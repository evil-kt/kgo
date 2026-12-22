package main

import (
	"pipeline.local/example/stats"
	"strings"
	"testing"
)

func TestSummary(t *testing.T) {
	got, err := stats.Summarize([]string{" green:3", " blue:1", "green: 6", "blue:5"})
	if err != nil || got != "green=9, blue=6" {
		t.Fatalf("report=%q err=%v", got, err)
	}
	if x, err := stats.Summarize([]string{}); err != nil || x != "" {
		t.Fatalf("empty: %q %v", x, err)
	}
}

func TestScopeFailure(t *testing.T) {
	if _, err := stats.Summarize([]string{"a:2", "x:nope", "y:5"}); err == nil || !strings.Contains(err.Error(), "nope") {
		t.Fatalf("expected the parse error, got %v", err)
	}
	if _, err := stats.Summarize([]string{"no count"}); err == nil {
		t.Fatal("expected a format error")
	}
}

func TestWindows(t *testing.T) {
	input := []string{"a:1", "b:3", "c:5", "a:7", "c:11"}
	for _, window := range []int{1, 2, 3, 64} {
		count, report, err := stats.SummarizeBatches(input, window)
		if err != nil || count != 5 || report != "a=8, b=3, c=16" {
			t.Fatalf("window=%d count=%d report=%q err=%v", window, count, report, err)
		}
	}
	count, report, err := stats.SummarizeBatches([]string{"a:2", "a:3", "c:nope"}, 2)
	if err == nil || count != 0 || report != "" {
		t.Fatalf("partial report exposed after failure %d %q %v", count, report, err)
	}
	if _, _, err := stats.SummarizeBatches(input, 0); err == nil {
		t.Fatal("invalid window accepted")
	}
}
