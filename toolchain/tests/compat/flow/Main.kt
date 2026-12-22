import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
fun main()=runBlocking{
    var count=0
    val source=flow {
        try {
            for(i in 1..6){delay(1);count++;emit(i)}
        } finally {println("closed")}
    }
    println(source.filter {it%2==0}.map {it*2}.take(2).toList())
    println(count)
    println(source.first())
    println(count)
    try {source.collect {if(it==2) throw IllegalStateException("catch")}} catch(e:Exception){println(e.message)}
    println(count)
}
