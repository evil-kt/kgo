class Squares(override val size:Int):AbstractList<Int>(){
    override fun get(index:Int):Int = index*index
}
class Buffer:AbstractMutableList<Int>(){
    private val data=mutableListOf<Int>()
    override val size get()=data.size
    override fun get(index:Int)=data[index]
    override fun set(index:Int,element:Int)=data.set(index,element)
    override fun add(index:Int,element:Int){data.add(index,element)}
    override fun removeAt(index:Int)=data.removeAt(index)
}
fun edit(data:MutableList<Int>){
    data.add(42)
    data.add(1,30)
}
fun main(){
    val x=Squares(5)
    val list:List<Int> = x
    println(list)
    println(list[3])
    println(x.indexOf(9))
    println(list.contains(4))
    println(x.subList(1,4))
    println(list.map{it+2})
    val b=Buffer()
    b.add(2)
    b.add(3)
    edit(b)
    println(b)
    println(b.set(1,5))
    println(b.removeAt(0))
    val read:List<Int> = b
    println(read)
    println(read.asReversed())
    println(read.sum())
}
