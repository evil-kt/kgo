import kotlinx.coroutines.*

private suspend fun registration(early: Boolean, cause: Throwable?) {
    try {
        suspendCancellableCoroutine<Unit> { c ->
            val handler: (Throwable?) -> Unit = {
                println(if (it == null) "null" else if (it === cause) "original" else "generated")
            }
            if (early) c.invokeOnCancellation(handler)
            println(c.cancel(cause))
            if (!early) c.invokeOnCancellation(handler)
            println(c.cancel())
            try {
                c.invokeOnCancellation { error("unexpected") }
            } catch (e: IllegalStateException) { println("single listener") }
        }
    } catch (e: Throwable) {
        println(e === cause || e is CancellationException)
    }
}

fun main() = runBlocking {
    registration(true, null)
    registration(false, null)
    registration(true, IllegalStateException("before"))
    registration(false, IllegalStateException("after"))
}
