private fun number(x: Number): String = when (x) {
    is Long -> "Long"
    is Float -> "Float"
    is Double -> "Double"
    else -> "other"
}
fun main() {
    println(number(-1L))
    println(number(-1.25f))
    println(UIntRange.EMPTY.first)
    println(ULongRange.EMPTY.first)
    println((0u until 0u).first)
    println((1..10).hashCode())
    println((1u..10u).hashCode())
    println((1L..10L).hashCode())
    println((1..10) == (1..10 step 1))
    println(IntRange.EMPTY == (5..4 step 5))
    println((0u downTo 3u step 2) == UIntRange.EMPTY)
    println(((1..10) as ClosedRange<Int>).isEmpty())
    val range: ClosedRange<Float> = -2.0f..2.0f
    println(Double.MAX_VALUE.toFloat())
    println(Double.MAX_VALUE in range)
}
