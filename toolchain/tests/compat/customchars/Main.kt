class TextView(var value:String): CharSequence {
    override val length:Int get()=value.length
    override fun get(index:Int):Char=value[index]
    override fun subSequence(startIndex:Int,endIndex:Int):CharSequence =
        TextView(value.substring(startIndex,endIndex))
    override fun toString(): String = value
}
fun main(){
    val t = TextView("ab")
    val source:CharSequence=t
    println(t===source)
    println(source.length)
    t.value="ab😀c"
    println(source.length)
    println(source[3].code)
    val sub=source.subSequence(1,4)
    println(sub is TextView)
    println(sub)
    println(source.toList().map { it.code })
    println(source.contentEquals("ab😀c"))
    println(source.substring(2,4))
    println(source.indexOf("c"))
    println(Regex("a.").find(source)?.value)
    println(StringBuilder().append(source).append(source,1,2))
    println(source.reversed())
    println(source.windowed(2).map { it.length })
}
