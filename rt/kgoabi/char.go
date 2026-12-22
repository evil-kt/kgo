package kgoabi

// A Kotlin Char is one unsigned UTF-16 code unit. Go rune also admits
// negative values and supplementary code points, so normalize each result.
func ToChar(n int) rune          { return rune(uint16(n)) }
func CharAdd(c rune, n int) rune { return rune(uint16(c) + uint16(n)) }
func CharSub(c rune, n int) rune { return rune(uint16(c) - uint16(n)) }
func CharInc(c rune) rune        { return CharAdd(c, 1) }
func CharDec(c rune) rune        { return CharSub(c, 1) }
