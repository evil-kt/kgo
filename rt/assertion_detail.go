package rt

// AssertionError(detail) converts even a non-string detail to Kotlin
// text and uses a throwable argument as the cause.
func AssertionWithDetail(detail any) AssertionError {
	cause, _ := detail.(Throwable)
	return NewAssertionError(Ptr(ToString(detail)), cause)
}
