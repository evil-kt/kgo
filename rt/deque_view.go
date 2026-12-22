package rt

// Non-generic operations allow ArrayDeque<*> to share the original ring,
// including updates through iterators and sublists. A projection never
// projects another projection, so nested casts keep a single source.
type dequeAccess interface {
	listAccess
	Clear()
	Structure(func(int, *KArray[any]))
	RemoveRange(int, int)
	insertDequeItems(int, []any) bool
	filterDequeItems([]any, bool) bool
	dequeEdge(bool, bool) any
}

func (d *Deque[T]) identitySource() any {
	if d.view != nil {
		return d.view
	}
	return d
}
func (*Deque[T]) projectElements(source any) (any, bool) {
	raw := originalIdentity(source)
	if same, ok := raw.(*Deque[T]); ok {
		return same, true
	}
	if q, ok := raw.(dequeAccess); ok {
		return &Deque[T]{view: q}, true
	}
	return nil, false
}
func (d *Deque[T]) dequeEdge(last, remove bool) any { return Erase(d.Edge(last, remove)) }
func (d *Deque[T]) insertDequeItems(index int, items []any) bool {
	return d.InsertAll(index, WidenList[T](items))
}
func (d *Deque[T]) filterDequeItems(items []any, keep bool) bool {
	return d.Filter(WidenList[T](items), keep)
}
