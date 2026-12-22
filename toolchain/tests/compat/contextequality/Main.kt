import kotlin.coroutines.*
import kotlinx.coroutines.*
class Attribute(val name:String):AbstractCoroutineContextElement(Attribute) {
    companion object Key:CoroutineContext.Key<Attribute>
    override fun toString()="Attr($name)"
}
fun main(){
    val empty:CoroutineContext=EmptyCoroutineContext
    println(empty)
    println(empty.hashCode())
    println(empty.fold(9){n,_ -> n+1})
    val name=CoroutineName("entry")
    val other=CoroutineName("entry")
    println(name==other)
    println(name.hashCode()==other.hashCode())
    val element=Attribute("hello")
    val left=element+name
    val right=other+element
    println(left)
    println(right)
    println(left==right)
    println(left.hashCode()==right.hashCode())
    println(left.minusKey(Attribute)===name)
    println((name+other)===other)
    println((element+empty)===element)
    println(left.minusKey(Attribute).minusKey(CoroutineName)===empty)
}
