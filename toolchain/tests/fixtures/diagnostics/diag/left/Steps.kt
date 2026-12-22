package diag.left

import diag.right.crash as other
import gokotlin.GoName

@GoName("GoPacket")
class Packet
class Reply

open class DomainError(message: String) : IllegalStateException(message)
@GoName("WireIssue")
class PacketError : DomainError("cycle")

fun crash(n: Int) {
    if (n == 0) throw PacketError()
    other(n - 1)
}

fun classify() {
    val value: Any = Packet()
    try {
        println(value as Reply)
    } catch (err: ClassCastException) {
        println(err.message)
    }
}
