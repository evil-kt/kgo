import kotlin.time.measureTime
import kotlin.time.TimeSource

private fun useList(xs: List<Int>?) {
    if (!xs.isNullOrEmpty()) println(xs.first())
}
private fun useText(text: String?) {
    if (!text.isNullOrBlank()) println(text.length)
}
private fun useMap(m: Map<String, Int>?) {
    if (!m.isNullOrEmpty()) println(m.size)
}
private fun useArray(a: Array<String>?) {
    if (!a.isNullOrEmpty()) println(a[0])
}

fun main() {
    val one: Int
    val two: Int
    val three: String
    val four: Int
    val five: String
    val six: Int
    val seven: String
    val eight: String
    val clock = TimeSource.Monotonic
    run { one = 1 }
    "ab".let { two = it.length }
    with("3") { three = this }
    "four".also { four = it.length }
    "five".apply { five = this }
    buildList<Int> { add(6); six = first() }
    buildString { append("7"); seven = toString() }
    clock.measureTime { eight = "8" }
    println("$one $two $three $four $five $six $seven $eight")
    useList(listOf(1))
    useText("nullable")
    useMap(mapOf("key" to 2))
    useArray(arrayOf("ok"))
    val computed: Int
    val value = intArrayOf(1).getOrElse(2) { computed = it; computed + 5 }
    println(value)
    val y: Int
    42.takeIf { y = it; true }
    println(y)
}
