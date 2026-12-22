@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private interface Transform {
    fun <T, R> change(values: Flow<T>, operation: suspend (T) -> R): Flow<R>
}

private class Apply : Transform {
    override fun <T, R> change(values: Flow<T>, operation: suspend (T) -> R): Flow<R> =
        values.transform { emit(operation(it)) }
}

private class ApplyAfter : Transform {
    override fun <T, R> change(values: Flow<T>, operation: suspend (T) -> R): Flow<R> =
        values.transform {
            val transformed = operation(it)
            yield()
            emit(transformed)
        }
}

private fun <T> same(x: T): T = x

private suspend fun inspect(op: Transform) {
    var count = 0
    val input = flowOf(1, 2, 3)
    val units = op.change(input) { yield(); count += it }
    println(units.map { same(it).toString() }.toList())
    println(count)
    println(op.change(input) { it * 2 }.toList())
    println(op.change(input) { if (it == 2) null else it }.toList())
}
fun main() = runBlocking {
    inspect(Apply())
    inspect(ApplyAfter())
}
