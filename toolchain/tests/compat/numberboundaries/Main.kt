fun conversions(n:Number) {
    println(n.toByte())
    println(n.toShort())
    println(n.toInt())
    println(n.toLong())
}
fun main(){
    conversions(Long.MIN_VALUE)
    conversions(Long.MAX_VALUE)
    conversions(4294967297L)
    conversions(Double.NaN)
    conversions(Double.POSITIVE_INFINITY)
    conversions(Float.NEGATIVE_INFINITY)
    conversions(-4294967297.5)
    conversions(1e10f)
    conversions(1e10)
    conversions(1234.99)
    val list: List<Number> = listOf(1.toByte(), 2.toShort(), 3, 4L, 5.0f, 6.0)
    println(list.map { it.toInt() })
    println(list.map { it::class.simpleName })
}
