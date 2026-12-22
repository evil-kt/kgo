@file:OptIn(ExperimentalStdlibApi::class)
import kotlinx.coroutines.runBlocking

fun main() {
    val a:Any?=null
    val s:String?=null
    println(a.toString())
    println(a.hashCode())
    println(s+42)
    println(Char(65))
    println(Char(66.toUShort()))
    try { Char(65536) } catch(e:IllegalArgumentException) { println("bad char") }
    val f=suspend { 42 }
    println(runBlocking { f() })
    println(true.onTrue { println("yes") }.onFalse {println("no")})
    println(ifOrNull(false){ "bad" })
    println(ifOrNull(true){ 9 })
    val fail=Result.failure<Int>(IllegalStateException("first"))
    println(fail.recoverCatching{7}.getOrNull())
    println(fail.recoverCatching{throw IllegalArgumentException("second")}.exceptionOrNull()?.message)
    println(emptyArray<String>().size)
}
