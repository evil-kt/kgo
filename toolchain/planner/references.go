package main

import (
	"bytes"
	"crypto/sha256"
	"encoding/base64"
	"fmt"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strconv"
	"strings"

	"golang.org/x/mod/modfile"
	"golang.org/x/mod/module"
)

var goQualified = regexp.MustCompile("(^|[^[:alnum:]_])go\x60?[[:space:]]*(\\.|/\\*)")

// Only start Kotlin's light parser for a possible non-import reference.
// Use one process per module, no type resolution or backend, and cache
// by file contents and the set of possible Kotlin package roots.
func (c *moduleCatalog) expandReferences(m *projectModule, tests bool) error {
	roots := map[string]bool{"go": true, "gokotlin": true}
	prefixes := map[string]bool{}
	for _, other := range c.order {
		if other == m {
			continue
		}
		for _, file := range other.files {
			pkg := file.header.pkg
			if pkg == "" || file.test {
				continue
			}
			first, _, _ := strings.Cut(pkg, ".")
			roots[first] = true
			prefixes[first+"."] = true
		}
	}
	var entries []*sourceHeader
	var names []string
	for key := range roots {
		names = append(names, key)
	}
	sort.Strings(names)
	input := strings.Join(names, "\t") + "\n"
	h := sha256.New()
	fmt.Fprintf(h, "kgo-imports/1 %q\n", input)
	for i := range m.files {
		src := &m.files[i]
		if !tests && src.test || src.err != nil {
			continue
		}
		data, err := sourceBytes(src.file)
		if err != nil {
			return err
		}
		if src.header.bodyStart > len(data) {
			return fmt.Errorf("source changed: %s", src.file)
		}
		body := data[src.header.bodyStart:]
		relevant := bytes.Contains(data, []byte("GoBlankImport")) || goQualified.Match(body)
		if !relevant {
			for prefix := range prefixes {
				if bytes.Contains(body, []byte(prefix)) {
					relevant = true
					break
				}
			}
		}
		if !relevant {
			continue
		}
		if strings.ContainsAny(src.file, "\r\n") {
			return fmt.Errorf("line break in source path")
		}
		input += sourcePath(src.file) + "\n"
		fmt.Fprintf(h, "%q %x\n", src.file, sha256.Sum256(data))
		entries = append(entries, src)
	}
	if len(entries) == 0 {
		return nil
	}
	lib := os.Getenv("KGO_ENGINE")
	if !filepath.IsAbs(lib) {
		return fmt.Errorf("set KGO_ENGINE to scan fully qualified references")
	}
	for _, jar := range []string{"gokotlin-compiler.jar", "kmr-k2.jar"} {
		digest, err := fileHash(filepath.Join(lib, jar))
		if err != nil {
			return err
		}
		h.Write(digest[:])
	}
	key := [32]byte(h.Sum(nil))
	out, e := cacheRead(key)
	if e != nil || os.Getenv("KGO_NOCACHE") == "1" {
		cmd, err := engineCommand(lib, "kgo.ImportFactsKt", nil)
		if err != nil {
			return err
		}
		var stderr bytes.Buffer
		cmd.Stdin, cmd.Stderr = strings.NewReader(input), &stderr
		out, err = cmd.Output()
		if err != nil {
			return fmt.Errorf("reading Kotlin references: %w: %s", err, strings.TrimSpace(stderr.String()))
		}
		if os.Getenv("KGO_NOCACHE") != "1" {
			_ = cacheWrite(key, out)
		}
	}
	for _, line := range strings.Split(strings.TrimSpace(string(out)), "\n") {
		if line == "" {
			continue
		}
		fields := strings.Split(line, "\t")
		if len(fields) != 3 {
			return fmt.Errorf("invalid import analysis response")
		}
		index, err := strconv.Atoi(fields[0])
		if err != nil || index < 0 || index >= len(entries) {
			return fmt.Errorf("invalid source index")
		}
		raw, err := base64.StdEncoding.DecodeString(fields[2])
		if err != nil {
			return err
		}
		name := string(raw)
		src := entries[index]
		switch fields[1] {
		case "blank":
			if err := module.CheckImportPath(name); err != nil {
				return fmt.Errorf("%s: %w", src.file, err)
			}
			src.header.blank = append(src.header.blank, name)
		case "qualified":
			if !strings.HasPrefix(name, "go.") {
				// A qualified Kotlin call can name a sibling module.
				// Unrelated expression roots need no import edge.
				if dep, _, err := c.imported(m, name); err != nil {
					return err
				} else if dep == nil || dep == m {
					continue
				}
			}
			src.header.imports = append(src.header.imports, kotlinImport{path: name, qualified: true})
		default:
			return fmt.Errorf("unknown Kotlin reference kind")
		}
	}
	return nil
}

// A module name and a package directory can both contain punctuation.
// A spelling such as my_lib is not invertible. Index actual directories,
// retain the original Go path and diagnose collisions when referenced.
func (c *moduleCatalog) physicalNames() map[string]string {
	if c.physical != nil {
		return c.physical
	}
	c.physical = map[string]string{}
	for _, m := range c.order {
		previous := ""
		for _, file := range m.goFiles {
			dir := filepath.Dir(file)
			if dir == previous || strings.HasSuffix(file, "_test.go") {
				continue
			}
			previous = dir
			rel, e := filepath.Rel(m.root, dir)
			if e != nil {
				continue
			}
			path := m.path
			if rel != "." {
				path += "/" + filepath.ToSlash(rel)
			}
			name := kotlinImportPath(path)
			if old, ok := c.physical[name]; ok && old != path {
				c.physical[name] = ""
			} else {
				c.physical[name] = path
			}
		}
	}
	return c.physical
}

// Resolve a fully qualified expression using the longest real package
// prefix. A value or a type can have further selectors after its name.
func (c *moduleCatalog) resolveReference(mod *modfile.File, ref string, qualified bool) (string, bool, error) {
	candidate := strings.TrimSuffix(ref, ".*")
	if qualified {
		if n := strings.LastIndexByte(candidate, '.'); n > 0 {
			candidate = candidate[:n]
		}
	}
	for name := candidate; name != ""; {
		path, err := resolveGoPackage(mod, name, c.sdk)
		if actual, ok := c.physicalNames()[name]; ok && err == nil {
			if actual == "" {
				return "", false, fmt.Errorf("ambiguous Go package go.%s", name)
			}
			return actual, !qualified && ref == name, nil
		}
		if err == nil {
			dir := filepath.Join(c.sdk, "src", filepath.FromSlash(path))
			if m := c.byPath(path); m != nil {
				dir = absoluteFrom(m.root, strings.TrimPrefix(strings.TrimPrefix(path, m.path), "/"))
			}
			if stat, e := os.Stat(dir); e == nil && stat.IsDir() {
				return path, !qualified && ref == name, nil
			}
		}
		if !qualified {
			// An ordinary import may identify a member. Keep the full
			// original directory name, including dots and hyphens.
			if dot := strings.LastIndexByte(ref, '.'); dot > 0 {
				if _, e := resolveGoPackage(mod, ref[:dot], c.sdk); e == nil {
					if p, yes := c.physicalNames()[ref[:dot]]; yes {
						if p == "" {
							return "", false, fmt.Errorf("ambiguous Go package go.%s", ref[:dot])
						}
						return p, false, nil
					}
				}
			}
			break
		}
		i := strings.LastIndexByte(name, '.')
		if i < 0 {
			break
		}
		name = name[:i]
	}
	return goReference(mod, ref, c.sdk)
}
