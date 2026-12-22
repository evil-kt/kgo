class Sink: Appendable {
    var text=""
    override fun append(value:Char):Sink{
        text+=value
        return this
    }
    override fun append(value:CharSequence?):Sink{
        text+=value.toString()
        return this
    }
    override fun append(value:CharSequence?,startIndex:Int,endIndex:Int):Sink{
        text+=value.toString().substring(startIndex,endIndex)
        return this
    }
}
fun feed(s:Appendable){
    s.append("a").append('b').append("hello",2,4)
    s.append(null)
    s.appendLine('!')
}
fun main(){
    val builder=StringBuilder()
    feed(builder)
    println(builder.toString().trimEnd())
    val sink=Sink()
    feed(sink)
    println(sink.text.trimEnd())
    val out=listOf(1,2,3).joinTo(sink,separator="|",limit=2) { "v$it" }
    println(out===sink)
    println(out.text)
    val b=StringBuilder()
    b.append("hello"," ","world")
    println(b.toString())
    val x=intArrayOf(1,2,3,4)
    val range=1..3
    println(x.slice(range).map {it*2})
    println(x.slice(1..2).size)
}
