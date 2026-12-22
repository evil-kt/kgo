@file:OptIn(kotlinx.coroutines.InternalCoroutinesApi::class)

import kotlin.coroutines.*
import kotlinx.coroutines.*

private class Work<T>(ctx: CoroutineContext) : AbstractCoroutine<T>(ctx, true, true) {
    var completed = false
    override fun onCompleted(value: T) {
        println(value)
        completed = true
    }
}

fun main() = runBlocking {
    val active = Work<Int>(coroutineContext)
    active.start(CoroutineStart.UNDISPATCHED, 20) {
        yield()
        this + 1
    }
    println(active.completed)
    active.join()
    println(active.completed)
    val effect = Work<Unit>(coroutineContext)
    effect.start(CoroutineStart.DEFAULT, "x") {
        println(this)
        yield()
    }
    effect.join()
    println(effect.completed)
}
