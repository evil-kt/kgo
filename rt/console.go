package rt

import (
	"fmt"
	"io"
	"os"
	"strings"
	"sync"

	"github.com/evil-kt/kgo/rt/internal/text16"
)

type consoleEncoder struct {
	mu      sync.Mutex
	pending string
}

var standardOutput consoleEncoder

// ConsoleWrite writes a single Kotlin console record. Format user values before
// acquiring the stream lock because toString() can itself print.
func ConsoleWrite(value any, line bool) {
	text, ok := value.(string)
	if !ok {
		text = fmt.Sprint(value)
	}
	standardOutput.write(os.Stdout, text, line)
}

// Two adjacent print calls can supply the halves of a UTF-16 pair. Keep
// only a final high surrogate until the next write, as the JVM encoder
// does. A newline or a non-matching unit ends the pending pair.
func (out *consoleEncoder) write(dst io.Writer, text string, line bool) {
	out.mu.Lock()
	defer out.mu.Unlock()
	if out.pending != "" {
		text = out.pending + text
		out.pending = ""
	}
	if line {
		text += "\n"
	} else if n := len(text); n >= 3 && text[n-3] == 0xed {
		if r, k := text16.Decode(text[n-3:]); k == 3 && r >= 0xd800 && r <= 0xdbff {
			out.pending = strings.Clone(text[n-3:])
			text = text[:n-3]
		}
	}
	encoded, _ := text16.Encode(text)
	_, _ = io.WriteString(dst, encoded)
}
