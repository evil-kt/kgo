package rt

import "context"

// Continuation<in T> accepts narrower values through a projected view.
// Preserve the original identity, dispatcher and failure object. The view
// never schedules a second resumption or creates an extra coroutine.
type continuationView[T, S any] struct{ source Continuation[S] }

func (v *continuationView[T, S]) projectedSource() any     { return unprojected(v.source) }
func (v *continuationView[T, S]) Context() context.Context { return v.source.Context() }
func (v *continuationView[T, S]) ResumeWith(result *Result[T]) {
	if result.err != nil {
		v.source.ResumeWith(ResultFailure[S](result.err))
		return
	}
	v.source.ResumeWith(ResultSuccess(Widen[S](Erase(result.value))))
}

func ProjectContinuation[T, S any](source Continuation[S]) Continuation[T] {
	if isNilValue(source) {
		return nil
	}
	if same, ok := unprojected(source).(Continuation[T]); ok {
		return same
	}
	return &continuationView[T, S]{source}
}
