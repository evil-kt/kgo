@file:OptIn(kotlin.concurrent.atomics.ExperimentalAtomicApi::class)
package kotlinx.atomicfu

// Test support for Resource in ChannelUndeliveredElementTest. Only the Go
// fixture needs this adapter. The JVM fixture links the pinned AtomicFU jar.
// This file is never present on an application classpath.
internal class AtomicBoolean(initial: Boolean) {
    private val state = kotlin.concurrent.atomics.AtomicBoolean(initial)
    val value: Boolean get() = state.load()
    fun getAndSet(newValue: Boolean): Boolean = state.exchange(newValue)
}

internal fun atomic(initial: Boolean): AtomicBoolean = AtomicBoolean(initial)
