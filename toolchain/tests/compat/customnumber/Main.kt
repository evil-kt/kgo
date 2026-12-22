class Scaled(val units:Int):Number() {
    override fun toByte():Byte=(units+1).toByte()
    override fun toShort():Short=(units+2).toShort()
    override fun toInt():Int=units
    override fun toLong():Long=units.toLong()*100
    override fun toDouble():Double=units.toDouble()/4
    override fun toFloat():Float=units.toFloat()/2
}
fun read(value:Number) {
    println(value.toByte())
    println(value.toShort())
    println(value.toInt())
    println(value.toLong())
    println(value.toFloat())
    println(value.toDouble())
}
fun label(x:Any) = when(x){
    is Number -> x.toInt()
    else -> -1
}
fun main(){
    val item=Scaled(13)
    read(item)
    val erased:Any=item
    println(erased is Number)
    println(Number::class.isInstance(erased))
    println((erased as Number).toLong())
    println(listOf<Number>(item,1,2L,3.4).map { it.toInt() })
    println(label(item))
    println(label("13"))
    println(label('a'))
    println((erased as? Number)?.toShort())
}
