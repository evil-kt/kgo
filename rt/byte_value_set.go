package rt

// ByteValueSet represents all 256 possible UByte values directly.
type ByteValueSet [4]uint64

func (s *ByteValueSet) Add(value uint8) bool {
	word, bit := value>>6, uint64(1)<<(value&63)
	newValue := s[word]&bit == 0
	s[word] |= bit
	return newValue
}
