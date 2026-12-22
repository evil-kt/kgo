fun value(input: Int): Int = 100 + try {
    if (input == 0) throw IllegalStateException("no")
    input
} catch (e: IllegalStateException) {
    -1
} finally {
    println("cleanup")
}
fun main() {
    println(value(0))
    println(value(1))
}
