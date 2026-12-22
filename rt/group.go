// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package rt

import (
	"context"
	"sync"
)

// Group runs explicitly requested Go goroutines. Kotlin callers can wait by
// continuation while ordinary Go callers use the completion channel.
type Group struct {
	ctx     context.Context
	cancel  context.CancelFunc
	mu      sync.Mutex
	running int
	done    chan struct{}
	waiters map[*suspension]bool
	failure Throwable
}

func NewGroup(parent context.Context) *Group {
	ctx, cancel := context.WithCancel(parent)
	return &Group{ctx: ctx, cancel: cancel}
}

func (g *Group) Context() context.Context { return g.ctx }

func (g *Group) Go(body func()) {
	g.mu.Lock()
	if g.running == 0 {
		g.done = make(chan struct{})
	}
	g.running++
	g.mu.Unlock()
	go func() {
		defer func() {
			var failure Throwable
			if r := recover(); r != nil {
				failure = ToThrowable(r)
			}
			g.end(failure)
		}()
		body()
	}()
}

func (g *Group) end(failure Throwable) {
	g.mu.Lock()
	if failure != nil && g.failure == nil {
		g.failure = failure
	}
	g.running--
	var listeners map[*suspension]bool
	if g.running == 0 {
		close(g.done)
		listeners, g.waiters = g.waiters, nil
	}
	first := g.failure
	g.mu.Unlock()
	if failure != nil || len(listeners) > 0 {
		g.cancel()
	}
	for w, report := range listeners {
		if report {
			w.resolve(nil, first)
		} else {
			w.resolve(nil, nil)
		}
	}
}

func (g *Group) wait(report bool) {
	g.mu.Lock()
	done := g.done
	g.mu.Unlock()
	if done != nil {
		<-done
	}
	g.cancel()
	g.mu.Lock()
	failure := g.failure
	g.mu.Unlock()
	if report && failure != nil {
		panic(failure)
	}
}

func (g *Group) Wait()    { g.wait(true) }
func (g *Group) Release() { g.cancel(); g.wait(false) }

// WaitFrame is used only for the group extension inside a suspend body.
// Releasing on the exceptional edge preserves the caller's original failure.
func (g *Group) WaitFrame(ctx context.Context, report bool) {
	if !report {
		g.cancel()
	}
	f, ok := ctx.(*Frame)
	if !ok {
		g.wait(report)
		return
	}
	g.mu.Lock()
	if g.running == 0 {
		failure := g.failure
		g.mu.Unlock()
		g.cancel()
		if report && failure != nil {
			panic(failure)
		}
		return
	}
	w := f.pause(false)
	w.unit = true
	if g.waiters == nil {
		g.waiters = make(map[*suspension]bool)
	}
	g.waiters[w] = report
	g.mu.Unlock()
	stop := context.AfterFunc(f.Context, g.cancel)
	w.onDispose(func() {
		stop()
		g.mu.Lock()
		delete(g.waiters, w)
		g.mu.Unlock()
	})
}
