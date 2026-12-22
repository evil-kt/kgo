import kotlin.random.Random

fun demo(start:Int,end:Int,step:Int) {
    val xs = start..end
    val p = xs step step
    println(xs.start)
    println(xs.endInclusive)
    println(3 in xs)
    println(xs.isEmpty())
    println(xs.map {it*2})
    println(p.toList())
    println(p.reversed().toList())
    println(p.lastOrNull())
    var total = 0
    for (v in p) total += v
    println(total)
}
fun main() {
    demo(1,6,2)
    demo(7,3,1)
    val down = 11 downTo 3 step 3
    println(down)
    println(down.last)
    println(down.toList())
    val chars = 'b'..'f'
    println(chars.reversed().toList())
    val r = 1..<4
    println(intArrayOf(2,4,6,8,10).sliceArray(r).joinToString())
    println(10.coerceIn(r))
    println((1..6).random(Random(123)))
    println(IntRange.EMPTY.isEmpty())
    val range = (Long.MIN_VALUE..Long.MAX_VALUE) step Long.MAX_VALUE
    println(range.toList())
    val x=0u..5u
    println(x.toList())
    try { demo(1,4,0) } catch (e: IllegalArgumentException){ println("step") }
}
