package rt

// Deque uses a circular buffer. Moving the shorter side during indexed
// insert/remove keeps the common push and pop operations amortized O(1).
type Deque[T any] struct {
	values     []T
	head, size int
	version    uint64
	// A star-projected Kotlin view delegates to the original ring.
	// All typed deques keep their direct storage and revision counter.
	view dequeAccess
}

func NewDeque[T any](capacity int) *Deque[T] {
	if capacity < 0 {
		panic(NewIllegalArgumentException(Ptr("Illegal Capacity: "+ToString(capacity)), nil))
	}
	return &Deque[T]{values: make([]T, capacity)}
}
func DequeFrom[T any](items []T) *Deque[T] {
	d := NewDeque[T](len(items))
	d.size = copy(d.values, items)
	return d
}
func (d *Deque[T]) Len() int {
	if d.view != nil {
		return d.view.Len()
	}
	return d.size
}
func (d *Deque[T]) pos(i int) int {
	n := d.head + i
	if n >= len(d.values) {
		n -= len(d.values)
	}
	return n
}
func (d *Deque[T]) check(i int, end bool) {
	if i < 0 || i > d.size || (!end && i == d.size) {
		panic(NewIndexOutOfBoundsException(Ptr("index: "+ToString(i)+", size: "+ToString(d.size)), nil))
	}
}
func (d *Deque[T]) Get(i int) T {
	if d.view != nil {
		return Widen[T](d.view.readAny(i))
	}
	d.check(i, false)
	return d.values[d.pos(i)]
}
func (d *Deque[T]) Set(i int, v T) T {
	if d.view != nil {
		return Widen[T](d.view.setAny(i, Erase(v)))
	}
	d.check(i, false)
	at := d.pos(i)
	old := d.values[at]
	d.values[at] = v
	return old
}
func (d *Deque[T]) copyInto(dst []T) {
	n := copy(dst, d.values[d.head:])
	if n < d.size {
		copy(dst[n:], d.values[:d.size-n])
	}
}
func (d *Deque[T]) Values() []T {
	out := make([]T, d.Len())
	if d.view != nil {
		for i := range out {
			out[i] = d.Get(i)
		}
	} else {
		d.copyInto(out)
	}
	return out
}
func (d *Deque[T]) ensure(n int) {
	if n <= len(d.values) {
		return
	}
	capacity := NextListCapacity(len(d.values), n)
	if len(d.values) == 0 {
		capacity = max(10, n)
	}
	buf := make([]T, capacity)
	d.copyInto(buf[:d.size])
	d.values = buf
	d.head = 0
}
func (d *Deque[T]) AddFirst(v T) {
	if d.view != nil {
		d.view.insertAny(0, Erase(v))
		return
	}
	d.ensure(d.size + 1)
	if d.head == 0 {
		d.head = len(d.values)
	}
	d.head--
	d.values[d.head] = v
	d.size++
	d.version++
}
func (d *Deque[T]) AddLast(v T) bool {
	if d.view != nil {
		d.view.insertAny(d.Len(), Erase(v))
		return true
	}
	d.ensure(d.size + 1)
	d.values[d.pos(d.size)] = v
	d.size++
	d.version++
	return true
}
func (d *Deque[T]) Insert(index int, value T) {
	if d.view != nil {
		d.view.insertAny(index, Erase(value))
		return
	}
	d.check(index, true)
	if index == d.size {
		d.AddLast(value)
		return
	}
	if index == 0 {
		d.AddFirst(value)
		return
	}
	d.ensure(d.size + 1)
	if index < d.size-index {
		if d.head == 0 {
			d.head = len(d.values)
		}
		d.head--
		for i := 0; i < index; i++ {
			d.values[d.pos(i)] = d.values[d.pos(i+1)]
		}
	} else {
		for i := d.size; i > index; i-- {
			d.values[d.pos(i)] = d.values[d.pos(i-1)]
		}
	}
	d.values[d.pos(index)] = value
	d.size++
	d.version++
}
func (d *Deque[T]) InsertAll(index int, items []T) bool {
	if d.view != nil {
		return d.view.insertDequeItems(index, WidenList[any](items))
	}
	d.check(index, true)
	n := len(items)
	if n == 0 {
		return false
	}
	d.ensure(d.size + n)
	// Shift the shorter side, in an order which also works when the
	// source and destination wrap around opposite ends of the buffer.
	if index < d.size-index {
		d.head -= n
		if d.head < 0 {
			d.head += len(d.values)
		}
		for i := 0; i < index; i++ {
			d.values[d.pos(i)] = d.values[d.pos(i+n)]
		}
	} else {
		for i := d.size - 1; i >= index; i-- {
			d.values[d.pos(i+n)] = d.values[d.pos(i)]
		}
	}
	for i, v := range items {
		d.values[d.pos(index+i)] = v
	}
	d.size += n
	d.version++
	return true
}
func (d *Deque[T]) AddAll(items []T) bool { return d.InsertAll(d.Len(), items) }
func (d *Deque[T]) RemoveAt(index int) T {
	if d.view != nil {
		return Widen[T](d.view.removeAtAny(index))
	}
	d.check(index, false)
	value := d.values[d.pos(index)]
	var empty T
	if index < d.size/2 {
		for i := index; i > 0; i-- {
			d.values[d.pos(i)] = d.values[d.pos(i-1)]
		}
		d.values[d.head] = empty
		d.head = d.pos(1)
	} else {
		for i := index; i < d.size-1; i++ {
			d.values[d.pos(i)] = d.values[d.pos(i+1)]
		}
		d.values[d.pos(d.size-1)] = empty
	}
	d.size--
	d.version++
	return value
}

// RemoveRange moves whichever side is shorter. The ring may wrap in
// either the source or destination, so choose a safe direction before
// clearing vacated slots. All affected views see a single revision.
func (d *Deque[T]) RemoveRange(from, to int) {
	if d.view != nil {
		d.view.RemoveRange(from, to)
		return
	}
	checkListRange(from, to, d.size)
	count := to - from
	if count == 0 {
		return
	}
	if count == d.size {
		d.Clear()
		return
	}
	var empty T
	if from < d.size-to {
		for i := from - 1; i >= 0; i-- {
			d.values[d.pos(i+count)] = d.values[d.pos(i)]
		}
		for i := 0; i < count; i++ {
			d.values[d.pos(i)] = empty
		}
		d.head = d.pos(count)
	} else {
		for i := to; i < d.size; i++ {
			d.values[d.pos(i-count)] = d.values[d.pos(i)]
		}
		for i := d.size - count; i < d.size; i++ {
			d.values[d.pos(i)] = empty
		}
	}
	d.size -= count
	d.version++
}
func (d *Deque[T]) Edge(last, remove bool) T {
	if d.view != nil {
		return Widen[T](d.view.dequeEdge(last, remove))
	}
	if d.size == 0 {
		panic(NewNoSuchElementException(Ptr("ArrayDeque is empty."), nil))
	}
	i := 0
	if last {
		i = d.size - 1
	}
	if remove {
		if last {
			return d.RemoveAt(i)
		}
		// Removing the first position advances the ring even if this
		// consumes the last remaining element.
		value := d.values[d.head]
		var zero T
		d.values[d.head] = zero
		d.head = d.pos(1)
		d.size--
		d.version++
		return value
	}
	return d.values[d.pos(i)]
}
func (d *Deque[T]) EdgeOrNil(last, remove bool) *T {
	if d.Len() == 0 {
		return nil
	}
	value := d.Edge(last, remove)
	return &value
}
func (d *Deque[T]) EdgeRef(last, remove bool) T {
	if d.Len() == 0 {
		var empty T
		return empty
	}
	return d.Edge(last, remove)
}
func (d *Deque[T]) Clear() {
	if d.view != nil {
		d.view.Clear()
		return
	}
	clear(d.values)
	d.size = 0
	d.head = 0
	d.version++
}
func (d *Deque[T]) IndexOf(x T, last bool) int {
	n := d.Len()
	for i := 0; i < n; i++ {
		index := i
		if last {
			index = n - 1 - i
		}
		if ObjectEquals(d.Get(index), x) {
			return index
		}
	}
	return -1
}
func (d *Deque[T]) Contains(x T) bool { return d.IndexOf(x, false) >= 0 }
func (d *Deque[T]) Remove(x T) bool {
	if i := d.IndexOf(x, false); i >= 0 {
		d.RemoveAt(i)
		return true
	}
	return false
}
func (d *Deque[T]) Filter(items []T, keep bool) bool {
	if d.view != nil {
		return d.view.filterDequeItems(WidenList[any](items), keep)
	}
	dst := 0
	for i := 0; i < d.size; i++ {
		v := d.values[d.pos(i)]
		found := false
		for _, item := range items {
			if ObjectEquals(item, v) {
				found = true
				break
			}
		}
		if found == keep {
			d.values[d.pos(dst)] = v
			dst++
		}
	}
	if d.size == dst {
		return false
	}
	var empty T
	for i := dst; i < d.size; i++ {
		d.values[d.pos(i)] = empty
	}
	d.size = dst
	d.version++
	return true
}
func (d *Deque[T]) String() string { return listText(d, d.Values()) }
func (d *Deque[T]) Equals(other any) bool {
	if d == other {
		return true
	}
	return listValuesEqual(d.Values(), other)
}
func (d *Deque[T]) HashCode() int         { return ArrayShallowHash(d.Values()) }
func (d *Deque[T]) Iterator() Iterator[T] { return &dequeIterator[T]{deque: d, version: d.Revision()} }

type dequeIterator[T any] struct {
	deque   *Deque[T]
	version uint64
	index   int
}

func (i *dequeIterator[T]) HasNext() bool { return i.index < i.deque.Len() }
func (i *dequeIterator[T]) Next() T {
	if i.version != i.deque.Revision() {
		panic(NewConcurrentModificationException(nil, nil))
	}
	if !i.HasNext() {
		panic(NewNoSuchElementException(nil, nil))
	}
	value := i.deque.Get(i.index)
	i.index++
	return value
}

// Add implements the erased MutableCollection receiver.
func (d *Deque[T]) Add(v T) bool { return d.AddLast(v) }

// Structure reports the signed logical start and an independent snapshot
// in iteration order. A wrapped nonempty buffer starts before position 0.
func (d *Deque[T]) Structure(report func(int, *KArray[any])) {
	if d.view != nil {
		d.view.Structure(report)
		return
	}
	head := d.head
	if d.size > 0 && head >= d.pos(d.size) {
		head -= len(d.values)
	}
	report(head, ReferenceArray(CollectionArray(d)))
}
