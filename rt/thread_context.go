package rt

import "context"

// A context can contain independently typed elements. Kotlin's generated
// bridge erases just the saved value, preserving nullable scalar boxes and
// identity-bearing objects. The saved state belongs to an invocation of
// the dispatcher, never to a job or to an operating system thread.
type ThreadContextElement interface {
	context.Context
	KgoUpdateThreadContext(context.Context) any
	KgoRestoreThreadContext(context.Context, any)
}

type CopyableThreadContextElement interface {
	ThreadContextElement
	KgoCopyForChild() CopyableThreadContextElement
	KgoMergeForChild(context.Context) context.Context
}

func UpdateThreadContext[T any](element ThreadContextElement, ctx context.Context) T {
	return frameValue[T](element.KgoUpdateThreadContext(ctx))
}
func ThreadState[T any](saved any) T { return frameValue[T](saved) }

type threadPlanKey struct{}
type threadPlan struct {
	hooks    []ThreadContextElement
	copyable bool
}

func planFor(items orderedElements) *threadPlan {
	var plan *threadPlan
	for _, key := range items.keys {
		if hook, ok := items.values[key].(ThreadContextElement); ok {
			if plan == nil {
				plan = new(threadPlan)
			}
			plan.hooks = append(plan.hooks, hook)
			if _, ok := hook.(CopyableThreadContextElement); ok {
				plan.copyable = true
			}
		}
	}
	return plan
}
func activePlan(ctx context.Context) *threadPlan {
	if ctx == nil {
		return nil
	}
	if hook, ok := ctx.(ThreadContextElement); ok {
		_, copyable := hook.(CopyableThreadContextElement)
		return &threadPlan{hooks: []ThreadContextElement{hook}, copyable: copyable}
	}
	plan, _ := ctx.Value(threadPlanKey{}).(*threadPlan)
	return plan
}

type contextOperation uint8

const (
	contextPlus contextOperation = iota
	launchContext
	switchContext
)

// Context.plus only combines keys. Launching a coroutine copies inherited
// state, even for a lazy task. A withContext switch reuses inherited state
// but must merge or copy any new copyable elements. Merges may themselves
// return a context containing multiple keys.
func combineElements(left, right orderedElements, kind contextOperation, put func(*ContextKey, context.Context)) {
	copyLeft := kind == launchContext && left.plan != nil && left.plan.copyable
	copyRight := kind != contextPlus && right.plan != nil && right.plan.copyable
	var consumed map[*ContextKey]bool
	for _, k := range left.keys {
		element := left.values[k]
		if copyLeft || copyRight {
			if local, ok := element.(CopyableThreadContextElement); ok {
				if other := storedKey(right.values, k); other != nil {
					if consumed == nil {
						consumed = make(map[*ContextKey]bool)
					}
					consumed[other] = true
					merged := orderedContext(local.KgoMergeForChild(right.values[other]))
					for _, key := range merged.keys {
						put(key, merged.values[key])
					}
					continue
				}
				if copyLeft {
					child := local.KgoCopyForChild()
					put(ContextKeyOf(child), child)
					continue
				}
			}
		}
		put(k, element)
	}
	for _, k := range right.keys {
		if consumed[k] {
			continue
		}
		item := right.values[k]
		if copyRight {
			if local, ok := item.(CopyableThreadContextElement); ok {
				item = local.KgoCopyForChild()
				k = ContextKeyOf(item)
			}
		}
		put(k, item)
	}
}

// A same-dispatcher withContext can enter a new set of elements while its
// caller is still installed. On a real suspension, release *all* layers.
// The next dispatcher reinstalls the active layer and unwinds into the
// caller's layer as frames return on the trampoline.
type installedThreadContext struct {
	owner *Frame
	ctx   context.Context
	plan  *threadPlan
	saved []any
}
type threadBindings []installedThreadContext

func (s *threadBindings) enter(f *Frame) {
	if f.plan == nil || len(*s) > 0 && (*s)[len(*s)-1].plan == f.plan {
		return
	}
	*s = append(*s, installedThreadContext{owner: f, ctx: f.Context, plan: f.plan,
		saved: make([]any, 0, len(f.plan.hooks))})
	top := &(*s)[len(*s)-1]
	f.invoke(func() {
		for _, h := range top.plan.hooks {
			top.saved = append(top.saved, h.KgoUpdateThreadContext(top.ctx))
		}
	})
}
func (s *threadBindings) leave(f *Frame) {
	if len(*s) == 0 {
		return
	}
	top := &(*s)[len(*s)-1]
	if top.owner != f {
		return
	}
	if f.parent != nil && f.parent.plan == top.plan {
		top.owner = f.parent
		return
	}
	s.pop()
}
func (s *threadBindings) pop() {
	index := len(*s) - 1
	top := (*s)[index]
	(*s)[index] = installedThreadContext{}
	*s = (*s)[:index]
	for i := len(top.saved) - 1; i >= 0; i-- {
		restoreThreadElement(top.plan.hooks[i], top.ctx, top.saved[i])
	}
}
func (s *threadBindings) clear() {
	for len(*s) > 0 {
		s.pop()
	}
}
func restoreThreadElement(h ThreadContextElement, ctx context.Context, old any) {
	// A broken callback must not leave the remaining elements installed.
	defer func() {
		if r := recover(); r != nil {
			reportCoroutineFailure(ToThrowable(r))
		}
	}()
	h.KgoRestoreThreadContext(ctx, old)
}
