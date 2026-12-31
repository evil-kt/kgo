// Optional project convenience for the local runtime. This layer runs
// before the SDK driver and is independent of AmiGo registration.
package main

import (
	"encoding/json"
	"errors"
	"fmt"
	"github.com/IceCream-QAQ/MixGo/protocol"
	"os"
	"os/exec"
	"path/filepath"
	"slices"
	"strings"
	"syscall"

	"golang.org/x/mod/modfile"
)

const runtimeModule = "github.com/evil-kt/kgo/rt"

func launch(args []string) error {
	sdk := protocol.Setting("SDK")
	if !filepath.IsAbs(sdk) {
		return fmt.Errorf("source the project activation first")
	}
	tool := filepath.Join(sdk, "bin", "go")
	raw := func() error { return syscall.Exec(tool, append([]string{tool}, args...), os.Environ()) }
	if len(args) == 0 {
		return raw()
	}
	// Like cmd/go, accept -C both before a command and as its first flag.
	i := 0
	switch args[0] {
	case "build", "test", "list", "vet", "run", "kgobind":
		i = 1
	case "mod", "work":
		i = 2
	}
	if i < len(args) {
		arg := strings.TrimPrefix(args[i], "-")
		arg = strings.TrimPrefix(arg, "-")
		if value, eq := strings.CutPrefix(arg, "C="); (eq || arg == "C" && i+1 < len(args)) && strings.HasPrefix(args[i], "-") {
			end := i + 1
			if !eq {
				value = args[end]
				end++
			}
			if err := os.Chdir(value); err != nil {
				return err
			}
			args = append(args[:i:i], args[end:]...)
			if len(args) == 0 {
				return raw()
			}
		}
	}
	rest := args
	if len(rest) >= 2 && (rest[0] == "mod" && (rest[1] == "tidy" || rest[1] == "vendor") || rest[0] == "work" && rest[1] == "vendor") {
		return moduleMaintenance(tool, sdk, rest, raw)
	}
	switch rest[0] {
	case "build", "test", "list", "vet", "run", "kgobind":
	default:
		return raw()
	}

	cwd, err := os.Getwd()
	if err != nil {
		return err
	}
	root, err := kotlinRoot()
	if err != nil {
		return err
	}
	work, err := activeWorkFile(cwd, root)
	if err != nil {
		return err
	}
	if root == "" && work == "" {
		if rest[0] == "kgobind" {
			return fmt.Errorf("no go.mod found")
		}
		return raw()
	}
	options := buildOptions(rest)
	modFile := goFlag(options, "-modfile")
	if modFile != "" {
		if work != "" {
			return raw()
		} // native Go reports mutually exclusive flags
		modFile = absoluteFrom(cwd, modFile)
	}
	configureTarget(sdk, options)
	workspace := rest[0] == "kgobind" && slices.Contains(rest, "-workspace")
	overlay := goFlag(options, "-overlay")
	if workspace || overlay != "" {
		if root == "" || workspace && root != cwd {
			return fmt.Errorf("workspace analysis requires the go.mod directory")
		}
		base, err := os.MkdirTemp("", "kgo-editor-")
		if err != nil {
			return err
		}
		defer os.RemoveAll(base)
		if workspace {
			if overlay != "" {
				return fmt.Errorf("duplicate source overlays")
			}
			if err = readEdits(root, base); err != nil {
				return err
			}
		} else {
			if goFlag(nil, "-overlay") != "" {
				return fmt.Errorf("pass -overlay on the command line rather than GOFLAGS")
			}
			if err = readOverlay(root, cwd, base, overlay); err != nil {
				return err
			}
			rest = append(append([]string{rest[0]}, withoutFlag(options, "overlay")...), rest[1+len(options):]...)
			options = buildOptions(rest)
		}
		if err = prepareOverlay(base); err != nil {
			return err
		}
	}
	modules, err := catalog(sdk, root, modFile, work, false, goFlag(options, "-mod"))
	if err != nil {
		return err
	}
	targets, err := modules.targets(cwd, rest)
	if err != nil {
		return err
	}
	tests := rest[0] == "test" || rest[0] == "vet" || rest[0] == "list" || rest[0] == "kgobind" && slices.Contains(rest, "-test")
	plan, err := modules.plan(targets, tests)
	plan.Inputs = sourceFiles
	if err != nil {
		return err
	}
	if rest[0] == "kgobind" {
		for i := 1; i < len(rest); i++ {
			flag := rest[i]
			if flag == "-tags" && i+1 < len(rest) {
				i++
				continue
			}
			if flag != "-test" && flag != "-workspace" && flag != "-model" && !strings.HasPrefix(flag, "-tags=") {
				return fmt.Errorf("usage: go kgobind [-model | -workspace] [-test] [-tags=tags]")
			}
		}
		if workspace && slices.Contains(rest, "-model") {
			return fmt.Errorf("choose either -workspace or -model")
		}
		base, err := os.MkdirTemp("", "kgo-inputs-")
		if err != nil {
			return err
		}
		defer os.RemoveAll(base)
		if workspace {
			// Keep editor candidates and failures out of the normal build cache.
			cache := os.Getenv("KGO_CACHE")
			if cache == "" {
				cache, err = os.UserCacheDir()
				if err != nil {
					return err
				}
			}
			if err = os.Setenv("KGO_CACHE", filepath.Join(cache, "kgo-editor")); err != nil {
				return err
			}
			if err = modules.mount(&plan, base); err != nil {
				return err
			}
		}
		activePlan = &plan
		defer func() { activePlan = nil; activeJob = nil }()
		if workspace {
			return workspaceInputs(root, base, plan)
		}
		for i, m := range plan.Modules {
			if m.Root == root {
				activeJob = &plan.Modules[i]
				break
			}
		}
		return printKotlinBindings(slices.Contains(rest, "-model"))
	}
	if len(plan.Modules) == 0 {
		return raw()
	}
	tmp, err := os.MkdirTemp("", "kgo-build-")
	if err != nil {
		return err
	}
	defer os.RemoveAll(tmp)
	// Resolve /tmp and equivalent aliases before passing paths to Go.
	base, err := filepath.EvalSymlinks(tmp)
	if err != nil {
		return err
	}
	if err := modules.mount(&plan, base); err != nil {
		return err
	}
	var roots []protocol.ModuleRoot
	for _, m := range plan.Modules {
		if m.target() != root {
			roots = append(roots, protocol.ModuleRoot{Name: m.Path, Dir: m.target()})
		}
	}
	if len(roots) > 0 {
		if extra := os.Getenv("MIXGO_MODULES"); extra != "" {
			old, err := protocol.ModuleRoots(extra)
			if err != nil {
				return err
			}
			for _, m := range roots {
				if prev := old[m.Name]; prev != "" && prev != m.Dir {
					return fmt.Errorf("conflicting root for %s", m.Name)
				}
				delete(old, m.Name)
			}
			for id, dir := range old {
				roots = append(roots, protocol.ModuleRoot{Name: id, Dir: dir})
			}
		}
		if err := setManifest(base, "MIXGO_MODULES", roots); err != nil {
			return err
		}
	}
	if err := setManifest(base, "KGO_MODULE_PLAN", plan); err != nil {
		return err
	}
	if plan.ModFile != modFile {
		next := append([]string{rest[0], "-modfile=" + plan.ModFile}, withoutModfile(options)...)
		rest = append(next, rest[1+len(options):]...)
	}
	cmd := exec.Command(tool, rest...)
	cmd.Stdin, cmd.Stdout, cmd.Stderr = os.Stdin, os.Stdout, os.Stderr
	return cmd.Run()
}

func setManifest(base, key string, v any) error {
	data, err := json.Marshal(v)
	if err != nil {
		return err
	}
	file := filepath.Join(base, key+".json")
	if err = os.WriteFile(file, data, 0600); err != nil {
		return err
	}
	return os.Setenv(key, file)
}

// Never interpret flags meant for the compiled application as driver flags.
func buildOptions(command []string) []string {
	args := command[1:]
	for i := 0; i < len(args); i++ {
		a := args[i]
		if a == "--" || command[0] == "test" && a == "-args" {
			return args[:i]
		}
		if command[0] == "run" && !strings.HasPrefix(a, "-") {
			return args[:i]
		}
		if consumesArgument(a) {
			i++
		}
	}
	return args
}
func consumesArgument(a string) bool {
	if strings.HasPrefix(a, "--") {
		a = a[1:]
	}
	switch a {
	case "-o", "-tags", "-mod", "-modfile", "-overlay", "-coverpkg", "-exec", "-run", "-bench", "-count", "-p", "-ldflags", "-gcflags", "-asmflags", "-covermode", "-pgo", "-buildmode", "-compiler", "-toolexec", "-pkgdir", "-installsuffix", "-vet", "-timeout", "-parallel", "-coverprofile", "-shuffle", "-f", "-fmt", "-list":
		return true
	}
	return false
}

func withoutModfile(args []string) []string { return withoutFlag(args, "modfile") }

func withoutFlag(args []string, key string) []string {
	var out []string
	for i := 0; i < len(args); i++ {
		opt := strings.TrimPrefix(args[i], "-")
		if opt == key || opt == "-"+key {
			i++
			continue
		}
		if strings.HasPrefix(opt, key+"=") || strings.HasPrefix(opt, "-"+key+"=") {
			continue
		}
		out = append(out, args[i])
	}
	return out
}

// Never place an overlay under GOMODCACHE. Go rejects this and its contents
// are shared by unrelated builds. Only selected Kotlin dependencies need a
// private source mirror. No dependency go.mod or go.sum is changed.
func (c *moduleCatalog) mount(plan *modulePlan, tmp string) error {
	mirrors := map[string]string{}
	for i, job := range plan.Modules {
		m := c.modules[job.Path]
		if !m.cached {
			continue
		}
		dst := filepath.Join(tmp, fmt.Sprintf("source%d", i))
		if err := os.CopyFS(dst, os.DirFS(m.root)); err != nil {
			return err
		}
		mirrors[m.path] = dst
		plan.Modules[i].Mount = dst
	}
	rt := os.Getenv("KGO_LOCAL_RT")
	if c.modules[runtimeModule] != nil {
		rt = ""
	}
	for _, m := range c.order {
		if !m.main {
			continue
		}
		for _, r := range m.mod.Require {
			if r.Mod.Path == runtimeModule {
				rt = ""
			}
		}
	}
	if c.vendor != "" {
		return c.mountVendor(plan, tmp, rt)
	}
	if rt == "" && len(mirrors) == 0 {
		return nil
	}
	if c.workspace != nil {
		w := c.workspace
		var dirs []*modfile.Use
		for _, u := range w.Use {
			dirs = append(dirs, &modfile.Use{Path: absoluteFrom(filepath.Dir(c.workFile), u.Path), ModulePath: u.ModulePath})
		}
		if rt != "" {
			dirs = append(dirs, &modfile.Use{Path: rt, ModulePath: runtimeModule})
		}
		w.SetUse(dirs)
		for _, r := range slices.Clone(w.Replace) {
			if r.New.Version == "" && !filepath.IsAbs(r.New.Path) {
				if err := w.AddReplace(r.Old.Path, r.Old.Version, absoluteFrom(filepath.Dir(c.workFile), r.New.Path), ""); err != nil {
					return err
				}
			}
		}
		for name, path := range mirrors {
			if err := w.AddReplace(name, "", path, ""); err != nil {
				return err
			}
		}
		w.Cleanup()
		file := filepath.Join(tmp, "go.work")
		if err := writePrivateModule(file, modfile.Format(w.Syntax), c.workFile+".sum", file+".sum"); err != nil {
			return err
		}
		return os.Setenv("GOWORK", file)
	}
	if c.primary == nil {
		return fmt.Errorf("missing main module")
	}
	f := c.primary.mod
	for name, path := range mirrors {
		for _, r := range slices.Clone(f.Replace) {
			if r.Old.Path == name {
				if err := f.DropReplace(name, r.Old.Version); err != nil {
					return err
				}
			}
		}
		if err := f.AddReplace(name, "", path, ""); err != nil {
			return err
		}
	}
	if rt != "" {
		const version = "v0.0.0"
		replaced := false
		for _, r := range f.Replace {
			if r.Old.Path == runtimeModule && (r.Old.Version == "" || r.Old.Version == version) {
				replaced = true
			}
		}
		if !replaced {
			if err := f.AddReplace(runtimeModule, "", rt, ""); err != nil {
				return err
			}
		}
		if err := f.AddRequire(runtimeModule, version); err != nil {
			return err
		}
	}
	f.Cleanup()
	data, err := f.Format()
	if err != nil {
		return err
	}
	sums := filepath.Join(c.primary.root, "go.sum")
	if plan.ModFile != "" {
		sums = strings.TrimSuffix(plan.ModFile, ".mod") + ".sum"
	}
	plan.ModFile = filepath.Join(tmp, "project.mod")
	return writePrivateModule(plan.ModFile, data, sums, filepath.Join(tmp, "project.sum"))
}

func writePrivateModule(file string, data []byte, source, sum string) error {
	if err := os.WriteFile(file, data, 0600); err != nil {
		return err
	}
	if b, err := os.ReadFile(source); err == nil {
		return os.WriteFile(sum, b, 0600)
	} else if !errors.Is(err, os.ErrNotExist) {
		return err
	}
	return nil
}
