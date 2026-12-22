package regexvm

import (
	"sort"
	"unicode/utf16"
)

// Grapheme segmentation follows the extended rules in UAX #29 (15.1).
// Properties are looked up once per scalar. No candidate match backtracks
// over the interior of a cluster.
func graphemeProperty(c rune) byte {
	if c >= 0xac00 && c <= 0xd7a3 {
		if (c-0xac00)%28 == 0 {
			return gbLV
		}
		return gbLVT
	}
	key := uint32(c)<<8 | 255
	index := sort.Search(len(graphemeTransitions), func(i int) bool { return graphemeTransitions[i] > key })
	return byte(graphemeTransitions[index-1])
}

type graphemeState struct {
	previous              byte
	regionalOdd           bool
	pictograph, joinEmoji bool
	consonant, linker     bool
}

func (s *graphemeState) advance(value byte) {
	kind := value & 15
	s.regionalOdd = kind == gbRegionalIndicator && !s.regionalOdd
	s.joinEmoji = kind == gbZWJ && s.pictograph
	if kind != gbExtend {
		s.pictograph = value&gbPictograph != 0
	}
	switch value & 96 {
	case incbConsonant:
		s.consonant, s.linker = true, false
	case incbLinker:
		s.linker = s.consonant
	case incbExtend:
	default:
		s.consonant, s.linker = false, false
	}
	s.previous = kind
}
func graphemeControl(k byte) bool { return k == gbCR || k == gbLF || k == gbControl }

func (s *graphemeState) continues(property byte) bool {
	prev, next := s.previous, property&15
	switch {
	case prev == gbCR && next == gbLF:
		return true
	case graphemeControl(prev) || graphemeControl(next):
		return false
	case prev == gbL && (next == gbL || next == gbV || next == gbLV || next == gbLVT):
		return true
	case (prev == gbLV || prev == gbV) && (next == gbV || next == gbT):
		return true
	case (prev == gbLVT || prev == gbT) && next == gbT:
		return true
	case next == gbExtend || next == gbZWJ || next == gbSpacingMark || prev == gbPrepend:
		return true
	case s.linker && property&96 == incbConsonant:
		return true
	case s.joinEmoji && property&gbPictograph != 0:
		return true
	case s.regionalOdd && next == gbRegionalIndicator:
		return true
	default:
		return false
	}
}
func nextGrapheme(text []rune, start int) int {
	if start >= len(text) {
		return start
	}
	var state graphemeState
	state.advance(graphemeProperty(text[start]))
	for i := start + 1; i < len(text); i++ {
		prop := graphemeProperty(text[i])
		if !state.continues(prop) {
			return i
		}
		state.advance(prop)
	}
	return len(text)
}

// Kotlin's MatchResult.next starts a fresh matcher at a UTF-16 offset.
// Java's boundary assertion checks the next break from the previous match
// end (zero for a new matcher). This differs from consuming a sequence of
// clusters with repeated \\X. A split surrogate is never a boundary.
func (in *Input) isBoundary(pos int) bool {
	if pos == 0 || pos == len(in.text) {
		return true
	}
	paired := func(i int) bool {
		return i+1 < len(in.text) && in.text[i] >= 0xd800 && in.text[i] < 0xdc00 && in.text[i+1] >= 0xdc00 && in.text[i+1] <= 0xdfff
	}
	if paired(pos - 1) {
		return false
	}
	in.boundaryOnce.Do(func() {
		var state graphemeState
		for i := 0; i < len(in.text); {
			r, n := in.text[i], 1
			if paired(i) {
				r, n = utf16.DecodeRune(r, in.text[i+1]), 2
			}
			prop := graphemeProperty(r)
			if i != 0 && !state.continues(prop) {
				in.firstBoundary = i
				return
			}
			state.advance(prop)
			i += n
		}
		in.firstBoundary = len(in.text)
	})
	return pos >= in.firstBoundary
}
