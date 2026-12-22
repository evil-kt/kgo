package rt

import "sync"

// The target preserves the underlying field ABI for Go consumers. All
// generated @Volatile loads and stores synchronize on the same lock. The
// expression producing a new value is evaluated before taking this lock.
// A read followed by a write (such as x++) remains two operations.
var volatileAccess sync.RWMutex

func VolatileLoad[T any](field *T) T {
	volatileAccess.RLock()
	value := *field
	volatileAccess.RUnlock()
	return value
}
func VolatileStore[T any](field *T, value T) {
	volatileAccess.Lock()
	*field = value
	volatileAccess.Unlock()
}
