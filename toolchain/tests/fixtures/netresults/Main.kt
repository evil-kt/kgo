import go.net.UDPConn
import go.net.IPConn
import go.net.UnixConn
fun main() {
    var socket = UDPConn()
    val ptr = socket.address()
    val m = ptr.readMsgUDP(ByteArray(8), null)
    check(m.error != null && m.addr == null)
    val (n, oobn, _, _, err) = ptr.readMsgUDP(ByteArray(8), null)
    check(n == 0 && oobn == 0 && err != null)
    check(ptr.readMsgUDPResult(ByteArray(8), null).isFailure)
    check(runCatching { ptr.readMsgUDPOrThrow(ByteArray(8), null) }.isFailure)
    check(ptr.readMsgUDPAddrPort(ByteArray(8), null).error != null)
    var ip = IPConn()
    check(ip.address().readMsgIP(ByteArray(8), null).error != null)
    var unix = UnixConn()
    check(unix.address().readMsgUnix(ByteArray(8), null).error != null)
    println("OK net")
}
