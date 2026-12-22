@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY","NON_MEMBER_FUNCTION_NO_BODY","NOTHING_TO_INLINE")
package kotlin.sequences

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.seq
import kotlin.random.Random

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqFromFactory(\$0)")
public fun <T> Sequence(iterator: () -> Iterator<T>): Sequence<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.IteratorSequence(\$0)")
public fun <T> Iterator<T>.asSequence(): Sequence<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqAsIterable(\$0)")
public fun <T> Sequence<T>.asIterable(): Iterable<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqOnce(\$0)")
public fun <T> Sequence<T>.constrainOnce(): Sequence<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqIfEmpty(\$0, \$1)")
public fun <T> Sequence<T>.ifEmpty(defaultValue: () -> Sequence<T>): Sequence<T>
public inline fun <T> Sequence<T>?.orEmpty(): Sequence<T> = this ?: emptySequence()
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqOnEachIndexed(\$0, \$1)")
public fun <T> Sequence<T>.onEachIndexed(action: (Int, T) -> Unit): Sequence<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqFilterIndexed(\$0, \$1)")
public fun <T> Sequence<T>.filterIndexed(predicate: (Int, T) -> Boolean): Sequence<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqDistinctBy(\$0, \$1)")
public fun <T,K> Sequence<T>.distinctBy(selector: (T) -> K): Sequence<T>
public inline fun <T,R:Any> Sequence<T>.mapIndexedNotNull(crossinline transform:(Int,T)->R?):Sequence<R> =
    mapIndexed { i,v -> transform(i,v) }.filterNotNull()
@OverloadResolutionByLambdaReturnType
public inline fun <T,R> Sequence<T>.flatMapIndexed(crossinline transform:(Int,T)->Iterable<R>):Sequence<R> =
    mapIndexed { i,v -> transform(i,v).asSequence() }.flatten()
@OverloadResolutionByLambdaReturnType
public inline fun <T,R> Sequence<T>.flatMapIndexed(crossinline transform:(Int,T)->Sequence<R>): Sequence<R> =
    mapIndexed { i,v -> transform(i,v) }.flatten()
public inline fun <T> Sequence<Iterable<T>>.flatten(): Sequence<T> = flatMap { it.asSequence() }
public inline fun <reified R> Sequence<*>.filterIsInstance(): Sequence<R> = seq { emit ->
    for (value in this) if (value is R && !emit(value)) return@seq
}
public inline fun <T:Any> Sequence<T?>.requireNoNulls(): Sequence<T> =
    map { it ?: throw IllegalArgumentException("null element found in sequence") }
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqAppend(\$0, \$1)")
public operator fun <T> Sequence<T>.plus(element: T): Sequence<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqPlus(\$0, \$1)")
public operator fun <T> Sequence<T>.plus(elements: Sequence<T>): Sequence<T>
public inline operator fun <T> Sequence<T>.plus(elements: Iterable<T>): Sequence<T> = this + elements.asSequence()
public inline operator fun <T> Sequence<T>.plus(elements: Array<out T>): Sequence<T> = this + elements.asSequence()
public inline fun <T> Sequence<T>.plusElement(element: T): Sequence<T> = this + element
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqMinus(\$0, \$1)")
public operator fun <T> Sequence<T>.minus(element: T): Sequence<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqDifference(\$0, \$1)")
public operator fun <T> Sequence<T>.minus(elements: Sequence<T>): Sequence<T>
public inline operator fun <T> Sequence<T>.minus(elements: Iterable<T>): Sequence<T> = this - elements.asSequence()
public inline operator fun <T> Sequence<T>.minus(elements: Array<out T>): Sequence<T> = this - elements.asSequence()
public inline fun <T> Sequence<T>.minusElement(element: T): Sequence<T> = this - element

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqShuffle(\$0, \$1)")
public fun <T> Sequence<T>.shuffled(random: Random): Sequence<T>
public inline fun <T> Sequence<T>.shuffled(): Sequence<T> = shuffled(Random.Default)
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqSortWith(\$0, \$1)")
public fun <T> Sequence<T>.sortedWith(comparator: Comparator<T>): Sequence<T>
public inline fun <T,R:Comparable<R>> Sequence<T>.sortedByDescending(crossinline selector:(T)->R?): Sequence<T> =
    sortedWith(compareByDescending { selector(it) })
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqWindowed(\$0, \$1, \$2, \$3)")
public fun <T> Sequence<T>.windowed(size:Int,step:Int=1,partialWindows:Boolean=false):Sequence<List<T>>
public inline fun <T,R> Sequence<T>.windowed(size:Int,step:Int=1,partialWindows:Boolean=false,crossinline transform:(List<T>)->R):Sequence<R> =
    windowed(size,step,partialWindows).map { transform(it) }
public inline fun <T,R> Sequence<T>.chunked(size:Int,crossinline transform:(List<T>)->R):Sequence<R> =
    chunked(size).map { transform(it) }
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqZipNext(\$0, \$1)")
public fun <T,R> Sequence<T>.zipWithNext(transform:(T,T)->R):Sequence<R>
public inline fun <T> Sequence<T>.zipWithNext(): Sequence<Pair<T,T>> = zipWithNext { a,b -> a to b }
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SeqRunningFold(\$0, \$1, \$2)")
public fun <T,R> Sequence<T>.runningFoldIndexed(initial:R,operation:(Int,R,T)->R):Sequence<R>
public inline fun <T,R> Sequence<T>.runningFold(initial:R,crossinline operation:(R,T)->R):Sequence<R> =
    runningFoldIndexed(initial) { _,acc,v -> operation(acc,v) }
public inline fun <T,R> Sequence<T>.scan(initial:R,crossinline operation:(R,T)->R):Sequence<R> =
    runningFold(initial,operation)
public inline fun <T,R> Sequence<T>.scanIndexed(initial:R,crossinline operation:(Int,R,T)->R):Sequence<R> =
    runningFoldIndexed(initial) { i,acc,v -> operation(i,acc,v) }
public inline fun <S,T:S> Sequence<T>.runningReduceIndexed(crossinline operation:(Int,S,T)->S):Sequence<S> =
    seq { emit ->
        val values = iterator()
        if (!values.hasNext()) return@seq
        var result:S = values.next()
        var index = 1
        if (!emit(result)) return@seq
        while (values.hasNext()) {
            result = operation(index++, result, values.next())
            if (!emit(result)) return@seq
        }
    }
public inline fun <S,T:S> Sequence<T>.runningReduce(crossinline operation:(S,T)->S):Sequence<S> =
    runningReduceIndexed<S,T> { _,acc,v -> operation(acc,v) }
