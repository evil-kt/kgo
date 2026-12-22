package peer

import (
	"encoding/json"
	"testing"
)

func TestExtensionAndCapabilityValidation(t *testing.T) {
	a, err := ParseAdvertisement([]byte(`{"extensions":["kt","kts"],"capabilities":["ami:stable:1.0","go.exports:stable:2.0"]}`))
	if err != nil || len(a.Extensions) != 2 || len(a.Capabilities) != 2 {
		t.Fatal(a, err)
	}
	for _, bad := range []string{
		`{"extensions":[".kt"]}`, `{"extensions":["*.kt"]}`, `{"extensions":["KT"]}`, `{"extensions":[""]}`, `{"extensions":["kt","kt"]}`,
		`{"capabilities":["ami:stable"]}`, `{"capabilities":["ami:stable:01.0"]}`, `{"capabilities":[1]}`, `{"capabilities":null}`,
		`{"capabilities":["ami:stable:1.0","ami:stable:1.0"]}`,
	} {
		if _, err := ParseAdvertisement([]byte(bad)); err == nil {
			t.Fatal(bad)
		}
	}
}
func TestNumericMatchAndChannelIsolation(t *testing.T) {
	a, _ := ParseAdvertisement([]byte(`{"capabilities":["ami:stable:1.10","ami:stable:1.9","ami:dev:2.0","ami:stable:3.0"]}`))
	client := []Capability{{"ami", "stable", 1, 9}, {"ami", "stable", 1, 10}, {"ami", "stable", 2, 0}, {"ami", "dev", 2, 0}}
	best, ok := a.Select("ami", "stable", client)
	if !ok || best.Minor != 10 || best.Major != 1 {
		t.Fatal(best, ok)
	}
	if _, ok := a.Select("ami", "stable", client[2:]); ok {
		t.Fatal("wrong channel or inferred compatibility")
	}
	if _, ok := a.Select("go.exports", "stable", client); ok {
		t.Fatal("wrong protocol")
	}
}
func TestMissingEmptyAndContradictoryOffers(t *testing.T) {
	dir := t.TempDir()
	basic := json.RawMessage(`{"extensions":[],"capabilities":["ami:stable:1.0"]}`)
	ep, err := Discover("peer", dir, basic, "go.exports", 1, 2)
	if err != nil || ep != nil {
		t.Fatal(ep, err)
	}
	for _, raw := range []string{
		`{"capabilities":[],"services":{"go.exports":{"transport":"stdio","program":"app","versions":[1]}}}`,
		`{"capabilities":["go.exports:stable:1.0"],"services":{"go.exports":{"transport":"stdio","program":"app","versions":[2]}}}`,
		`{"capabilities":["go.exports:stable:1.1"],"services":{"go.exports":{"transport":"stdio","program":"app"}}}`,
	} {
		if _, err := Discover("peer", dir, json.RawMessage(raw), "go.exports", 1, 2); err == nil {
			t.Fatal(raw)
		}
	}
}

func TestArrayPresence(t *testing.T) {
	legacy, err := ParseAdvertisement([]byte(`{"other":"allowed"}`))
	if err != nil || legacy.Extensions != nil || legacy.Capabilities != nil {
		t.Fatal(legacy, err)
	}
	empty, err := ParseAdvertisement([]byte(`{"extensions":[],"capabilities":[]}`))
	if err != nil || empty.Extensions == nil || empty.Capabilities == nil || len(empty.Extensions)+len(empty.Capabilities) != 0 {
		t.Fatal(empty, err)
	}
	for _, bad := range []string{`{"extensions":null}`, `{"extensions":[null]}`, `{"extensions":["a/b"]}`, `{"capabilities":"ami:stable:1.0"}`, `{"capabilities":["ami:stable:18446744073709551616.1"]}`} {
		if _, err := ParseAdvertisement([]byte(bad)); err == nil {
			t.Fatal(bad)
		}
	}
}

func TestCapabilityWithoutEndpointIsNotCallable(t *testing.T) {
	raw := []byte(`{"capabilities":["go.exports:stable:1.0"],"services":{"unrelated":{}}}`)
	ep, err := Discover("peer", t.TempDir(), raw, "go.exports", 1)
	if err != nil || ep != nil {
		t.Fatal(ep, err)
	}
}

func TestExplicitVersionIntersection(t *testing.T) {
	for _, tc := range []struct {
		label    string
		metadata string
		want     int
	}{
		{"absent", `{"services":{"go.exports":{"transport":"stdio","program":"entry","versions":[2,1]}}}`, 2},
		{"new", `{"capabilities":["go.exports:stable:1.0","go.exports:stable:2.1","go.exports:dev:2.0"],"services":{"go.exports":{"transport":"stdio","program":"entry"}}}`, 1},
		{"mirror", `{"capabilities":["ami:stable:1.0","go.exports:stable:2.0","go.exports:stable:1.0"],"services":{"go.exports":{"transport":"stdio","program":"entry","versions":[1,2]}}}`, 2},
	} {
		t.Run(tc.label, func(t *testing.T) {
			ep, err := Discover("peer", t.TempDir(), []byte(tc.metadata), "go.exports", 1, 2)
			if err != nil || ep == nil || ep.Version != tc.want {
				t.Fatal(ep, err)
			}
		})
	}
}
