@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY","NOTHING_TO_INLINE")
package kotlin.collections
import gokotlin.internal.GoIntrinsic

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortArrayWith(\$0,\$1,\$2,\$3)")
public fun <T> Array<out T>.sortWith(comparator:Comparator<in T>, fromIndex:Int = 0, toIndex:Int = size)
public inline fun <T> Array<out T>.sortWith(comparator:Comparator<in T>) {
    sortWith(comparator,0,size)
}
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SortedArrayWith(\$0,\$1)")
public fun <T> Array<out T>.sortedArrayWith(comparator:Comparator<in T>):Array<out T>
public inline fun <T,R:Comparable<R>> Array<out T>.sortBy(crossinline selector:(T)->R?) {
    sortWith(compareBy<T>{selector(it)})
}
public inline fun <T,R:Comparable<R>> Array<out T>.sortByDescending(crossinline selector:(T)->R?) {
    sortWith(compareByDescending<T>{selector(it)})
}
