fun show(data:Collection<Int>){
    println(data.size)
    println(2 in data)
    println(data.toList())
    println(data.sorted())
    var total=0
    for(v in data) total+=v
    println(total)
}
fun change(data:MutableCollection<Int>){
    println(data.add(7))
    println(data.remove(2))
}
fun main() {
    val a=mutableListOf(3,2,1)
    val live:Collection<Int> = a
    a.add(2)
    show(live)
    change(a)
    println(a)
    val b=mutableSetOf(1,2,3)
    show(b)
    change(b)
    println(b)
    val d=ArrayDeque(listOf(1,2,3))
    show(d)
    change(d)
    println(d)
    val m=mutableMapOf("b" to 2,"a" to 1)
    val values=m.values
    val keys=m.keys
    m["z"]=4
    println(values)
    println(values.size)
    show(values)
    println(values.remove(1))
    println(m)
    println(keys.remove("b"))
    println(m)
    val array=values.toIntArray()
    m["w"]=10
    println(array.toList())
    println(values.sum())
    println(values.toList())
    values.clear()
    println(m)
    println(keys)
    val l=mutableListOf(1,2)
    println(l.addAll(setOf(3,4)))
    println(l)
    val x:Collection<Int>?=null
    println(x.isNullOrEmpty())
    println(x.orEmpty().toList())
}
