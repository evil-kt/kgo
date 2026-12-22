package rt

func CheckedChar(code int) rune {
	if code < 0 || code > 0xffff {
		panic(NewIllegalArgumentException(Ptr("Invalid Char code: "+ToString(code)), nil))
	}
	return rune(code)
}
func EnumValueOf[T any](name string, options []T, entry string) T {
	for _, x := range options {
		if ToString(x) == entry {
			return x
		}
	}
	panic(NewIllegalArgumentException(Ptr("No enum constant "+name+"."+entry), nil))
}
