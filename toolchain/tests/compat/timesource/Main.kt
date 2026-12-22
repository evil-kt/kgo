@file:OptIn(kotlin.time.ExperimentalTime::class)
import kotlin.time.*
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class Ticks(var n:Long):AbstractLongTimeSource(DurationUnit.MILLISECONDS){
    override fun read():Long=n
}
class Fixed(val value:Instant):Clock { override fun now():Instant=value }
fun later(source:TimeSource):TimeMark = source.markNow()+2.seconds
fun timestamp(c:Clock):Long = c.now().epochSeconds

fun main(){
    val ticks=Ticks(19)
    val first=ticks.markNow()
    val second=later(ticks)
    ticks.n+=43
    println(first.elapsedNow())
    println(second.elapsedNow())
    val (v,delta)=ticks.measureTimedValue { ticks.n+=10; 7 }
    println(v)
    println(delta)
    println(ticks.markNow()-first)
    println(first+53.milliseconds == ticks.markNow())
    val time=TimeSource.Monotonic.markNow()
    val delayed:TimeSource.Monotonic.ValueTimeMark=time+1.seconds
    println(delayed-time)
    println(time<delayed)
    val simulated=TestTimeSource()
    val ref=simulated.markNow()
    simulated+=1.milliseconds
    println(ref.elapsedNow())
    try {println(first-ref)} catch(e: IllegalArgumentException) {println("different time sources")}
    println(timestamp(Fixed(Instant.fromEpochSeconds(7))))
    println(TimedValue("a",1.seconds)==TimedValue("a",1.seconds))
}
