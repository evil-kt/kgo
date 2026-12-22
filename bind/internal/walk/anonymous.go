package walk

import (
	"crypto/sha256"
	"fmt"
	"go/types"
	"strconv"
	"strings"

	"github.com/evil-kt/kgo/bind/internal/model"
)

// A virtual Kotlin namespace. This sentinel is never an import in Go.
const anonymousPath = "@interfaces"

// The identity of a literal is its flattened method set. In particular,
// neither the package spelling it nor the names of parameters participate.
func (g *signatureGraph) interfaceName(it *types.Interface, ref model.TypeRef) string {
	if it.NumMethods() == 0 || ref.Sealed || !it.IsMethodSet() {
		return ""
	}
	var key strings.Builder
	if !writeIdentity(&key, it) {
		return ""
	}
	digest := sha256.Sum256([]byte(key.String()))
	name := fmt.Sprintf("Go%s_%x", it.Method(0).Name(), digest[:8])
	if previous := g.literals[name]; previous != nil {
		if !types.Identical(previous, it) {
			return ""
		}
		return name
	}
	g.literals[name] = it
	// The literal is not a new Go defined type. Its Kotlin projection is
	// used for resolution only; the backend reconstructs interface{ ... }.
	m := g.dependency(anonymousPath, "interfaces")
	m.Types = append(m.Types, model.Type{Name: name, Kind: "interface", Underlying: &model.TypeRef{Kind: "interface"}, Methods: ref.Methods})
	m.Native.Types = append(m.Native.Types, model.TypeInfo{Path: anonymousPath, Name: name, Kind: "anonymous", Comparable: true, ValueMethods: exportedMethods(it)})
	return name
}

// Use counts and quoted identifiers so distinct signatures cannot alias
// through punctuation. Never erase an open type parameter or a hidden
// method into an empty interface.
func writeIdentity(b *strings.Builder, t types.Type) bool {
	emit := func(t types.Type) bool { return writeIdentity(b, t) }
	n := func(i int) { b.WriteString(strconv.Itoa(i)); b.WriteByte(':') }
	id := func(s string) { b.WriteString(strconv.Quote(s)) }
	switch v := types.Unalias(t).(type) {
	case *types.Basic:
		if v.Kind() == types.UnsafePointer {
			return false
		}
		b.WriteByte('b')
		n(int(v.Kind()))
	case *types.Named:
		obj := v.Obj()
		b.WriteByte('n')
		if pkg := obj.Pkg(); pkg != nil {
			if !obj.Exported() || hidden(pkg.Path()) {
				return false
			}
			id(pkg.Path())
		} else {
			id("")
		}
		id(obj.Name())
		n(v.TypeArgs().Len())
		for i := 0; i < v.TypeArgs().Len(); i++ {
			if !emit(v.TypeArgs().At(i)) {
				return false
			}
		}
	case *types.Slice:
		b.WriteByte('s')
		return emit(v.Elem())
	case *types.Pointer:
		b.WriteByte('*')
		return emit(v.Elem())
	case *types.Map:
		b.WriteByte('m')
		return emit(v.Key()) && emit(v.Elem())
	case *types.Chan:
		b.WriteByte('c')
		n(int(v.Dir()))
		return emit(v.Elem())
	case *types.Array:
		b.WriteByte('a')
		b.WriteString(strconv.FormatInt(v.Len(), 10))
		b.WriteByte(':')
		return emit(v.Elem())
	case *types.Tuple:
		b.WriteByte('t')
		n(v.Len())
		for i := 0; i < v.Len(); i++ {
			if !emit(v.At(i).Type()) {
				return false
			}
		}
	case *types.Signature:
		if v.Variadic() {
			b.WriteByte('v')
		} else {
			b.WriteByte('f')
		}
		return emit(v.Params()) && emit(v.Results())
	case *types.Interface:
		if !v.IsMethodSet() {
			return false
		}
		b.WriteByte('i')
		n(v.NumMethods())
		for i := 0; i < v.NumMethods(); i++ {
			method := v.Method(i)
			if !method.Exported() {
				return false
			}
			id(method.Name())
			if !emit(method.Type()) {
				return false
			}
		}
	default:
		return false
	}
	return true
}
