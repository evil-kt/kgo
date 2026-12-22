package rt

import (
	"sync"
	"testing"
)

func TestKotlinTraceNames(t *testing.T) {
	const a = "billing/Main.kt"
	const b = "query/Main.kt"
	const merged = "example.org/demo/internal/kgoscc123456789abcd."
	kotlinFiles.Store(a, frameTable("app.billing", "WireName loadURL\nPage.Read Page.readABC\nLookup_Int lookup\nLookup_String lookup\nOdd name with spaces"))
	kotlinFiles.Store(b, frameTable("app.query", "WireName search"))
	defer kotlinFiles.Delete(a)
	defer kotlinFiles.Delete(b)

	for _, tc := range []struct{ fn, file, name string }{
		{"main.WireName", a, "app.billing.loadURL"},
		{"main.WireName", b, "app.query.search"},
		{"query.Unknown[...]", b, ""},
		{"query.WireName[...]", b, "app.query.search"},
		{"billing.(*Page[...]).Read", a, "app.billing.Page.readABC"},
		{"billing.Page.Read", a, "app.billing.Page.readABC"},
		{"billing.Odd", a, "app.billing.name with spaces"},
		{merged + "Kgo0_WireName", a, "app.billing.loadURL"},
		{merged + "(*Kgo13_Page[...]).Read", a, "app.billing.Page.readABC"},
		{"main.Kgo0_WireName", a, ""},
		{"kgosccUser.Kgo0_WireName", a, ""},
		{"main.WireName", "billing/Main.go", ""},
	} {
		if name := sourceFrameName(tc.fn, tc.file); name != tc.name {
			t.Errorf("symbol %s in %s: got %q, want %q", tc.fn, tc.file, name, tc.name)
		}
	}
	fs := []frame{
		{merged + "Kgo0_WireName.func1", a, 3},
		{merged + "Kgo0_WireName", a, 2},
		{"example.org/demo/billing.WireName", a, 1}, // synthetic facade
		{"main.Lookup_Int", a, 4},
		{"main.Lookup_String", a, 5}, // distinct overload, same display name
		{"main.Lookup_String", a, 5}, // recursion
		{"main.WireName", b, 6},
	}
	got := traceFrames(fs)
	if len(got) != 5 || got[0].name != "app.billing.loadURL" || got[0].line != 3 ||
		got[1].name != "app.billing.lookup" || got[2].name != got[1].name || got[3].line != 5 ||
		got[4].name != "app.query.search" {
		t.Fatalf("synthetic and real frames: %#v", got)
	}
}

func TestConcurrentFrameTable(t *testing.T) {
	const file = "concurrent/Names.kt"
	kotlinFiles.Store(file, frameTable("app.concurrent", "Worker.Run Worker.perform"))
	defer kotlinFiles.Delete(file)
	var wg sync.WaitGroup
	for range 32 {
		wg.Go(func() {
			if s := sourceFrameName("concurrent.(*Worker).Run", file); s != "app.concurrent.Worker.perform" {
				t.Errorf("unexpected resolved name %q", s)
			}
		})
	}
	wg.Wait()
}

func TestExplicitBridgeAndUserClosureNames(t *testing.T) {
	const file = "sample/Api.kt"
	kotlinFiles.Store(file, frameTable("demo", "func1 func1\nExchange \nparse parse\nmain main"))
	defer kotlinFiles.Delete(file)
	frames := traceFrames([]frame{
		{"main.func1.func2.1", file, 7},
		{"main.func1", file, 6},
		{"main.parse", file, 14},
		{"main.Exchange.func1", file, 9},
		{"runtime.helper", "asm.s", 1},
		{"main.Exchange", file, 9},
		{"main.main", file, 33},
	})
	if len(frames) != 3 || frames[0].name != "demo.func1" || frames[0].line != 7 ||
		frames[1].name != "demo.parse" || frames[2].name != "demo.main" {
		t.Fatalf("lost a source function or leaked a bridge: %#v", frames)
	}
}
