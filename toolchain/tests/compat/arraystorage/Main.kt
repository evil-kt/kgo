private class Group<T>(private val data: List<T>) : AbstractCollection<T>() {
    override val size get() = data.size
    override fun iterator() = data.iterator()
    public override fun <S> toArray(array: Array<S>): Array<S> = super.toArray(array)
}

private fun readAfterEdit(items: Array<out Number>, edit: () -> Unit): Number {
    edit()
    return items[0]
}

fun main() {
    val storage = arrayOf(1, 2, 3)
    val view: Array<out Number> = storage
    println(view === storage)
    println(readAfterEdit(storage) { storage[0] = 7 })
    println(view.asList())

    val words = arrayOf("a", "b", "c", "d")
    val wordsNullable: Array<out String?> = words
    val list = wordsNullable.asList()
    val result = Group(listOf("x", "y")).toArray(words)
    println(result === words)
    println(list)
    println(wordsNullable[2] == null)
    words[2] = ""
    println(wordsNullable[2] == "")
    println(result.contentToString())

    val ints = arrayOf(9, 8, 7, 6)
    val numbers: Array<out Int?> = ints
    val after = Group(listOf(2, 3)).toArray(ints)
    println(ints === after)
    println(numbers.toList())
    after.copyInto(after, 1, 0, 3)
    println(numbers.contentToString())
    ints[3] = 0
    println(numbers[3] == 0)
    println(numbers.contentToString())
}
