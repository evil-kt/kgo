import kotlin.ranges.*

fun main(){
    val start:Byte = 2
    val stop:Short = 6
    println((start..stop).toList())
    println((stop downTo start step 2).toList())
    println((start until 6L).toList())
    println((6L downTo start).toList())
    println((start..<stop).toList())
    var n=0L
    for(i in start..6L) n+=i
    println(n)
    println((1.toUByte()..3.toUByte()).toList())
    val range=2..20
    val optional:Int?=null
    println(optional in range)
    println(3L in range)
    println(0x100000003L in range)
    println(2.toShort() in range)
    println(4 in 1L..9L)
    println(8uL in 1u..10u)
    println(5000000000uL in 1u..10u)
    val floats=0.0..1.0
    println(Float.NaN in 1f..2f)
    println(0.0 in floats)
    println(0.5 in (0.0..<1.0))
    println((Double.NaN..5.0).isEmpty())
    println((-0.0..0.0).isEmpty())
    println(99.5.coerceIn(floats))
    println(Double.NaN.coerceIn(floats))
    println(42.coerceIn(6,null))
    println(1.coerceIn(6,null))
    println(21u.coerceIn(1u,20u))
    println(1.0f.coerceAtLeast(3.0f))
    try {println(1.coerceIn(3,2))} catch(e:IllegalArgumentException){println(e.message)}
    try {println(0.0.coerceIn(1.0..0.0))} catch(e:IllegalArgumentException){println("empty")}
}
