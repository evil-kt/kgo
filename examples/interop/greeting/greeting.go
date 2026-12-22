package greeting

import "interop.local/demo/records"

type Labels = records.Labels

func Words() Labels                    { return Labels{"hello": "Hello"} }
func Person(name string) *records.User { return &records.User{Name: name} }

// Format accepts either a Go pointer or a Kotlin implementation.
func Format[T any](who interface{ Display() string }, render records.Render[T]) (T, error) {
	return render(who.Display())
}
