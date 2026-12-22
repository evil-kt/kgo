import kotlinx.coroutines.channels.Channel
import kotlin.reflect.*

class Reflected(val key:String)
fun main() {
    val type=Reflected::class
    println(type.qualifiedName)
    println(type.isInstance(Reflected("ok")))
    println(typeOf<List<Int?>>().arguments[0].type?.isMarkedNullable)
    println(UInt.MAX_VALUE)
    println(ULong.MAX_VALUE)
    println(Int.MIN_VALUE)
    println(Channel.RENDEZVOUS)
    println(Channel.UNLIMITED)
    val channel=Channel<Int>()
    println(channel.tryReceive().isFailure)
    channel.close()
}
