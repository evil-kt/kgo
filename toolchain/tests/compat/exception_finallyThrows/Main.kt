fun go(): Int {
    try {
        throw IllegalStateException("from body")
    } catch (e: IllegalStateException) {
        throw RuntimeException("from handler")
    } finally {
        throw IllegalArgumentException("from finally")
    }
}
fun main() {
    try {
        println(go())
    } catch (e: Exception) {
        println(e.message)
    }
}
