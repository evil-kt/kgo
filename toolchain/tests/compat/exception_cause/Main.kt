fun main() {
    val a = IllegalArgumentException("original")
    val b = IllegalStateException("wrapper", a)
    b.addSuppressed(Exception("cleanup"))
    try {
        throw b
    } catch (e: Exception) {
        println(e === b)
        println(e.cause === a)
        println(e.cause?.message)
        println(e.suppressedExceptions.size)
        println(e.suppressedExceptions[0].message)
    }
}
