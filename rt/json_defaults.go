package rt

import (
	"bytes"
	"encoding/json"
	"fmt"
	"reflect"
	"strings"
)

// Immutable defaults may be interned. JSON input must replace the owning
// slot instead of mutating the globally shared instance. A missing property
// keeps the original object and constructors' default values.
type jsonReplacement interface{ jsonReplacement() any }

func (l *KList[T]) jsonReplacement() any {
	if l.backing != nil || l.gate != nil {
		return EmptyArrayList[T]()
	}
	return nil
}
func (m *HashMap[K, V]) jsonReplacement() any {
	if m.builder() != nil {
		return CopyKotlinHashMap[K, V](true, m)
	}
	return nil
}
func (s *HashSet[E]) jsonReplacement() any {
	if s.view != nil || s.m.gate != nil {
		return NewKotlinHashSet[E](true, 0, 1)
	}
	return nil
}
func (*KArray[T]) jsonReplacement() any { return new(KArray[T]) }

func freshJSONValue(slot reflect.Value) any {
	if slot.Kind() != reflect.Pointer || !slot.CanSet() || slot.IsNil() || !slot.CanInterface() {
		return nil
	}
	if value, ok := slot.Interface().(jsonReplacement); ok {
		return value.jsonReplacement()
	}
	return nil
}

// JSONDestination also handles the **KList and **HashMap arguments passed
// by decodeJson(target) when a collection is itself the root JSON value.
func JSONDestination(value any) any {
	pointer := reflect.ValueOf(value)
	if pointer.Kind() == reflect.Pointer && !pointer.IsNil() {
		slot := pointer.Elem()
		if fresh := freshJSONValue(slot); fresh != nil {
			slot.Set(reflect.ValueOf(fresh))
		}
	}
	return value
}

// DecodeJSONFields receives a method-free view of the generated struct.
// Standard encoding/json still handles tags, custom decoders, field
// matching and validation. Copy only fields that need fresh storage.
// Decoding into a temporary also preserves a failed field's old default.
func DecodeJSONFields[T any](data []byte, target *T) error {
	if target == nil {
		return &json.InvalidUnmarshalError{Type: reflect.TypeOf(target)}
	}
	next := *target
	record := reflect.ValueOf(&next).Elem()
	var keys map[string]json.RawMessage
	for i := 0; i < record.NumField(); i++ {
		slot := record.Field(i)
		fresh := freshJSONValue(slot)
		if fresh == nil {
			continue
		}
		member := record.Type().Field(i)
		key, _, _ := strings.Cut(member.Tag.Get("json"), ",")
		if key == "-" {
			continue
		}
		if key == "" {
			key = member.Name
		}
		if keys == nil {
			if err := json.Unmarshal(data, &keys); err != nil {
				return err
			}
			if keys == nil {
				return nil
			}
		}
		for name := range keys {
			if strings.EqualFold(key, name) {
				slot.Set(reflect.ValueOf(fresh))
				break
			}
		}
	}
	if err := json.Unmarshal(data, &next); err != nil {
		return err
	}
	*target = next
	return nil
}

func (a *KArray[T]) jsonElements() (any, error)   { return arrayLogicalValues(a), nil }
func (a *KArray[T]) MarshalJSON() ([]byte, error) { return encodeCollection(a) }
func (a *KArray[T]) UnmarshalJSON(data []byte) error {
	if a.source != nil {
		return fmt.Errorf("cannot replace the storage of a projected Kotlin array")
	}
	var elements []json.RawMessage
	if err := json.Unmarshal(data, &elements); err != nil {
		return err
	}
	if a.data != nil && len(a.data) != len(elements) {
		return fmt.Errorf("cannot resize an existing Kotlin array from %d to %d", len(a.data), len(elements))
	}
	decoded := NewReferenceArray[T](len(elements))
	for i, raw := range elements {
		if bytes.Equal(bytes.TrimSpace(raw), []byte("null")) {
			decoded.arrayStore(i, nil)
		} else if err := json.Unmarshal(raw, &decoded.data[i]); err != nil {
			return err
		}
	}
	if a.data == nil {
		a.data = decoded.data
	} else {
		copy(a.data, decoded.data)
	}
	a.nulls = decoded.nulls
	return nil
}
