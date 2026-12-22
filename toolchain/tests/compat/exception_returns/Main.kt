fun overrideReturn(n: Int): Int {
    try {
        if (n == 0) throw IllegalStateException("discard")
        return n
    } finally {
        println("clean")
        if (n < 2) return 42
    }
}
fun main() {
    println(overrideReturn(0))
    println(overrideReturn(1))
    println(overrideReturn(7))
}
