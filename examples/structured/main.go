package main

import (
	"context"
	"fmt"
)

var entered = make(chan struct{})
var released = make(chan struct{})

func ready()   { close(entered) }
func cleaned() { close(released) }

func main() {
	total, err := SumBatches(context.Background(), []int{1, 2, 3, 4, 5, 6}, 2)
	if err != nil {
		panic(err)
	}
	fmt.Println("total", total)
	ctx, cancel := context.WithCancel(context.Background())
	go func() { <-entered; cancel() }()
	if err := WaitForStop(ctx); err == nil {
		panic("expected cancellation")
	}
	select {
	case <-released:
		fmt.Println("cleanup complete")
	default:
		panic("the child was still running")
	}
}
