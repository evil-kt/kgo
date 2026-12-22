fun main() {
    for (a in listOf(doubleArrayOf(0.0, -0.0), doubleArrayOf(-0.0, 0.0))) {
        println(a.min().toBits())
        println(a.max().toBits())
        val b = a.map { it.toFloat() }.toFloatArray()
        println(b.minOrNull()!!.toBits())
        println(b.maxOrNull()!!.toBits())
    }
    println(floatArrayOf(Float.NaN, Float.NEGATIVE_INFINITY).min().isNaN())
    println(doubleArrayOf(Double.POSITIVE_INFINITY, Double.NaN).max().isNaN())
    val c = compareBy<String> { it.length }
    println(c.reversed().reversed() === c)
    println(c.reversed().compare("a","bcd"))
    val text = StringBuilder("a😀")
    val units = mutableListOf<Int>()
    for (ch in text) units.add(ch.code)
    println(units)
}
