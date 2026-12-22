fun status(n: Int): Int {
    try {
        try {
            if (n == 0) throw IllegalStateException("body")
            if (n == 1) throw ArithmeticException("math")
            if (n == 2) throw AssertionError("err")
            return 70
        } catch (e: IllegalStateException) {
            println("first")
            throw IllegalArgumentException("new")
        } catch (e: RuntimeException) {
            println("second")
            return 42
        } finally {
            println("inner finally")
            if (n == 3) throw IllegalArgumentException("override")
        }
    } catch (e: Exception) {
        println(e.message)
        return 1
    } catch (e: Throwable) {
        println(e.message)
        return 2
    } finally {
        println("outer finally")
    }
}
fun main() {
    println(status(0))
    println(status(1))
    println(status(2))
    println(status(3))
    println(status(4))
}
