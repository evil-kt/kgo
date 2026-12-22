package rt

import "testing"

func TestChannelResultFailureDiagnostics(t *testing.T) {
	for _, tc := range []struct {
		result          *ChannelResult[*int]
		current, legacy string
	}{
		{ChannelFailure[*int](), "Trying to call 'getOrThrow' on a failed result of a non-closed channel", "Trying to call 'getOrThrow' on a failed channel result: Failed"},
		{ChannelClosed[*int](nil), "Trying to call 'getOrThrow' on a channel closed without a cause", "Trying to call 'getOrThrow' on a failed channel result: Closed(null)"},
	} {
		check := func(get func() *int, text string) {
			t.Helper()
			failure := thrown(func() { get() })
			if _, ok := failure.(IllegalStateException); !ok || msg(failure) != text {
				t.Fatalf("wrong diagnostic: %v", failure)
			}
		}
		check(tc.result.GetOrThrow, tc.current)
		check(func() *int { return tc.result.GetOrThrowForApi(true) }, tc.legacy)
	}
	success := ChannelSuccess[*int](nil)
	if success.GetOrThrow() != nil || success.GetOrThrowForApi(true) != nil {
		t.Fatal("successful null changed")
	}
	cause := NewIllegalStateException(Ptr("closed by caller"), nil)
	closed := ChannelClosed[*int](cause)
	for _, get := range []func() *int{closed.GetOrThrow, func() *int { return closed.GetOrThrowForApi(true) }} {
		if err := thrown(func() { get() }); err != cause {
			t.Fatalf("cause replaced: %v", err)
		}
	}
}
