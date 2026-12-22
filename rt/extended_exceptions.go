package rt

type CharacterCodingException interface {
	Exception
	isCharacterCodingException()
}
type CharacterCodingExceptionBase struct{ ExceptionBase }

func (*CharacterCodingExceptionBase) isCharacterCodingException() {}
func (*CharacterCodingExceptionBase) Kind() string                { return "CharacterCodingException" }
func NewCharacterCodingException(m *string, cause Throwable) CharacterCodingException {
	b := &CharacterCodingExceptionBase{}
	InitThrowable(&b.ThrowableBase, b, m, cause)
	return b
}

type ConcurrentModificationException interface {
	RuntimeException
	isConcurrentModificationException()
}
type ConcurrentModificationExceptionBase struct{ RuntimeExceptionBase }

func (*ConcurrentModificationExceptionBase) isConcurrentModificationException() {}
func (*ConcurrentModificationExceptionBase) Kind() string                       { return "ConcurrentModificationException" }
func NewConcurrentModificationException(m *string, cause Throwable) ConcurrentModificationException {
	b := &ConcurrentModificationExceptionBase{}
	InitThrowable(&b.ThrowableBase, b, m, cause)
	return b
}
func NewConcurrentModificationExceptionCause(t Throwable) ConcurrentModificationException {
	return NewConcurrentModificationException(CauseMessage(t), t)
}
