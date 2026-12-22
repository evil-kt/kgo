fun main() {
    val a = listOf(1,2,3,4)
    println(a.joinToString(limit=2))
    println(a.joinToString(limit=0, truncated="END"))
    println(a.joinToString("|","[","]",2,"more") { (it*10).toString() })
    println(intArrayOf(1,2,3).joinToString(limit=2))
    println(charArrayOf('a','b','c').joinToString(separator="", limit=1))
    println(arrayOf("one","two").joinToString(limit=1))
    var consumed = 0
    println(generateSequence(1) { it+1 }.onEach { consumed++ }.joinToString(limit=3))
    println(consumed)
    val out = StringBuilder("prefix")
    println(a.joinTo(out,separator=":",prefix="(",postfix=")", limit=2) === out)
    println(out.toString())
    println(listOf<String?>("one",null).joinToString(limit=4))
}
