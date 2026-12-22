package rt

// A parameterized runtime value can have many distinct Go instantiations
// but only one Kotlin classifier. No registration is needed per instantiation.
type libraryClass interface{ kotlinClassName() string }

func (*Pair[A, B]) kotlinClassName() string      { return "kotlin.Pair" }
func (*Triple[A, B, C]) kotlinClassName() string { return "kotlin.Triple" }
func (*Result[T]) kotlinClassName() string       { return "kotlin.Result" }
func (IndexedValue[T]) kotlinClassName() string  { return "kotlin.collections.IndexedValue" }
func (*TimedValue[T]) kotlinClassName() string   { return "kotlin.time.TimedValue" }
func (*KTypeProjection) kotlinClassName() string { return "kotlin.reflect.KTypeProjection" }
func (*MatchGroup) kotlinClassName() string      { return "kotlin.text.MatchGroup" }
func (*BytesHexFormat) kotlinClassName() string  { return "kotlin.text.HexFormat.BytesHexFormat" }
func (*NumberHexFormat) kotlinClassName() string { return "kotlin.text.HexFormat.NumberHexFormat" }
func (*CoroutineName) kotlinClassName() string   { return "kotlinx.coroutines.CoroutineName" }
func (*emptyContext) kotlinClassName() string    { return "kotlin.coroutines.EmptyCoroutineContext" }

func (p *Progression[T, S]) kotlinClassName() string {
	var name string
	switch any(p.Start).(type) {
	case int:
		name = "Int"
	case int64:
		name = "Long"
	case int32:
		name = "Char"
	case uint:
		name = "UInt"
	case uint64:
		name = "ULong"
	}
	if p.rangeValue {
		return "kotlin.ranges." + name + "Range"
	}
	return "kotlin.ranges." + name + "Progression"
}
func (p *PointProgression) kotlinClassName() string {
	if p.plain {
		return "kotlin.text.unicode.CodePointRange"
	}
	return "kotlin.text.unicode.CodePointProgression"
}
func (source *TimeSource) baseTimeSource() *TimeSource { return source }
func (source *TimeSource) kotlinClassName() string {
	switch {
	case source == MonotonicTime:
		return "kotlin.time.TimeSource.Monotonic"
	case source.LongReader != nil:
		return "kotlin.time.AbstractLongTimeSource"
	case source.DoubleReader != nil:
		return "kotlin.time.AbstractDoubleTimeSource"
	default:
		return "kotlin.time.TestTimeSource"
	}
}
func (m *TimeMark) kotlinClassName() string {
	if m.source == MonotonicTime {
		return "kotlin.time.TimeSource.Monotonic.ValueTimeMark"
	}
	return "kotlin.time.ComparableTimeMark"
}
func (clock *Clock) kotlinClassName() string {
	if clock == SystemClock {
		return "kotlin.time.Clock.System"
	}
	return "kotlin.time.Clock"
}
func (encoding *Base64) kotlinClassName() string {
	if encoding == Base64Default {
		return "kotlin.io.encoding.Base64.Default"
	}
	return "kotlin.io.encoding.Base64"
}

// These classifiers can share a physical carrier, so a Go type assertion
// alone would accept a progression as a range or another clock as System.
func IsLibraryClass(class *KClass, value any, nullable bool) bool {
	if isNilValue(value) {
		return nullable
	}
	return class.IsInstance(value)
}

func CastLibraryClass[T any](class *KClass, value any, nullable, safe bool) T {
	var zero T
	if nullable && isNilValue(value) {
		return zero
	}
	if v, ok := tokenValue[T](class, value); ok {
		return v
	}
	if safe {
		return zero
	}
	castFail(value, class.name)
	return zero
}
