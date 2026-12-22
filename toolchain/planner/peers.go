package main

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"github.com/IceCream-QAQ/MixGo/protocol"
	"github.com/evil-kt/kgo/amigos/peer"
	"go/ast"
	"go/token"
	"io/fs"
	"os"
	"path/filepath"
	"sort"
)

const declarations = "go.exports"

type exportQuery struct {
	Root   string   `json:"root"`
	Target string   `json:"target"`
	OS     string   `json:"os"`
	Arch   string   `json:"arch"`
	Cgo    bool     `json:"cgo"`
	Tags   []string `json:"tags"`
}

type signature struct {
	Name    string   `json:"name"`
	Inputs  []string `json:"inputs"`
	Results []string `json:"results"`
}

// The bindings subcommand runs without a host callback. Recreate the public
// directory from the caller's explicit registrations only in this CLI path.
func bindingDirectory() ([]protocol.AmiGo, error) {
	var entries []protocol.AmiGo
	for _, path := range filepath.SplitList(protocol.Setting("AMIGOS")) {
		if !filepath.IsAbs(path) {
			return nil, fmt.Errorf("absolute manifest path required")
		}
		data, err := os.ReadFile(path)
		if err != nil {
			return nil, err
		}
		var reg protocol.Registration
		if err = protocol.Decode(data, &reg); err != nil {
			return nil, err
		}
		entries = append(entries, reg.Public(path))
	}
	return entries, nil
}
func attachExports(root string, units []*kotlinUnit) error {
	var directory []protocol.AmiGo
	caller, target := request.ID, request.Target
	if request.Scratch != "" {
		info, err := request.ReadContext()
		if errors.Is(err, fs.ErrNotExist) {
			return nil
		} // legacy host
		if err != nil {
			return err
		}
		directory = info.AmiGos
	} else {
		var err error
		directory, err = bindingDirectory()
		if err != nil {
			return err
		}
		caller = "kotlin.go"
		if version, err := os.ReadFile(filepath.Join(targetContext.GOROOT, "VERSION")); err == nil {
			fmt.Sscan(string(version), &target)
		}
	}
	q := exportQuery{root, target, targetContext.GOOS, targetContext.GOARCH, targetContext.CgoEnabled, targetContext.BuildTags}
	// Use declarations, never another AmiGo's AST or private scratch path.
	seen := map[string]string{}
	for _, p := range directory {
		if p.ID == caller {
			continue
		}
		ep, err := peer.Discover(p.ID, p.Directory, p.Metadata, declarations, 1, 2)
		if err != nil {
			return err
		}
		if ep == nil {
			continue
		}
		if os.Getenv("KGO_TRACE") == "1" {
			fmt.Fprintf(os.Stderr, "peer %s -> %s %s/v%d\n", caller, p.ID, ep.Service, ep.Version)
		}
		payload, err := ep.Call(context.Background(), caller, q)
		if err != nil {
			return fmt.Errorf("peer %s: %w", p.ID, err)
		}
		groups, err := parseExports(ep.Version, payload)
		if err != nil {
			return fmt.Errorf("peer %s: %w", p.ID, err)
		}
		for _, u := range units {
			if u.external {
				continue
			}
			for _, sig := range groups[u.name] {
				key := u.path + "." + sig.Name
				if prev := seen[key]; prev != "" {
					return fmt.Errorf("ambiguous export %s: %s and %s", key, prev, p.ID)
				}
				seen[key] = p.ID
				fn, e := sig.declaration()
				if e != nil {
					return fmt.Errorf("peer %s: %w", p.ID, e)
				}
				u.exports = append(u.exports, fn)
			}
		}
	}
	for _, u := range units {
		sort.Slice(u.exports, func(i, j int) bool { return u.exports[i].Name.Name < u.exports[j].Name.Name })
	}
	return nil
}

func parseExports(v int, raw []byte) (map[string][]signature, error) {
	switch v {
	case 1:
		var old struct {
			Functions []struct{ Package, Name, Result string }
		}
		if err := json.Unmarshal(raw, &old); err != nil || old.Functions == nil {
			return nil, fmt.Errorf("invalid go.exports v1")
		}
		groups := map[string][]signature{}
		for _, f := range old.Functions {
			if !token.IsIdentifier(f.Package) {
				return nil, fmt.Errorf("invalid package %q", f.Package)
			}
			groups[f.Package] = append(groups[f.Package], signature{Name: f.Name, Results: []string{f.Result}})
		}
		return groups, nil
	case 2:
		var reply struct{ Packages map[string][]signature }
		if err := json.Unmarshal(raw, &reply); err != nil || reply.Packages == nil {
			return nil, fmt.Errorf("invalid go.exports v2")
		}
		for name, sigs := range reply.Packages {
			if !token.IsIdentifier(name) || sigs == nil {
				return nil, fmt.Errorf("invalid package %q", name)
			}
			for _, f := range sigs {
				if f.Inputs == nil || f.Results == nil {
					return nil, fmt.Errorf("incomplete signature %q", f.Name)
				}
			}
		}
		return reply.Packages, nil
	}
	return nil, fmt.Errorf("unsupported go.exports version %d", v)
}

// Reuse the ordinary Go projection. Only names and scalar signatures can
// enter the stub, never unparsed text from another AmiGo.
func (s signature) declaration() (*ast.FuncDecl, error) {
	if !token.IsIdentifier(s.Name) || !token.IsExported(s.Name) || len(s.Results) > 1 {
		return nil, fmt.Errorf("unsupported export %q", s.Name)
	}
	ft := &ast.FuncType{Params: &ast.FieldList{}, Results: &ast.FieldList{}}
	for i, list := range [][]string{s.Inputs, s.Results} {
		fields := ft.Params
		if i == 1 {
			fields = ft.Results
		}
		for _, typ := range list {
			id := ast.NewIdent(typ)
			if kotlinScalar(id) == "" {
				return nil, fmt.Errorf("unsupported scalar type %q", typ)
			}
			fields.List = append(fields.List, &ast.Field{Type: id})
		}
	}
	return &ast.FuncDecl{Name: ast.NewIdent(s.Name), Type: ft}, nil
}
