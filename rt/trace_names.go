package rt

import (
	"runtime"
	"strings"
	"sync"
)

// A Kotlin file registers its own names once. The runtime's actual source
// path is the key: this also works with -trimpath and with two Main.kt files
// in different packages. No function pointers or absolute paths are emitted.
var kotlinFiles sync.Map // source file -> lazy map[Go symbol]Kotlin qualified name

// RegisterKotlinFrames uses the same filename as runtime.CallersFrames,
// including when the Go build uses -trimpath. No per-function map is
// allocated unless a stack actually visits the file.
//
//go:noinline
func RegisterKotlinFrames(pkg, table string, _ ...struct{}) struct{} {
	_, file, _, ok := runtime.Caller(1)
	if ok && table != "" && strings.HasSuffix(file, ".kt") {
		kotlinFiles.Store(file, frameTable(pkg, table))
	}
	return struct{}{}
}

func frameTable(pkg, table string) func() map[string]string {
	return sync.OnceValue(func() map[string]string {
		names := make(map[string]string, strings.Count(table, "\n")+1)
		for row := range strings.SplitSeq(table, "\n") {
			if symbol, name, ok := strings.Cut(row, " "); ok {
				// An empty entry is an explicitly marked ABI bridge.
				if name != "" {
					name = pkg + "." + name
				}
				names[symbol] = name
			}
		}
		return names
	})
}

// A merged package has an internal/kgoscc<digest> import path and gives
// package declarations a Kgo<index>_ prefix. Never strip the prefix from an
// ordinary user symbol. See toolchain/planner/cycles.go.
func unmergeSymbol(pkg, symbol string) (string, bool) {
	pkg = pkg[strings.LastIndexByte(pkg, '/')+1:]
	digest, ok := strings.CutPrefix(pkg, "kgoscc")
	if !ok || len(digest) != 13 || strings.Trim(digest, "0123456789abcdef") != "" {
		return symbol, false
	}
	prefix, rest, ok := strings.Cut(symbol, "_")
	index, marked := strings.CutPrefix(prefix, "Kgo")
	if !ok || !marked || index == "" || strings.Trim(index, "0123456789") != "" {
		return symbol, false
	}
	return rest, true
}

// Normalize generic instantiations and pointer receivers to the spelling
// used by the joint compiler, before looking up the source declaration.
func sourceSymbol(fn string) (string, bool) {
	fn = fn[strings.LastIndexByte(fn, '/')+1:]
	pkg, symbol, ok := strings.Cut(fn, ".")
	if !ok {
		return fn, false
	}
	symbol = strings.ReplaceAll(symbol, "[...]", "")
	if strings.HasPrefix(symbol, "(*") {
		if receiver, method, ok := strings.Cut(symbol[2:], ")."); ok {
			symbol = receiver + "." + method
		}
	}
	return unmergeSymbol(pkg, symbol)
}

// Check the exact symbol before interpreting a Go closure suffix. A Kotlin
// private function can itself be called func1. For its generated .func2,
// the correct parent is func1 and not the surrounding package.
func lookupFrame(fn, file string) (string, bool) {
	table, ok := kotlinFiles.Load(file)
	if !ok {
		return "", false
	}
	names := table.(func() map[string]string)()
	symbol, _ := sourceSymbol(fn)
	for {
		if name, found := names[symbol]; found {
			return name, true
		}
		i := strings.LastIndex(symbol, ".func")
		if i < 0 || !closureSuffix.MatchString(symbol[i:]) {
			return "", false
		}
		symbol = symbol[:i]
	}
}

func sourceFrameName(fn, file string) string {
	name, _ := lookupFrame(fn, file)
	return name
}

// A wrapper calling a merged package has the original symbol in the
// original file. Never discard two calls based on display names alone:
// overloads and recursion can have the same displayed name.
func syntheticCaller(inner, caller frame) bool {
	if !strings.HasSuffix(caller.file, ".kt") {
		return false
	}
	if inner.file == caller.file && strings.HasPrefix(inner.fn, caller.fn+".") {
		if start := closureSuffix.FindStringIndex(inner.fn); start != nil && start[0] <= len(caller.fn) {
			return true
		}
	}
	// SCC forwarders are generated at the package position (line 1).
	// Under -trimpath the facade and implementation can have different
	// directory prefixes for the same .kt file.
	if caller.line != 1 || !strings.Contains(inner.fn, "kgoscc") {
		return false
	}
	physical := closureSuffix.ReplaceAllString(inner.fn, "")
	target, merged := sourceSymbol(physical)
	if _, known := lookupFrame(physical, inner.file); !merged || !known {
		return false
	}
	wrapper, internal := sourceSymbol(caller.fn)
	if internal || wrapper != target {
		return false
	}
	if inner.file == caller.file {
		return true
	}
	base := func(file string) string { return file[strings.LastIndexAny(file, "/\\")+1:] }
	return base(inner.file) == base(caller.file) && sourceFrameName(caller.fn, caller.file) == ""
}
