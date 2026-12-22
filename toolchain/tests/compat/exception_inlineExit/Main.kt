inline fun guard(block: () -> Int): Int {
    try { return block() } finally { println("exit") }
}
fun compute(): Int {
    return guard { return 42 }
}
fun main() { println(compute()) }
