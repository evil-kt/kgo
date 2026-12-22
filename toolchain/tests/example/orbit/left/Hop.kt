package orbit.left

import orbit.right.hop as fromRight

fun hop(n: Int): String = if (n <= 0) "L" else "L" + fromRight(n - 1)
