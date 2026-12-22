fun demo(s:CharSequence) {
    println(s.map { it.code }.sum())
    println(s.fold(2) { a,c -> a + c.code })
    println(s.windowed(3,2,true))
    println(s.chunked(2))
    println(s.zipWithNext { a,b -> b-a })
    println(s.groupBy {it.isDigit()}[true])
    println(s.mapIndexed { i, c -> c.code + i })
    println(s.count {it.isLetter()})
    println(s.any {it.isLetter()})
    println(s.findLast { it.isDigit() })
    println(s.indexOfFirst { it.isLetter() })
}
fun main() {
    demo("a22D3")
    println("AaaaB".trim {it=='A'||it=='B'})
    println("12xy4".filter {it.isDigit()})
    println("xy123".dropLastWhile {it.isDigit()})
    println("abcdef".filterIndexed {i,c -> i%2==0})
    println("1234a".partition {it.isLetter()})
}
