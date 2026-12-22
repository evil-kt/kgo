fun main(){
    val s="abc😀xyz"
    val r=3..4
    println(s.substring(r))
    println(s.slice(2..5))
    println(s.slice(6..1))
    println(s.removeRange(r))
    println(s.replaceRange(r,"!"))
    val t:CharSequence="--go--"
    println(t.trim('-'))
    println(t.trimStart('-'))
    println(t.trimEnd('-'))
    println(t.substring(2..3))
    println(t.subSequence(1..4))
    println(t.slice(0..2))
    println(t.contentEquals("--go--"))
    val dest=StringBuilder("*")
    println(t.filterTo(dest){it.isLetter()}.toString())
    println("123".filterNotTo(dest){ it=='2' }.toString())
    println("ab345".mapNotNullTo(mutableListOf()){it.digitToIntOrNull()})
    println("hello".replaceFirstChar {it.uppercaseChar()})
    println("ßa".replaceFirstChar {it.uppercase()})
    println(listOf("a","B","A","z").sortedWith(String.CASE_INSENSITIVE_ORDER))
    var n=0
    val windows="abcdef".windowedSequence(3,step=2,partialWindows=true){n++;it.toString()}
    println(n)
    println(windows.take(2).toList())
    println(n)
    println("abcdef".chunkedSequence(4){it.length}.toList())
}
