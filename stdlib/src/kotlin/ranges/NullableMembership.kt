@file:Suppress("NOTHING_TO_INLINE")
package kotlin.ranges

// A range that also supports iteration has a more specific nullable
// membership check than Iterable.contains. Preserve its own comparison.
public inline operator fun <T, R> R.contains(element: T?): Boolean
    where T : Comparable<T>, R : ClosedRange<T>, R : Iterable<T> =
    element != null && contains(element)

public inline operator fun <T, R> R.contains(element: T?): Boolean
    where T : Comparable<T>, R : OpenEndRange<T>, R : Iterable<T> =
    element != null && contains(element)
