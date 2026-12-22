package main

import (
	"context"
	"errors"
	"strings"
	"testing"
	"time"
)

func TestAwaitChildren(t *testing.T) {
	values := make([]int, 1000)
	for i := range values {
		values[i] = i + 1
	}
	total, err := SumBatches(context.Background(), values, 9)
	if err != nil || total != 500500 {
		t.Fatalf("sum %d, error %v", total, err)
	}
	if _, err = SumBatches(context.Background(), values, 0); err == nil || !strings.Contains(err.Error(), "batchSize") {
		t.Fatalf("unexpected error %v", err)
	}
}

func TestCancellationWaitsForCleanup(t *testing.T) {
	entered = make(chan struct{})
	released = make(chan struct{})
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	done := make(chan error, 1)
	go func() { done <- WaitForStop(ctx) }()
	select {
	case <-entered:
		cancel()
	case <-ctx.Done():
		t.Fatal("child did not start")
	}
	select {
	case err := <-done:
		if !errors.Is(err, context.Canceled) {
			t.Fatalf("unexpected error %v", err)
		}
		select {
		case <-released:
		default:
			t.Fatal("Go resumed before the Kotlin child finished cleanup")
		}
	case <-time.After(5 * time.Second):
		t.Fatal("cancel did not resume Kotlin")
	}
}
