class Count(private val limit:Int):AbstractIterator<Int>(){
    var at=0
    override fun computeNext(){if(at==limit)done() else setNext(at++)}
}
class Numbers(override val size:Int):AbstractCollection<Int>(){
    override fun iterator():Iterator<Int> = Count(size)
}
class Tags:AbstractMutableSet<String>(){
    private val store=mutableSetOf<String>()
    override val size get()=store.size
    override fun iterator():MutableIterator<String> = store.iterator()
    override fun add(element:String)=store.add(element)
}
fun addAll(set:MutableSet<String>){set.add("six");set.add("nine");set.remove("six")}
fun main(){
    val cursor=Count(2)
    println(cursor.hasNext())
    println(cursor.hasNext())
    println(cursor.next())
    println(cursor.next())
    println(cursor.hasNext())
    val values:Collection<Int> = Numbers(5)
    println(values)
    println(values.sum())
    println(3 in values)
    val t=Tags()
    t.add("other")
    addAll(t)
    println(t)
    println(t.size)
    t.clear()
    println(t.isEmpty())
}
