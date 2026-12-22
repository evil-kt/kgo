@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY","NOTHING_TO_INLINE")
package kotlin.collections
import gokotlin.internal.GoIntrinsic
import kotlin.random.Random

public interface RandomAccess

// A generic equality check must retain the boxed equality rules even
// when inline expansion replaces T with Float or Double.
@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ObjectEquals(\$0, \$1)")
internal fun sameElement(a: Any?, b: Any?): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.IterableFactory[\$T0](\$0)")
public fun <T> Iterable(iterator:()->Iterator<T>):Iterable<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.IndexIterator(\$0)")
public fun <T> Iterator<T>.withIndex():Iterator<IndexedValue<T>>
public inline fun <T> Iterator<T>.forEach(operation:(T)->Unit){
    while(hasNext()) operation(next())
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ProjectedContainsAll(\$0, \$1)")
public fun <@kotlin.internal.OnlyInputTypes T> Collection<T>.containsAll(elements: Collection<T>): Boolean
public inline fun <T> Collection<T>.random(random:Random):T{
    if(isEmpty())throw NoSuchElementException("Collection is empty.")
    return elementAt(random.nextInt(size))
}
public inline fun <T> Collection<T>.random():T=random(Random.Default)
public inline fun <T> Collection<T>.randomOrNull(random:Random):T?=if(isEmpty())null else random(random)
public inline fun <T> Collection<T>.randomOrNull():T?=randomOrNull(Random.Default)
public inline fun <T> Collection<T>.toMutableList():MutableList<T>{
    val out=mutableListOf<T>()
    for(v in this)out.add(v)
    return out
}
@GoIntrinsic("append(\$R{}, \$0...)")
public fun <T> Collection<T>.toTypedArray():Array<T>
@GoIntrinsic("slices.Clone(\$0)",into="\$0")
public fun <E> MutableList<E>.trimToSize()

public inline fun <T> Iterable<Iterable<T>>.flatten():List<T>{
    val out=mutableListOf<T>()
    for (row in this) for (v in row) out.add(v)
    return out
}
public inline fun <T,R> Iterable<Pair<T,R>>.unzip():Pair<List<T>,List<R>>{
    val a=mutableListOf<T>()
    val b=mutableListOf<R>()
    for (entry in this) { a.add(entry.first); b.add(entry.second) }
    return a to b
}

public inline fun <T:Any> Iterable<T?>.filterNotNull():List<T> = filterNotNullTo(mutableListOf<T>())
public inline fun <C:MutableCollection<in T>,T:Any> Iterable<T?>.filterNotNullTo(destination:C):C{
    for(v in this)if(v!=null)destination.add(v)
    return destination
}
public inline fun <reified R> Iterable<*>.filterIsInstance():List<R> {
    val out=mutableListOf<R>()
    for(v in this) if(v is R)out.add(v)
    return out
}
public inline fun <reified R,C:MutableCollection<in R>> Iterable<*>.filterIsInstanceTo(destination:C):C{
    for(v in this) if(v is R)destination.add(v)
    return destination
}
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.RequireList[\$T0](\$0)")
public fun <T : Any> List<T?>.requireNoNulls(): List<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.RequireIterable[\$T0](\$0)")
public fun <T : Any> Iterable<T?>.requireNoNulls(): Iterable<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.RequireArray[\$T0](\$0)")
public fun <T : Any> Array<T?>.requireNoNulls(): Array<T>

public inline fun <T> Collection<T>.count(): Int = size

public inline fun <T> List<T>.slice(indices:kotlin.ranges.IntRange):List<T> {
    if (indices.isEmpty()) return emptyList()
    return subList(indices.first, indices.last + 1).toList()
}

public inline fun <T> MutableIterable<T>.removeAll(predicate:(T)->Boolean):Boolean {
    val cursor = iterator()
    var changed = false
    while (cursor.hasNext()) {
        if (predicate(cursor.next())) {
            cursor.remove()
            changed = true
        }
    }
    return changed
}

public inline fun <T> MutableIterable<T>.retainAll(predicate:(T)->Boolean):Boolean =
    removeAll { !predicate(it) }

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Membership[\$T0](\$0)")
internal fun <T> membership(values: Iterable<T>): (T) -> Boolean
