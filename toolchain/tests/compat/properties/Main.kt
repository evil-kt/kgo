import kotlin.reflect.*

class Counter(var number:Int){
    val doubled:Int get()=number*2
}
var top=10
fun label(p:KProperty<*>):String = p.name
fun square(x:Int) = x*x
private var times=0
fun make():Counter{times++;return Counter(21)}
class Record(private var raw:Int) {
    operator fun getValue(owner:Any?, property:KProperty<*>):Int {
        println(property.name)
        return raw
    }
    operator fun setValue(owner:Any?, property:KProperty<*>, value:Int){
        println(property.name + "=" + value)
        raw=value
    }
}
class Store {var score by Record(5)}
var value by Record(9)
fun main(){
    val a=Counter(1)
    val p=Counter::number
    println(p.name)
    p.set(a,42)
    println(p.get(a))
    println(p(a))
    val bound=make()::number
    println(bound())
    bound.set(13)
    println(bound.get())
    println(times)
    println(label(Counter::doubled))
    println(Counter::doubled.get(a))
    val t=::top
    t.set(14)
    println(t())
    println(::square.name)
    val store=Store()
    store.score++
    println(store.score)
    value=31
    println(value)
}
