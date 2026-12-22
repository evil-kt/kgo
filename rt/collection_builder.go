package rt

import (
	"reflect"
	"sync"
)

// Only builder-created collections have a gate. Views produced while the
// block is running consult the very same gate after the block returns.
type builderGate struct {
	finished bool
}

func (g *builderGate) check() {
	if g != nil && g.finished {
		panic(NewUnsupportedOperationException(nil, nil))
	}
}

type builderOwner interface {
	Len() int
	beginBuilder()
	builder() *builderGate
}

var emptyBuilderCollections sync.Map

func StartBuilding[B builderOwner](value B) B {
	value.beginBuilder()
	return value
}
func FinishBuilding[B builderOwner](value B) B {
	gate := value.builder()
	if gate == nil || gate.finished {
		panic(NewIllegalStateException(Ptr("Collection builder already finished"), nil))
	}
	gate.finished = true
	if value.Len() != 0 {
		return value
	}
	cached, _ := emptyBuilderCollections.LoadOrStore(reflect.TypeFor[B](), value)
	return cached.(B)
}

func (l *KList[T]) beginBuilder()              { l.arrayList = false; l.gate = &builderGate{} }
func (l *KList[T]) builder() *builderGate      { return l.gate }
func (l *KList[T]) checkWrite()                { l.gate.check() }
func (m *HashMap[K, V]) beginBuilder()         { m.gate = &builderGate{}; m.implementation = abstractHash }
func (m *HashMap[K, V]) builder() *builderGate { return m.backing().gate }
func (m *HashMap[K, V]) checkWrite() {
	base := m.backing()
	base.gate.check()
	if p, ok := base.native.(*mapProjection[K, V]); ok {
		checkCollectionWrite(p.src)
	}
}
func (s *HashSet[T]) beginBuilder()         { s.m.gate = &builderGate{}; s.m.implementation = abstractHash }
func (s *HashSet[T]) builder() *builderGate { return s.m.gate }
func (s *HashSet[T]) checkWrite() {
	s.m.gate.check()
	if s.view != nil {
		if s.view.checkWrite != nil {
			s.view.checkWrite()
		}
		if s.view.original != nil {
			checkCollectionWrite(s.view.original)
		}
	}
}
func (v *valueView[K, V]) checkWrite()         { v.m.checkWrite() }
func (v *mutableProjection[D, S]) checkWrite() { checkCollectionWrite(v.source) }

// No-op writes such as clear() on an empty builder or addAll(emptyList())
// still have to check mutability, even if no primitive mutation is reached.
func checkCollectionWrite(value any) {
	if owner, ok := value.(interface{ checkWrite() }); ok {
		owner.checkWrite()
	}
}
