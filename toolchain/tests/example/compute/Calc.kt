package compute

import bridge.Forward
import host.Bounce
import tailkt.finish

fun adjust(n: Int): Int = Forward(n) + finish(n)
fun ping(n: Int): Int = if (n <= 0) 0 else Bounce(n - 1) + 1
