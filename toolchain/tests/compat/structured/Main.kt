import kotlinx.coroutines.*
fun main() = runBlocking {
    try {
        coroutineScope {
            launch {
                try {awaitCancellation()} finally {
                    withContext(NonCancellable) { delay(2);println("sibling") }
                }
            }
            launch {yield(); throw IllegalArgumentException("failure")}
        }
    } catch (e: Exception) { println(e.message) }
    finally { println("outer") }
    supervisorScope {
        val bad=async<Int> {yield();throw IllegalArgumentException("supervised")}
        val good=async {delay(2);42}
        try {bad.await()} catch(e:Exception){println(e.message)}
        println(good.await())
    }
    val parent = launch {
        launch {delay(2);println("inner")}
        println("launch")
    }
    parent.join()
    println("parent")
}
