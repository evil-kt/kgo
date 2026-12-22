import kotlin.coroutines.*

private data class Key(val id: String) : CoroutineContext.Key<Value> {
    override fun hashCode() = 7
}
private class Value(val text: String, override val key: Key) : CoroutineContext.Element
private fun asKey(k: Key): CoroutineContext.Key<Value> = k

fun main() {
    val one = Key("one")
    val a = Value("first", one)
    val b = Value("other", Key("two"))
    val c = Value("replaced", Key("one"))
    val start = a + b
    println(start[Key("one")] === a)
    println(start[Key("two")] === b)
    println(start[Key("three")] == null)
    println(start.minusKey(Key("one")) === b)
    val replaced = start + c
    println(replaced[one] === c)
    println(replaced.fold("") { text, e -> text + (e as Value).text })
    println(replaced == c + b)
    println(asKey(one) == Key("one"))
    println(asKey(one) === one)
    println(asKey(one) !== Key("one"))
}
