package rt

import (
	"context"
	"slices"
	"testing"
)

func TestAbstractFlowDirectCollection(t *testing.T) {
	ctx := context.Background()
	var calls []bool
	var items []int
	sink := CollectorFunc[any](func(_ context.Context, v any) { items = append(items, v.(int)) })
	raw := CheckedFlow(func(ctx context.Context, collector CollectorRef[int]) {
		calls = append(calls, SameReference(collector, sink))
		collector.Emit(ctx, len(calls))
	})

	CollectSafelyRef(ctx, raw, NarrowCollector[int](sink))
	erased := CastFlow[any](raw, "AbstractFlow", false, false)
	CollectSafelyRef(ctx, erased, sink)
	CollectRef(ctx, raw, NarrowCollector[int](sink))
	if !slices.Equal(items, []int{1, 2, 3}) || !slices.Equal(calls, []bool{true, true, false}) {
		t.Fatalf("items %v, direct collector identity %v", items, calls)
	}
	plain := Flow[int](func(context.Context, func(context.Context, int)) { t.Fatal("ordinary Flow was collected") })
	if err := thrown(func() { CollectSafelyRef(ctx, plain, NarrowCollector[int](sink)) }); err == nil || err.Kind() != "ClassCastException" {
		t.Fatalf("ordinary flow cast: %v", err)
	}
}
