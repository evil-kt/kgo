import kotlin.reflect.KProperty0
import kotlin.reflect.KProperty1

private class Record(var count: Int)
private fun readLength(value: StringBuilder, length: (StringBuilder) -> Int): Int = length(value)
private fun <T> read(property: KProperty0<T>) = property.get()
private fun mainNumber(p: KProperty1<Record, Number>, record: Record): Number = p.get(record)

fun main() {
    val record = Record(1)
    val ref = record::count
    val wide: KProperty0<Number> = ref
    println(ref === wide)
    println(read<Number>(ref))
    record.count = 8
    println(wide.get())
    println(mainNumber(Record::count, record))
    println(readLength(StringBuilder("Kotlin"), CharSequence::length))
    val source = mapOf("a" to "value")
    val fallback: Map<String, String?> = source.withDefault { null }
    val missing: String? by fallback
    println(missing)
    val storage = mutableMapOf<String, Any?>()
    var n: String? by storage
    n = "answer"
    println(storage["n"])
    n = null
    println("n" in storage)
    println(storage["n"])
}
