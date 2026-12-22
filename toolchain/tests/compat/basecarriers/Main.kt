import kotlin.coroutines.*

private class Label(val title: String) : AbstractCoroutineContextElement(Label) {
    companion object Key : CoroutineContext.Key<Label>
}
private fun inspect(element: AbstractCoroutineContextElement) {
    println(element.key === Label)
    println(element[Label]?.title)
    println(element.minusKey(Label) == EmptyCoroutineContext)
    println(element.fold(0) { sum, next -> sum + if (next === element) 1 else 0 })
}
private class Squares : AbstractList<Int>() {
    override val size: Int get() = 4
    override fun get(index: Int): Int = index * index
}
private fun read(list: AbstractList<Int>) {
    val values = listOf(0, 1, 4, 9)
    println(list.equals(values))
    println(list.hashCode() == values.hashCode())
    println(list.toString())
    println(list.subList(1, 3))
}

fun main() {
    inspect(Label("tag"))
    read(Squares())
    val bytes: ByteArray? = null
    val xs = bytes?.asList()
    println(xs.toString())
    println(xs.hashCode())
    println(bytes?.asList().toString() == bytes.contentToString())
}
