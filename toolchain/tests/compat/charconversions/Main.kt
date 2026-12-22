@file:Suppress("DEPRECATION")
fun main() {
    for (unit in charArrayOf('\u0000', 'A', '\u00ff', '\uD834', '\uffff')) {
        println(unit.toChar() == unit)
        println(unit.toByte())
        println(unit.toShort())
        println(unit.toInt())
        println(unit.toLong())
        println(unit.toFloat())
        println(unit.toDouble())
    }
    val x = ArrayDeque<String>()
    x.add("one")
    x.add("two")
    println(x.toArray().contentToString())
    val target = arrayOfNulls<String>(4)
    target[3] = "end"
    println(x.toArray(target) === target)
    println(target.contentToString())
    println(x.toArray(emptyArray<String>()).contentToString())
}
