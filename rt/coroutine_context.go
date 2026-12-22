package rt

import (
	"context"
	"fmt"
	"iter"
	"sort"
	"sync"
	"sync/atomic"
	"time"
)

// The public Go ABI remains context.Context. Kotlin elements are immutable
// snapshots stored on top of it. A child installs its own Job, but inherits
// names, dispatcher selection, completion handlers and Go context values.
type ContextKey struct {
	value any
	hash  int
	name  string
	root  *ContextKey
	cast  func(context.Context) context.Context
}

var (
	JobKey        = &ContextKey{name: "Job"}
	NameKey       = &ContextKey{name: "CoroutineName"}
	DispatcherKey = &ContextKey{name: "ContinuationInterceptor"}
	HandlerKey    = &ContextKey{name: "CoroutineExceptionHandler"}
)

type contextElementsKey struct{}
type elements map[*ContextKey]context.Context
type orderedElements struct {
	values elements
	keys   []*ContextKey
	plan   *threadPlan
}

// Embedded by generated classes implementing CoroutineContext.Element.
// Constructors can install a key, or the Kotlin class can override Key().
type ContextElementBase struct{ ElementKey *ContextKey }

func (e *ContextElementBase) Key() *ContextKey          { return e.ElementKey }
func (*ContextElementBase) Deadline() (time.Time, bool) { return time.Time{}, false }
func (*ContextElementBase) Done() <-chan struct{}       { return nil }
func (*ContextElementBase) Err() error                  { return nil }
func (*ContextElementBase) Value(any) any               { return nil }

var contextKeys sync.Map

var CoroutineDispatcherKey = DerivedContextKey("CoroutineDispatcher", DispatcherKey, func(value context.Context) context.Context {
	if d, ok := value.(*markerContext); ok {
		return d
	}
	if _, ok := value.(dispatchElement); ok {
		return value
	}
	return nil
})

// A derived key looks up its root and applies the most specific cast only.
// Interning preserves the identity of a companion object across accesses.
func DerivedContextKey[T context.Context](name string, base *ContextKey, cast func(context.Context) T) *ContextKey {
	if existing, ok := contextKeys.Load(name); ok {
		return existing.(*ContextKey)
	}
	root := base
	if base.root != nil {
		root = base.root
	}
	key, _ := contextKeys.LoadOrStore(name, &ContextKey{name: name, root: root, cast: func(element context.Context) context.Context {
		value := cast(element)
		if isNilValue(value) {
			return nil
		}
		return value
	}})
	return key.(*ContextKey)
}

func UnpackContextElement(value any) context.Context {
	item, _ := unOpt(value).(context.Context)
	if isNilValue(item) {
		return nil
	}
	return item
}

type contextGetter interface {
	KgoContextGet(*ContextKey) context.Context
}

func lookupElement(e elements, key *ContextKey, explicit bool) (*ContextKey, context.Context) {
	// getPolymorphicElement is the non-virtual implementation called by
	// user overrides. It must not enter those same overrides again.
	if !explicit && key != nil {
		root := key
		if key.root != nil {
			root = key.root
		}
		if stored := storedKey(e, root); stored != nil {
			if custom, ok := e[stored].(contextGetter); ok {
				return stored, custom.KgoContextGet(key)
			}
		}
	}
	if stored := storedKey(e, key); stored != nil {
		return stored, e[stored]
	}
	if key != nil && key.root != nil && (explicit || key.root == DispatcherKey) {
		if root := storedKey(e, key.root); root != nil {
			return root, key.cast(e[root])
		}
	}
	return key, nil
}

func PolymorphicElement[T any](ctx context.Context, key *ContextKey) T {
	_, item := lookupElement(elementsOf(ctx), key, true)
	value, _ := any(item).(T)
	return value
}

func MinusPolymorphicKey(ctx context.Context, key *ContextKey) context.Context {
	root, v := lookupElement(elementsOf(ctx), key, true)
	if v == nil {
		return ctx
	}
	return ContextMinus(ctx, root)
}

func UserContextKey(name string) *ContextKey {
	if stored, ok := contextKeys.Load(name); ok {
		return stored.(*ContextKey)
	}
	key, _ := contextKeys.LoadOrStore(name, &ContextKey{name: name})
	return key.(*ContextKey)
}
func NewContextElement(key any) ContextElementBase {
	return ContextElementBase{ElementKey: ContextKeyFrom(key)}
}
func (k *ContextKey) String() string {
	if k.value != nil {
		return ToString(k.value)
	}
	return k.name
}

type CoroutineName struct {
	context.Context
	Name string
}

func NewCoroutineName(name string) *CoroutineName { return &CoroutineName{context.Background(), name} }
func (n *CoroutineName) String() string           { return "CoroutineName(" + n.Name + ")" }

type FailureHandler struct {
	context.Context
	handle func(context.Context, Throwable)
}

func NewFailureHandler(handler func(context.Context, Throwable)) *FailureHandler {
	return &FailureHandler{context.Background(), handler}
}
func reportTaskFailure(ctx context.Context, t Throwable) {
	if handler := ContextGet[ExceptionHandler](ctx, HandlerKey); handler != nil {
		defer func() {
			if r := recover(); r != nil {
				reportCoroutineFailure(ToThrowable(r))
			}
		}()
		handler.HandleException(ctx, t)
		return
	}
	reportCoroutineFailure(t)
}

func (j *job) Deadline() (time.Time, bool) { return j.scope.ctx.Deadline() }
func (j *job) Done() <-chan struct{}       { return j.scope.ctx.Done() }
func (j *job) Err() error                  { return j.scope.ctx.Err() }
func (j *job) Value(key any) any           { return j.scope.ctx.Value(key) }
func ContextKeyOf(ctx context.Context) *ContextKey {
	switch item := ctx.(type) {
	case interface{ KgoContextKey() *ContextKey }:
		return item.KgoContextKey()
	case interface{ Key() *ContextKey }:
		return item.Key()
	case Job:
		return JobKey
	case *CoroutineName:
		return NameKey
	case *FailureHandler:
		return HandlerKey
	case *markerContext:
		return DispatcherKey
	}
	return nil
}
func orderedContext(ctx context.Context) orderedElements {
	if ctx == nil {
		return orderedElements{}
	}
	if k := ContextKeyOf(ctx); k != nil {
		item := orderedElements{values: elements{k: ctx}, keys: []*ContextKey{k}}
		item.plan = planFor(item)
		return item
	}
	e, _ := ctx.Value(contextElementsKey{}).(orderedElements)
	return e
}
func elementsOf(ctx context.Context) elements { return orderedContext(ctx).values }

func overlayElements(base context.Context, extra context.Context, child Job) context.Context {
	return composeElements(base, extra, child, contextPlus)
}
func composeElements(base, extra context.Context, child Job, operation contextOperation) context.Context {
	result := orderedElements{values: make(elements)}
	put := func(k *ContextKey, item context.Context) {
		if previous := storedKey(result.values, k); previous != nil {
			delete(result.values, previous)
			for i, key := range result.keys {
				if key == previous {
					result.keys = append(result.keys[:i], result.keys[i+1:]...)
					break
				}
			}
		}
		result.values[k] = item
		result.keys = append(result.keys, k)
	}
	left, right := orderedContext(base), orderedContext(extra)
	combineElements(left, right, operation, put)
	if child != nil {
		put(JobKey, child)
	}
	// Kotlin keeps the continuation interceptor at the end of the fold.
	if d := result.values[DispatcherKey]; d != nil {
		put(DispatcherKey, d)
	}
	if extra == nil && operation == contextPlus {
		result.plan = left.plan
	} else if left.plan != nil || right.plan != nil {
		result.plan = planFor(result)
	}
	return &combinedContext{base, result}
}

func ContextPlus(left, right context.Context) context.Context {
	if len(elementsOf(right)) == 0 {
		return left
	}
	if len(elementsOf(left)) == 0 {
		return right
	}
	result := overlayElements(left, right, nil)
	entries := orderedContext(result)
	if len(entries.keys) == 1 {
		return entries.values[entries.keys[0]]
	}
	return result
}
func ContextMinus(ctx context.Context, key *ContextKey) context.Context {
	e := orderedContext(ctx)
	key, found := lookupElement(e.values, key, false)
	if found == nil {
		return ctx
	}
	out := orderedElements{values: make(elements)}
	for _, k := range e.keys {
		if k == key {
			continue
		}
		out.keys = append(out.keys, k)
		out.values[k] = e.values[k]
	}
	if len(out.keys) == 0 {
		return EmptyContext
	}
	if len(out.keys) == 1 {
		return out.values[out.keys[0]]
	}
	if key == JobKey {
		ctx = context.WithoutCancel(ctx)
	}
	if e.plan != nil {
		out.plan = planFor(out)
	}
	return &combinedContext{ctx, out}
}
func ContextGet[T any](ctx context.Context, key *ContextKey) T {
	_, item := lookupElement(elementsOf(ctx), key, false)
	v, _ := any(item).(T)
	return v
}
func ContextFold[T any](ctx context.Context, initial T, op func(T, context.Context) T) T {
	e := orderedContext(ctx)
	for _, k := range e.keys {
		initial = op(initial, e.values[k])
	}
	return initial
}
func CurrentJob(ctx context.Context) Job {
	if j := ContextGet[Job](ctx, JobKey); j != nil {
		return j
	}
	panic(NewIllegalStateException(Ptr("Current context does not contain Job"), nil))
}
func LimitedDispatcher(ctx context.Context, n int) context.Context {
	if ctx == DispatchersUnconfined {
		panic(NewUnsupportedOperationException(Ptr("limitedParallelism is not supported by Dispatchers.Unconfined"), nil))
	}
	if _, ok := ctx.(immediateProvider); ok {
		return MainLimited(ctx, n)
	}
	if n < 1 {
		panic(NewIllegalArgumentException(Ptr("Expected positive parallelism level"), nil))
	}
	base := dispatchFor(ctx, defaultPool)
	if prior, ok := base.(*limitedDispatcher); ok && prior.limit <= n {
		return ctx
	}
	view := context.WithValue(context.Background(), dispatcherKey{}, dispatcher(&limitedDispatcher{base: base, limit: n}))
	if clock, ok := clockDelegate(ctx).(DelayProvider); ok {
		view = context.WithValue(view, clockDelegateKey{}, clock)
	}
	return &markerContext{view, fmt.Sprintf("%v.limitedParallelism(%d)", ctx, n)}
}

// A plain Job is manually completed. Its parent waits until complete or
// cancel, followed by completion of any children. Handles never own workers.
var childOrder atomic.Uint64

func NewJob(parent Job, supervisor bool) Job {
	j := &job{}
	ctx := context.Background()
	var owner *task
	if parent != nil {
		ctx = parent.base().scope.ctx
		owner = parent.base().scope.task
	}
	t := newTask(owner, ctx, contextDispatcher(ctx, defaultPool), j, false, supervisor, nil)
	t.setManual()
	return j
}
func (t *task) setManual() {
	t.mu.Lock()
	t.manual = true
	t.mu.Unlock()
	onContextCancelled(t.job.scope.ctx, func() {
		t.mu.Lock()
		if t.complete || t.bodyDone || t.claimed {
			t.mu.Unlock()
			return
		}
		t.bodyDone = true
		t.mu.Unlock()
		t.tryFinish()
	})
}

func Complete(j Job, failure Throwable) bool {
	t := j.base().scope.task
	if t == nil {
		return false
	}
	return t.completeManual(nil, failure)
}
func (t *task) completeManual(value any, failure Throwable) bool {
	t.mu.Lock()
	if !t.manual || t.claimed || t.bodyDone || t.complete {
		t.mu.Unlock()
		return false
	}
	t.claimed = true
	t.directCompletion = true
	t.mu.Unlock()
	defer t.endDirectCompletion()
	t.bodyEnded(outcome{value, failure})
	return true
}
func NewCompletable[T any](parent Job) *Deferred[T] {
	d := new(Deferred[T])
	ctx := context.Background()
	var owner *task
	if parent != nil {
		ctx = parent.base().scope.ctx
		owner = parent.base().scope.task
	}
	t := newTask(owner, ctx, contextDispatcher(ctx, defaultPool), d, true, false, nil)
	t.setManual()
	return d
}
func Completed[T any](value T) *Deferred[T] {
	d := NewCompletable[T](nil)
	d.Complete(value)
	return d
}
func (d *Deferred[T]) Complete(value T) bool { return d.scope.task.completeManual(value, nil) }
func (d *Deferred[T]) CompleteExceptionally(failure Throwable) bool {
	return d.scope.task.completeManual(nil, failure)
}
func (d *Deferred[T]) GetCompleted() T {
	if !d.IsCompleted() {
		panic(NewIllegalStateException(Ptr("This job has not completed yet"), nil))
	}
	if d.outcome != nil {
		panic(d.outcome)
	}
	return d.value
}

func ScopeFor(ctx context.Context) *Scope {
	j := ContextGet[Job](ctx, JobKey)
	if j == NonCancellable {
		return scopeWithContext(ctx)
	}
	if j == nil {
		j = NewJob(nil, false)
		ctx = ContextPlus(ctx, j)
	}
	base := j.base().scope
	d := dispatchFor(ctx, defaultPool)
	actual := context.WithValue(jobContext(j, ctx), dispatcherKey{}, d)
	return &Scope{task: base.task, ctx: actual, cancel: base.cancel, supervisor: base.supervisor}
}

// Keep Go cancellation and the parent task, but inherit Kotlin elements
// only from the context supplied by the caller. Using the job's private
// elements here could reintroduce a dispatcher removed with minusKey.
func jobContext(job Job, visible context.Context) context.Context {
	return &combinedContext{Context: job.base().scope.ctx, contents: orderedContext(visible)}
}
func (s *Scope) Cancel() { CurrentJob(s.Context()).Cancel() }
func CancelJob(j Job, cause CancellationException) {
	if producer, ok := j.(*producerHandle); ok {
		producer.endpoint.Cancel(cause)
		return
	}
	if j == NonCancellable {
		return
	}
	if cause == nil {
		j.Cancel()
		return
	}
	if t := j.base().scope.task; t != nil {
		t.cancel(cause)
	} else {
		j.base().scope.cancel(cause)
	}
}
func JobChildren(j Job) iter.Seq[Job] {
	return func(yield func(Job) bool) {
		t := j.base().scope.task
		if t == nil {
			return
		}
		t.mu.Lock()
		children := make([]*task, 0, len(t.children))
		for child := range t.children {
			children = append(children, child)
		}
		t.mu.Unlock()
		sort.Slice(children, func(i, k int) bool { return children[i].order < children[k].order })
		for _, child := range children {
			if !yield(child.handle) {
				return
			}
		}
	}
}
func CancelChildren(j Job) {
	for c := range JobChildren(j) {
		c.Cancel()
	}
}
func JobParent(j Job) Job {
	if t := j.base().scope.task; t != nil {
		t.mu.Lock()
		defer t.mu.Unlock()
		if t.parent != nil {
			return t.parent.handle
		}
	}
	return nil
}

type DisposableHandle struct {
	once    sync.Once
	dispose func()
}

func (d *DisposableHandle) Dispose() { d.once.Do(d.dispose) }
func (s *Scope) childContext(with context.Context) (*task, context.Context, dispatcher) {
	view := s.Context()
	parent, base := s.task, view
	var fallback dispatcher = defaultPool
	if s.owner != nil || s.standalone {
		if job := ContextGet[Job](view, JobKey); job != nil {
			parent = job.base().scope.task
			base = jobContext(job, view)
		}
	} else if parent != nil {
		fallback = contextDispatcher(base, parent.dispatcher)
	}
	d := dispatchFor(with, dispatchFor(view, fallback))
	if _, ok := d.(*unconfinedDispatcher); ok && s.current != nil {
		d = s.current
	}
	switch j := elementsOf(with)[JobKey]; {
	case j == NonCancellable:
		parent = nil
		base = context.WithoutCancel(base)
	case j != nil:
		if replacement, ok := j.(Job); ok {
			parent = replacement.base().scope.task
			base = jobContext(replacement, view)
		}
	}
	return parent, defaultContext(composeElements(base, with, nil, launchContext)), d
}

// A named view has the same execution policy. Give the view its own
// label without mutating the dispatcher shared by other scopes.
func NamedLimitedDispatcher(ctx context.Context, n int, name *string) context.Context {
	view := LimitedDispatcher(ctx, n)
	if name == nil {
		return view
	}
	if m, ok := view.(*markerContext); ok {
		return &markerContext{m.Context, *name}
	}
	return &markerContext{context.WithValue(context.Background(), dispatcherKey{}, dispatchFor(view, defaultPool)), *name}
}
