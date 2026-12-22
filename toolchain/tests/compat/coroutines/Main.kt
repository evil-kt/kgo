import kotlinx.coroutines.*
private var counter=0
fun readOnce():Int{counter++;return 40}
suspend fun delayed(n:Int):Int { delay(1);return n+1 }
suspend fun pair(n:Int):Pair<Int,Int> {
    val x=delayed(n)
    return x to delayed(x)
}
fun main()=runBlocking {
    val value=readOnce()+delayed(1)
    println(value)
    println(counter)
    val (x,y)=pair(40)
    println(x)
    println(y)
    var sum=0
    for (i in 1..4) {
        delay(1)
        if(i==2)continue
        sum+=i
    }
    println(sum)
    val task:suspend (Int)->Int=::delayed
    println(task(41))
    println(async { 12 }.await() + async {30}.await())
}
