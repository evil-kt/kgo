// Project supported signatures of a Go package into a Kotlin go.* namespace.
// Only the native go command sees external dependencies. No Kotlin lowering,
// helper injection or cycle folding is performed on a dependency's directory.
package main

import (
	"bytes"
	"encoding/json"
	"fmt"
	"go/ast"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"sort"
	"strings"
)

// Only the Kotlin file header is relevant to package discovery. A file
// annotation may span multiple lines and may itself contain text that looks
// like an import. K2 remains responsible for validating the syntax.
func headerTrivia(source string) string {
	for {
		source = strings.TrimLeft(source, " \t\r\n")
		switch {
		case strings.HasPrefix(source, "//"):
			_, source, _ = strings.Cut(source, "\n")
		case strings.HasPrefix(source, "/*"):
			source = source[2:]
			for depth := 1; depth > 0; {
				i := strings.IndexAny(source, "/*")
				if i < 0 {
					return ""
				}
				source = source[i:]
				switch {
				case strings.HasPrefix(source, "/*"):
					depth++
					source = source[2:]
				case strings.HasPrefix(source, "*/"):
					depth--
					source = source[2:]
				default:
					source = source[1:]
				}
			}
		default:
			return source
		}
	}
}

// Skip a balanced annotation argument list or @file:[...]. In a string,
// only a template expression can open a new code region.
func annotationBody(source string) string {
	ends := []string{}
	for len(source) > 0 {
		if len(ends) > 0 {
			end := ends[len(ends)-1]
			if strings.HasPrefix(source, end) {
				source = source[len(end):]
				ends = ends[:len(ends)-1]
				if len(ends) == 0 {
					return source
				}
				continue
			}
			switch end {
			case "\"", "'", "\x60", "\"\"\"":
				switch {
				case len(end) == 1 && end != "\x60" && source[0] == '\\' && len(source) > 1:
					source = source[2:]
				case end[0] == '"' && strings.HasPrefix(source, "${"):
					source = source[2:]
					ends = append(ends, "}")
				default:
					source = source[1:]
				}
				continue
			}
		}
		switch {
		case strings.HasPrefix(source, "//") || strings.HasPrefix(source, "/*"):
			source = headerTrivia(source)
			continue
		case strings.HasPrefix(source, "\"\"\""):
			ends = append(ends, "\"\"\"")
			source = source[3:]
			continue
		}
		switch source[0] {
		case '"', '\'', '\x60':
			ends = append(ends, source[:1])
		case '(':
			ends = append(ends, ")")
		case '[':
			ends = append(ends, "]")
		case '{':
			ends = append(ends, "}")
		}
		source = source[1:]
	}
	return ""
}

func externalUnits(root string, requested map[string]bool) ([]*kotlinUnit, error) {
	qualifiers := map[string]bool{}
	if activeJob != nil && activeJob.GoImports != nil {
		qualifiers = activeJob.GoImports
	} else if len(requested) > 0 {
		// Compatibility for a single-module direct host invocation.
		mod, err := readModule(root, "")
		if err != nil {
			return nil, err
		}
		for ref := range requested {
			path, q, err := goReference(mod, ref, targetContext.GOROOT)
			if err != nil {
				return nil, err
			}
			qualifiers[path] = qualifiers[path] || q
		}
	}
	if len(qualifiers) == 0 {
		return nil, nil
	}
	packages := map[string]string{}
	var paths []string
	for path := range qualifiers {
		paths = append(paths, path)
		packages[path] = "go." + kotlinImportPath(path)
	}
	sort.Strings(paths)
	args := []string{"list", "-find", projectionMode(), "-json=Dir,ImportPath,Name,GoFiles"}
	if tags := targetContext.BuildTags; len(tags) > 0 {
		args = append(args, "-tags="+strings.Join(tags, ","))
	}
	if activePlan != nil {
		root = activePlan.Project
		if activePlan.ModFile != "" {
			args = append(args, "-modfile="+activePlan.ModFile)
		}
	}
	cmd := exec.Command(filepath.Join(targetContext.GOROOT, "bin", "go"), append(args, paths...)...)
	cmd.Dir = root
	cmd.Env = append(os.Environ(), "GOTOOLCHAIN=local", "GOFLAGS=")
	var stderr bytes.Buffer
	cmd.Stderr = &stderr
	output, e := cmd.Output()
	if e != nil {
		return nil, fmt.Errorf("Go imports: %w: %s", e, strings.TrimSpace(stderr.String()))
	}
	decoder := json.NewDecoder(bytes.NewReader(output))
	var units []*kotlinUnit
	for {
		var p struct {
			Dir, ImportPath, Name string
			GoFiles               []string
		}
		if e := decoder.Decode(&p); e == io.EOF {
			break
		} else if e != nil {
			return nil, e
		}
		pkg, ok := packages[p.ImportPath]
		if !ok || p.Name == "main" || p.Dir == "" {
			return nil, fmt.Errorf("cannot import %q", p.ImportPath)
		}
		u := &kotlinUnit{external: true, pkg: pkg, path: p.ImportPath, name: p.Name, dir: p.Dir, qualifier: qualifiers[p.ImportPath]}
		for _, file := range p.GoFiles {
			u.gofiles = append(u.gofiles, filepath.Join(p.Dir, file))
		}
		units = append(units, u)
	}
	if err := bindModels(root, units); err != nil {
		return nil, err
	}
	return units, nil
}

// Build intrinsic templates in argument order. Go int32 and the current
// Go int carrier for Kotlin Int need explicit conversions at the boundary.
func kotlinSignature(f *ast.FuncDecl, u *kotlinUnit, recv string) string {
	primary := projectSignature(f, u, recv, false)
	if primary == "" {
		return ""
	}
	return primary + projectSignature(f, u, recv, true)
}
func projectSignature(f *ast.FuncDecl, u *kotlinUnit, recv string, arrays bool) string {
	adapted := false
	name := f.Name.Name
	if f.Type.TypeParams != nil || name == "main" || name == "init" || name == "_" {
		return ""
	}
	if (u.external || recv != "") && !f.Name.IsExported() {
		return ""
	}
	offset := 0
	fun := "\x60" + u.path + "\x60." + name
	if recv != "" {
		if f.Recv == nil || len(f.Recv.List) != 1 {
			return ""
		}
		id, ok := f.Recv.List[0].Type.(*ast.Ident)
		if !ok || id.Name != recv {
			return ""
		} // pointer receivers require a separate write-back policy
		offset = 1
		fun = "$0." + name
	} else if f.Recv != nil {
		return ""
	}
	var params, args []string
	for _, field := range f.Type.Params.List {
		typ := field.Type
		prefix := ""
		if vararg, ok := typ.(*ast.Ellipsis); ok {
			prefix = "vararg "
			typ = vararg.Elt
		}
		shape := nativeShape(u, typ)
		if arrays && prefix == "" {
			if input := arrayArgument(u, typ); input.kotlin != "" {
				shape = input
				adapted = true
			}
		}
		if shape.kotlin == "" || prefix != "" && shape.input != "" {
			return ""
		}
		for i := 0; i < max(1, len(field.Names)); i++ {
			arg := fmt.Sprintf("$%d", len(params)+offset)
			args = append(args, wrapCall(shape.input, arg))
			params = append(params, fmt.Sprintf("%sarg%d: %s", prefix, len(params), shape.kotlin))
		}
	}
	if arrays && !adapted {
		return ""
	}
	ret, target := projectResults(u, f.Type.Results, fun+"("+strings.Join(args, ", ")+")")
	if ret == "" {
		return ""
	}
	if u.external || recv != "" {
		name = propertyName(name)
	}
	quoted := strings.ReplaceAll(fmt.Sprintf("%q", target), "$", "\\$")
	return fmt.Sprintf("@gokotlin.internal.GoIntrinsic(%s)\nfun \x60%s\x60(%s): %s\n", quoted, name, strings.Join(params, ", "), ret)
}
