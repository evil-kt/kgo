@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY","NOTHING_TO_INLINE","REDUNDANT_PROJECTION")
package kotlin.comparisons

import gokotlin.internal.GoIntrinsic

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.OrderedComparator[\$T0](false)")
public fun <T : Comparable<T>> naturalOrder(): Comparator<T>
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.OrderedComparator[\$T0](true)")
public fun <T : Comparable<T>> reverseOrder(): Comparator<T>

public inline fun <T:Any> nullsFirst(comparator: Comparator<in T>): Comparator<T?> =
    Comparator { a,b -> if (a == null) { if (b == null) 0 else -1 } else if (b == null) 1 else comparator.compare(a,b) }
public inline fun <T:Any> nullsLast(comparator: Comparator<in T>): Comparator<T?> =
    Comparator { a,b -> if (a == null) { if (b == null) 0 else 1 } else if (b == null) -1 else comparator.compare(a,b) }
public inline fun <T:Comparable<T>> nullsFirst(): Comparator<T?> = nullsFirst(naturalOrder<T>())
public inline fun <T:Comparable<T>> nullsLast(): Comparator<T?> = nullsLast(naturalOrder<T>())

public inline fun <T> compareValuesBy(a:T,b:T,selector:(T)->Comparable<*>?):Int =
    compareValues(selector(a), selector(b))
public inline fun <T,K> compareValuesBy(a:T,b:T,comparator:Comparator<in K>,selector:(T)->K):Int =
    comparator.compare(selector(a),selector(b))
public inline fun <T> compareValuesBy(a:T,b:T,vararg selectors:(T)->Comparable<*>?):Int{
    require(selectors.isNotEmpty())
    for (selector in selectors) {
        val result = compareValuesBy(a,b,selector)
        if (result!=0) return result
    }
    return 0
}
public inline fun <T> compareBy(vararg selectors:(T)->Comparable<*>?):Comparator<T>{
    require(selectors.isNotEmpty())
    return Comparator { a,b ->
        var result=0
        for (selector in selectors) {
            result=compareValuesBy(a,b,selector)
            if(result!=0) break
        }
        result
    }
}
public inline fun <T,K> compareBy(comparator:Comparator<in K>,crossinline selector:(T)->K):Comparator<T> =
    Comparator {a,b -> comparator.compare(selector(a),selector(b))}
public inline fun <T,K> compareByDescending(comparator:Comparator<in K>,crossinline selector:(T)->K):Comparator<T> =
    Comparator {a,b -> comparator.compare(selector(b),selector(a))}
public inline fun <T,K> Comparator<T>.thenBy(comparator:Comparator<in K>,crossinline selector:(T)->K):Comparator<T> =
    then(compareBy(comparator,selector))
public inline fun <T,K> Comparator<T>.thenByDescending(comparator:Comparator<in K>,crossinline selector:(T)->K):Comparator<T> =
    then(compareByDescending(comparator,selector))
public inline fun <T> Comparator<T>.thenComparator(crossinline comparison:(T,T)->Int):Comparator<T> =
    then(Comparator {a,b -> comparison(a,b)})
public inline infix fun <T> Comparator<T>.thenDescending(comparator:Comparator<in T>):Comparator<T> =
    then(Comparator {a,b -> comparator.compare(b,a)})
