@file:OptIn(ExperimentalUnsignedTypes::class)
import kotlin.random.*

fun main(){
    val r=Random(-873L)
    println(r.nextUInt())
    println(r.nextUInt(5u))
    println(r.nextUInt(7u,UInt.MAX_VALUE))
    println(r.nextUInt(0u..UInt.MAX_VALUE))
    println(r.nextUInt(4000000000u..UInt.MAX_VALUE))
    println(r.nextULong())
    println(r.nextULong(1uL shl 45))
    println(r.nextULong(3uL..ULong.MAX_VALUE))
    println(r.nextULong(8uL,ULong.MAX_VALUE))
    println(r.nextInt(Int.MIN_VALUE..Int.MAX_VALUE))
    println(r.nextLong(-99999L..1000L))
    println((1u..20u).random(r))
    println((100uL..500uL).random(r))
    println(r.nextUBytes(11).toList())
    val b=UByteArray(10)
    println(r.nextUBytes(b,fromIndex=3).toList())
    println(b.toList())
    try {r.nextInt(2..1)}catch(e:IllegalArgumentException){ println("empty") }
    try {r.nextUInt(0u)}catch(e:IllegalArgumentException){ println("zero") }
}
