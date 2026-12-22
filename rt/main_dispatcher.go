package rt

import (
	"context"
	"slices"
	"sync"
	"sync/atomic"
)

// MainEventLoop lets a native host provide its UI queue. Post enqueues
// work. IsCurrent identifies the queue's own thread for Main.immediate.
// The host retains ownership of the queue and of its shutdown.
type MainEventLoop interface {
	Post(func())
	IsCurrent() bool
}

type mainDispatcher struct {
	ContextElementBase
	loop      MainEventLoop
	immediate *mainDispatcher
	inline    unconfinedDispatcher
}

var mainLoops struct {
	sync.RWMutex
	installed []*mainDispatcher
}
var missingMain = makeMainDispatcher(nil)

func makeMainDispatcher(loop MainEventLoop) *mainDispatcher {
	normal := &mainDispatcher{ContextElementBase: NewContextElement(DispatcherKey), loop: loop}
	normal.immediate = normal
	if loop != nil {
		fast := &mainDispatcher{ContextElementBase: NewContextElement(DispatcherKey), loop: loop}
		fast.immediate = fast
		normal.immediate = fast
	}
	return normal
}

// InstallMainDispatcher affects future Dispatchers.Main lookups. Existing
// scopes keep their dispatcher, so a host must finish their jobs before
// stopping its event loop. Disposing a handle removes only its registration.
func InstallMainDispatcher(loop MainEventLoop) *DisposableHandle {
	if isNilValue(loop) {
		panic(NewIllegalArgumentException(Ptr("A main event loop is required"), nil))
	}
	binding := makeMainDispatcher(loop)
	mainLoops.Lock()
	mainLoops.installed = append(mainLoops.installed, binding)
	mainLoops.Unlock()
	return &DisposableHandle{dispose: func() {
		mainLoops.Lock()
		mainLoops.installed = slices.DeleteFunc(mainLoops.installed, func(old *mainDispatcher) bool { return binding == old })
		mainLoops.Unlock()
	}}
}
func MainDispatcher() context.Context {
	mainLoops.RLock()
	defer mainLoops.RUnlock()
	if n := len(mainLoops.installed); n > 0 {
		return mainLoops.installed[n-1]
	}
	return missingMain
}
func MainScope() *Scope {
	return ScopeFor(ContextPlus(NewJob(nil, true), MainDispatcher()))
}
func (d *mainDispatcher) requireLoop() MainEventLoop {
	if d.loop == nil {
		panic(NewIllegalStateException(Ptr("Main dispatcher is unavailable. The native host must install a main event loop."), nil))
	}
	return d.loop
}
func (d *mainDispatcher) IsDispatchNeeded(context.Context) bool {
	loop := d.requireLoop()
	return d.immediate != d || !loop.IsCurrent()
}
func (d *mainDispatcher) Dispatch(_ context.Context, task Runnable) { d.requireLoop().Post(task.Run) }
func (d *mainDispatcher) String() string {
	if d.loop == nil {
		return "Dispatchers.Main[missing]"
	}
	if d == d.immediate {
		return "Dispatchers.Main.immediate"
	}
	return "Dispatchers.Main"
}
func (d *mainDispatcher) Immediate() context.Context { return d.immediate }

type immediateProvider interface{ Immediate() context.Context }

func ImmediateDispatcher(d context.Context) context.Context {
	if main, ok := d.(immediateProvider); ok {
		return main.Immediate()
	}
	panic(NewUnsupportedOperationException(Ptr("Immediate dispatch is unavailable"), nil))
}
func MainLimited(d context.Context, parallelism int) context.Context {
	if main, ok := d.(*mainDispatcher); ok {
		main.requireLoop()
	}
	if parallelism < 1 {
		panic(NewIllegalArgumentException(Ptr("Expected positive parallelism level"), nil))
	}
	return d
}

// A dispatcher can reject either the initial submission or a continuation.
// Do not leave the parent waiting for a child that could never start.
// A callback racing with rejection is allowed to claim the task only once.
func dispatchOwned(d dispatcher, yield bool, task func(), reject func(Throwable)) {
	if limited, ok := d.(*limitedDispatcher); ok {
		limited.submit(task, reject)
		return
	}
	custom, ok := d.(*userDispatcher)
	if !ok {
		d.dispatch(task)
		return
	}
	var claimed atomic.Bool
	run := func() {
		if claimed.CompareAndSwap(false, true) {
			task()
		}
	}
	defer func() {
		if problem := recover(); problem != nil {
			if claimed.CompareAndSwap(false, true) {
				reject(ToThrowable(problem))
			} else {
				panic(problem)
			}
		}
	}()
	if yield {
		custom.dispatchYield(run)
	} else {
		custom.dispatch(run)
	}
}
