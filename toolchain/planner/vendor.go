package main

import (
	"fmt"
	"github.com/IceCream-QAQ/MixGo/protocol"
	"go/version"
	"os"
	"os/exec"
	"path/filepath"
	"slices"
	"strings"

	"golang.org/x/mod/modfile"
	"golang.org/x/mod/module"
	"golang.org/x/mod/semver"
)

// A vendored build must see the selected vendor tree even when the
// original replacement or module cache is missing. Let Go validate the
// original modules.txt before providing an additional local runtime.
func (c *moduleCatalog) vendoring(mode string) (bool, error) {
	if mode != "" && mode != "vendor" {
		return false, nil
	}
	root, lang, minLang := c.project, "", "go1.14"
	if c.workspace != nil {
		root = filepath.Dir(c.workFile)
		minLang = "go1.22"
		if c.workspace.Go != nil {
			lang = "go" + c.workspace.Go.Version
		}
	} else if c.primary != nil && c.primary.mod.Go != nil {
		lang = "go" + c.primary.mod.Go.Version
	}
	vendor := filepath.Join(root, "vendor")
	file := filepath.Join(vendor, "modules.txt")
	data, err := os.ReadFile(file)
	if os.IsNotExist(err) {
		return false, nil
	}
	if err != nil {
		return false, err
	}
	if mode == "" {
		if version.Compare(lang, minLang) < 0 {
			return false, nil
		}
		if strings.HasPrefix(string(data), "## workspace") != (c.workspace != nil) {
			return false, nil
		}
	}
	args := []string{"list", "-m", "-mod=vendor"}
	if c.modFile != "" {
		args = append(args, "-modfile="+c.modFile)
	}
	cmd := exec.Command(filepath.Join(c.sdk, "bin", "go"), args...)
	cmd.Dir = c.project
	cmd.Env = append(os.Environ(), "GOTOOLCHAIN=local", "GOFLAGS=", "GOPROXY=off")
	if log, e := cmd.CombinedOutput(); e != nil {
		return false, fmt.Errorf("Go vendor selection: %s", strings.TrimSpace(string(log)))
	}
	c.vendor = vendor
	return true, nil
}

// Modern Go deliberately leaves dependency go.mod files out of vendor.
// Use the same module keys as Go and index each selected directory with
// nested modules excluded. The original tree stays read-only.
func (c *moduleCatalog) vendorModules() error {
	data, err := os.ReadFile(filepath.Join(c.vendor, "modules.txt"))
	if err != nil {
		return err
	}
	var names []string
	for _, line := range strings.Split(string(data), "\n") {
		f := strings.Fields(line)
		if len(f) < 3 || f[0] != "#" || !semver.IsValid(f[2]) || f[1] == runtimeModule || c.modules[f[1]] != nil {
			continue
		}
		if err := module.CheckImportPath(f[1]); err != nil {
			return err
		}
		name := f[1]
		root := filepath.Join(c.vendor, filepath.FromSlash(name))
		if !within(c.vendor, root) {
			return fmt.Errorf("invalid vendored module %s", name)
		}
		if _, err := os.Stat(root); os.IsNotExist(err) {
			continue
		}
		file, err := modfile.Parse("go.mod", []byte("module "+modfile.AutoQuote(name)+"\n"), nil)
		if err != nil {
			return err
		}
		m := &projectModule{path: name, root: root, mod: file, vendored: true}
		c.modules[name] = m
		c.order = append(c.order, m)
		names = append(names, name)
	}
	// All vendored packages share the already selected versions.
	// Build one immutable list instead of a copy for every module.
	var selected []*modfile.Require
	for _, name := range names {
		m := c.modules[name]
		selected = append(selected, &modfile.Require{Mod: module.Version{Path: name}})
		if i := strings.LastIndexByte(name, '/'); i >= 0 {
			if parent := c.byPath(name[:i]); parent != nil && parent.vendored {
				parent.excluded = append(parent.excluded, m.root)
			}
		}
	}
	for _, name := range names {
		m := c.modules[name]
		m.mod.Require = selected
		if err := m.indexMode(c.maintenance); err != nil {
			return err
		}
	}
	slices.SortFunc(c.order, func(a, b *projectModule) int { return strings.Compare(a.path, b.path) })
	return nil
}

func stableSource(p string) string {
	if activePlan != nil && activePlan.VendorMount != "" && within(activePlan.VendorMount, p) {
		if rel, e := filepath.Rel(activePlan.VendorMount, p); e == nil {
			return filepath.Join(activePlan.Vendor, rel)
		}
	}
	return p
}

func (c *moduleCatalog) mountVendor(plan *modulePlan, tmp, rt string) error {
	need := rt != ""
	for _, job := range plan.Modules {
		need = need || c.modules[job.Path].vendored
	}
	if !need {
		return nil
	}
	if plan.ModFile != "" {
		return fmt.Errorf("cannot combine -modfile with a temporary runtime workspace in vendor mode")
	}
	w := c.workspace
	if w == nil {
		lang := "1.26.0"
		if g := c.primary.mod.Go; g != nil && version.Compare("go"+g.Version, "go"+lang) > 0 {
			lang = g.Version
		}
		var err error
		w, err = modfile.ParseWork("go.work", []byte("go "+lang+"\n"), nil)
		if err != nil {
			return err
		}
	}
	var use []*modfile.Use
	for _, m := range c.order {
		if m.main {
			use = append(use, &modfile.Use{Path: m.root, ModulePath: m.path})
		}
	}
	if rt != "" {
		use = append(use, &modfile.Use{Path: rt, ModulePath: runtimeModule})
	}
	w.SetUse(use)
	dest := filepath.Join(tmp, "vendor")
	plan.VendorMount = dest
	if err := os.CopyFS(dest, os.DirFS(c.vendor)); err != nil {
		return err
	}
	// A workspace and a single-module vendor tree have different metadata.
	// Translate the already validated local replacements to the private
	// copy, so that relative paths and spaces in the workspace remain safe.
	file := filepath.Join(dest, "modules.txt")
	data, err := os.ReadFile(file)
	if err != nil {
		return err
	}
	lines := strings.Split(string(data), "\n")
	for i, line := range lines {
		f := strings.Fields(line)
		if len(f) < 4 || f[0] != "#" || f[len(f)-2] != "=>" {
			continue
		}
		if err = module.CheckImportPath(f[1]); err != nil {
			return err
		}
		oldVersion := ""
		if len(f) == 5 {
			oldVersion = f[2]
		}
		dst := "./vendor/" + f[1]
		if err = w.AddReplace(f[1], oldVersion, dst, ""); err != nil {
			return err
		}
		f[len(f)-1] = dst
		lines[i] = strings.Join(f, " ")
	}
	if lines[0] != "## workspace" {
		lines = append([]string{"## workspace"}, lines...)
	}
	if err = os.WriteFile(file, []byte(strings.Join(lines, "\n")), 0600); err != nil {
		return err
	}
	for i, job := range plan.Modules {
		if m := c.modules[job.Path]; m.vendored {
			dir := filepath.Join(dest, filepath.FromSlash(m.path))
			plan.Modules[i].Mount = dir
			if err = os.WriteFile(filepath.Join(dir, "go.mod"), []byte("module "+modfile.AutoQuote(m.path)+"\n"), 0600); err != nil {
				return err
			}
		}
	}
	w.Cleanup()
	filename := filepath.Join(tmp, "go.work")
	if err = os.WriteFile(filename, modfile.Format(w.Syntax), 0600); err != nil {
		return err
	}
	return os.Setenv("GOWORK", filename)
}

// A mixed cyclic component creates a private Go implementation package
// during lowering. Recent Go versions require every vendored package to
// appear in modules.txt. This is the launcher's disposable copy only.
func registerVendorUnits(job moduleJob, units []protocol.Injection) error {
	mount := activePlan.VendorMount
	file := os.Getenv("KGO_MODULE_PLAN")
	if !filepath.IsAbs(file) || filepath.Base(file) != "KGO_MODULE_PLAN.json" || mount != filepath.Join(filepath.Dir(file), "vendor") || !within(mount, job.Mount) {
		return fmt.Errorf("invalid private vendor root")
	}
	seen := map[string]bool{}
	var packages []string
	for _, u := range units {
		dir := filepath.ToSlash(filepath.Dir(u.Path))
		if !strings.HasPrefix(dir, "internal/kgoscc") || seen[dir] {
			continue
		}
		seen[dir] = true
		packages = append(packages, job.Path+"/"+dir)
	}
	if len(packages) == 0 {
		return nil
	}
	slices.Sort(packages)
	index := filepath.Join(mount, "modules.txt")
	if info, e := os.Lstat(index); e != nil || !info.Mode().IsRegular() {
		return fmt.Errorf("missing private vendor index")
	}
	data, err := os.ReadFile(index)
	if err != nil {
		return err
	}
	lines := strings.Split(string(data), "\n")
	for i, line := range lines {
		f := strings.Fields(line)
		if len(f) < 3 || f[0] != "#" || f[1] != job.Path || !semver.IsValid(f[2]) {
			continue
		}
		end := i + 1
		for end < len(lines) && strings.HasPrefix(lines[end], "##") {
			end++
		}
		lines = slices.Insert(lines, end, packages...)
		return os.WriteFile(index, []byte(strings.Join(lines, "\n")), 0600)
	}
	return fmt.Errorf("missing vendored module %s", job.Path)
}
