data class Key(val code:Int)
fun main(){
    val m = mutableMapOf("z" to 1,"a" to 2,"m" to 3)
    println(m)
    m["z"]=5
    println(m.keys.toList())
    println(m.values.toList())
    for ((k,v) in m)println(k+v)
    println(m.put("a",7))
    println(m.remove("z"))
    m["z"]=9
    println(m)
    val x=linkedMapOf("b" to "B","a" to "A")
    println(x)
    println(m["m"])
    println(m.getOrPut("k"){ 42 })
    val s=mutableSetOf(3,1,7,1)
    println(s.add(3))
    println(s.remove(7))
    println(s.toList())
    println(s.sorted())
    val words=listOf("aaa","b","zz","c").groupBy { it.length }
    println(words)
    println(words.keys.toList())
    val byKey=mutableMapOf(Key(1) to "a", Key(2) to "b")
    println(byKey[Key(2)])
    println(byKey.size)
    println(setOf(2,1,2).asSequence().toList())
}
