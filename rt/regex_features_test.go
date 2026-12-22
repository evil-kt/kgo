package rt

import (
	"slices"
	"sync"
	"testing"
)

func TestRegexLineTerminators(t *testing.T) {
	for _, tc := range []struct {
		pattern string
		input   string
		options map[RegexOption]struct{}
		want    []int
	}{
		{`(?m)^`, "a\r\nb\u2028c\n", nil, []int{0, 3, 5}},
		{`(?m)$`, "a\r\nb\u2028c\n", nil, []int{1, 4, 6, 7}},
		{`$`, "a\r\n", nil, []int{1, 3}},
		{`\Z`, "a\n", nil, []int{1, 2}},
		{`\z`, "a\n", nil, []int{2}},
		{`.$`, "a\r\n", map[RegexOption]struct{}{RegexOptionUnixLines: {}}, []int{1}},
		{`\R`, "a\r\nb\u2028c\n", nil, []int{1, 4, 6}},
		{`\G\w`, "ab cd", nil, []int{0, 1}},
	} {
		re := NewRegex(tc.pattern, tc.options)
		var got []int
		for m := range re.All(tc.input, 0) {
			got = append(got, m.Range().Start)
		}
		if !slices.Equal(got, tc.want) {
			t.Errorf("%q on %q: %v, expected %v", tc.pattern, tc.input, got, tc.want)
		}
	}
}

func TestRegexClassIntersectionsAndOptions(t *testing.T) {
	cases := []struct {
		pattern, input string
		match          bool
	}{
		{`[a-z&&[^aeiou]]+`, "bcdf", true},
		{`[a-z&&[^aeiou]]+`, "bcad", false},
		{`[[a-g]&&[e-z]]+`, "egf", true},
		{`[\p{L}&&[^\p{Lu}]]+`, "aéλ", true},
		{`\p{InBasic_Latin}+`, "abcd", true},
		{`\p{IsHan}+\p{IsLatin}+`, "混编Go", true},
		{`\p{javaMirrored}`, "(", true},
		{`(?U)\w+`, "λ汉1", true},
		{`(?i)i`, "ı", false},
		{`(?iu)i`, "ı", true},
		{`(?x)\Qx # y\E`, "x # y", true},
		{`(?i:a)(?-i:b)`, "AB", false},
		{`a++a`, "aa", false},
		{`a+a`, "aa", true},
		{`(?:a|b){1,3}+b`, "aab", false},
		{`\Qab\E++`, "abbb", true},
	}
	for _, tc := range cases {
		if got := NewRegex(tc.pattern, nil).Matches(tc.input); got != tc.match {
			t.Errorf("%s on %q returned %t", tc.pattern, tc.input, got)
		}
	}
	re := NewRegex("(?m)(?i:a)b", nil)
	if _, ok := re.options[RegexOptionMultiline]; !ok {
		t.Fatal("missing global flag")
	}
	if _, ok := re.options[RegexOptionIgnoreCase]; ok {
		t.Fatal("scoped flag escaped")
	}
}

func TestRegexCanonicalGroupsAndSharedMatches(t *testing.T) {
	re := RegexWithOption(`(?<word>é+)(\X)`, RegexOptionCanonEq)
	input := "..e\u0301é👨‍👩‍👦‍👦 e\u0301a"
	hit := re.Find(input, 0)
	if hit == nil || hit.Range().Start != 2 || hit.Range().Last != 15 ||
		hit.Groups().Named("word").Value != "e\u0301é" || hit.Part(2) != "👨‍👩‍👦‍👦" {
		t.Fatal("normalization changed the capture or UTF-16 offsets", hit)
	}
	var wg sync.WaitGroup
	for range 32 {
		wg.Go(func() {
			next := hit.Next()
			if next == nil || next.Part(1) != "e\u0301" || next.Part(2) != "a" || next.Next() != nil {
				t.Error("invalid next match")
			}
		})
	}
	wg.Wait()
}
