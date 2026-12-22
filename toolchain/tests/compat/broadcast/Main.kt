@file:OptIn(kotlinx.coroutines.ObsoleteCoroutinesApi::class)
@file:Suppress("DEPRECATION", "DEPRECATION_ERROR")

import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.selects.*

fun main() = runBlocking {
    val channel = BroadcastChannel<Int>(1)
    val a = channel.openSubscription()
    val b = channel.openSubscription()
    channel.send(1)
    println(a.receive())
    println(channel.trySend(2).isSuccess)
    println(a.tryReceive().isSuccess)
    val task = launch(start = CoroutineStart.UNDISPATCHED) { channel.send(3) }
    println(task.isCompleted)
    println(b.receive())
    task.join()
    channel.close()
    println(a.toList())
    println(b.toList())

    val latest = ConflatedBroadcastChannel<String?>()
    latest.send(null)
    val late = latest.openSubscription()
    println(late.receiveCatching().isSuccess)
    latest.send("a")
    latest.send("b")
    println(late.receive())
    println(latest.value)
    latest.close()
    println(latest.valueOrNull)
    val data = broadcast<Int> {
        send(4)
        select<Unit> { onSend(5) {} }
    }
    println((data as Job).isActive)
    println(data.openSubscription().toList())
    println((data as Job).isCompleted)
}
