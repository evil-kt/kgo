package rt

import (
	"strings"
	"sync"
	"testing"
	"unicode/utf8"

	"github.com/evil-kt/kgo/rt/internal/text16"
)

func TestConsoleSurrogatePairs(t *testing.T) {
	var out consoleEncoder
	var text strings.Builder
	high, low := text16.Char(0xd83d), text16.Char(0xde42)
	out.write(&text, high, false)
	out.write(&text, "", false)
	out.write(&text, low, true)
	out.write(&text, high, true)
	out.write(&text, low, false)
	out.write(&text, high+low, true)
	if text.String() != "🙂\n?\n?🙂\n" || !utf8.ValidString(text.String()) {
		t.Fatalf("%q", text.String())
	}
}

func TestConsoleWriteOrdering(t *testing.T) {
	var out consoleEncoder
	var text strings.Builder
	var wg sync.WaitGroup
	for range 200 {
		wg.Go(func() { out.write(&text, "λ", true) })
	}
	wg.Wait()
	if strings.Count(text.String(), "λ\n") != 200 {
		t.Fatal("incomplete line")
	}
}
