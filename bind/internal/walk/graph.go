package walk

import (
	"go/types"
	"sort"

	"github.com/evil-kt/kgo/bind/internal/model"
	"golang.org/x/tools/go/packages"
)

func newSignatureGraph(pkgs []*packages.Package) *signatureGraph {
	g := &signatureGraph{
		packages: map[string]*packages.Package{}, roots: map[string]bool{},
		requested: map[*types.TypeName]bool{}, literals: map[string]*types.Interface{},
		partial: map[string]*model.Package{},
	}
	packages.Visit(pkgs, func(p *packages.Package) bool {
		if p.Types != nil {
			g.packages[p.PkgPath] = p
		}
		return true
	}, nil)
	for _, p := range pkgs {
		g.roots[p.PkgPath] = true
	}
	return g
}

// NativePackages binds a single go/packages universe. Only exported type
// declarations referenced by signatures are followed. No dependency's
// functions, globals or init code are pulled into the set of root imports.
func NativePackages(pkgs []*packages.Package) []*model.Package {
	g := newSignatureGraph(pkgs)
	models := make([]*model.Package, len(pkgs))
	for i, p := range pkgs {
		models[i] = packageAPI(p, g)
		models[i].Native = Native(p)
	}
	g.complete(models)
	return models
}

func (g *signatureGraph) complete(models []*model.Package) {
	for i := 0; i < len(g.queue); i++ {
		g.include(g.queue[i])
	}
	var deps []*model.Package
	for _, partial := range g.partial {
		sort.Slice(partial.Types, func(i, j int) bool { return partial.Types[i].Name < partial.Types[j].Name })
		sort.Slice(partial.Native.Types, func(i, j int) bool { return partial.Native.Types[i].Name < partial.Native.Types[j].Name })
		sort.Slice(partial.Native.Sources, func(i, j int) bool { return partial.Native.Sources[i].Name < partial.Native.Sources[j].Name })
		deps = append(deps, partial)
	}
	sort.Slice(deps, func(i, j int) bool { return deps[i].Path < deps[j].Path })
	g.relations(append(append([]*model.Package{}, models...), deps...))
	// A batch is read and cached as a unit. Store each partial package only
	// once in the lexically first root. Root order is not an ABI input.
	if len(models) > 0 {
		anchor := models[0]
		for _, m := range models[1:] {
			if m.Path < anchor.Path {
				anchor = m
			}
		}
		anchor.Native.Dependencies = deps
	}
}

type signatureGraph struct {
	packages  map[string]*packages.Package
	roots     map[string]bool
	requested map[*types.TypeName]bool
	queue     []*types.TypeName
	partial   map[string]*model.Package
	literals  map[string]*types.Interface
}

func (g *signatureGraph) reference(o *types.TypeName) {
	if o.Pkg() == nil || !o.Exported() {
		return
	}
	path := o.Pkg().Path()
	if g.roots[path] || hidden(path) || g.packages[path] == nil || path == "unsafe" {
		return
	}
	// An alias instantiation refers to the declaration in its package scope.
	original, ok := o.Pkg().Scope().Lookup(o.Name()).(*types.TypeName)
	if !ok || g.requested[original] {
		return
	}
	g.requested[original] = true
	g.queue = append(g.queue, original)
}

func (g *signatureGraph) dependency(path, name string) *model.Package {
	if m := g.partial[path]; m != nil {
		return m
	}
	m := &model.Package{SchemaVersion: model.SchemaVersion, Path: path, Name: name, Module: "std", Native: &model.NativeInfo{}}
	if p := g.packages[path]; p != nil && p.Module != nil {
		m.Module, m.ModuleVersion = p.Module.Path, p.Module.Version
	}
	g.partial[path] = m
	return m
}

func (g *signatureGraph) include(o *types.TypeName) {
	p := g.packages[o.Pkg().Path()]
	m := g.dependency(p.PkgPath, p.Name)
	// Retain the alias declaration as well as the target. In particular a
	// map or a scalar alias must never be recovered as a pointer to a class.
	w := walker{pkg: p.Types, graph: g}
	decl := w.typeDecl(o)
	m.Types = append(m.Types, decl)
	if !o.IsAlias() {
		m.Native.Types = append(m.Native.Types, nativeFact(o, true))
	}
	addLocation(m.Native, p, o.Name(), o)
	if n, ok := o.Type().(*types.Named); ok {
		if st, ok := n.Underlying().(*types.Struct); ok {
			for i := 0; i < st.NumFields(); i++ {
				f := st.Field(i)
				addLocation(m.Native, p, o.Name()+"."+f.Name(), f)
			}
		}
		if it, ok := n.Underlying().(*types.Interface); ok {
			for i := 0; i < it.NumMethods(); i++ {
				f := it.Method(i)
				addLocation(m.Native, p, o.Name()+"."+f.Name(), f)
			}
		} else {
			for i := 0; i < n.NumMethods(); i++ {
				f := n.Method(i)
				addLocation(m.Native, p, o.Name()+"."+f.Name(), f)
			}
		}
	}
}

func (g *signatureGraph) object(pkg string, t *model.Type) types.Type {
	if pkg == anonymousPath {
		return g.literals[t.Name]
	}
	if t.Kind == "alias" {
		return nil
	}
	n, ok := g.packages[pkg].Types.Scope().Lookup(t.Name).Type().(*types.Named)
	if !ok {
		return nil
	}
	if n.TypeParams().Len() > 0 {
		if t.Kind == "interface" {
			return nil
		}
		return overOwnParams(n)
	}
	return n
}

// Compare the actual Go method sets, including promoted methods. packages
// which expose and implement an interface need not import one another.
func (g *signatureGraph) relations(all []*model.Package) {
	var interfaces []scopedIface
	for _, p := range all {
		for i := range p.Types {
			t := &p.Types[i]
			if t.Kind != "interface" || len(t.TypeParams) != 0 || len(t.Methods) == 0 || t.Underlying.Sealed {
				continue
			}
			typ := g.object(p.Path, t)
			if typ == nil {
				continue
			}
			it, ok := typ.Underlying().(*types.Interface)
			if ok && it.IsMethodSet() {
				interfaces = append(interfaces, scopedIface{name: p.Path + "." + t.Name, pkgPath: p.Path, iface: it})
			}
		}
	}
	for _, p := range all {
		for i := range p.Types {
			t := &p.Types[i]
			typ := g.object(p.Path, t)
			if typ == nil {
				continue
			}
			self, _ := typ.Underlying().(*types.Interface)
			ptr := types.NewPointer(typ)
			known := map[string]bool{}
			for _, impl := range t.Implements {
				known[impl.Iface] = true
			}
			for _, candidate := range interfaces {
				if known[candidate.name] {
					continue
				}
				if candidate.name == p.Path+"."+t.Name {
					continue
				}
				// Preserve equivalence in the model. The Kotlin emitter
				// handles equal method sets with typed argument overloads
				// rather than a cycle between two nominal supertypes.
				if self != nil && self.NumMethods() < candidate.iface.NumMethods() {
					continue
				}
				via := false
				if !types.Implements(typ, candidate.iface) {
					if self != nil || !types.Implements(ptr, candidate.iface) {
						continue
					}
					via = true
				}
				t.Implements = append(t.Implements, model.Implements{Iface: candidate.name, ViaPointer: via})
			}
			sort.Slice(t.Implements, func(i, j int) bool { return t.Implements[i].Iface < t.Implements[j].Iface })
		}
	}
}
