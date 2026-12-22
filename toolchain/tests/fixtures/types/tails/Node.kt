package tails
import heads.Head
class Tail(val head: Head?)
fun size(t: Tail): Int = if (t.head == null) 1 else 1 + heads.depth(t.head)
