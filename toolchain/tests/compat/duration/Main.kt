import kotlin.time.*
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.nanoseconds
import kotlinx.coroutines.*

fun main(){
    val a=2.seconds+345.milliseconds
    println(a)
    println(a.toIsoString())
    println(a.inWholeMilliseconds)
    println(a.inWholeNanoseconds)
    println(2*a)
    println(a/2)
    println(a/1.seconds)
    println(1.25.seconds.toString(DurationUnit.MILLISECONDS,2))
    val b=Duration.parse("1d 3h 12m 4.000000005s")
    println(b)
    println(-b)
    println(b.toIsoString())
    println(b.toComponents {d,h,m,s,ns -> "$d/$h/$m/$s/$ns" })
    println(Duration.parseIsoString("PT1.5S"))
    println(Duration.parseOrNull("invalid"))
    println(a > Duration.ZERO)
    println(Duration.INFINITE.isInfinite())
    println(Duration.INFINITE.inWholeNanoseconds)
    println(Long.MAX_VALUE.days.isInfinite())
    println(1001.nanoseconds)
    println(0.5.milliseconds)
    runBlocking {
        delay(1.milliseconds)
        println(withTimeout(1.seconds){42})
        println(withTimeoutOrNull(2.milliseconds){delay(2.seconds);"late"})
    }
}
