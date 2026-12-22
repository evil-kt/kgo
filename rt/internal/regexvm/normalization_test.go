package regexvm

import (
	"bufio"
	"os"
	"strconv"
	"strings"
	"testing"
)

func TestCanonicalForms(t *testing.T) {
	pairs := map[string]string{"a\u030a": "å", "e\u0301": "é", "각": "각", "A\u030a\u0301": "Ǻ", "x\u0300\u0327": "x\u0327\u0300"}
	for d, c := range pairs {
		if got := string(nfc([]rune(d))); got != c {
			t.Fatalf("%q -> %q", d, got)
		}
		if string(nfd([]rune(c))) != string(nfd([]rune(d))) {
			t.Fatal("different NFD", c, d)
		}
	}
}

// When supplied, run the entire unmodified Unicode conformance file.
func TestOfficialNormalization(t *testing.T) {
	name := os.Getenv("KGO_UNICODE_NORMALIZATION_TEST")
	if name == "" {
		t.Skip("supply NormalizationTest.txt from UCD 15.1")
	}
	f, err := os.Open(name)
	if err != nil {
		t.Fatal(err)
	}
	defer f.Close()
	parse := func(s string) string {
		var b strings.Builder
		for _, h := range strings.Fields(s) {
			n, e := strconv.ParseInt(h, 16, 32)
			if e != nil {
				t.Fatal(e)
			}
			b.WriteRune(rune(n))
		}
		return b.String()
	}
	rows := 0
	input := bufio.NewScanner(f)
	for input.Scan() {
		line := strings.TrimSpace(strings.SplitN(input.Text(), "#", 2)[0])
		if line == "" || line[0] == '@' {
			continue
		}
		fields := strings.Split(line, ";")
		if len(fields) < 5 {
			t.Fatal("truncated normalization test")
		}
		n1, n2, d1, d2 := parse(fields[1]), parse(fields[3]), parse(fields[2]), parse(fields[4])
		for i := 0; i < 5; i++ {
			original := []rune(parse(fields[i]))
			wantN, wantD := n1, d1
			if i >= 3 {
				wantN, wantD = n2, d2
			}
			if string(nfd(original)) != wantD || string(nfc(original)) != wantN {
				t.Fatalf("normalization mismatch on row %d, column %d: %q", rows, i, line)
			}
		}
		rows++
	}
	if err := input.Err(); err != nil {
		t.Fatal(err)
	}
	if rows != 19074 {
		t.Fatal("incomplete normalization corpus", rows)
	}
}
