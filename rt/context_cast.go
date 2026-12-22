package rt

import "context"

// CoroutineContext has a common Go carrier, but only a subset of its
// elements intercept continuations and only dispatchers schedule work.
func IsContextType(value any, kind string, nullable bool) bool {
	if isNilValue(value) {
		return nullable
	}
	ctx, ok := unprojected(value).(context.Context)
	if !ok {
		return false
	}
	switch kind {
	case "CoroutineContext":
		return true
	case "EmptyCoroutineContext":
		return ctx == EmptyContext
	case "Element":
		return ContextKeyOf(ctx) != nil
	case "AbstractCoroutineContextElement":
		if _, isJob := ctx.(Job); isJob {
			return false
		}
		return ContextKeyOf(ctx) != nil
	case "ContinuationInterceptor":
		if _, ok := ctx.(continuationInterceptor); ok {
			return true
		}
		return CoroutineDispatcherKey.cast(ctx) != nil
	case "CoroutineDispatcher":
		return CoroutineDispatcherKey.cast(ctx) != nil
	case "MainCoroutineDispatcher":
		_, ok := ctx.(immediateProvider)
		return ok
	case "CloseableCoroutineDispatcher":
		_, ok := ctx.(CloseableDispatcher)
		return ok
	}
	return false
}

func CastContextType[T any](value any, kind string, nullable, safe bool) T {
	var zero T
	if IsContextType(value, kind, false) {
		if ctx, ok := unprojected(value).(T); ok {
			return ctx
		}
	}
	if !safe && !(nullable && isNilValue(value)) {
		castFail(value, kind)
	}
	return zero
}
