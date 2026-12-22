package main

import (
	"context"
	"fmt"
	"runtime"
	"sync"

	"github.com/evil-kt/kgo/rt"
)

// A UI toolkit can implement Post with its own thread-safe enqueue call.
// Never block the event loop waiting for a slot in its own queue.
type eventLoop struct {
	mu      sync.Mutex
	pending []func()
	wake    chan struct{}
}

func (l *eventLoop) Post(task func()) {
	l.mu.Lock()
	l.pending = append(l.pending, task)
	l.mu.Unlock()
	select {
	case l.wake <- struct{}{}:
	default:
	}
}

// A toolkit with a native thread check can return true on that thread.
// This portable example always queues Main.immediate work.
func (*eventLoop) IsCurrent() bool { return false }

func runUI(message string) (string, int) {
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()
	ui := &eventLoop{wake: make(chan struct{}, 1)}
	handle := rt.InstallMainDispatcher(ui)
	defer handle.Dispose()

	// Calling a Kotlin suspend function from Go waits for its result.
	// Keep the event loop available to process every resume.
	done := make(chan string, 1)
	go func() { done <- Render(context.Background(), message) }()
	executed := 0
	for {
		select {
		case <-ui.wake:
			ui.mu.Lock()
			batch := ui.pending
			ui.pending = nil
			ui.mu.Unlock()
			for _, task := range batch {
				task()
				executed++
			}
		case text := <-done:
			return text, executed
		}
	}
}

func main() {
	text, _ := runUI("Kotlin/Go")
	fmt.Println(text)
}
