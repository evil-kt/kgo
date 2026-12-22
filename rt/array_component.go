package rt

import "reflect"

// ComponentKind distinguishes classifiers which otherwise share the same
// Go carrier (any). The tag describes the leaf of a potentially nested
// reference array. Its depth and all other element types come from T.
type ComponentKind uint8

const (
	DefaultComponent ComponentKind = iota
	NumberComponent
	CharSequenceComponent
	ComparableComponent
)

type arrayComponent struct {
	element reflect.Type
	kind    ComponentKind
}

func elementType(t reflect.Type, kind ComponentKind) arrayComponent {
	// Boxed scalars implement nullable slots. The array's runtime
	// component does not encode Kotlin nullability.
	if t.Kind() == reflect.Pointer && isScalarKind(t.Elem().Kind()) {
		t = t.Elem()
	}
	return arrayComponent{t, kind}
}

func componentFor[T any](kinds []ComponentKind) arrayComponent {
	var kind ComponentKind
	if len(kinds) != 0 {
		kind = kinds[0]
	}
	return elementType(reflect.TypeFor[T](), kind)
}

func (c arrayComponent) nested() (arrayComponent, bool) {
	if !c.element.Implements(reflect.TypeFor[arrayStorage]()) {
		return arrayComponent{}, false
	}
	inner := reflect.Zero(c.element).Interface().(arrayStorage).arrayType()
	inner.kind = c.kind
	return inner, true
}

func (c arrayComponent) accepts(src arrayComponent) bool {
	if c == src {
		return true
	}
	if c.element == reflect.TypeFor[any]() {
		switch c.kind {
		case DefaultComponent:
			return true
		case NumberComponent:
			return src.element.Implements(reflect.TypeFor[KotlinNumber]()) || IsNumber(reflect.Zero(src.element).Interface())
		case CharSequenceComponent:
			return src.element == reflect.TypeFor[string]() || src.element.Implements(reflect.TypeFor[charSource]())
		case ComparableComponent:
			return comparableType(src.element)
		}
	}
	if target, nested := c.nested(); nested {
		inner, ok := src.nested()
		return ok && target.accepts(inner)
	}
	return src.element.AssignableTo(c.element)
}

func comparableType(t reflect.Type) bool {
	if isScalarKind(t.Kind()) {
		return true
	}
	_, ok := t.MethodByName("CompareTo")
	return ok
}

// Unchecked casts can write through a wider view whose Go element is any.
// Validate against the original component even for an initially empty or
// all-null array. Storing null is allowed for every reference component.
func (c arrayComponent) check(v any) {
	if c.kind == DefaultComponent || isNilValue(v) {
		return
	}
	if element, nested := c.nested(); nested {
		if a, ok := v.(arrayStorage); ok && element.accepts(a.arrayType()) {
			return
		}
	} else if c.accepts(elementType(reflect.TypeOf(unbox(v)), DefaultComponent)) {
		return
	}
	panic(NewClassCastException(Ptr("Incompatible array element"), nil))
}
