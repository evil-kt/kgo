package rt

// Distinct instantiations preserve type tests as well as singleton identity.
// The payload makes the marker non-zero-sized even for an empty owner.
type Companion[T any] struct{ owner string }

var (
	SharingStartedCompanion = &Companion[SharingPolicy]{"SharingStarted"}
	BooleanCompanion        = &Companion[bool]{"Boolean"}
	ByteCompanion           = &Companion[int8]{"Byte"}
	ShortCompanion          = &Companion[int16]{"Short"}
	IntCompanion            = &Companion[int]{"Int"}
	LongCompanion           = &Companion[int64]{"Long"}
	FloatCompanion          = &Companion[float32]{"Float"}
	DoubleCompanion         = &Companion[float64]{"Double"}
	UByteCompanion          = &Companion[uint8]{"UByte"}
	UShortCompanion         = &Companion[uint16]{"UShort"}
	UIntCompanion           = &Companion[uint]{"UInt"}
	ULongCompanion          = &Companion[uint64]{"ULong"}
	StringCompanion         = &Companion[string]{"String"}
	CharCompanion           = &Companion[rune]{"Char"}
	EnumCompanion           = &Companion[struct{}]{"Enum"}
)
