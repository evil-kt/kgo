package heads
import tails.Tail
class Head(val tail: Tail?)
fun depth(h: Head): Int = if (h.tail == null) 1 else 1 + tails.size(h.tail)
