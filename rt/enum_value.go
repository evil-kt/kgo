package rt

import "reflect"

// Enum values are typed integers. The compiler emits a name table for
// user enums, keeping the entry name separate from an overridden String.
type namedEnum interface{ KgoEnumName() string }

func runtimeEnumClass(v any) string {
	switch v.(type) {
	case AnnotationTarget:
		return "kotlin.annotation.AnnotationTarget"
	case InvocationKind:
		return "kotlin.contracts.InvocationKind"
	case AnnotationRetention:
		return "kotlin.annotation.AnnotationRetention"
	case DeprecationLevel:
		return "kotlin.DeprecationLevel"
	case OptInLevel:
		return "kotlin.RequiresOptIn.Level"
	case KVariance:
		return "kotlin.reflect.KVariance"
	case LazyThreadSafetyMode:
		return "kotlin.LazyThreadSafetyMode"
	case DurationUnit:
		return "kotlin.time.DurationUnit"
	case PaddingOption:
		return "kotlin.io.encoding.Base64.PaddingOption"
	case RegexOption:
		return "kotlin.text.RegexOption"
	case CharCategory:
		return "kotlin.text.CharCategory"
	case CoroutineStart:
		return "kotlinx.coroutines.CoroutineStart"
	case BufferOverflow:
		return "kotlinx.coroutines.channels.BufferOverflow"
	case SharingCommand:
		return "kotlinx.coroutines.flow.SharingCommand"
	}
	return ""
}

func IsEnum(v any, nullable bool) bool {
	if isNilValue(v) {
		return nullable
	}
	v = unbox(unOpt(v))
	_, user := v.(namedEnum)
	return user || runtimeEnumClass(v) != ""
}

func CastEnum(v any, nullable, safe bool) any {
	if isNilValue(v) {
		if nullable || safe {
			return nil
		}
	} else if IsEnum(v, false) {
		return unbox(unOpt(v))
	}
	if !safe {
		castFail(v, "kotlin.Enum")
	}
	return nil
}
func EnumName(v any) string {
	v = CastEnum(v, false, false)
	if e, ok := v.(namedEnum); ok {
		return e.KgoEnumName()
	}
	return ToString(v)
}
func EnumOrdinal(v any) int {
	return int(reflect.ValueOf(CastEnum(v, false, false)).Int())
}
func EnumCompare(left, right any) int {
	left = CastEnum(left, false, false)
	right = CastEnum(right, false, false)
	if reflect.TypeOf(left) != reflect.TypeOf(right) {
		panic(NewClassCastException(Ptr("Different enum classes"), nil))
	}
	return EnumOrdinal(left) - EnumOrdinal(right)
}

type AnnotationTarget int

const (
	AnnotationTargetClass AnnotationTarget = iota
	AnnotationTargetAnnotationClass
	AnnotationTargetTypeParameter
	AnnotationTargetProperty
	AnnotationTargetField
	AnnotationTargetLocalVariable
	AnnotationTargetValueParameter
	AnnotationTargetConstructor
	AnnotationTargetFunction
	AnnotationTargetPropertyGetter
	AnnotationTargetPropertySetter
	AnnotationTargetType
	AnnotationTargetExpression
	AnnotationTargetFile
	AnnotationTargetTypealias
)

func (t AnnotationTarget) String() string {
	return [...]string{
		"CLASS", "ANNOTATION_CLASS", "TYPE_PARAMETER", "PROPERTY", "FIELD",
		"LOCAL_VARIABLE", "VALUE_PARAMETER", "CONSTRUCTOR", "FUNCTION", "PROPERTY_GETTER",
		"PROPERTY_SETTER", "TYPE", "EXPRESSION", "FILE", "TYPEALIAS",
	}[t]
}

type AnnotationRetention int

const (
	AnnotationRetentionSource AnnotationRetention = iota
	AnnotationRetentionBinary
	AnnotationRetentionRuntime
)

func (r AnnotationRetention) String() string { return [...]string{"SOURCE", "BINARY", "RUNTIME"}[r] }

type DeprecationLevel int

const (
	DeprecationLevelWarning DeprecationLevel = iota
	DeprecationLevelError
	DeprecationLevelHidden
)

func (l DeprecationLevel) String() string { return [...]string{"WARNING", "ERROR", "HIDDEN"}[l] }

type OptInLevel int

const (
	OptInLevelWarning OptInLevel = iota
	OptInLevelError
)

func (l OptInLevel) String() string { return [...]string{"WARNING", "ERROR"}[l] }

// InvocationKind is ordinary enum data when referenced outside a
// compile-time contract expression.
type InvocationKind int

const (
	InvocationKindAtMostOnce InvocationKind = iota
	InvocationKindAtLeastOnce
	InvocationKindExactlyOnce
	InvocationKindUnknown
)

func (k InvocationKind) String() string {
	return [...]string{"AT_MOST_ONCE", "AT_LEAST_ONCE", "EXACTLY_ONCE", "UNKNOWN"}[k]
}
