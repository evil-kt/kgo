import kotlinx.coroutines.*

private typealias Handler<E> = suspend CoroutineScope.(E) -> Unit

@Suppress("UNCHECKED_CAST")
private fun <T : Throwable> checked(action: Handler<T>): Handler<Throwable> =
    action as Handler<Throwable>

fun main() = runBlocking {
    val handle = checked<IllegalArgumentException> { e -> yield(); println(e.message) }
    handle(this, IllegalArgumentException("accepted"))
    try {
        handle(this, IllegalStateException("rejected"))
    } catch (e: ClassCastException) { println("rejected") }
}
