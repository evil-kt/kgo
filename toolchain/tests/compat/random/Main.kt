import kotlin.random.Random

fun main() {
    val r = Random(42)
    println(r.nextInt())
    println(r.nextInt(-8, 8))
    println(r.nextInt(17))
    println(r.nextLong())
    println(r.nextLong(1L shl 44))
    println(r.nextBoolean())
    println(r.nextFloat().toBits())
    println(r.nextDouble().toBits())
    println(r.nextBytes(11).joinToString())
    println(Random(-1L).nextInt())
    println(Random.nextInt(1))
    println(Random.Default.nextInt(3, 4))
}
