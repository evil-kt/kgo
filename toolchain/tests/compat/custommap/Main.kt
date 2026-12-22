class Table:AbstractMap<String,Int>(){
    override val entries:Set<Map.Entry<String,Int>>
        get()=mapOf("blue" to 2,"red" to 9).entries
}
class MutableTable:AbstractMutableMap<String,Int>(){
    private val store=mutableMapOf<String,Int>()
    override val entries:MutableSet<MutableMap.MutableEntry<String,Int>> get()=store.entries
    override fun put(key:String,value:Int):Int? = store.put(key,value)
}
fun main(){
    val r:Map<String,Int> = Table()
    println(r)
    println(r["red"])
    println(r.size)
    println("blue" in r)
    println(r.values.toList())
    val table=MutableTable()
    val m:MutableMap<String,Int> = table
    m["b"]=32
    m["a"]=12
    println(m["a"])
    println(table.put("b",2))
    println(m)
    println(m.remove("b"))
    println(table.entries)
    m.clear()
    println(m.isEmpty())
}
