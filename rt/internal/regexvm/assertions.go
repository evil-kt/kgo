package regexvm

import "unicode"

// Assertions are evaluated at positions in the original input, never a
// sliced suffix. The zero-width operations do not allocate captures.
func lineBreak(ch rune, unix bool) bool {
	return ch == '\n' || !unix && (ch == '\r' || ch == 0x85 || ch == 0x2028 || ch == 0x2029)
}
func word(ch rune) bool {
	return ch >= 0 && (unicode.IsLetter(ch) || unicode.IsMark(ch) ||
		unicode.IsDigit(ch) || unicode.Is(unicode.Nl, ch) || unicode.Is(unicode.Pc, ch) ||
		ch == 0x200c || ch == 0x200d || unicode.Is(unicode.Other_Alphabetic, ch))
}

func (c *cursor) assertion(kind string, pos int) bool {
	left, right := rune(-1), rune(-1)
	if pos > 0 {
		left = c.at(pos - 1)
	}
	if pos < len(c.text) {
		right = c.at(pos)
	}
	unix := kind[len(kind)-1] == 'D'
	middle := !unix && left == '\r' && right == '\n'
	switch kind {
	case "grapheme":
		return pos != c.low && c.input.isBoundary(pos)
	case "asciiWord":
		return c.wordAt(pos-1) != c.wordAt(pos)
	case "asciiNonWord":
		return c.wordAt(pos-1) == c.wordAt(pos)
	case "begin", "beginD":
		return right >= 0 && !middle && (pos == 0 || lineBreak(left, unix))
	case "end", "endD":
		return right < 0 || !middle && lineBreak(right, unix)
	case "final", "finalD":
		if right < 0 {
			return true
		}
		if middle || !lineBreak(right, unix) {
			return false
		}
		return pos+1 == len(c.text) || !unix && right == '\r' && pos+2 == len(c.text) && c.text[pos+1] == '\n'
	case "search":
		return pos == c.start
	case "word":
		return word(left) != word(right)
	case "nonword":
		return word(left) == word(right)
	}
	return false
}

// In non-Unicode mode a nonspacing mark inherits a letter/digit base
// for boundary tests. Leading marks and marks after punctuation do not.
func (c *cursor) wordAt(i int) bool {
	if i < 0 || i >= len(c.text) {
		return false
	}
	ch := c.at(i)
	if ch < 128 {
		return ch == '_' || ch >= 'a' && ch <= 'z' || ch >= 'A' && ch <= 'Z' || ch >= '0' && ch <= '9'
	}
	if !unicode.Is(unicode.Mn, ch) {
		return false
	}
	for i--; i >= 0; i-- {
		if c.work--; c.work < 0 {
			c.exhausted = true
			return false
		}
		ch = c.at(i)
		if !unicode.Is(unicode.Mn, ch) {
			return unicode.IsLetter(ch) || unicode.IsDigit(ch)
		}
	}
	return false
}
