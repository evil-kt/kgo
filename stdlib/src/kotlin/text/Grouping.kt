package kotlin.text

import kotlin.collections.Grouping
import kotlin.collections.grouping

public inline fun <K> CharSequence.groupingBy(noinline keySelector: (Char) -> K): Grouping<Char,K> =
    grouping({ iterator() }, keySelector)
