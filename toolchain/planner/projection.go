package main

import (
	"bytes"
	"crypto/sha256"
	"encoding/json"
	"fmt"
	"io"
	"io/fs"
	"os"
	"os/exec"
	"path/filepath"
	"sort"
	"strings"
)

// A local package may depend on a declaration which has not yet been
// injected. Its lexical view is built by kotlinStubs. For a complete Go
// dependency use the Go type checker, including its selected dependencies.
func bindModels(root string, units []*kotlinUnit) error {
	var paths []string
	var bound []*kotlinUnit
	names := map[string]string{}
	for _, u := range units {
		mixed := false
		if activePlan != nil {
			for _, m := range activePlan.Modules {
				if m.Path == u.path || strings.HasPrefix(u.path, m.Path+"/") {
					mixed = true
					break
				}
			}
		}
		if mixed && !completeGoPackage(root, u.path) {
			continue
		}
		name := strings.ReplaceAll(u.path, "/", "_") + ".json"
		if prev := names[name]; prev != "" {
			return fmt.Errorf("ambiguous Go binding file for %s and %s", prev, u.path)
		}
		names[name] = u.path
		paths = append(paths, u.path)
		bound = append(bound, u)
	}
	if len(paths) == 0 {
		return nil
	}
	sort.Strings(paths)
	data, err := goModels(root, paths)
	if err != nil {
		return err
	}
	for _, u := range bound {
		u.model = data[u.path]
		if len(u.model) == 0 {
			return fmt.Errorf("missing Go binding for %s", u.path)
		}
	}
	return nil
}

// A Go-only subpackage inside a mixed module can still have a complete
// checked API. Inspect its selected graph before choosing the fallback:
// do not run go/packages on any unresolved Kotlin-to-Go-to-Kotlin edge.
func completeGoPackage(root, path string) bool {
	env, err := binderEnvironment()
	if err != nil {
		return false
	}
	args := []string{"list", "-deps", "-e", "-json=Dir,ImportPath,Standard,Error"}
	if tags := targetContext.BuildTags; len(tags) > 0 {
		args = append(args, "-tags="+strings.Join(tags, ","))
	}
	cmd := exec.Command(filepath.Join(targetContext.GOROOT, "bin", "go"), append(args, path)...)
	cmd.Dir, cmd.Env = root, env
	data, e := cmd.Output()
	if e != nil {
		return false
	}
	decoder := json.NewDecoder(bytes.NewReader(data))
	found := false
	for {
		var p struct {
			Dir, ImportPath string
			Standard        bool
			Error           *struct{ Err string }
		}
		if e := decoder.Decode(&p); e == io.EOF {
			return found
		} else if e != nil {
			return false
		}
		if p.Error != nil {
			return false
		}
		if p.Standard {
			continue
		}
		if p.ImportPath == path {
			found = true
		}
		entries, e := os.ReadDir(p.Dir)
		if e != nil {
			return false
		}
		for _, file := range entries {
			if ktSource(file) && !strings.HasSuffix(file.Name(), "_test.kt") {
				src := filepath.Join(p.Dir, file.Name())
				if sourcePath(src) == "" {
					continue
				}
				data, err := sourceBytes(src)
				if err != nil {
					return false
				}
				if ok, e := matchKotlin(targetContext, src, data); e != nil || ok {
					return false
				}
			}
		}
	}
}

func projectionMode() string {
	if activePlan != nil && activePlan.Vendor != "" {
		return "-mod=vendor"
	}
	return "-mod=readonly"
}
func binderEnvironment() ([]string, error) {
	c := targetContext
	sdk := c.GOROOT
	flags := []string{projectionMode()}
	if goOverlay != "" {
		flags = append(flags, "-overlay="+goOverlay)
	}
	if activePlan != nil && activePlan.ModFile != "" {
		flags = append(flags, "-modfile="+activePlan.ModFile)
	}
	var opts []string
	for _, s := range flags {
		if strings.ContainsAny(s, " \t") {
			quote := "'"
			if strings.Contains(s, quote) {
				quote = "\""
			}
			if strings.Contains(s, quote) {
				return nil, fmt.Errorf("unrepresentable Go module flag %q", s)
			}
			s = quote + s + quote
		}
		opts = append(opts, s)
	}
	env := append(os.Environ(), "GOTOOLCHAIN=local", "GOFLAGS="+strings.Join(opts, " "),
		"KGO_BIND_OVERLAY="+goOverlay,
		"GOROOT="+sdk, "PATH="+filepath.Join(sdk, "bin")+string(os.PathListSeparator)+os.Getenv("PATH"),
		"GOOS="+c.GOOS, "GOARCH="+c.GOARCH, "CGO_ENABLED="+map[bool]string{true: "1", false: "0"}[c.CgoEnabled],
		"MIXGO_AMIGOS=", "MIXGO_PROVIDERS=", "GO_AST_PROVIDERS=")
	return env, nil
}

// Before a hit, ask Go which sources belong to the active build. Hash the
// selected graph, including changes inside a local replacement or a package
// referenced by an exported signature. The K2 cache sees model content, so
// an unchanged API can still reuse a prior compilation.
func modelKey(tool, root string, paths []string, env []string) ([32]byte, error) {
	var none [32]byte
	digest, err := fileHash(tool)
	if err != nil {
		return none, err
	}
	c := targetContext
	h := sha256.New()
	fmt.Fprintf(h, "kgo-model/v1 %x %q %q %q %q %q %q %t %q %q %q\n", digest, paths, c.GOROOT, c.GOOS, c.GOARCH, c.Compiler, c.BuildTags, c.CgoEnabled, c.ToolTags, c.ReleaseTags, os.Getenv("GOEXPERIMENT"))
	args := []string{"list", "-deps", "-json=Dir,ImportPath,GoFiles,CgoFiles,HFiles,Module"}
	if len(c.BuildTags) > 0 {
		args = append(args, "-tags="+strings.Join(c.BuildTags, ","))
	}
	cmd := exec.Command(filepath.Join(c.GOROOT, "bin", "go"), append(args, paths...)...)
	cmd.Dir, cmd.Env = root, env
	var stderr bytes.Buffer
	cmd.Stderr = &stderr
	data, err := cmd.Output()
	if err != nil {
		return none, fmt.Errorf("loading Go projection inputs: %w: %s", err, strings.TrimSpace(stderr.String()))
	}
	dec := json.NewDecoder(bytes.NewReader(data))
	for {
		var p struct {
			Dir, ImportPath           string
			GoFiles, CgoFiles, HFiles []string
			Module                    *struct {
				Path, Version string
				Replace       *struct{ Path, Version string }
			}
		}
		if e := dec.Decode(&p); e == io.EOF {
			break
		} else if e != nil {
			return none, e
		}
		info, e := json.Marshal(p.Module)
		if e != nil {
			return none, e
		}
		fmt.Fprintf(h, "%q %q %s\n", stableSource(p.Dir), p.ImportPath, info)
		for _, files := range [][]string{p.GoFiles, p.CgoFiles, p.HFiles} {
			for _, file := range files {
				sum, e := fileHash(sourcePath(absoluteFrom(p.Dir, file)))
				if e != nil {
					return none, e
				}
				fmt.Fprintf(h, "%q %x\n", file, sum)
			}
		}
	}
	return [32]byte(h.Sum(nil)), nil
}

func goModels(root string, paths []string) (map[string][]byte, error) {
	self, err := os.Executable()
	if err != nil {
		return nil, err
	}
	tool := filepath.Join(filepath.Dir(self), "kgo-bind")
	env, err := binderEnvironment()
	if err != nil {
		return nil, err
	}
	trace := os.Getenv("KGO_TRACE") == "1"
	useCache := !request.Rebuild && os.Getenv("KGO_NOCACHE") != "1"
	var key [32]byte
	if useCache {
		key, err = modelKey(tool, root, paths, env)
		if err != nil {
			return nil, err
		}
		if b, e := cacheRead(key); e == nil {
			var models map[string][]byte
			if json.Unmarshal(b, &models) == nil && len(models) == len(paths) {
				if trace {
					fmt.Fprintf(os.Stderr, "kgo: projection cache hit %v\n", paths)
				}
				return models, nil
			}
		}
	}
	if trace {
		fmt.Fprintf(os.Stderr, "kgo: loading Go types %v\n", paths)
	}
	work, err := os.MkdirTemp("", "kgo-types-")
	if err != nil {
		return nil, err
	}
	defer os.RemoveAll(work)
	args := []string{"-native", "-dir", root, "-out", work}
	if tags := targetContext.BuildTags; len(tags) > 0 {
		args = append(args, "-tags", strings.Join(tags, ","))
	}
	cmd := exec.Command(tool, append(args, paths...)...)
	cmd.Dir, cmd.Env = root, env
	out, e := cmd.CombinedOutput()
	if e != nil {
		return nil, fmt.Errorf("loading Go types: %w: %s", e, strings.TrimSpace(string(out)))
	}
	models := map[string][]byte{}
	for _, path := range paths {
		data, e := os.ReadFile(filepath.Join(work, strings.ReplaceAll(path, "/", "_")+".json"))
		if e != nil {
			return nil, e
		}
		if activePlan != nil && activePlan.VendorMount != "" {
			src, _ := json.Marshal(activePlan.VendorMount + string(os.PathSeparator))
			dst, _ := json.Marshal(activePlan.Vendor + string(os.PathSeparator))
			data = bytes.ReplaceAll(data, src[:len(src)-1], dst[:len(dst)-1])
		}
		var header struct{ Path string }
		if err := json.Unmarshal(data, &header); err != nil || header.Path != path {
			return nil, fmt.Errorf("unexpected Go API model for %s", path)
		}
		models[path] = data
	}
	if useCache {
		after, err := modelKey(tool, root, paths, env)
		if err != nil {
			return nil, err
		}
		if after != key {
			return nil, fmt.Errorf("Go projection inputs changed, please retry")
		}
		data, e := json.Marshal(models)
		if e != nil {
			return nil, e
		}
		if err = cacheWrite(key, data); err != nil && trace {
			fmt.Fprintf(os.Stderr, "kgo: cannot save Go types: %v\n", err)
		}
	}
	return models, nil
}

func renderBindings(units []*kotlinUnit, snapshot map[string]string) error {
	var anyModel bool
	for _, u := range units {
		anyModel = anyModel || len(u.model) > 0 || len(u.headers) > 0
		if !anyModel {
			for _, src := range u.kt {
				data, err := sourceBytes(src)
				if err != nil {
					return err
				}
				if bytes.Contains(data, []byte("gokotlin")) {
					anyModel = true
					break
				}
			}
		}
	}
	if !anyModel {
		return nil
	}
	dir, err := os.MkdirTemp("", "kgo-headers-")
	if err != nil {
		return err
	}
	defer os.RemoveAll(dir)
	var imports, sources []string
	for i, u := range units {
		for _, path := range u.kt {
			sources = append(sources, sourcePath(path))
		}
		for _, api := range u.headers {
			sub := filepath.Join(dir, "dependency", fmt.Sprint(i))
			if err := os.MkdirAll(sub, 0700); err != nil {
				return err
			}
			path := filepath.Join(sub, api.name)
			if err := os.WriteFile(path, api.data, 0600); err != nil {
				return err
			}
			sources = append(sources, path)
		}
		if len(u.model) == 0 {
			continue
		}
		job := filepath.Join(dir, fmt.Sprint(i))
		if err := os.Mkdir(job, 0700); err != nil {
			return err
		}
		name := fmt.Sprintf("GoDecls%d.kt", i)
		for file, data := range map[string][]byte{name: []byte(snapshot[name]), "path.txt": []byte(u.path), "model.json": u.model} {
			if err = os.WriteFile(filepath.Join(job, file), data, 0600); err != nil {
				return err
			}
		}
		if u.qualifier {
			if err := os.WriteFile(filepath.Join(job, "qualifier"), nil, 0600); err != nil {
				return err
			}
		}
		imports = append(imports, filepath.Join(fmt.Sprint(i), name))
	}
	for file, lines := range map[string][]string{"imports.txt": imports, "sources.txt": sources} {
		for _, v := range lines {
			if strings.ContainsAny(v, "\r\n") {
				return fmt.Errorf("line breaks in projection paths")
			}
		}
		if err := os.WriteFile(filepath.Join(dir, file), []byte(strings.Join(lines, "\n")), 0600); err != nil {
			return err
		}
	}
	j, err := engineCommand(os.Getenv("KGO_ENGINE"), "kgo.ProjectionKt", []string{dir})
	if err != nil {
		return err
	}
	j.Stdout, j.Stderr = os.Stderr, os.Stderr
	if err = j.Run(); err != nil {
		return fmt.Errorf("rendering Kotlin bindings: %w", err)
	}
	removed, err := os.ReadFile(filepath.Join(dir, "replaced.txt"))
	if err != nil {
		return err
	}
	for _, name := range strings.Fields(string(removed)) {
		delete(snapshot, name)
	}
	root := filepath.Join(dir, "extensions")
	if _, err := os.Stat(root); os.IsNotExist(err) {
		return nil
	}
	return filepath.WalkDir(root, func(path string, d fs.DirEntry, e error) error {
		if e != nil {
			return e
		}
		if !d.Type().IsRegular() || !strings.HasSuffix(path, ".kt") {
			return nil
		}
		name, err := filepath.Rel(root, path)
		if err != nil {
			return err
		}
		b, err := os.ReadFile(path)
		if err != nil {
			return err
		}
		snapshot[filepath.ToSlash(name)] = string(b)
		return nil
	})
}
