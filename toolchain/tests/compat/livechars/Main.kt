fun chooseText(source: CharSequence):CharSequence = source
fun showChars(source: CharSequence) {
    println(source.length)
    println(source[0])
    println(source.subSequence(1,source.length))
    println(source.toString())
    println(source.map { it.code })
    println(source.startsWith("a"))
    println(source.contains("bc"))
    println(source.substring(1))
}
fun nullable(source:CharSequence?):String = source?.toString() ?: "missing"
fun main() {
    val b = StringBuilder("ab")
    val c:CharSequence=chooseText(b)
    b.append("cd")
    println(c === b)
    showChars(c)
    b[0]='A'
    println(c[0])
    println(c.contentEquals("abcd",ignoreCase=true))
    println(Regex("b.").find(c)?.value)
    val seq:CharSequence = "wxyz"
    println(seq is String)
    println((seq as String).uppercase())
    val q: CharSequence?=b
    println(nullable(q))
    println(nullable(null))
    println(listOf<CharSequence>(c,"z").joinToString("|"))
    println(listOf(1,2).joinToString("/") { StringBuilder("v").append(it) })
}
