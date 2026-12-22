@file:JvmName("MainKt")
import kotlin.jvm.JvmInline

@JvmInline
value class BatchId(val raw:Int)

class Session @JvmOverloads constructor(val prefix:String="k") {
    @JvmField val label="items"
    companion object {
        @JvmStatic
        fun id(n:Int) = BatchId(n)
    }
}
fun format(id:BatchId):String = "batch-" + id.raw
fun main(){
    val session=Session()
    println(session.prefix)
    println(session.label)
    println(format(Session.id(4)))
    val values=listOf(BatchId(1),BatchId(2),BatchId(1))
    println(values.distinct().map { it.raw })
    val erased:Any=values.first()
    println(erased is BatchId)
    println((erased as BatchId).raw)
}
