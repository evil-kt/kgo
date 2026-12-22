import kotlinx.coroutines.*

private fun nearTop(from: ULong, count: ULong) {
    var n = 0
    for (x in from..(from + count)) {
        println(x)
        check(++n <= 5)
        if (x == ULong.MAX_VALUE) continue
    }
    println(n)
}
private fun descending(from: ULong, to: ULong) {
    var n = 0
    for (x in from downTo to step 2L) {
        println(x)
        check(++n <= 6)
    }
}
private suspend fun suspended(first: Long, last: Long) {
    var count = 0
    for (x in first..last) {
        check(++count <= 4)
        yield()
        if (x == last) continue
        println(x)
    }
    println(count)
}
private fun signed(top: Long, low: Long) {
    var n = 0
    for (x in top-4..top step 3L) {
        println(x)
        check(++n <= 2)
    }
    for (x in low+2 downTo low) {
        println(x)
        check(++n <= 5)
        if (x == low) continue
    }
    var seen = 0
    for (x in top..low) seen++
    println(seen)
}
fun main() = runBlocking<Unit> {
    nearTop(ULong.MAX_VALUE-2u, 2u)
    nearTop(3uL, 0u)
    descending(9u, 0u)
    descending(8u, 0u)
    suspended(Long.MAX_VALUE-2L, Long.MAX_VALUE)
    signed(Long.MAX_VALUE, Long.MIN_VALUE)
    var count = 0
    for (x in 0uL..ULong.MAX_VALUE) {
        println(x)
        if (++count == 3) break
    }
    for (x in (Long.MAX_VALUE-1)..Long.MAX_VALUE) {
        println(x)
        check(++count <= 5)
    }
    for (x in UInt.MAX_VALUE-2u..UInt.MAX_VALUE) {
        println(x)
        check(++count <= 8)
    }
    for (i in 3L..Long.MAX_VALUE step Long.MAX_VALUE) {
        println(i)
        check(++count <= 9)
    }
}
