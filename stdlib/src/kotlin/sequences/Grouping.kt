package kotlin.sequences

import kotlin.collections.Grouping
import kotlin.collections.grouping

public inline fun <T,K> Sequence<T>.groupingBy(noinline keySelector: (T) -> K): Grouping<T,K> =
    grouping({ iterator() }, keySelector)
