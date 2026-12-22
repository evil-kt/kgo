package rt

import (
	"reflect"
	"strings"
	"sync"
)

// Class tokens use the Kotlin classifier name and the corresponding Go
// carrier. The same carrier may represent more than one Kotlin type.
type KClassifier interface{ classifierName() string }
type KClass struct {
	name               string
	carrier            reflect.Type
	component          arrayComponent
	annotationInstance bool
}

var tokens sync.Map
var dynamicNames sync.Map

func (k KClass) intern() *KClass {
	if cached, ok := tokens.Load(k); ok {
		return cached.(*KClass)
	}
	value, _ := tokens.LoadOrStore(k, &k)
	return value.(*KClass)
}

// The read-only and mutable collection interfaces share a runtime class.
// Kotlin still checks mutability for source-level "is MutableList<*>".
func internToken(name string, t reflect.Type) *KClass {
	switch name {
	case "kotlin.go.GoSlice":
		// The classifier is independent of the backing []T and List view.
		t = nil
	case "kotlin.Array":
		if t != nil {
			if a, ok := reflect.Zero(t).Interface().(arrayStorage); ok {
				return arrayToken(a.arrayType())
			}
		}
		return ArrayClassToken[any]()
	case "kotlin.collections.MutableList", "kotlin.collections.MutableMap", "kotlin.collections.MutableSet",
		"kotlin.collections.MutableIterable", "kotlin.collections.MutableCollection",
		"kotlin.collections.MutableIterator", "kotlin.collections.MutableListIterator",
		"kotlin.collections.MutableMap.MutableEntry":
		name = strings.ReplaceAll(name, ".Mutable", ".")
	}
	return KClass{name: name, carrier: t}.intern()
}

func arrayToken(element arrayComponent) *KClass {
	return KClass{name: "kotlin.Array", component: element}.intern()
}
func ArrayClassToken[T any](kinds ...ComponentKind) *KClass {
	return arrayToken(componentFor[T](kinds))
}
func ClassToken[T any](name string) *KClass { return internToken(name, reflect.TypeFor[T]()) }
func ErasedClass(name string) *KClass       { return internToken(name, nil) }

// RegisterKotlinType is emitted as a blank package variable initializer.
func RegisterKotlinType(sample any, name string) struct{} {
	dynamicNames.Store(reflect.TypeOf(sample), name)
	return struct{}{}
}
func DynamicClass(v any) *KClass {
	if isNilValue(v) {
		panic(NewNullPointerException(nil, nil))
	}
	v = unbox(unOpt(v))
	if k := knownClass(v); k != nil {
		return k
	}
	t := reflect.TypeOf(v)
	return internToken(className(classBase(t)), t)
}

func classBase(t reflect.Type) reflect.Type {
	if t.Kind() == reflect.Pointer {
		return t.Elem()
	}
	return t
}

// knownClass returns a Kotlin classifier for an unboxed, non-null value.
// A native Go value with no Kotlin metadata needs a caller-specific fallback.
func knownClass(v any) *KClass {
	if a, ok := v.(arrayStorage); ok {
		return arrayToken(a.arrayType())
	}
	t := reflect.TypeOf(v)
	// An annotation's implementation and its declared annotation type
	// have different class tokens, even when both display the source name.
	if a, ok := v.(*AnnotationValue); ok {
		return KClass{name: a.name, carrier: t, annotationInstance: true}.intern()
	}
	if name := runtimeEnumClass(v); name != "" {
		return internToken(name, t)
	}
	if name, ok := dynamicNames.Load(t); ok {
		return internToken(name.(string), t)
	}
	if value, ok := v.(libraryClass); ok {
		return internToken(value.kotlinClassName(), t)
	}
	// A generic user class can be instantiated outside its declaring
	// package. Ask the instance for its source classifier rather than
	// guessing from the spelling of a monomorphized Go name.
	if value, ok := v.(interface{ KgoGenericClassName() string }); ok {
		return internToken(value.KgoGenericClassName(), t)
	}
	if throwable, ok := v.(Throwable); ok {
		if token := throwableClass(throwable); token != nil {
			return token
		}
	}
	if _, ok := v.(interface{ hashImplementation() hashImplementation }); ok {
		for _, kind := range []string{"LinkedHashMap", "HashMap", "LinkedHashSet", "HashSet"} {
			if IsCollectionType(v, kind, false) {
				return internToken("kotlin.collections."+kind, t)
			}
		}
	}
	var name string
	switch v.(type) {
	case *Regex:
		name = "kotlin.text.Regex"
	case *StringBuilder:
		name = "kotlin.text.StringBuilder"
	case *HexFormat:
		name = "kotlin.text.HexFormat"
	case *KotlinVersion:
		name = "kotlin.KotlinVersion"
	case Duration:
		name = "kotlin.time.Duration"
	case Instant, *Instant:
		name = "kotlin.time.Instant"
	case Uuid, *Uuid:
		name = "kotlin.uuid.Uuid"
	case CodePoint:
		name = "kotlin.text.unicode.CodePoint"
	case *anyInstance:
		name = "kotlin.Any"
	case string:
		name = "kotlin.String"
	case int:
		name = "kotlin.Int"
	case int8:
		name = "kotlin.Byte"
	case int16:
		name = "kotlin.Short"
	case int32:
		name = "kotlin.Char"
	case int64:
		name = "kotlin.Long"
	case uint:
		name = "kotlin.UInt"
	case uint8:
		name = "kotlin.UByte"
	case uint16:
		name = "kotlin.UShort"
	case uint64:
		name = "kotlin.ULong"
	case bool:
		name = "kotlin.Boolean"
	case float64:
		name = "kotlin.Double"
	case float32:
		name = "kotlin.Float"
	case []uint:
		name = "kotlin.UIntArray"
	case []uint64:
		name = "kotlin.ULongArray"
	case []uint16:
		name = "kotlin.UShortArray"
	case boxedUBytes:
		name = "kotlin.UByteArray"
	case []int:
		name = "kotlin.IntArray"
	case []int16:
		name = "kotlin.ShortArray"
	case []int32:
		name = "kotlin.CharArray"
	case []int64:
		name = "kotlin.LongArray"
	case []bool:
		name = "kotlin.BooleanArray"
	case []float32:
		name = "kotlin.FloatArray"
	case []float64:
		name = "kotlin.DoubleArray"
	case []byte, []int8:
		name = "kotlin.ByteArray"
	case struct{}:
		name = "kotlin.Unit"
	default:
		switch {
		case IsCollectionType(v, "GoSlice", false):
			name = "kotlin.go.GoSlice"
		case IsCollectionType(v, "ArrayList", false):
			name = "kotlin.collections.ArrayList"
		case IsCollectionType(v, "ArrayDeque", false):
			name = "kotlin.collections.ArrayDeque"
		default:
			if n, ok := classNames.Load(classBase(t)); ok {
				return internToken(n.(string), t)
			}
			return nil
		}
	}
	return internToken(name, t)
}
func (k *KClass) classifierName() string { return k.name }
func (k *KClass) SimpleName() *string {
	if k.name == "" {
		return nil
	}
	return Ptr(k.name[strings.LastIndexByte(k.name, '.')+1:])
}
func (k *KClass) QualifiedName() *string {
	if k.name == "" {
		return nil
	}
	return Ptr(k.name)
}
func (k *KClass) String() string { return "class " + k.name }
func (k *KClass) HashCode() int  { return HashString(k.name) }
func (k *KClass) Equals(v any) bool {
	o, ok := v.(*KClass)
	if !ok || o == nil {
		return false
	}
	if k == o {
		return true
	}
	if k.name == "" || k.name != o.name || k.annotationInstance != o.annotationInstance {
		return false
	}
	if k.name == "kotlin.Array" {
		return k.component.accepts(o.component) && o.component.accepts(k.component)
	}
	return true
}
func (k *KClass) IsInstance(value any) bool {
	if isNilValue(value) {
		return false
	}
	value = unbox(unOpt(value))
	t := reflect.TypeOf(value)
	if k.carrier == reflect.TypeFor[*AnnotationValue]() || k.name == "kotlin.Annotation" {
		a, ok := value.(*AnnotationValue)
		return ok && (k.name == a.name || k.name == "kotlin.Annotation")
	}
	switch k.name {
	case "kotlin.Any":
		return true
	case "kotlin.go.GoSlice":
		return IsCollectionType(value, "GoSlice", false)
	case "kotlin.Nothing":
		return false
	case "kotlin.Array":
		a, ok := value.(arrayStorage)
		return ok && k.component.accepts(a.arrayType())
	case "kotlinx.coroutines.CancellableContinuation":
		_, ok := unprojected(value).(cancellableAccess)
		return ok
	case "kotlin.coroutines.Continuation":
		if _, ok := unprojected(value).(cancellableAccess); ok {
			return true
		}
	case "kotlin.Comparable":
		return comparableType(t)
	case "kotlin.ranges.ClosedRange", "kotlin.ranges.OpenEndRange", "kotlin.ranges.ClosedFloatingPointRange":
		return rangeView(value, k.name) != nil
	case "kotlin.time.AbstractLongTimeSource", "kotlin.time.AbstractDoubleTimeSource":
		source, ok := value.(interface{ baseTimeSource() *TimeSource })
		if !ok {
			return false
		}
		n := source.baseTimeSource().kotlinClassName()
		return n == k.name || n == "kotlin.time.TestTimeSource" && k.name == "kotlin.time.AbstractLongTimeSource"
	case "kotlinx.coroutines.sync.Mutex", "kotlinx.coroutines.sync.Semaphore",
		"kotlin.ranges.IntRange", "kotlin.ranges.LongRange", "kotlin.ranges.UIntRange",
		"kotlin.ranges.ULongRange", "kotlin.ranges.CharRange", "kotlin.text.unicode.CodePointRange",
		"kotlin.time.TestTimeSource", "kotlin.time.Clock.System", "kotlin.time.TimeSource.Monotonic",
		"kotlin.io.encoding.Base64.Default", "kotlin.time.TimeSource.Monotonic.ValueTimeMark":
		actual, ok := value.(libraryClass)
		return ok && actual.kotlinClassName() == k.name
	case "kotlin.coroutines.CoroutineContext", "kotlin.coroutines.CoroutineContext.Element",
		"kotlin.coroutines.AbstractCoroutineContextElement", "kotlin.coroutines.EmptyCoroutineContext",
		"kotlin.coroutines.ContinuationInterceptor", "kotlinx.coroutines.CoroutineDispatcher",
		"kotlinx.coroutines.MainCoroutineDispatcher", "kotlinx.coroutines.CloseableCoroutineDispatcher":
		return IsContextType(value, k.name[strings.LastIndexByte(k.name, '.')+1:], false)
	case "kotlinx.coroutines.channels.Channel", "kotlinx.coroutines.channels.ReceiveChannel",
		"kotlinx.coroutines.channels.SendChannel", "kotlinx.coroutines.channels.ProducerScope",
		"kotlinx.coroutines.channels.BufferedChannel", "kotlinx.coroutines.channels.ConflatedBufferedChannel",
		"kotlinx.coroutines.channels.BroadcastChannel", "kotlinx.coroutines.channels.BroadcastChannelImpl",
		"kotlinx.coroutines.channels.ConflatedBroadcastChannel":
		return IsChannelType(value, strings.TrimPrefix(k.name, "kotlinx.coroutines.channels."), false)
	case "kotlinx.coroutines.Job", "kotlinx.coroutines.CompletableJob", "kotlinx.coroutines.Deferred", "kotlinx.coroutines.CompletableDeferred":
		return IsJobType(value, strings.TrimPrefix(k.name, "kotlinx.coroutines."), false)
	case "kotlin.Enum":
		return IsEnum(value, false)
	case "kotlin.Number":
		return IsNumber(value)
	case "kotlin.CharSequence":
		return IsCharSequence(value)
	case "kotlin.UByteArray":
		_, ok := value.(boxedUBytes)
		return ok
	case "kotlin.ByteArray":
		_, ok := value.([]byte)
		return ok || t == reflect.TypeFor[[]int8]()
	case "kotlin.collections.Iterator", "kotlin.collections.ListIterator", "kotlin.collections.Iterable":
		return IsIterationType(value, strings.TrimPrefix(k.name, "kotlin.collections."), false)
	case "kotlin.sequences.Sequence":
		return IsIterationType(value, "Sequence", false)
	case "kotlin.collections.AbstractMutableList", "kotlin.collections.AbstractList",
		"kotlin.collections.List", "kotlin.collections.Collection",
		"kotlin.collections.HashMap", "kotlin.collections.LinkedHashMap", "kotlin.collections.HashSet",
		"kotlin.collections.LinkedHashSet", "kotlin.collections.ArrayList", "kotlin.collections.ArrayDeque",
		"kotlin.collections.Set", "kotlin.collections.Map", "kotlin.collections.RandomAccess":
		return IsCollectionType(value, strings.TrimPrefix(k.name, "kotlin.collections."), false)
	case "kotlinx.coroutines.flow.Flow", "kotlinx.coroutines.flow.FlowCollector", "kotlinx.coroutines.flow.AbstractFlow",
		"kotlinx.coroutines.flow.SharedFlow", "kotlinx.coroutines.flow.MutableSharedFlow",
		"kotlinx.coroutines.flow.StateFlow", "kotlinx.coroutines.flow.MutableStateFlow":
		return IsFlowType(value, strings.TrimPrefix(k.name, "kotlinx.coroutines.flow."), false)
	case "kotlin.collections.Map.Entry":
		return IsReadEntry(value, false)
	}
	if k.carrier != nil && t.AssignableTo(k.carrier) {
		return true
	}
	return k.Equals(DynamicClass(value))
}

// Cast and safeCast share both the check and the projection. An erased
// collection or array must remain a live view of the original object.
func tokenValue[T any](k *KClass, v any) (T, bool) {
	var zero T
	if !k.IsInstance(v) {
		return zero, false
	}
	v = unbox(unOpt(v))
	if k.name == "kotlin.UByteArray" {
		v = UnboxUBytes(v)
	}
	if x, ok := v.(T); ok {
		return x, true
	}
	if b, ok := v.([]byte); ok {
		if x, ok := any(Int8s(b)).(T); ok {
			return x, true
		}
	}
	var projected any
	switch reflect.TypeFor[T]() {
	case reflect.TypeFor[ClosedRange[any]](), reflect.TypeFor[OpenEndRange[any]](), reflect.TypeFor[ClosedFloatingPointRange[any]]():
		projected = rangeView(v, k.name)
	case reflect.TypeFor[*TimeSource]():
		if source, ok := v.(interface{ baseTimeSource() *TimeSource }); ok {
			projected = source.baseTimeSource()
		}
	case reflect.TypeFor[*HotFlow[any]]():
		projected = ProjectHotFlow[any](v)
	case reflect.TypeFor[DeferredRef[any]]():
		projected = ProjectDeferred[any](v)
	case reflect.TypeFor[CollectorRef[any]]():
		projected = CastFlowCollector[any](v, "FlowCollector", false, true)
	case reflect.TypeFor[FlowRef[any]]():
		projected = CastFlow[any](v, "Flow", false, true)
	case reflect.TypeFor[*KList[any]]():
		projected = CastKList[any](v, "List", false, true)
	case reflect.TypeFor[*HashMap[any, any]]():
		projected = ProjectMap[any, any](v, false, true)
	case reflect.TypeFor[*HashSet[any]]():
		projected = ProjectSet[any](v, false, true)
	case reflect.TypeFor[ReadEntry[any, any]]():
		projected = CastReadEntry[any, any](v, false, true)
	case reflect.TypeFor[Iterable[any]]():
		projected = CastIterable[any](v, "Iterable", false, true)
	case reflect.TypeFor[Iterator[any]]():
		projected = CastIterator[any](v, "Iterator", false, true)
	case reflect.TypeFor[*Cursor[any]]():
		projected = CastCursor[any](v, strings.TrimPrefix(k.name, "kotlin.collections."), false, true)
	case reflect.TypeFor[*KSequence[any]]():
		projected = CastSequence[any](v, "Sequence", false, true)
	case reflect.TypeFor[MutableCollection[any]]():
		projected = CastMutableCollection[any](v, "MutableCollection", false, true)
	case reflect.TypeFor[Collection[any]]():
		projected = CollectionOf[any](v)
	default:
		if p, ok := any(zero).(interface{ projectElements(any) (any, bool) }); ok {
			projected, _ = p.projectElements(v)
		}
	}
	x, ok := projected.(T)
	return x, ok && !isNilValue(projected)
}

func CastToken[T any](k *KClass, v any) T {
	if x, ok := tokenValue[T](k, v); ok {
		return x
	}
	panic(NewClassCastException(Ptr("Value cannot be cast to "+k.name), nil))
}
func SafeToken[T any](k *KClass, v any) *T {
	if x, ok := tokenValue[T](k, v); ok {
		return &x
	}
	return nil
}
func SafeTokenRef[T any](k *KClass, v any) T {
	x, _ := tokenValue[T](k, v)
	return x
}
