@file:OptIn(ExperimentalCollectionLiteralsApi::class)
fun main() {
    println(Sequence.of<String>().toList())
    println(Sequence.of("first").toList())
    val xs = Sequence.of(3, 4, 5)
    println(xs.sum())
    println(xs.joinToString("/"))
}
