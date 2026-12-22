fun main() {
    val left: CharSequence = "abc"
    val right: CharSequence = "XY"
    println(left zip right)
    val words = listOf("b", "z", "aa", "bB", "a")
    val byLength = compareBy<String> { it.length }
    val letter = naturalOrder<String>()
    println(words.sortedWith(byLength then letter))
    println(words.sortedWith(byLength thenDescending letter))
    val needle: CharSequence = "b"
    println(needle in left)
    println("B" !in left)
    println('c' in left)
    println(left.contains('B', ignoreCase = true))
    val maybe: CharSequence? = null
    println(maybe contentEquals null)
    println(left contentEquals "abc")
}
