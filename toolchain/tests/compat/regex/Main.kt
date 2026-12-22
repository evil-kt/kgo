fun main() {
    val r = Regex("(?<key>[a-z]+)=([0-9]+)", RegexOption.IGNORE_CASE)
    val input = "😀 x=21 A=2"
    val first=r.find(input)!!
    println(first.value)
    println(first.range)
    println(first.groups["key"]?.range)
    println(first.next()?.groupValues)
    val (key,v)=first.destructured
    println("$key/$v")
    println(r.findAll(input).map {it.groupValues[2].toInt()}.sum())
    println(r.replace(input) { it.groupValues[1].uppercase() })
    println(r.replace(input,"\$2:\$1"))
    println("a,,b,c".split(",+".toRegex()))
    println(r.matches("a=1"))
    println("ab" matches Regex("a|ab"))
    println(r.matchesAt(input,3))
    println("x.?".contains(Regex.fromLiteral(".?")))
    println(Regex("a*").findAll("ab").map {it.range.first}.toList())
    println(Regex("^a",RegexOption.MULTILINE).findAll("ab\na").count())
    println(Regex("x(abc)?").matchEntire("x")!!.groups[1]?.value)
}
