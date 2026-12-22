package rt

import "runtime/trace"

// Report low-level continuation transitions to the active Go trace.
// Never replace the supplied completion, even if the context has an
// interceptor. Ordinary builds need no debug agent.
func ProbeCoroutineCreated[T any](completion Continuation[T]) Continuation[T] {
	if trace.IsEnabled() {
		trace.Log(completion.Context(), "kotlin.continuation", "created")
	}
	return completion
}

func ProbeCoroutineResumed[T any](completion Continuation[T]) {
	if trace.IsEnabled() {
		trace.Log(completion.Context(), "kotlin.continuation", "resumed")
	}
}

// Continuations run on different workers. The label identifies the
// resumption point while the frame address joins its suspend/resume pair.
func (f *Frame) traceState(action string) {
	if trace.IsEnabled() {
		trace.Logf(f.Context, "kotlin.frame", "%s %p state %d", action, f, f.label)
	}
}
