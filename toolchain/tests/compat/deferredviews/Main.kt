@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.InternalCoroutinesApi::class)
@file:Suppress("UNCHECKED_CAST")

import kotlinx.coroutines.*
import kotlinx.coroutines.selects.*

private class Wrapped(private val origin: Deferred<String>) : Deferred<String> by origin

private fun widen(d: Deferred<Int>): Deferred<Any> = d
private suspend fun read(d: Deferred<*>): Any? = d.await()
private suspend fun choose(d: Deferred<Any>): Any = select { d.onAwait { it } }

fun main() = runBlocking {
    val word = CompletableDeferred<String>()
    val wrapped = Wrapped(word)
    val anonymous = object : Deferred<String> by word {}
    println((wrapped as Any) !== word)
    val asDeferred: Deferred<String> = wrapped
    println(asDeferred === wrapped)
    println(asDeferred === word)
    val value = async(start = CoroutineStart.LAZY) { yield(); 42 }
    val wider = widen(value)
    println(value === wider)
    launch { yield(); word.complete("ok") }
    println(awaitAll(wrapped, anonymous, word))
    println(awaitAll(word, value))
    println(awaitAll(wider, value))
    println(listOf<Deferred<Any>>(word, value).awaitAll())
    println(read(word))
    println(read(wrapped))
    println(choose(wider))
    println(wider.getCompleted())
    println(anonymous.await())
    val raw: Any = wider
    println(raw is Deferred<*>)
    println(raw is Job)
    println((raw as? Deferred<*>)?.getCompleted())
    println((raw as Deferred<Int>) === value)
    val pending = CompletableDeferred<String>()
    val delegated = object : Deferred<String> by pending {}
    launch { pending.cancel() }
    try { awaitAll(delegated) } catch (err: CancellationException) { println("cancelled") }
    Unit
}
