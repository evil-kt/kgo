import kotlinx.coroutines.*
import kotlin.coroutines.*

fun main() = runBlocking {
    val a: Int
    val value = suspendCoroutine<Int> {
        a = 17
        it.resume(a)
    }
    println(value + a)

    val b: String
    val text = suspendCancellableCoroutine<String> { continuation ->
        b = "done"
        launch {
            yield()
            continuation.resume(b)
        }
    }
    println(text + "/" + b)
}
