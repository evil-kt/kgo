package regexvm

import (
	"slices"
	"testing"
)

func TestAssertions(t *testing.T) {
	cases := []struct {
		pattern, text string
		want          []int
	}{
		{`(?<=USD )\d+(?=\.00)`, "USD 45.00", []int{4, 6}},
		{`(?<!a)b(?!x)`, "ab bx bb", []int{6, 7}},
		{`(?<a>[a-z]+)-\k<a>`, "ab-zz ab-ab", []int{6, 11, 6, 8}},
		{`(\w+) +\1`, "abc def def", []int{4, 11, 4, 7}},
		{`(?=(\d{2}))`, "123", []int{0, 0, 0, 2}},
		{`(?>ab|a)b`, "ab", nil},
		{`(ab|a)b(?=$)`, "ab", []int{0, 2, 0, 1}},
	}
	for _, tc := range cases {
		p, err := Compile(tc.pattern)
		if err != nil {
			t.Fatal(err)
		}
		got, err := p.Find(tc.text, 0, false)
		if err != nil || !slices.Equal(got, tc.want) {
			t.Errorf("%s got %v want %v err %v", tc.pattern, got, tc.want, err)
		}
	}
}
