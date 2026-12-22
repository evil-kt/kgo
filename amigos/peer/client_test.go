package peer

import (
	"context"
	"encoding/json"
	"testing"
)

func TestNegotiation(t *testing.T) {
	m := json.RawMessage(`{"services":{"names":{"versions":[1,5,2,3],"transport":"stdio","program":"names"}}}`)
	dir := t.TempDir()
	entry, err := Discover("p", dir, m, "names", 2, 1)
	if err != nil || entry.Version != 2 {
		t.Fatal(entry, err)
	}
	if _, err = Discover("p", dir, m, "names", 4); err == nil {
		t.Fatal("version mismatch accepted")
	}
	if x, e := Discover("p", dir, m, "other", 2); e != nil || x != nil {
		t.Fatal(x, e)
	}
	if _, e := entry.Call(context.Background(), "p", nil); e == nil {
		t.Fatal("self query")
	}
	t.Setenv("AST_PEER_QUERY", "1")
	if _, e := entry.Call(context.Background(), "other", nil); e == nil {
		t.Fatal("recursive query")
	}
}
