@file:OptIn(kotlin.experimental.ExperimentalObjCName::class, kotlin.js.ExperimentalJsExport::class)
import kotlin.js.JsExport
import kotlin.js.JsName
import kotlin.native.ObjCName

@JvmInline
value class Counter(val value:Int)

@ObjCName("SharedPoint")
data class Point(val x:Int,val y:Int)

@JsName("doubleIt")
fun twice(n:Int)=n*2

@JsExport
fun publicCounter(input:Int):Int=Counter(twice(input)).value

fun main(){
    val p=Point(2,3)
    println(publicCounter(p.x+p.y))
}
