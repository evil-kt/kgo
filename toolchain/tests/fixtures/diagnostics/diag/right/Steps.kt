package diag.right

import diag.left.crash as other

fun crash(n: Int) {
    if (n == 0) throw IllegalStateException("cycle")
    other(n - 1)
}
