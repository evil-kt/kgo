import kotlinx.coroutines.*
suspend fun result(input:Int):Int {
    try {
        delay(1)
        if(input<0) throw IllegalArgumentException("bad")
        return input
    } catch (e:IllegalArgumentException) {
        delay(1)
        return 42
    } finally {
        delay(1)
        println("finally")
        if(input==0) return 99
    }
}
fun main() = runBlocking {
    println(result(1))
    println(result(-2))
    println(result(0))
}
