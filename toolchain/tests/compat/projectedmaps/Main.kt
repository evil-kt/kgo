private fun <K, V> lookup(input: Map<K, V>, key: Any?): V? {
    println(input.containsKey(key))
    return input[key]
}

private class Record(val n: Int)
private fun <T, R> applyTo(input: T, function: T.() -> R): R = input.function()
private fun <T, R> verify(input: T, what: kotlin.reflect.KProperty1<in T, R>): R = applyTo(input, what)

fun main() {
    val data = mutableMapOf("x" to 0, "y" to 2)
    val q: Any? = "x"
    val none: Any? = null
    val wrong: Any = 42
    println(data[q])
    println(data[none])
    println(lookup(data, wrong))
    println(lookup(data, q))
    println(data.containsKey(none))
    println(data.remove(q))
    println(data.remove(wrong))
    println(data)
    val nullable = mutableMapOf<Int?, String?>(null to "nil", 0 to null, 3 to "three")
    println(lookup(nullable, null))
    println(lookup(nullable, 0L))
    println(lookup(nullable, 0))
    println(lookup(nullable, 3))
    val empty = mapOf(0 to "zero")
    println(empty[none])
    println(verify(Record(42), Record::n))
    val property: kotlin.reflect.KProperty1<Record, Int> = Record::n
    val callback: (Record) -> Int = property
    println(callback(Record(7)))
}
