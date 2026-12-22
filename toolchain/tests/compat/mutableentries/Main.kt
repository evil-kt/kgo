fun render(entry:Map.Entry<String,Int>) = entry.key + "=" + entry.value
fun main(){
    val map=mutableMapOf("k" to 2,"z" to 8)
    val entries=map.entries
    val first=entries.first()
    println(first.key)
    println(first.setValue(3))
    println(map)
    println(render(first))
    map["k"]=7
    println(first.value)
    println(first.setValue(9))
    println(entries)
    val iter=entries.iterator()
    while(iter.hasNext()){
        val entry=iter.next()
        if(entry.key=="k")iter.remove() else entry.setValue(10)
    }
    println(map)
    map["b"]=12
    println(entries.map { (k,v) -> k+v })
    val it=map.iterator()
    println(it.next().setValue(42))
    println(map)
    it.remove()
    println(map)
    println(entries.size)
    for (entry in map.entries) entry.setValue(entry.value+1)
    println(map)
    entries.clear()
    println(map)
}
