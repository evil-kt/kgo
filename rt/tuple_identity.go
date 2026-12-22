package rt

import (
	"runtime"
	"sync"
	"weak"
)

// Pair and Triple have public Go struct layouts. Widening an immutable
// tuple requires a different Go instantiation while Kotlin reference
// identity stays unchanged. Only projected values need an entry. Both
// sides are weak identities, so the table cannot keep a tuple or any of
// its fields alive, including cyclic user objects. Weak keys also prevent
// reusing a previous identity after the allocator recycles an address.
type tupleObject interface{ tupleIdentity() any }

var tupleOrigins sync.Map

func (p *Pair[A, B]) tupleIdentity() any      { return tupleOrigin(p) }
func (p *Triple[A, B, C]) tupleIdentity() any { return tupleOrigin(p) }
func (p *TimedValue[T]) tupleIdentity() any   { return tupleOrigin(p) }

func tupleOrigin[T any](p *T) any {
	key := weak.Make(p)
	origin, ok := tupleOrigins.Load(key)
	runtime.KeepAlive(p)
	if ok {
		return origin
	}
	return key
}

// TupleView is used both by ordinary runtime conversions and by
// compiler-generated adapters for nested tuple elements.
func TupleView[T any](target *T, source tupleObject) *T {
	if target == nil || isNilValue(source) {
		return target
	}
	if same, ok := any(source).(*T); ok {
		return same
	}
	key := weak.Make(target)
	tupleOrigins.Store(key, source.tupleIdentity())
	runtime.AddCleanup(target, dropTupleOrigin[T], key)
	return target
}
func dropTupleOrigin[T any](key weak.Pointer[T]) { tupleOrigins.Delete(key) }

func (v *IndexedValue[T]) tupleIdentity() any { return tupleOrigin(v) }
