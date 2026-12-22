@file:OptIn(ExperimentalUnsignedTypes::class)
inline fun checkBounds(block:()->Unit) {
    try { block(); println("ok") }
    catch(e:IllegalArgumentException) { println("argument") }
    catch(e:IndexOutOfBoundsException) { println("bounds") }
    catch(e:RuntimeException) { println("runtime") }
}
fun checkIndex(i:Int) {
    val a=intArrayOf(5,6,7)
    val target=intArrayOf(3,2,1)
    checkBounds { a.copyOfRange(i, i+1) }
    checkBounds { a.copyOfRange(2,i) }
    checkBounds { a.copyInto(target, i, 0, 1) }
    checkBounds { a.copyInto(target, 0, 2, i) }
    checkBounds { a.fill(0,1,i) }
    checkBounds { a.reverse(0,i) }
    checkBounds { a.sort(0,i) }
    checkBounds { a.slice(i..i+1) }
    checkBounds { a.sliceArray(i..i+1) }
    checkBounds { a.copyOf(i) }
    checkBounds { IntArray(i) }
    checkBounds { arrayOfNulls<String>(i) }
    checkBounds { arrayOf("a","b").copyOfRange(1,i) }
    checkBounds { uintArrayOf(1u,2u).copyOfRange(1,i) }
    checkBounds { uintArrayOf(1u,2u).fill(0u,1,i) }
    println(a.contentToString())
    println(target.contentToString())
}
fun main(){
    for(i in listOf(-1,0,1,2,3,4))checkIndex(i)
    val values=intArrayOf(1,2,3,4)
    values.copyInto(values,1,0,3)
    println(values.contentToString())
    values.copyInto(values,0,1,4)
    println(values.contentToString())
    println(values.slice(9..8))
    println(values.sliceArray(9..8).size)
}
