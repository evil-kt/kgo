package rt

import "strings"

// AnnotationValue represents an annotation constructor used as an
// expression. Annotation syntax attached to a declaration remains metadata.
// Keep member order, including nested annotations and vararg arrays.
type AnnotationValue struct {
	name   string
	fields []AnnotationField
}

type AnnotationField struct {
	name  string
	value any
}

func AnnotationArgument[T any](name string, value T) AnnotationField {
	return AnnotationField{name, value}
}

func NewAnnotation(name string, fields ...AnnotationField) *AnnotationValue {
	return &AnnotationValue{name, fields}
}

func ReadAnnotation[T any](annotation *AnnotationValue, name string) T {
	for _, field := range annotation.fields {
		if field.name == name {
			return Widen[T](field.value)
		}
	}
	panic(NewIllegalStateException(Ptr("Missing annotation member "+annotation.name+"."+name), nil))
}

func (a *AnnotationValue) Equals(other any) bool {
	b, ok := other.(*AnnotationValue)
	if !ok || b == nil || a.name != b.name || len(a.fields) != len(b.fields) {
		return false
	}
	for i, item := range a.fields {
		peer := b.fields[i]
		if item.name != peer.name || !ReferenceArrayDeepEqual(item.value, peer.value) {
			return false
		}
	}
	return true
}

func (a *AnnotationValue) HashCode() int {
	var hash int32
	for _, field := range a.fields {
		hash += (127 * int32(HashString(field.name))) ^ int32(ReferenceArrayDeepHash(field.value))
	}
	return int(hash)
}

func (a *AnnotationValue) String() string {
	var text strings.Builder
	text.WriteByte('@')
	text.WriteString(a.name)
	text.WriteByte('(')
	for i, field := range a.fields {
		if i > 0 {
			text.WriteString(", ")
		}
		text.WriteString(field.name)
		text.WriteByte('=')
		if IsArrayValue(field.value) {
			text.WriteString(ReferenceArrayText(field.value))
		} else {
			text.WriteString(ToString(field.value))
		}
	}
	text.WriteByte(')')
	return text.String()
}
