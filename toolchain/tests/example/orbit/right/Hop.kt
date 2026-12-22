package orbit.right

import orbit.left.hop as fromLeft

fun hop(n: Int): String = if (n <= 0) "R" else "R" + fromLeft(n - 1)
