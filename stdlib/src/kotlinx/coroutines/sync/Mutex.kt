// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED")
package kotlinx.coroutines.sync

import kotlin.contracts.*

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime

/** FIFO non-reentrant lock. Suspended waiters are removed on cancellation. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewSuspendMutex(\$0)")
public fun Mutex(locked: Boolean = false): Mutex

@GoRuntime("PermitPool")
public interface Mutex {
    @Deprecated("Use withLock or lock instead")
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.OnLock(\$0)")
    public val onLock: kotlinx.coroutines.selects.SelectClause2<Any?,Mutex>

    @GoIntrinsic("\$0.Acquire(ctx, nil)", statement = true)
    public suspend fun lock()
    @GoIntrinsic("\$0.Acquire(ctx, \$1)", statement = true)
    public suspend fun lock(owner: Any?)
    @GoIntrinsic("\$0.Release(nil)", statement = true)
    public fun unlock()
    @GoIntrinsic("\$0.Release(\$1)", statement = true)
    public fun unlock(owner: Any?)
    @GoIntrinsic("\$0.Try(nil)")
    public fun tryLock(): Boolean
    @GoIntrinsic("\$0.Try(\$1)")
    public fun tryLock(owner: Any?): Boolean
    @GoIntrinsic("\$0.Holds(\$1)")
    public fun holdsLock(owner: Any): Boolean
    @get:GoIntrinsic("\$0.Available() == 0")
    public val isLocked: Boolean
}

public suspend inline fun <T> Mutex.withLock(action: () -> T): T {
    contract { callsInPlace(action, InvocationKind.EXACTLY_ONCE) }
    lock()
    try { return action() } finally { unlock() }
}
public suspend inline fun <T> Mutex.withLock(owner: Any?, action: () -> T): T {
    contract { callsInPlace(action, InvocationKind.EXACTLY_ONCE) }
    lock(owner)
    try { return action() } finally { unlock(owner) }
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewSemaphore(\$0, \$1)")
public fun Semaphore(permits: Int, acquiredPermits: Int = 0): Semaphore

@GoRuntime("PermitPool")
public interface Semaphore {
    @GoIntrinsic("\$0.Acquire(ctx, nil)", statement = true)
    public suspend fun acquire()
    @GoIntrinsic("\$0.Release(nil)", statement = true)
    public fun release()
    @GoIntrinsic("\$0.Try(nil)")
    public fun tryAcquire(): Boolean
    @get:GoIntrinsic("\$0.Available()")
    public val availablePermits: Int
}

public suspend inline fun <T> Semaphore.withPermit(action: () -> T): T {
    contract { callsInPlace(action, InvocationKind.EXACTLY_ONCE) }
    acquire()
    try { return action() } finally { release() }
}
