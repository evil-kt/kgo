import kotlin.random.Random
class CountingRandom(private val seed: Int): Random() {
    val calls = mutableListOf<Int>()
    override fun nextBits(bitCount: Int): Int {
        calls.add(bitCount)
        if (bitCount == 0) return 0
        return seed ushr (32-bitCount)
    }
}
fun sample(r:Random) {
    println(r.nextBits(0))
    println(r.nextInt())
    println(r.nextInt(8))
    println(r.nextInt(7))
    println(r.nextLong())
    println(r.nextBoolean())
    println(r.nextBytes(5).contentToString())
    println(listOf("one","two","three").random(r))
    println((10..30).random(r))
    println((1..5).toList().shuffled(r))
}
fun main() {
    val r = CountingRandom(0x5a123456)
    sample(r)
    println(r.calls)
    println(r.nextInt(4))
    println(r.nextBits(3))
    val alias:Random=r
    println(alias===r)
}
