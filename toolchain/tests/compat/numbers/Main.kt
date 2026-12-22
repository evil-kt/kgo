import kotlin.math.*

fun main() {
    println((-7).floorDiv(3))
    println((-7).mod(3))
    println((-1L).mod(-5))
    println(Int.MIN_VALUE.countOneBits())
    println((-1).countLeadingZeroBits())
    println(8.toByte().countTrailingZeroBits())
    println(1.rotateRight(1))
    println((-42).takeHighestOneBit())
    println((-42).takeLowestOneBit())
    println((-1.5).roundToInt())
    println(1.5f.roundToLong())
    println(round(2.5).toInt())
    println(Double.fromBits(1.0.toBits()).toInt())
    println(Float.fromBits(1.5f.toRawBits()).roundToInt())
    println(Double.NaN.isNaN())
    println(Double.POSITIVE_INFINITY.roundToInt())
    println(Float.NEGATIVE_INFINITY.roundToLong())
    println(1.0.nextUp() - 1.0 == 1.0.ulp)
    println(1f.nextDown() == 1f.nextTowards(0f))
    println((-4.0).withSign(2).toInt())
    println(log(32.0, 2.0).roundToInt())
    println(sqrt(16f).toInt())
    println((-4).sign)
    println((-8L).absoluteValue)
    println((-3).toByte().rotateLeft(2))
    println(1u.rotateRight(1))
    try {
        Double.NaN.roundToInt()
    } catch (e: IllegalArgumentException) {
        println("nan")
    }
}
