package rt

import (
	"reflect"
	"sync"
)

// InitializedEnum retains the static Go type of an enum entry or slice
// while ensuring Kotlin constructor effects precede its first use.
func InitializedEnum[T any](initialize func(), value T) T {
	initialize()
	return value
}

var entryLists sync.Map

// Enum.entries and enumEntries<E>() denote the same immutable, ordinal-
// ordered list. Values() of an enum, in contrast, supplies a fresh array.
func EnumList[T any](values []T) *KList[T] {
	key := reflect.TypeFor[T]()
	if stored, ok := entryLists.Load(key); ok {
		return stored.(*KList[T])
	}
	list, _ := entryLists.LoadOrStore(key, &KList[T]{backing: enumStorage[T](values)})
	return list.(*KList[T])
}

type enumStorage[T any] []T

func (e enumStorage[T]) Revision() uint64 { return 0 }
func (e enumStorage[T]) Len() int         { return len(e) }
func (e enumStorage[T]) Get(i int) T      { checkListIndex(i, len(e), false); return e[i] }
func (e enumStorage[T]) Set(int, T) T     { panic(NewUnsupportedOperationException(nil, nil)) }
func (e enumStorage[T]) RemoveAt(int) T   { panic(NewUnsupportedOperationException(nil, nil)) }
func (e enumStorage[T]) Insert(int, T)    { panic(NewUnsupportedOperationException(nil, nil)) }
