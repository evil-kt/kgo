package regexvm

import (
	"slices"
	"strconv"
	"strings"
	"testing"
)

func TestUnicodeGraphemeBreaks(t *testing.T) {
	count := 0
	for _, line := range strings.Split(graphemeBreakCases, "\n") {
		if line == "" {
			continue
		}
		var text []rune
		var expected []int
		for _, part := range strings.Fields(line) {
			switch part {
			case "÷":
				expected = append(expected, len(text))
			case "×":
			default:
				scalar, err := strconv.ParseInt(part, 16, 32)
				if err != nil {
					t.Fatal(err)
				}
				text = append(text, rune(scalar))
			}
		}
		observed := []int{0}
		for i := 0; i < len(text); {
			i = nextGrapheme(text, i)
			observed = append(observed, i)
		}
		if !slices.Equal(observed, expected) {
			t.Errorf("%s got %v want %v", line, observed, expected)
		}
		count++
	}
	if count != 1187 {
		t.Fatal("incomplete break data", count)
	}
}
