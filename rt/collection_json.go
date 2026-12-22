package rt

import (
	"bytes"
	"encoding"
	"encoding/json"
	"fmt"
	"reflect"
	"strconv"
)

// A Go encoder sees the public value of a Kotlin collection, never the
// buckets, backing slice, iterator or view used to implement it.
type jsonCollection interface{ jsonElements() (any, error) }
type jsonVisit struct {
	typ     reflect.Type
	address uintptr
	size    int
}

func encodeCollection(c jsonCollection) ([]byte, error) {
	// json.Marshal starts a fresh encoder inside a MarshalJSON method. Check
	// the current reference path first so a self-reference through a DTO or
	// another collection cannot re-enter a fresh encoder indefinitely.
	contents, err := c.jsonElements()
	if err != nil {
		return nil, err
	}
	active := map[jsonVisit]bool{{reflect.TypeOf(c), reflect.ValueOf(c).Pointer(), 0}: true}
	if err = checkJSONPath(reflect.ValueOf(contents), active); err != nil {
		return nil, err
	}
	return json.Marshal(contents)
}

func checkJSONPath(v reflect.Value, active map[jsonVisit]bool) error {
	if !v.IsValid() {
		return nil
	}
	switch v.Kind() {
	case reflect.Interface:
		if v.IsNil() {
			return nil
		}
		return checkJSONPath(v.Elem(), active)
	case reflect.Pointer, reflect.Map, reflect.Slice:
		if v.IsNil() {
			return nil
		}
		key := jsonVisit{typ: v.Type(), address: v.Pointer()}
		if v.Kind() == reflect.Slice {
			key.size = v.Len()
		}
		if active[key] {
			return &json.UnsupportedValueError{Value: v, Str: "encountered a cycle via " + v.Type().String()}
		}
		active[key] = true
		defer delete(active, key)
	}
	if v.CanInterface() {
		if child, ok := v.Interface().(jsonCollection); ok {
			contents, err := child.jsonElements()
			if err != nil {
				return err
			}
			return checkJSONPath(reflect.ValueOf(contents), active)
		}
		if _, ok := v.Interface().(json.Marshaler); ok {
			return nil
		}
	}
	switch v.Kind() {
	case reflect.Pointer:
		return checkJSONPath(v.Elem(), active)
	case reflect.Map:
		entries := v.MapRange()
		for entries.Next() {
			if err := checkJSONPath(entries.Value(), active); err != nil {
				return err
			}
		}
	case reflect.Slice, reflect.Array:
		for i := 0; i < v.Len(); i++ {
			if err := checkJSONPath(v.Index(i), active); err != nil {
				return err
			}
		}
	case reflect.Struct:
		for i := 0; i < v.NumField(); i++ {
			field := v.Type().Field(i)
			if !field.IsExported() || field.Tag.Get("json") == "-" {
				continue
			}
			if err := checkJSONPath(v.Field(i), active); err != nil {
				return err
			}
		}
	}
	return nil
}

func jsonItems[T any](items []T) (any, error) {
	// A List<UByte> is a list of numbers even though Go aliases byte to
	// uint8. Keep encoding/json's byte-slice rule for real Go byte arrays.
	if _, ok := any(items).([]uint8); ok {
		result := make([]any, len(items))
		for i, v := range items {
			result[i] = v
		}
		return result, nil
	}
	if items == nil {
		return []T{}, nil
	}
	return items, nil
}
func (l *KList[T]) jsonElements() (any, error) {
	if values, ok := l.logicalArrayElements(); ok {
		return values, nil
	}
	return jsonItems(l.Values())
}
func (l *KList[T]) MarshalJSON() ([]byte, error) { return encodeCollection(l) }
func (l *KList[T]) UnmarshalJSON(text []byte) error {
	if gate := l.gate; gate != nil && gate.finished {
		return fmt.Errorf("cannot decode into a frozen Kotlin collection")
	}
	if l.backing != nil {
		return fmt.Errorf("cannot replace the storage of a Kotlin list view")
	}
	var values []T
	if err := json.Unmarshal(text, &values); err != nil {
		return err
	}
	l.data = values
	l.version++
	return nil
}
func (d *Deque[T]) jsonElements() (any, error)   { return jsonItems(d.Values()) }
func (d *Deque[T]) MarshalJSON() ([]byte, error) { return encodeCollection(d) }
func (d *Deque[T]) UnmarshalJSON(text []byte) error {
	var values []T
	if err := json.Unmarshal(text, &values); err != nil {
		return err
	}
	d.Clear()
	d.AddAll(values)
	return nil
}
func (s *HashSet[T]) jsonElements() (any, error)   { return jsonItems(s.Values()) }
func (s *HashSet[T]) MarshalJSON() ([]byte, error) { return encodeCollection(s) }
func (s *HashSet[T]) UnmarshalJSON(text []byte) error {
	if gate := s.m.gate; gate != nil && gate.finished {
		return fmt.Errorf("cannot decode into a frozen Kotlin collection")
	}
	if s.view != nil {
		return fmt.Errorf("cannot replace the contents of a Kotlin set view")
	}
	var values []T
	if err := json.Unmarshal(text, &values); err != nil {
		return err
	}
	s.Clear()
	s.m.arrayIdentity = true
	for _, item := range values {
		s.Add(item)
	}
	return nil
}

func encodeMapKey(k any) (string, error) {
	v := reflect.ValueOf(k)
	if !v.IsValid() {
		return "", fmt.Errorf("null JSON map key")
	}
	if v.Kind() == reflect.String {
		return v.String(), nil
	}
	if encoder, ok := k.(encoding.TextMarshaler); ok && !isNilValue(k) {
		text, err := encoder.MarshalText()
		return string(text), err
	}
	switch v.Kind() {
	case reflect.Int, reflect.Int8, reflect.Int16, reflect.Int32, reflect.Int64:
		return strconv.FormatInt(v.Int(), 10), nil
	case reflect.Uint, reflect.Uint8, reflect.Uint16, reflect.Uint32, reflect.Uint64, reflect.Uintptr:
		return strconv.FormatUint(v.Uint(), 10), nil
	}
	return "", &json.UnsupportedTypeError{Type: v.Type()}
}
func decodeMapKey[K any](text string) (K, error) {
	var key K
	if decoder, ok := any(&key).(encoding.TextUnmarshaler); ok {
		err := decoder.UnmarshalText([]byte(text))
		return key, err
	}
	v := reflect.ValueOf(&key).Elem()
	switch v.Kind() {
	case reflect.String:
		v.SetString(text)
	case reflect.Interface:
		if item, ok := any(text).(K); ok {
			return item, nil
		}
		return key, &json.UnsupportedTypeError{Type: v.Type()}
	case reflect.Int, reflect.Int8, reflect.Int16, reflect.Int32, reflect.Int64:
		width := v.Type().Bits()
		if v.Kind() == reflect.Int {
			width = 32
		}
		n, err := strconv.ParseInt(text, 10, width)
		if err != nil {
			return key, err
		}
		v.SetInt(n)
	case reflect.Uint, reflect.Uint8, reflect.Uint16, reflect.Uint32, reflect.Uint64, reflect.Uintptr:
		width := v.Type().Bits()
		if v.Kind() == reflect.Uint {
			width = 32
		}
		n, err := strconv.ParseUint(text, 10, width)
		if err != nil {
			return key, err
		}
		v.SetUint(n)
	default:
		return key, &json.UnsupportedTypeError{Type: v.Type()}
	}
	return key, nil
}

func (m *HashMap[K, V]) jsonElements() (any, error) {
	out := make(map[string]V, m.Len())
	for k, v := range m.All() {
		name, err := encodeMapKey(k)
		if err != nil {
			return nil, err
		}
		if _, ok := out[name]; ok {
			return nil, fmt.Errorf("ambiguous JSON key %q", name)
		}
		out[name] = v
	}
	return out, nil
}
func (m *HashMap[K, V]) MarshalJSON() ([]byte, error) { return encodeCollection(m) }
func (m *HashMap[K, V]) UnmarshalJSON(text []byte) error {
	if gate := m.builder(); gate != nil && gate.finished {
		return fmt.Errorf("cannot decode into a frozen Kotlin collection")
	}
	decoder := json.NewDecoder(bytes.NewReader(text))
	opening, err := decoder.Token()
	if err != nil {
		return err
	}
	if opening == nil {
		m.Clear()
		return nil
	}
	if opening != json.Delim('{') {
		return fmt.Errorf("expected a JSON object for Kotlin map")
	}
	// Stream keys in source order. A native Go map would lose that order.
	var pending []Entry[K, V]
	for decoder.More() {
		name, err := decoder.Token()
		if err != nil {
			return err
		}
		key, err := decodeMapKey[K](name.(string))
		if err != nil {
			return err
		}
		var value V
		if err = decoder.Decode(&value); err != nil {
			return err
		}
		pending = append(pending, Entry[K, V]{Key: key, Value: value})
	}
	if _, err = decoder.Token(); err != nil {
		return err
	}
	if m.Len() == 0 {
		m.backing().arrayIdentity = true
	}
	for _, p := range pending {
		m.Put(p.Key, p.Value)
	}
	return nil
}
