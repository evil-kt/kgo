package main

import (
	"go/ast"
	"strings"
)

// A projection records how values cross a Go signature. Empty conversions
// preserve the existing ABI. A conversion is applied once to the complete
// expression, including when that expression produces multiple results.
type projection struct {
	kotlin, input, output string
}

const runtimeRef = "`" + runtimeModule + "`."

func wrapCall(conversion, value string) string {
	if conversion == "" {
		return value
	}
	return conversion + "(" + value + ")"
}
func nativeShape(u *kotlinUnit, e ast.Expr) projection {
	switch t := e.(type) {
	case *ast.Ident:
		switch t.Name {
		case "int32":
			return projection{"Int", "int32", "int"}
		case "uint32":
			return projection{"UInt", "uint32", "uint"}
		case "uint":
			return projection{kotlin: "UInt"}
		case "uintptr":
			return projection{"ULong", "uintptr", "uint64"}
		case "rune":
			return projection{kotlin: "Char"}
		case "error":
			return projection{"kotlin.GoError?", runtimeRef + "ErrorOf", runtimeRef + "WrapError"}
		case "int8":
			return projection{kotlin: "Byte"}
		case "int16":
			return projection{kotlin: "Short"}
		case "uint8", "byte":
			return projection{kotlin: "UByte"}
		case "uint16":
			return projection{kotlin: "UShort"}
		case "uint64":
			return projection{kotlin: "ULong"}
		case "any":
			return projection{kotlin: "Any?"}
		}
		if u.bound[t.Name] {
			return projection{kotlin: t.Name}
		}
		return projection{kotlin: kotlinScalar(t)}
	case *ast.MapType:
		k, ok1 := t.Key.(*ast.Ident)
		if _, slice := t.Value.(*ast.ArrayType); ok1 && slice {
			key, value := nativeShape(u, k), nativeShape(u, t.Value)
			if directShape(key) && directShape(value) {
				return projection{kotlin: "kotlin.go.GoMap<" + key.kotlin + ", " + value.kotlin + ">"}
			}
		}
		v, ok2 := t.Value.(*ast.Ident)
		if !ok1 || !ok2 {
			return projection{}
		}
		switch k.Name {
		case "string", "int", "int64", "bool":
		default:
			return projection{}
		}
		value := nativeShape(u, v)
		if value.kotlin == "" || value.input != "" || value.output != "" || u.bound[v.Name] {
			return projection{}
		}
		return projection{"kotlin.collections.MutableMap<" + kotlinScalar(k) + ", " + value.kotlin + ">", runtimeRef + "ToGoMap", runtimeRef + "FromGoMap"}
	case *ast.ArrayType:
		if t.Len != nil {
			return projection{}
		}
		elem := nativeElement(u, t.Elt)
		if elem != "" {
			return projection{kotlin: "kotlin.go.GoSlice<" + elem + ">"}
		}
	case *ast.StarExpr:
		if a, ok := t.X.(*ast.ArrayType); ok && a.Len == nil {
			if item := nativeShape(u, a); directShape(item) {
				return projection{kotlin: "kotlin.Ptr<" + item.kotlin + ">?"}
			}
		}
	}
	return projection{}
}

func directShape(item projection) bool {
	return item.kotlin != "" && item.input == "" && item.output == ""
}

// Same-package declarations use the same physical layout as go/types
// projections. A slice may contain another slice without copying rows.
func nativeElement(u *kotlinUnit, e ast.Expr) string {
	if id, ok := e.(*ast.Ident); ok {
		switch id.Name {
		case "int32":
			return "kotlin.go.GoInt32"
		case "uint32":
			return "kotlin.go.GoUInt32"
		case "uintptr":
			return "kotlin.go.GoUintptr"
		}
	}
	if p, ok := e.(*ast.StarExpr); ok {
		if id, ok := p.X.(*ast.Ident); ok {
			switch id.Name {
			case "int32":
				return "kotlin.go.Int32Ptr?"
			case "uint32":
				return "kotlin.go.UInt32Ptr?"
			case "uintptr":
				return "kotlin.go.UintptrPtr?"
			}
			if v := nativeShape(u, id); directShape(v) {
				return "kotlin.Ptr<" + v.kotlin + ">?"
			}
		}
	}
	if elem := nativeShape(u, e); directShape(elem) {
		return elem.kotlin
	}
	return ""
}

func arrayArgument(u *kotlinUnit, e ast.Expr) projection {
	a, ok := e.(*ast.ArrayType)
	if !ok || a.Len != nil {
		return projection{}
	}
	if id, ok := a.Elt.(*ast.Ident); ok {
		switch id.Name {
		case "uint8", "byte":
			return projection{"ByteArray", runtimeRef + "Bytes", ""}
		case "int", "int8", "int16", "int64", "uint", "uint16", "uint64", "float32", "float64", "bool", "rune":
			return projection{kotlin: nativeShape(u, id).kotlin + "Array"}
		}
	}
	if elem := nativeElement(u, a.Elt); elem != "" {
		// Kotlin intrinsics already receive the physical Array<T>.Values().
		return projection{kotlin: "Array<" + elem + ">"}
	}
	return projection{}
}

func projectResults(u *kotlinUnit, fields *ast.FieldList, target string) (string, string) {
	if fields == nil || fields.NumFields() == 0 {
		return "Unit", target
	}
	if fields.NumFields() > 3 {
		return "", ""
	}
	var result []projection
	var labels []string
	for _, f := range fields.List {
		item := nativeShape(u, f.Type)
		if item.kotlin == "" {
			return "", ""
		}
		for i := 0; i < max(1, len(f.Names)); i++ {
			result = append(result, item)
			labels = append(labels, item.kotlin)
		}
	}
	if len(result) == 1 {
		return labels[0], wrapCall(result[0].output, target)
	}
	tuple, convert := "Pair", "MakePair"
	if len(result) == 3 {
		tuple, convert = "Triple", "MakeTriple"
	}
	if labels[len(labels)-1] == "kotlin.GoError?" {
		// Preserve the original value even on a non-nil error; Go I/O
		// functions can return useful partial results together with an error.
		convert = "Native" + tuple + "Error"
		if len(result) == 2 {
			switch result[0].output {
			case runtimeRef + "Int8s":
				convert = "NativeBytesError"
			case "int":
				convert = "NativeInt32Error"
			case "": // native scalar or slice
			default:
				return "", ""
			}
		} else if result[0].output != "" || result[1].output != "" {
			return "", ""
		}
	} else {
		for _, r := range result {
			if r.output != "" {
				return "", ""
			}
		}
	}
	return "kotlin." + tuple + "<" + strings.Join(labels, ", ") + ">", wrapCall(runtimeRef+convert, target)
}
