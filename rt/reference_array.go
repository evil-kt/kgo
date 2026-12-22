package rt

import (
	"iter"
	"reflect"
	"slices"
)

// KArray represents Kotlin's generic Array<...>. Primitive arrays keep
// their compact Go slices. A non-projected array owns or borrows one
// slice; projections refer to the original storage for both reads and writes.
// The sparse null set is allocated only for a foreign null written into a
// slot whose static Go type has no nil (for example Collection.toArray).
type KArray[T any] struct {
	data   []T
	source arrayStorage
	nulls  map[int]struct{}
	kind   ComponentKind
}
type arrayStorage interface {
	Len() int
	arrayItem(int) any
	arrayStore(int, any)
	arrayNull(int) bool
	arrayType() arrayComponent
	arraySwap(i, j int)
	arrayClone(from, to int) arrayStorage
}

func ReferenceArray[T any](items []T, kinds ...ComponentKind) *KArray[T] {
	if items == nil {
		return nil
	}
	a := &KArray[T]{data: items}
	if len(kinds) != 0 {
		a.kind = kinds[0]
	}
	return a
}
func VarargArray[T any](items []T, kinds ...ComponentKind) *KArray[T] {
	if items == nil {
		items = []T{}
	}
	return ReferenceArray(items, kinds...)
}
func NewReferenceArray[T any](n int) *KArray[T] {
	return ReferenceArray(make([]T, ArraySize(n)))
}
func (a *KArray[T]) arrayType() arrayComponent {
	if a != nil && a.source != nil {
		return a.source.arrayType()
	}
	var kind ComponentKind
	if a != nil {
		kind = a.kind
	}
	return elementType(reflect.TypeFor[T](), kind)
}
func (a *KArray[T]) identitySource() any {
	if a != nil && a.source != nil {
		return a.source
	}
	return a
}
func (a *KArray[T]) Len() int {
	if a == nil {
		panic(NewNullPointerException(nil, nil))
	}
	if a.source != nil {
		return a.source.Len()
	}
	return len(a.data)
}
func (a *KArray[T]) arrayNull(i int) bool {
	if a.source != nil {
		return a.source.arrayNull(i)
	}
	_, found := a.nulls[i]
	return found || isNilValue(a.data[i])
}
func (a *KArray[T]) arrayItem(i int) any {
	if a.source != nil {
		return a.source.arrayItem(i)
	}
	v := a.data[i]
	if a.nulls != nil {
		if _, ok := a.nulls[i]; ok {
			return nil
		}
	}
	return Erase(v)
}
func (a *KArray[T]) arrayStore(i int, v any) {
	if a.source != nil {
		a.source.arrayStore(i, v)
		return
	}
	if isNilValue(v) {
		var zero T
		a.data[i] = zero
		if !isNilValue(zero) {
			if a.nulls == nil {
				a.nulls = make(map[int]struct{})
			}
			a.nulls[i] = struct{}{}
		}
		return
	}
	item, ok := projectedKey[T](v)
	if !ok {
		panic(NewClassCastException(Ptr("Incompatible array element"), nil))
	}
	a.Set(i, item)
}
func (a *KArray[T]) Get(i int) T {
	if a.source != nil {
		return Widen[T](a.source.arrayItem(i))
	}
	return a.data[i]
}
func (a *KArray[T]) Set(i int, value T) {
	if a.source != nil {
		a.source.arrayStore(i, Erase(value))
		return
	}
	if a.kind != DefaultComponent {
		a.arrayType().check(value)
	}
	a.data[i] = value
	delete(a.nulls, i)
}
func (a *KArray[T]) Values() []T {
	if a == nil {
		return nil
	}
	if a.source == nil {
		return a.data
	}
	out := make([]T, a.Len())
	for i := range out {
		out[i] = a.Get(i)
	}
	return out
}
func (a *KArray[T]) Indexed() iter.Seq2[int, T] {
	return func(yield func(int, T) bool) {
		n := a.Len()
		for i := 0; i < n; i++ {
			if !yield(i, a.Get(i)) {
				return
			}
		}
	}
}
func (a *KArray[T]) Iterator() Iterator[T] {
	return &Cursor[T]{cursorPosition: &cursorPosition{last: -1}, size: a.Len, read: a.Get}
}
func (a *KArray[T]) String() string { return ArrayObjectText(a) }

func ProjectArray[D, S any](src *KArray[S]) *KArray[D] {
	if src == nil {
		return nil
	}
	return referenceView[D](src.identitySource().(arrayStorage))
}
func RequireReferenceArray[D, S any](src *KArray[S]) *KArray[D] {
	for i := 0; i < src.Len(); i++ {
		if src.arrayNull(i) {
			panic(NewIllegalArgumentException(Ptr("null element found in array"), nil))
		}
	}
	return ProjectArray[D](src)
}
func CopyReferenceArray[S, D any](from *KArray[S], to *KArray[D], offset, start, end int) *KArray[D] {
	checkCopyRange(from.Len(), to.Len(), offset, start, end)
	if from.source == nil && to.source == nil && (from.kind == to.kind || to.kind == DefaultComponent) && len(from.nulls) == 0 && len(to.nulls) == 0 {
		if same, ok := any(from.data).([]D); ok {
			copy(to.data[offset:], same[start:end])
			return to
		}
	}
	if SameReference(from, to) && offset > start {
		for i := end - 1; i >= start; i-- {
			to.arrayStore(offset+i-start, from.arrayItem(i))
		}
	} else {
		for i := start; i < end; i++ {
			to.arrayStore(offset+i-start, from.arrayItem(i))
		}
	}
	return to
}

// Use the original array if it fits. A larger target gets a null after
// the last copied value; all positions beyond that retain their contents.
func CollectionReferenceArrayInto[S, T any](c Collection[S], a *KArray[T]) *KArray[T] {
	values := c.Values()
	if a.Len() < len(values) {
		kind := a.arrayType().kind
		a = ReferenceArray(make([]T, len(values)), kind)
	}
	for i, value := range values {
		a.arrayStore(i, Erase(value))
	}
	if len(values) < a.Len() {
		a.arrayStore(len(values), nil)
	}
	return a
}

type arrayListStorage[T any] struct{ array *KArray[T] }

func (s *arrayListStorage[T]) Len() int    { return s.array.Len() }
func (s *arrayListStorage[T]) Get(i int) T { return s.array.Get(i) }
func (s *arrayListStorage[T]) Set(i int, v T) T {
	previous := s.array.Get(i)
	s.array.Set(i, v)
	return previous
}
func (*arrayListStorage[T]) Insert(int, T)         { readOnlyCollection() }
func (*arrayListStorage[T]) RemoveAt(int) T        { panic(NewUnsupportedOperationException(nil, nil)) }
func (*arrayListStorage[T]) Revision() uint64      { return 0 }
func (s *arrayListStorage[T]) nullSlot(i int) bool { return s.array.arrayNull(i) }
func ReferenceArrayListView[D, S any](a *KArray[S], copyItems bool) *KList[D] {
	view := ProjectArray[D](a)
	if copyItems {
		return OwnedArrayList(slices.Clone(view.Values()))
	}
	return &KList[D]{backing: &arrayListStorage[D]{array: view}}
}

func arrayLogicalValues(v any) []any {
	if isNilValue(v) {
		return nil
	}
	if a, ok := v.(arrayStorage); ok {
		out := make([]any, a.Len())
		for i := range out {
			out[i] = a.arrayItem(i)
		}
		return out
	}
	raw := reflect.ValueOf(v)
	data := make([]any, raw.Len())
	for i := range data {
		data[i] = raw.Index(i).Interface()
	}
	return data
}
func ReferenceArrayText(v any) string {
	if isNilValue(v) {
		return "null"
	}
	return listText(v, arrayLogicalValues(v))
}
func ReferenceArrayHash(v any) int {
	if isNilValue(v) {
		return 0
	}
	return ArrayShallowHash(arrayLogicalValues(v))
}
func ReferenceArrayEqual(a, b any) bool {
	if isNilValue(a) || isNilValue(b) {
		return isNilValue(a) && isNilValue(b)
	}
	return ArrayShallowEqual(arrayLogicalValues(a), arrayLogicalValues(b))
}

func ReferenceArrayDeepEqual(left, right any) bool {
	if !IsArrayValue(left) || !IsArrayValue(right) {
		return ObjectEquals(left, right)
	}
	if isNilValue(left) || isNilValue(right) {
		return isNilValue(left) && isNilValue(right)
	}
	_, a := left.(arrayStorage)
	_, b := right.(arrayStorage)
	if a != b || !a && reflect.TypeOf(left) != reflect.TypeOf(right) {
		return false
	}
	if SameReference(left, right) {
		return true
	}
	x, y := arrayLogicalValues(left), arrayLogicalValues(right)
	return slices.EqualFunc(x, y, ReferenceArrayDeepEqual)
}
func ReferenceArrayDeepHash(value any) int {
	if isNilValue(value) {
		return 0
	}
	if !IsArrayValue(value) {
		return ObjectHash(value)
	}
	hash := 1
	for _, x := range arrayLogicalValues(value) {
		hash = HashCombine(hash, ReferenceArrayDeepHash(x))
	}
	return hash
}
