package rt

import (
	"context"
	"strings"
)

type emptyContext struct{ context.Context }

var EmptyContext context.Context = &emptyContext{context.Background()}

func (*emptyContext) String() string { return "EmptyCoroutineContext" }
func (*emptyContext) HashCode() int  { return 0 }

// Kotlin context equality is independent of insertion order. Folding and
// presentation use the ordered keys, with the continuation interceptor last.
type combinedContext struct {
	context.Context
	contents orderedElements
}

func (c *combinedContext) Value(key any) any {
	switch key.(type) {
	case contextElementsKey:
		return c.contents
	case threadPlanKey:
		return c.contents.plan
	}
	return c.Context.Value(key)
}
func (c *combinedContext) Equals(other any) bool {
	right, ok := other.(*combinedContext)
	if !ok || len(c.contents.keys) != len(right.contents.keys) {
		return false
	}
	for k, v := range c.contents.values {
		if !Equals(v, right.contents.values[storedKey(right.contents.values, k)]) {
			return false
		}
	}
	return true
}
func (c *combinedContext) HashCode() int {
	var hash int32
	for _, v := range c.contents.values {
		hash += int32(HashCode(v))
	}
	return int(hash)
}
func (c *combinedContext) String() string {
	parts := make([]string, 0, len(c.contents.keys))
	for _, key := range c.contents.keys {
		parts = append(parts, ToString(c.contents.values[key]))
	}
	return "[" + strings.Join(parts, ", ") + "]"
}
func (n *CoroutineName) Equals(v any) bool {
	other, ok := v.(*CoroutineName)
	return ok && other != nil && n.Name == other.Name
}
func (n *CoroutineName) HashCode() int { return HashString(n.Name) }
