fun main(){
    val text="😀 USD 45.00, USD 67.00"
    println(Regex("(?<=USD )\\d+(?=\\.00)").findAll(text).map {it.value}.toList())
    println(Regex("(?<!a)b(?!x)").find("ab bx bb")!!.range)
    println(Regex("(\\w+) +\\1").find("abc def def")!!.value)
    println(Regex("(?<x>[a-z]+)-\\k<x>").find("ab-zz ab-ab")!!.groups["x"]?.value)
    println(Regex("(?=(\\d{2}))").findAll("1234").map { it.groupValues[1] }.toList())
    println(Regex("(?>ab|a)b").matches("ab"))
    println(Regex("(ab|a)b(?=$)").matches("ab"))
}
