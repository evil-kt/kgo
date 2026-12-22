import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
fun main()=runBlocking {
    val q=Channel<Int>()
    val senders=(1..4).map { n->launch { repeat(20){q.send(n)} } }
    var sum=0
    repeat(80){sum+=q.receive()}
    println(sum)
    senders.forEach {it.join()}
    q.close()
    println(q.receiveCatching().isClosed)
    val wait=Channel<Int>()
    val j=launch {try {wait.receive()} finally{println("receiver")}}
    yield()
    j.cancelAndJoin()
    println(j.isCancelled)
    val data=Channel<Int>(2)
    data.send(2)
    data.send(4)
    println(data.trySend(8).isFailure)
    data.close()
    for(v in data)println(v)
}
