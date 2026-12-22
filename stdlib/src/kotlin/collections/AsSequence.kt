@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "NOTHING_TO_INLINE")

package kotlin.collections

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.seq
import kotlin.sequences.Sequence

/** The sequence reads the list when iteration starts. */
@GoIntrinsic("slices.Values(\$0)")
public fun <T> List<T>.asSequence(): Sequence<T>

/** Iterate the current contents, including elements added before traversal. */
public inline fun <T> MutableList<T>.asSequence(): Sequence<T> = seq { `yield` ->
    for (element in this) {
        if (!`yield`(element)) {
            return@seq
        }
    }
}

@GoIntrinsic("slices.Values(\$0)")
public fun <T> Array<out T>.asSequence(): Sequence<T>

/** Retain the order exposed by this set. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqOfSet(\$0)")
public fun <T> Set<T>.asSequence(): Sequence<T>

/** Iterate key/value pairs in the order exposed by this map. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqOfMap(\$0)")
public fun <K, V> Map<out K, V>.asSequence(): Sequence<Map.Entry<K, V>>

/** A value that implements `Iterable` (a class of the program with `iterator()`). */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqOfIterable(\$0)")
public fun <T> Iterable<T>.asSequence(): Sequence<T>
