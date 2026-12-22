package rt

// User-created keys belong to a context, never to a process-wide intern
// table. Kotlin may override equals/hashCode or inherit identity equality.
func ContextKeyFrom(key any) *ContextKey {
	if stored, ok := key.(*ContextKey); ok {
		return stored
	}
	if isNilValue(key) {
		return nil
	}
	return &ContextKey{value: key, hash: ObjectHash(key)}
}

func EqualContextKeys(a, b any) bool {
	x, y := ContextKeyFrom(a), ContextKeyFrom(b)
	if x == y {
		return true
	}
	return x != nil && y != nil && x.value != nil && y.value != nil && ObjectEquals(x.value, y.value)
}
func (k *ContextKey) identitySource() any {
	if k != nil && k.value != nil {
		return k.value
	}
	return k
}
func (k *ContextKey) Equals(other any) bool { return EqualContextKeys(k, other) }
func (k *ContextKey) HashCode() int {
	if k.value != nil {
		return k.hash
	}
	return HashString(k.name)
}

// Built-in singleton keys keep the direct map path. For a Kotlin key only
// scan the (typically very small) current context, checking hash collisions
// with the actual equality implementation before replacing an element.
func storedKey(entries elements, key *ContextKey) *ContextKey {
	if _, ok := entries[key]; ok {
		return key
	}
	if key != nil && key.value != nil {
		for candidate := range entries {
			if candidate.value != nil && candidate.hash == key.hash && ObjectEquals(candidate.value, key.value) {
				return candidate
			}
		}
	}
	return nil
}
