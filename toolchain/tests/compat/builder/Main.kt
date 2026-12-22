fun main() {
    val b = StringBuilder("a😀中")
    println(b.length)
    println(b[1].code)
    b[0]='Z'
    b.insert(1, "bc").append(42).append('!').append(true)
    println(b.toString())
    println(b.indexOf("中"))
    println(b.substring(1,5))
    b.deleteRange(1,3).deleteAt(3)
    println(b.toString())
    b.setRange(1,3,"ABC")
    println(b.reverse().toString())
    b.clear().append(charArrayOf('u','v'))
    b.appendRange("abcdef",1,3)
    println(b.toString())
    b.setLength(2)
    println(b.toString())
    b.setLength(5)
    println(b[4].code)
    println(buildString(4) {
        for (c in "你😀好") append(c)
    })
    val text: String? = null
    println(b.clear().append(text).toString())
}
