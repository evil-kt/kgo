@file:Suppress("UNREACHABLE_CODE")

private var calls = 0
private fun fail(): Nothing {
    calls++
    throw IllegalStateException("one")
}

private fun chosen(flag: Boolean): String {
    try {
        if (flag) throw TODO("later")
        throw fail()
    } finally {
        println("cleanup")
    }
}

fun main() {
    try { chosen(false) } catch (e: IllegalStateException) { println(e.message) }
    println(calls)
    try { chosen(true) } catch (e: NotImplementedError) { println(e.message) }
    try { throw error("two") } catch (e: IllegalStateException) { println(e.message) }
}
