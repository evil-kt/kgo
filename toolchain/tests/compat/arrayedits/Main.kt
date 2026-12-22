import kotlin.random.Random

private fun manipulate(view: Array<out Number>) {
    view.reverse()
    println(view.contentToString())
    view.reverse(1, 4)
    println(view.contentToString())
    view.shuffle(Random(9876))
    println(view.contentToString())
    view.sortByDescending { it.toInt() }
    println(view.contentToString())
    view.sortWith(compareBy<Number> { it.toInt() }, 1, 4)
    println(view.contentToString())
}

private class Entries(private val data: List<Int>) : AbstractCollection<Int>() {
    override val size get() = data.size
    override fun iterator() = data.iterator()
    public override fun <T> toArray(array: Array<T>): Array<T> = super.toArray(array)
}

fun main() {
    val storage = arrayOf(1, 7, 4, 6, 2)
    manipulate(storage)
    println(storage.contentToString())
    val view: Array<out Int?> = storage
    Entries(listOf(4, 0)).toArray(storage)
    println(storage.contentToString())
    println(storage.asList())
    println(storage.asList().hashCode() == view.asList().hashCode())
    println(storage.copyOf().contentToString())
    println(storage.copyOfRange(1, 4).contentToString())
    storage.reverse()
    println(view.contentToString())
    storage.shuffle(Random(77))
    println(view.contentToString())
    view.sortWith(nullsFirst(naturalOrder<Int>()))
    println(storage.contentToString())
    println(view.contentToString())
    storage.fill(0, 0, 2)
    println(view.contentToString())
    val nullable = arrayOf<Int?>(3, 4, 1, 7)
    val actual = nullable.requireNoNulls()
    actual.sort()
    println(nullable.contentToString())
    actual.sortDescending(1, 4)
    println(nullable.contentToString())
    actual.reverse()
    println(nullable.contentToString())
}
