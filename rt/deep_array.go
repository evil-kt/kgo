package rt

import (
	"reflect"
	"strconv"
	"strings"
)

type arrayPath struct {
	address uintptr
	length  int
	kind    reflect.Type
}

// Only arrays currently on the recursion path are considered cycles.
// A shared subarray that appears twice must be printed in full both times.
func ArrayDeepText(array any) string {
	var text strings.Builder
	active := make(map[arrayPath]bool)
	var visit func(any)
	visit = func(value any) {
		if !IsArrayValue(value) {
			text.WriteString(ToString(value))
			return
		}
		var original arrayStorage
		if storage, ok := value.(arrayStorage); ok {
			original = storage
			value = arrayLogicalValues(storage)
		}
		items := reflect.ValueOf(Unbytes(value))
		if items.IsNil() {
			text.WriteString("null")
			return
		}
		path := arrayPath{items.Pointer(), items.Len(), items.Type()}
		if original != nil {
			path.address = reflect.ValueOf(originalIdentity(original)).Pointer()
		}
		if active[path] {
			text.WriteString("[...]")
			return
		}
		active[path] = true
		text.WriteByte('[')
		for i := 0; i < items.Len(); i++ {
			if i != 0 {
				text.WriteString(", ")
			}
			visit(items.Index(i).Interface())
		}
		text.WriteByte(']')
		delete(active, path)
	}
	visit(array)
	return text.String()
}

// Like Any.toString on an array, this is an identity description. It
// never descends into nested arrays, including the array itself.
func ArrayObjectText(value any) string {
	if isNilValue(value) {
		return "null"
	}
	return "Array@" + strconv.FormatUint(uint64(uint32(ObjectHash(value))), 16)
}

func collectionMember(owner, value any, text string) string {
	if SameReference(owner, value) {
		return text
	}
	return ToString(value)
}
func listText[T any](owner any, values []T) string {
	var text strings.Builder
	text.WriteByte('[')
	for i, v := range values {
		if i != 0 {
			text.WriteString(", ")
		}
		if IsArrayValue(v) {
			text.WriteString(ArrayObjectText(v))
		} else {
			text.WriteString(collectionMember(owner, v, "(this Collection)"))
		}
	}
	text.WriteByte(']')
	return text.String()
}
