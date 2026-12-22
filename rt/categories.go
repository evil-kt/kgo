package rt

import "unicode"

// Category uses the same numeric category values as Kotlin, which skips 17.
func Category(c rune) CharCategory {
	if c >= 0xd800 && c <= 0xdfff {
		return CharCategorySurrogate
	}
	for value := CharCategory(1); value <= CharCategoryFinalQuotePunctuation; value++ {
		if table := unicode.Categories[value.Code()]; table != nil && unicode.Is(table, c) {
			return value
		}
	}
	return CharCategoryUnassigned
}
