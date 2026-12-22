package rt

import "context"

// Ordinary child cancellation aborts a flow operator. An operator can
// explicitly stop a superseded child without cancelling the collector.
type ChildCancelledException interface {
	CancellationException
	isChildCancelledException()
}
type ChildCancelledExceptionBase struct{ CancellationExceptionBase }

func (*ChildCancelledExceptionBase) isChildCancelledException() {}
func (*ChildCancelledExceptionBase) Kind() string               { return "ChildCancelledException" }
func NewChildCancelledException() ChildCancelledException {
	e := new(ChildCancelledExceptionBase)
	InitThrowable(&e.ThrowableBase, e, Ptr("Child of the scoped flow was cancelled"), nil)
	return e
}

func FlowScope[T any](ctx context.Context, block func(context.Context, *Scope) T) T {
	return Machine[T](ctx, func(f *Frame) {
		result := CoroutineScope(f, func(c context.Context, s *Scope) T {
			s.task.mu.Lock()
			s.task.flowScope = true
			s.task.mu.Unlock()
			return block(c, s)
		})
		f.Then(1, func() { ReturnValue(f, FrameResult(f, result)) })
	})
}
func FlowScopeUnit(ctx context.Context, block func(context.Context, *Scope)) {
	FlowScope(ctx, unitBody(block))
}

func (t *task) childCancelled(cause Throwable) {
	if _, internal := cause.(ChildCancelledException); internal {
		return
	}
	t.mu.Lock()
	flow := t.flowScope
	t.mu.Unlock()
	if flow {
		t.cancel(cause)
	}
}

// Flow aborts are cancellation exceptions. Only the operator that created
// the token may consume it, including across a suspension or a flowOn.
type AbortFlowException interface {
	CancellationException
	AbortOwner() any
}
type flowAbort struct {
	CancellationExceptionBase
	owner any
}

func (*flowAbort) Kind() string      { return "AbortFlowException" }
func (e *flowAbort) AbortOwner() any { return e.owner }
func NewAbortFlowException(owner any) *flowAbort {
	e := &flowAbort{owner: owner}
	InitThrowable(&e.ThrowableBase, e, Ptr("Flow was aborted, no more elements needed"), nil)
	return e
}
func newFlowAbort() *flowAbort {
	token := NewAbortFlowException(nil)
	token.owner = token
	return token
}

var NopCollector CollectorRef[any] = CollectorFunc[any](func(context.Context, any) {})
