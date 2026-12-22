private fun syntax(pattern: String) {
    try { println(Regex(pattern).containsMatchIn("aaaa")) }
    catch (_: IllegalArgumentException) { println("invalid") }
}
fun main() {
    println(Regex("(a)\\12").matches("aa2"))
    println(Regex("a\\0141").matches("aa"))
    println(Regex("\\😀").matches("😀"))
    println(Regex("(?<item>[a-z]+)-\\k<item>").matches("ok-ok"))
    syntax("(?<g>a)(?<g>a)")
    syntax("a(a)\\2")
    syntax("a\\1(a)")
    syntax("a\\k<later>(?<later>a)")
    syntax("a\\0")
    try { Regex("(a)").replace("aa", "\$2") }
    catch (_: IndexOutOfBoundsException) { println("invalid replacement") }
    val input = "😀\uD801x"
    println(Regex(".").findAll(input).map { it.range }.toList())
    println(Regex(".").find(input, 1)!!.value[0].code)
    println(Regex("").split(input).map { part -> part.map { it.code } })
    println(Regex("").replace(input, "-").map { it.code })
    println(Regex("").replace(input, "") == input)
}
