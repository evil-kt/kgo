package rt

import (
	"slices"
	"sync"
	"testing"

	"github.com/evil-kt/kgo/rt/internal/text16"
)

func TestKotlinCaptureRules(t *testing.T) {
	for _, tc := range []struct {
		regex, source string
		want          bool
	}{
		{`(a)\12`, "aa2", true},
		{`a\0141`, "aa", true},
		{`a\2|ok`, "ok", true},
		{`a\2`, "aa", false},
		{`a(a\1)`, "aaa", false},
		{`(?<section>[a-z]+)-\k<section>`, "abc-abc", true},
		{`(?i)([ab])\1`, "aA", true},
		{`\Q(\12)\E`, `(\12)`, true},
		{`\😀`, "😀", true},
		{`\uD83D\uDE00`, "😀", true},
	} {
		if got := NewRegex(tc.regex, nil).Matches(tc.source); got != tc.want {
			t.Errorf("%q %q: %v", tc.regex, tc.source, got)
		}
	}
	for _, source := range []string{`(?<g>a)(?<g>b)`, `\k<later>(?<later>x)`, `\0`} {
		func() {
			defer func() {
				if _, ok := recover().(IllegalArgumentException); !ok {
					t.Errorf("did not reject %q", source)
				}
			}()
			NewRegex(source, nil)
		}()
	}
}

func TestRegexSurrogates(t *testing.T) {
	high := text16.Char(0xd83d)
	low := text16.Char(0xde00)
	isolated := text16.Char(0xd801)
	input := "😀" + isolated + "x"
	if got := NewRegex("", nil).Split(input, 0); !slices.Equal(got, []string{"", high, low, isolated, "x", ""}) {
		t.Fatalf("%q", got)
	}
	dot := NewRegex(".", nil)
	var positions []int
	for m := range dot.All(input, 0) {
		positions = append(positions, m.Range().Start, m.Range().Last)
	}
	if !slices.Equal(positions, []int{0, 1, 2, 2, 3, 3}) {
		t.Fatal(positions)
	}
	if got := dot.Find(input, 1); got == nil || got.Part(0) != low {
		t.Fatal("search started between a surrogate pair")
	}
	if !NewRegex(isolated, nil).Matches(isolated) {
		t.Fatal("literal isolated surrogate")
	}
	if got := NewRegex("", nil).Replace(input, "-", false); got != "-"+high+"-"+low+"-"+isolated+"-x-" {
		t.Fatalf("%q", got)
	}
	if got := NewRegex("", nil).Replace(input, "", false); got != input {
		t.Fatalf("empty replacement: %q", got)
	}
}

func TestRegexFallbackShared(t *testing.T) {
	r := NewRegex("(?<ch>.)", nil)
	var wg sync.WaitGroup
	for n := range 24 {
		wg.Go(func() {
			s := string(rune('A' + n))
			if n%2 == 0 {
				s = text16.Char(rune(0xd800 + n))
			}
			if m := r.Entire(s); m == nil || m.Groups().Named("ch").Value != s {
				t.Errorf("bad match %q", s)
			}
		})
	}
	wg.Wait()
}
