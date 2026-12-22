class Problem(msg: String) : RuntimeException(msg)
fun main() {
    val original = Problem("boom")
    try {
        try {
            throw original
        } catch (e: Problem) {
            println(e === original)
            throw e
        } finally {
            println("inner")
        }
    } catch (e: Exception) {
        println(e === original)
        println(e.message)
    } finally {
        println("outer")
    }
}
