package main

import (
	"fmt"
	"go/token"
	"io/fs"
	"os"
	"path/filepath"
	"strings"
	"unicode"
	"unicode/utf8"
)

// Only read the package/import directives, never string literals in the body.
// Keep the full path for Kotlin dependencies and the spelling used by K2.
type kotlinImport struct {
	path      string
	alias     string
	qualified bool
}
type fileHeader struct {
	pkg       string
	imports   []kotlinImport
	bodyStart int
	blank     []string
}

func (h fileHeader) goImports(names map[string]bool) {
	for _, ref := range h.imports {
		if rest, ok := strings.CutPrefix(ref.path, "go."); ok {
			if at := strings.LastIndexByte(rest, '.'); at > 0 {
				names[rest[:at]] = true
			}
		}
	}
}

func kotlinHeader(src []byte, found map[string]bool) string {
	h, _ := readHeader(src)
	h.goImports(found)
	return h.pkg
}

func headerIdent(s string) (string, string) {
	if tail, ok := strings.CutPrefix(s, "\x60"); ok {
		if word, rest, ok := strings.Cut(tail, "\x60"); ok && word != "" && !strings.ContainsAny(word, "./\\\n\r") {
			return word, rest
		}
		return "", s
	}
	for i, r := range s {
		if r != '_' && !unicode.IsLetter(r) && !(i > 0 && unicode.IsDigit(r)) {
			return s[:i], s[i:]
		}
	}
	return s, ""
}

func directive(s, keyword string) bool {
	rest, ok := strings.CutPrefix(s, keyword)
	if !ok || rest == "" {
		return ok
	}
	r, _ := utf8.DecodeRuneInString(rest)
	return unicode.IsSpace(r) || r == '/' || r == '\x60'
}

func readHeader(src []byte) (fileHeader, error) {
	source := strings.TrimPrefix(string(src), "\ufeff")
	if strings.HasPrefix(source, "#!") {
		_, source, _ = strings.Cut(source, "\n")
	}
	var h fileHeader
	for {
		source = headerTrivia(source)
		if rest, ok := strings.CutPrefix(source, ";"); ok {
			source = rest
			continue
		}
		if rest, ok := strings.CutPrefix(source, "@file:"); ok {
			source = headerTrivia(rest)
			if n := strings.IndexAny(source, "([ \t\r\n/;"); n >= 0 {
				source = headerTrivia(source[n:])
			} else {
				return h, nil
			}
			if strings.HasPrefix(source, "(") || strings.HasPrefix(source, "[") {
				source = annotationBody(source)
			}
			continue
		}
		pkg := directive(source, "package")
		if !pkg && !directive(source, "import") {
			h.bodyStart = len(src) - len(source)
			return h, nil
		}
		start := len(src) - len(source)
		line := func() int { return 1 + strings.Count(string(src[:start]), "\n") }
		if pkg {
			source = source[len("package"):]
		} else {
			source = source[len("import"):]
		}
		var parts []string
		for {
			source = headerTrivia(source)
			if !pkg && len(parts) > 0 && strings.HasPrefix(source, "*") {
				source = source[1:]
				parts = append(parts, "*")
				break
			}
			id, rest := headerIdent(source)
			if id == "" {
				return h, fmt.Errorf("line %d: malformed package or import directive", line())
			}
			parts = append(parts, id)
			source = headerTrivia(rest)
			if !strings.HasPrefix(source, ".") {
				break
			}
			source = source[1:]
		}
		path := strings.Join(parts, ".")
		if pkg {
			h.pkg = path
			continue
		}
		ref := kotlinImport{path: path}
		if directive(source, "as") {
			ref.alias, source = headerIdent(headerTrivia(source[2:]))
			if ref.alias == "" {
				return h, fmt.Errorf("line %d: missing import alias", line())
			}
		}
		h.imports = append(h.imports, ref)
	}
}

func goPackageName(pkg string) string {
	n := pkg[strings.LastIndexByte(pkg, '.')+1:]
	if n == "" {
		return "main"
	}
	if token.IsKeyword(n) || n == "_" {
		return n + "_"
	}
	return n
}

// Apply the same module boundaries for build and dependency maintenance.
func skipModuleDir(root, path string, d fs.DirEntry) (bool, error) {
	n := d.Name()
	if path == root {
		return false, nil
	}
	if n == "vendor" || n == "testdata" || n == "node_modules" || strings.HasPrefix(n, ".") || strings.HasPrefix(n, "_") {
		return true, nil
	}
	info, err := os.Stat(filepath.Join(path, "go.mod"))
	if os.IsNotExist(err) {
		return false, nil
	}
	if err != nil {
		return false, err
	}
	return info.Mode().IsRegular(), nil
}

func ktSource(d fs.DirEntry) bool {
	n := d.Name()
	return d.Type().IsRegular() && !strings.HasPrefix(n, ".") && !strings.HasPrefix(n, "_") && strings.HasSuffix(n, ".kt")
}
