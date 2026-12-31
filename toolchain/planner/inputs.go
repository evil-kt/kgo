package main

import (
	"bytes"
	"encoding/json"
	"fmt"
	"go/ast"
	"go/build"
	"go/parser"
	"go/token"
	"io"
	"io/fs"
	"os"
	"path/filepath"
	"sort"
	"strconv"
	"strings"
)

// The launcher and the AmiGo run in separate processes. Retain logical
// filenames for package selection, and only substitute bytes when reading.
var sourceFiles map[string]string

func sourcePath(name string) string {
	if replacement, ok := sourceFiles[name]; ok {
		return replacement
	}
	return name
}

func sourceBytes(path string) ([]byte, error) { return os.ReadFile(sourcePath(path)) }

// MatchFile accepts non-Go assembler files, applying Go's filename, release,
// tool, user, cgo and OS tags without trying to parse a Kotlin package as Go.
func matchKotlin(ctx build.Context, name string, data []byte) (bool, error) {
	if !strings.HasSuffix(name, ".kt") {
		return false, nil
	}
	if ctx.UseAllFiles {
		return true, nil
	}
	ctx.OpenFile = func(string) (io.ReadCloser, error) { return io.NopCloser(bytes.NewReader(data)), nil }
	ok, err := ctx.MatchFile(".", strings.TrimSuffix(filepath.Base(name), ".kt")+".s")
	if err != nil {
		return false, fmt.Errorf("%s: invalid Kotlin build constraint: %w", name, err)
	}
	return ok, nil
}

func configureTarget(sdk string, options []string) {
	targetContext.GOROOT = sdk
	if tags := goFlag(options, "-tags"); tags != "" {
		targetContext.BuildTags = strings.FieldsFunc(tags, func(r rune) bool { return r == ',' || r == ' ' })
	}
	for _, name := range []string{"race", "msan", "asan"} {
		for _, flag := range options {
			if flag == "-"+name || flag == "-"+name+"=true" {
				targetContext.ToolTags = append(targetContext.ToolTags, name)
			}
		}
	}
	// The AmiGo may have been compiled with a different SDK.
	if data, err := os.ReadFile(filepath.Join(sdk, "VERSION")); err == nil {
		line, _, _ := strings.Cut(string(data), "\n")
		if suffix, ok := strings.CutPrefix(line, "go1."); ok {
			minor, _, _ := strings.Cut(suffix, ".")
			if m, e := strconv.Atoi(minor); e == nil && m > 0 && m < 1000 {
				targetContext.ReleaseTags = nil
				for k := 1; k <= m; k++ {
					targetContext.ReleaseTags = append(targetContext.ReleaseTags, fmt.Sprintf("go1.%d", k))
				}
			}
		}
	}
}

// A shared immutable view for CLI overlays, PSI import collection, the Go
// type checker and IDE inputs. Backings keep the logical Kotlin basename.
func stageSources(root, temp string, edits map[string]string) error {
	for logical, text := range edits {
		if !filepath.IsLocal(logical) || filepath.Clean(logical) != logical ||
			strings.ContainsAny(logical, "\x00\r\n") {
			return fmt.Errorf("invalid overlay path %q", logical)
		}
		file := filepath.Join(root, logical)
		dir, err := filepath.EvalSymlinks(filepath.Dir(file))
		if err != nil || dir != filepath.Dir(file) || !within(root, dir) {
			return fmt.Errorf("invalid overlay directory %s", logical)
		}
		for d := dir; d != root; d = filepath.Dir(d) {
			if _, e := os.Stat(filepath.Join(d, "go.mod")); e == nil {
				return fmt.Errorf("overlay crosses module at %s", logical)
			}
		}
		st, err := os.Lstat(file)
		if err != nil && !os.IsNotExist(err) || err == nil && !st.Mode().IsRegular() {
			return fmt.Errorf("invalid overlay target %s", file)
		}
		switch filepath.Ext(logical) {
		case ".go":
			if err != nil || strings.HasSuffix(file, "_test.go") {
				return fmt.Errorf("Go overlay requires an existing non-test source: %s", file)
			}
			selected, e := targetContext.MatchFile(dir, filepath.Base(file))
			if e != nil || !selected {
				return fmt.Errorf("Go overlay target is not active: %s", file)
			}
		case ".kt":
		default:
			return fmt.Errorf("expected a .kt or .go overlay: %s", file)
		}
		if err == nil {
			data, e := os.ReadFile(file)
			if e != nil {
				return e
			}
			if string(data) == text {
				continue
			}
		}
		target := filepath.Join(temp, "inputs", logical)
		if err := os.MkdirAll(filepath.Dir(target), 0700); err != nil {
			return err
		}
		if err := os.WriteFile(target, []byte(text), 0600); err != nil {
			return err
		}
		if sourceFiles == nil {
			sourceFiles = map[string]string{}
		}
		sourceFiles[file] = target
	}
	return nil
}

func readEdits(root, temp string) error {
	var edits map[string]string
	if err := json.NewDecoder(os.Stdin).Decode(&edits); err != nil {
		return fmt.Errorf("workspace inputs: %w", err)
	}
	return stageSources(root, temp, edits)
}

// Existing Go files can be replaced using the same authorized AST operation
// used to move handwritten sources out of a mixed package cycle.
func readOverlay(root, cwd, temp, path string) error {
	raw, err := os.ReadFile(absoluteFrom(cwd, path))
	if err != nil {
		return err
	}
	var overlay struct{ Replace map[string]string }
	if err := json.Unmarshal(raw, &overlay); err != nil {
		return err
	}
	edits := map[string]string{}
	seen := map[string]bool{}
	for name, backing := range overlay.Replace {
		file := absoluteFrom(cwd, name)
		rel, e := filepath.Rel(root, file)
		if e != nil || !filepath.IsLocal(rel) || seen[rel] {
			return fmt.Errorf("conflicting or non-local overlay %s", file)
		}
		seen[rel] = true
		if backing == "" {
			if !strings.HasSuffix(file, ".kt") {
				return fmt.Errorf("only Kotlin sources can be removed by a mixed overlay: %s", file)
			}
			if sourceFiles == nil {
				sourceFiles = map[string]string{}
			}
			sourceFiles[file] = ""
			continue
		}
		data, e := os.ReadFile(absoluteFrom(cwd, backing))
		if e != nil {
			return e
		}
		edits[rel] = string(data)
	}
	return stageSources(root, temp, edits)
}

func sourceWalk(root string, visit fs.WalkDirFunc) error {
	// Additions in existing directories participate in the same scan order.
	added := map[string][]string{}
	for name, backing := range sourceFiles {
		if backing == "" || !strings.HasSuffix(name, ".kt") || !within(root, name) {
			continue
		}
		if _, err := os.Stat(name); os.IsNotExist(err) {
			d := filepath.Dir(name)
			added[d] = append(added[d], name)
		}
	}
	return filepath.WalkDir(root, func(path string, entry fs.DirEntry, err error) error {
		if err := visit(path, entry, err); err != nil {
			return err
		}
		names := added[path]
		sort.Strings(names)
		for _, name := range names {
			info, e := os.Stat(sourcePath(name))
			if e != nil {
				return e
			}
			if err := visit(name, fs.FileInfoToDirEntry(info), nil); err != nil {
				return err
			}
		}
		return nil
	})
}

func useInputs(files map[string]string) {
	sourceFiles = files
	if len(files) > 0 {
		targetContext.OpenFile = func(path string) (io.ReadCloser, error) { return os.Open(sourcePath(path)) }
	}
}

func parseGo(fs *token.FileSet, path string, mode parser.Mode) (*ast.File, error) {
	if backing, ok := sourceFiles[path]; ok {
		data, err := os.ReadFile(backing)
		if err != nil {
			return nil, err
		}
		return parser.ParseFile(fs, path, data, mode)
	}
	return parser.ParseFile(fs, path, nil, mode)
}

var goOverlay string

func prepareOverlay(temp string) error {
	useInputs(sourceFiles)
	goFiles := map[string]string{}
	for src, replacement := range sourceFiles {
		if !strings.HasSuffix(src, ".go") {
			continue
		}
		ok, e := targetContext.MatchFile(filepath.Dir(src), filepath.Base(src))
		if e != nil || !ok {
			return fmt.Errorf("Go replacement excluded by build constraints: %s", src)
		}
		goFiles[src] = replacement
	}
	if len(goFiles) == 0 {
		return nil
	}
	raw, err := json.Marshal(map[string]any{"Replace": goFiles})
	if err != nil {
		return err
	}
	goOverlay = filepath.Join(temp, "go-overlay.json")
	return os.WriteFile(goOverlay, raw, 0600)
}
