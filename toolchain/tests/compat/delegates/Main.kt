import kotlin.properties.*
import kotlin.reflect.*

class Config(private val settings:MutableMap<String,Int>){
    var count:Int by settings
    val max:Int by settings
    var cached:Int by Delegates.notNull<Int>()
    var observed:String by Delegates.observable("old") { p, before, after ->
        println(p.name+" "+before+" "+after)
    }
    var allowed:Int by Delegates.vetoable(0) { p,before,after ->
        println(p.name+" "+before+" "+after)
        after>=0
    }
    val label:String by ReadOnlyProperty<Any?,String> { _,p -> "key="+p.name }
    var explicit:Int=0
    var alias:Int by this::explicit
}

var top:Int by Delegates.notNull()
fun main(){
    val m=mutableMapOf("count" to 31,"max" to 42)
    val c=Config(m)
    println(c.count)
    println(c.max)
    c.count++
    println(m)
    try {println(c.cached)} catch(e:IllegalStateException){println(e.message)}
    c.cached=12
    println(c.cached)
    c.observed="new"
    println(c.observed)
    c.allowed=4
    c.allowed=-1
    println(c.allowed)
    top=13
    println(top)
    println(c.label)
    c.alias=8
    println(c.explicit)
    c.explicit=14
    println(c.alias)
}
