//go:build ignore

// Executable model of the proposed internal ABI. No dependency on the compiler
// or on a shipped rt. Run with go test -race -count=1 tests/bridge_test.go.
package metadata_test

import (
	"fmt"
	"sync"
	"sync/atomic"
	"testing"
)

type bridge func([]any, []uint64) (any, error)
type counter struct {
	start    int
	defaults int
}
type parameter struct {
	optional bool
	accepts  func(any) bool
}

func present(bits []uint64, i int) bool { return bits[i/64]&(1<<uint(i%64)) != 0 }

func check(sig []parameter, args []any, bits []uint64) error {
	n := len(sig)
	if len(args) != n || len(bits) != (n+63)/64 {
		return fmt.Errorf("arity")
	}
	if r := n % 64; r != 0 && bits[n/64]>>uint(r) != 0 {
		return fmt.Errorf("padding")
	}
	for i, s := range sig {
		if !present(bits, i) {
			if !s.optional || args[i] != nil {
				return fmt.Errorf("absent slot %d", i)
			}
		} else if !s.accepts(args[i]) {
			return fmt.Errorf("type %d", i)
		}
	}
	return nil
}

func accepts[T any](v any) bool { _, ok := v.(T); return ok }
func receiver(v any) bool       { p, ok := v.(*counter); return ok && p != nil }

// Counter.advance(step = nextSeed(), total = start + step, suffix: String).
// All supplied arguments are checked before evaluating a default expression.
func advance(args []any, bits []uint64) (any, error) {
	sig := []parameter{{false, receiver}, {true, accepts[int]}, {true, accepts[int]}, {false, accepts[string]}}
	if err := check(sig, args, bits); err != nil {
		return nil, err
	}
	c := args[0].(*counter)
	var step, total int
	if present(bits, 1) {
		step = args[1].(int)
	} else {
		c.defaults++
		step = c.defaults + 10
	}
	if present(bits, 2) {
		total = args[2].(int)
	} else {
		total = c.start + step
	}
	return fmt.Sprint(total) + args[3].(string), nil
}

func optional(args []any, bits []uint64) (any, error) {
	sig := []parameter{{false, receiver}, {true, func(v any) bool { return v == nil || accepts[string](v) }}}
	if err := check(sig, args, bits); err != nil {
		return nil, err
	}
	if !present(bits, 1) {
		return "default", nil
	}
	return args[1], nil
}

func TestDefaultsAreLazyAndOrdered(t *testing.T) {
	c := &counter{start: 2}
	test := func(mask uint64, want string, calls int, a ...any) {
		t.Helper()
		got, err := advance(a, []uint64{mask})
		if err != nil || got != want || c.defaults != calls {
			t.Fatalf("got %v %v calls %d", got, err, c.defaults)
		}
	}
	test(9, "13!", 1, c, nil, nil, "!")
	test(11, "9?", 1, c, 7, nil, "?")
	test(13, "0", 2, c, nil, 0, "")
	test(15, "7", 2, c, 0, 7, "")
	for _, bad := range []struct {
		m uint64
		a []any
	}{
		{9, []any{c, nil, nil, 7}},
		{9, []any{(*counter)(nil), nil, nil, "!"}},
		{1, []any{c, nil, nil, nil}},
		{11, []any{c, nil, nil, "!"}},
		{9, []any{c, 33, nil, "!"}},
		{25, []any{c, nil, nil, "!"}},
		{9, []any{c}},
	} {
		if _, err := advance(bad.a, []uint64{bad.m}); err == nil || c.defaults != 2 {
			t.Fatal("side effect before validation")
		}
	}
}

func TestExplicitNull(t *testing.T) {
	args := []any{&counter{}, nil}
	for mask, want := range map[uint64]any{1: "default", 3: nil} {
		got, err := optional(args, []uint64{mask})
		if err != nil || got != want {
			t.Fatalf("mask %d: %v %v", mask, got, err)
		}
	}
}

func TestWordBoundaries(t *testing.T) {
	for _, n := range []int{0, 1, 63, 64, 65, 127, 128, 129, 1024} {
		sig := make([]parameter, n)
		args := make([]any, n)
		mask := make([]uint64, (n+63)/64)
		for i := range sig {
			sig[i] = parameter{true, accepts[int]}
			if i == n-1 || i%2 == 1 {
				args[i] = i
				mask[i/64] |= 1 << uint(i%64)
			}
		}
		if err := check(sig, args, mask); err != nil {
			t.Fatal(n, err)
		}
		if err := check(sig, args, append(mask, 0)); err == nil {
			t.Fatal("accepted extra word")
		}
	}
}

// One private package batch becomes visible in one commit. Readers never
// observe a partly installed SCC. A failed batch leaves the old view intact.
type snapshot map[string]bridge
type registry struct {
	writers sync.Mutex
	current atomic.Pointer[snapshot]
}

func (r *registry) install(batch snapshot) error {
	r.writers.Lock()
	defer r.writers.Unlock()
	next := snapshot{}
	if prev := r.current.Load(); prev != nil {
		for k, v := range *prev {
			next[k] = v
		}
	}
	for k, v := range batch {
		if v == nil || next[k] != nil {
			return fmt.Errorf("conflict %s", k)
		}
		next[k] = v
	}
	r.current.Store(&next)
	return nil
}
func TestPackagePublish(t *testing.T) {
	var r registry
	if err := r.install(snapshot{"existing": optional}); err != nil {
		t.Fatal(err)
	}
	before := r.current.Load()
	start := make(chan struct{})
	var wg sync.WaitGroup
	for range 16 {
		wg.Go(func() {
			<-start
			for range 500 {
				s := *r.current.Load()
				if (s["left"] == nil) != (s["right"] == nil) || s["existing"] == nil {
					t.Error("partial registration")
					return
				}
				if _, err := s["existing"]([]any{&counter{}, nil}, []uint64{1}); err != nil {
					t.Error(err)
					return
				}
			}
		})
	}
	close(start)
	input := snapshot{"left": optional, "right": advance}
	if err := r.install(input); err != nil {
		t.Fatal(err)
	}
	delete(input, "left")
	if err := r.install(snapshot{"leak": optional, "left": optional}); err == nil {
		t.Fatal("accepted collision")
	}
	wg.Wait()
	if len(*before) != 1 || len(*r.current.Load()) != 3 || (*r.current.Load())["leak"] != nil {
		t.Fatal("bad snapshot")
	}
}
