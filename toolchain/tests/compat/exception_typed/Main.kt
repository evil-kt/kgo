fun explode(n: Int): Int {
    if (n == 0) throw IllegalStateException("broken")
    return n
}
fun checkOne(n: Int): Int = try {
    explode(n)
} catch (e: IllegalArgumentException) {
    -1
} catch (e: RuntimeException) {
    println(e.message)
    42
} finally {
    println("final")
}
fun main() {
    println(checkOne(0))
    println(checkOne(7))
}
