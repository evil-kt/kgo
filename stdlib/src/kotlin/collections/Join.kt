// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package kotlin.collections

// String separator shortcuts keep the receiver's concrete iteration path.
// Build one buffer and accept every CharSequence returned by the transform.

public inline fun <T> List<T>.joinToString(separator: String = ", ", prefix: String = "", postfix: String = ""): String {
    val result = StringBuilder(prefix)
    for (i in 0 until size) {
        if (i > 0) {
            result.append(separator)
        }
        result.append(this[i].toString())
    }
    return result.append(postfix).toString()
}

public inline fun <T> List<T>.joinToString(
    separator: String = ", ",
    prefix: String = "",
    postfix: String = "",
    transform: (T) -> CharSequence,
): String {
    val result = StringBuilder(prefix)
    for (i in 0 until size) {
        if (i > 0) {
            result.append(separator)
        }
        result.append(transform(this[i]))
    }
    return result.append(postfix).toString()
}
