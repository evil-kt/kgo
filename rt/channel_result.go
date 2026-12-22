package rt

// A successful null, temporary failure and normally closed channel carry
// no non-null value. Preserve the discriminator across erased comparisons.
type channelOutcome interface{ channelOutcome() (int, any) }

func (r *ChannelResult[T]) channelOutcome() (int, any) {
	switch r.state {
	case resultSuccess:
		return r.state, Erase(r.value)
	case resultClosed:
		return r.state, r.cause
	default:
		return r.state, nil
	}
}
func (r *ChannelResult[T]) Equals(other any) bool {
	that, ok := other.(channelOutcome)
	if !ok || isNilValue(other) {
		return false
	}
	state, a := r.channelOutcome()
	next, b := that.channelOutcome()
	return state == next && ObjectEquals(a, b)
}
func (r *ChannelResult[T]) HashCode() int {
	_, value := r.channelOutcome()
	return ObjectHash(value)
}
func (r *ChannelResult[T]) String() string {
	switch r.state {
	case resultFailed:
		return "Value(Failed)"
	case resultClosed:
		return "Closed(" + ToString(r.cause) + ")"
	default:
		return "Value(" + ToString(r.value) + ")"
	}
}

// A normally closed channel has no failure cause. Reading its result via
// getOrThrow is an illegal state, unlike calling receive on that channel.
func (r *ChannelResult[T]) GetOrThrow() T { return r.GetOrThrowForApi(false) }

// GetOrThrowForApi keeps the error contract selected at compile time.
// The two APIs agree on success, a successful null and an explicit cause.
func (r *ChannelResult[T]) GetOrThrowForApi(legacy bool) T {
	if r.state == resultSuccess {
		return r.value
	}
	if r.cause != nil {
		panic(r.cause)
	}
	var message string
	switch {
	case legacy:
		reason := "Failed"
		if r.state == resultClosed {
			reason = r.String()
		}
		message = "Trying to call 'getOrThrow' on a failed channel result: " + reason
	case r.state == resultClosed:
		message = "Trying to call 'getOrThrow' on a channel closed without a cause"
	default:
		message = "Trying to call 'getOrThrow' on a failed result of a non-closed channel"
	}
	panic(NewIllegalStateException(&message, nil))
}

func ChannelSuccess[T any](item T) *ChannelResult[T] { return &ChannelResult[T]{value: item} }
func ChannelFailure[T any]() *ChannelResult[T]       { return &ChannelResult[T]{state: resultFailed} }
func ChannelClosed[T any](cause Throwable) *ChannelResult[T] {
	return &ChannelResult[T]{state: resultClosed, cause: cause}
}
