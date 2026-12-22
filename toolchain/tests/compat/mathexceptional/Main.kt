import kotlin.math.*

private const val CIRCLE = PI.toFloat()
private const val GROWTH = E.toFloat()

fun main() {
    println(CIRCLE)
    println(GROWTH)
    for (v in listOf(710.0, -710.0)) {
        println(sinh(v).isFinite())
        println(cosh(v).isFinite())
        println(asinh(sinh(v)))
        println(acosh(cosh(v)))
    }
    println(asinh(sinh(0.00001)) == 0.00001)
    println(1.0.pow(Double.NaN).isNaN())
    println(1.0.pow(Double.NEGATIVE_INFINITY).isNaN())
    println((-1.0f).pow(Float.POSITIVE_INFINITY).isNaN())
    println(Double.NaN.pow(0))
    println(sinh(-0.0).toBits())
}
