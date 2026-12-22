class ReadView<T>(val source: List<T>) : List<T> by source
class MutableView<T>(val source: MutableList<T>) : MutableList<T> by source

fun main() {
    val values = mutableListOf(3, 1, 2)
    val items = ReadView(values)
    val rw = MutableView(values)
    println(items.takeLast(2))
    println(items[1])
    rw.add(4)
    println(items.size)
    println(items.toList())
    val asList: List<Int> = items
    println(asList is RandomAccess)
    val plain: MutableList<Int> = rw
    plain[2] = 5
    println(plain.removeAt(0))
    println(values)
    val nested = object : List<Int> by values {}
    println(nested.last())
    println(nested.takeLast(2))
}
