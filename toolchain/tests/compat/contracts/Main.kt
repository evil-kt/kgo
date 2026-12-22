@file:OptIn(kotlin.contracts.ExperimentalContracts::class)
import kotlin.contracts.*

inline fun once(block:()->Unit){
    contract { callsInPlace(block,InvocationKind.EXACTLY_ONCE) }
    block()
}
fun present(x:String?):Boolean {
    contract { returns(true) implies (x != null) }
    return x!=null
}
fun requireString(x:Any?) {
    contract { returns() implies (x is String) }
    if(x !is String)throw IllegalArgumentException()
}
fun run(x:Any?,s:String?){
    val n:Int
    once { n=42 }
    println(n)
    if(present(s))println(s.length)
    requireString(x)
    println(x.uppercase())
}
fun main(){run("ok","😀")}
