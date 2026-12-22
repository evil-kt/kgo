@file:OptIn(ExperimentalUnsignedTypes::class)
fun main(){
    val a:UByte=13u
    val b:UShort=5u
    println(a.floorDiv(b))
    println(a.mod(b))
    println(UInt.MAX_VALUE.floorDiv(10u))
    println(ULong.MAX_VALUE.mod(100u))
    println(b.mod(3uL))
    println(ulongArrayOf(1u,2u).containsAll(listOf(2uL)))
    println(ushortArrayOf(4u,5u).containsAll(listOf(4u.toUShort(),6u.toUShort())))
}
