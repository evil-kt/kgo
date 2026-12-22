// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

// Package app implements the gokt-bind command line.
package app

import (
	"bytes"
	"encoding/json"
	"flag"
	"fmt"
	"go/version"
	"io"
	"os"
	"path/filepath"
	"strings"

	"github.com/evil-kt/kgo/bind/internal/load"
	"github.com/evil-kt/kgo/bind/internal/model"
	"github.com/evil-kt/kgo/bind/internal/walk"
)

// Exit codes.
const (
	ExitOK    = 0
	ExitError = 1 // packages could not be loaded or output not written
	ExitUsage = 2
)

// FileName is the output file name for an import path: "/" becomes "_",
// e.g. "net/http" -> "net_http.json".
func FileName(importPath string) string {
	return strings.ReplaceAll(importPath, "/", "_") + ".json"
}

// Run executes gokt-bind: gokt-bind [-dir <module>] [-tags a,b] -out <dir> <pkg>...
// env is the full environment for the go command.
func Run(args, env []string, stderr io.Writer) int {
	fs := flag.NewFlagSet("gokt-bind", flag.ContinueOnError)
	fs.SetOutput(stderr)
	dir := fs.String("dir", ".", "module directory packages are resolved in")
	tags := fs.String("tags", "", "comma separated Go build tags (go build -tags) that select the files of the packages")
	native := fs.Bool("native", false, "include source positions, native type and method information")
	out := fs.String("out", "", "output directory for <pkg>.json files")
	if err := fs.Parse(args); err != nil {
		return ExitUsage
	}
	if *out == "" || fs.NArg() == 0 {
		fmt.Fprintln(stderr, "usage: gokt-bind [-dir <module>] [-tags a,b] -out <dir> <pkg>...")
		return ExitUsage
	}
	pkgs, err := load.PackagesTags(*dir, env, *tags, fs.Args()...)
	if err != nil {
		fmt.Fprintln(stderr, err)
		return ExitError
	}
	if err := os.MkdirAll(*out, 0o755); err != nil {
		fmt.Fprintln(stderr, err)
		return ExitError
	}
	var models []*model.Package
	if *native {
		models = walk.NativePackages(pkgs)
	}
	for i, p := range pkgs {
		var api *model.Package
		if !*native {
			api = walk.Package(p)
		} else {
			api = models[i]
			// The same binary can target several installed SDKs.
			if root := os.Getenv("GOROOT"); filepath.IsAbs(root) {
				if data, e := os.ReadFile(filepath.Join(root, "VERSION")); e == nil {
					name, _, _ := strings.Cut(string(data), "\n")
					if lang := version.Lang(strings.TrimSpace(name)); lang != "" {
						api.GoVersion = lang
					}
				}
			}
		}
		data, err := Marshal(api)
		if err == nil {
			err = os.WriteFile(filepath.Join(*out, FileName(p.PkgPath)), data, 0o644)
		}
		if err != nil {
			fmt.Fprintln(stderr, err)
			return ExitError
		}
	}
	return ExitOK
}

// Marshal renders v as 2-space indented JSON with a trailing newline and
// without HTML escaping.
func Marshal(v any) ([]byte, error) {
	var buf bytes.Buffer
	enc := json.NewEncoder(&buf)
	enc.SetEscapeHTML(false)
	enc.SetIndent("", "  ")
	if err := enc.Encode(v); err != nil {
		return nil, err
	}
	return buf.Bytes(), nil
}
