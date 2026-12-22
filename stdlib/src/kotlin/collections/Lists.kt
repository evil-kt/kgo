@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY","NON_MEMBER_FUNCTION_NO_BODY","NOTHING_TO_INLINE")
package kotlin.collections

import kotlin.contracts.*
import gokotlin.internal.GoIntrinsic
import kotlin.random.Random

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Shuffled(\$0, \$1)")
public fun <T> List<T>.shuffled(random:Random): List<T>
public inline fun <T> List<T>.shuffled(): List<T> = shuffled(Random.Default)
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.RandomItem(\$0, \$1)")
public fun <T> List<T>.random(random:Random): T
public inline fun <T> List<T>.random(): T = random(Random.Default)
public inline fun <T> List<T>.randomOrNull(): T? = if (isEmpty()) null else random()
public inline fun <T> List<T>.randomOrNull(random:Random): T? = if (isEmpty()) null else random(random)
public inline operator fun <T> List<T>.component1():T = this[0]
public inline operator fun <T> List<T>.component2():T = this[1]
public inline operator fun <T> List<T>.component3():T = this[2]
public inline operator fun <T> List<T>.component4():T = this[3]
public inline operator fun <T> List<T>.component5():T = this[4]
public inline fun <T> List<T>.elementAt(index:Int):T = this[index]
public inline fun <T> List<T>.elementAtOrNull(index:Int):T? = getOrNull(index)
public inline fun <T> List<T>.elementAtOrElse(index:Int, defaultValue:(Int)->T):T {
    contract { callsInPlace(defaultValue, InvocationKind.AT_MOST_ONCE) }
    return getOrElse(index,defaultValue)
}
public inline fun <T> List<T>.getOrElse(index:Int, defaultValue:(Int)->T):T {
    contract { callsInPlace(defaultValue, InvocationKind.AT_MOST_ONCE) }
    return if(index>=0 && index<size) this[index] else defaultValue(index)
}

public inline fun <T> List<T>.indexOfLast(predicate:(T)->Boolean):Int {
    for (i in size-1 downTo 0) if(predicate(this[i])) return i
    return -1
}
public inline fun <T> List<T>.findLast(predicate:(T)->Boolean):T? = lastOrNull(predicate)
public inline fun <T> List<T>.singleOrNull():T? = if(size==1) this[0] else null
public inline fun <T> List<T>.takeLastWhile(predicate:(T)->Boolean):List<T> =
    drop(indexOfLast { !predicate(it) }+1)
public inline fun <T> List<T>.dropLastWhile(predicate:(T)->Boolean):List<T> =
    take(indexOfLast { !predicate(it) }+1)
public inline fun <T,R> List<T>.foldRight(initial:R, operation:(T,R)->R):R {
    var result=initial
    for(i in size-1 downTo 0)result=operation(this[i],result)
    return result
}
public inline fun <T,R> List<T>.foldRightIndexed(initial:R, operation:(Int,T,R)->R):R {
    var result=initial
    for(i in size-1 downTo 0)result=operation(i,this[i],result)
    return result
}
public inline fun <S, T:S> List<T>.reduceRightIndexed(operation:(Int,T,S)->S):S {
    if(isEmpty()) throw UnsupportedOperationException("Empty list can't be reduced.")
    var result:S=this[size-1]
    for(i in size-2 downTo 0) result=operation(i,this[i],result)
    return result
}
public inline fun <S,T:S> List<T>.reduceRight(operation:(T,S)->S):S =
    reduceRightIndexed<S,T> { _,v,acc -> operation(v,acc) }
public inline fun <S,T:S> List<T>.reduceRightOrNull(operation:(T,S)->S):S? =
    if(isEmpty()) null else reduceRight(operation)
public inline fun <S,T:S> List<T>.reduceRightIndexedOrNull(operation:(Int,T,S)->S):S? =
    if(isEmpty()) null else reduceRightIndexed(operation)

public inline fun <T> List<T>.binarySearch(fromIndex:Int=0,toIndex:Int=size,comparison:(T)->Int):Int {
    if(fromIndex>toIndex)throw IllegalArgumentException()
    if(fromIndex<0||toIndex>size)throw IndexOutOfBoundsException()
    var low=fromIndex
    var high=toIndex-1
    while(low<=high){
        val mid=(low+high) ushr 1
        val order=comparison(this[mid])
        if(order<0)low=mid+1 else if(order>0)high=mid-1 else return mid
    }
    return -(low+1)
}
public inline fun <T:Comparable<T>> List<T?>.binarySearch(element:T?,fromIndex:Int=0,toIndex:Int=size):Int =
    binarySearch(fromIndex,toIndex) { compareValues(it,element) }
public inline fun <T> List<T>.binarySearch(element:T,comparator:Comparator<T>,fromIndex:Int=0,toIndex:Int=size):Int =
    binarySearch(fromIndex,toIndex) { comparator.compare(it,element) }
public inline fun <T,K:Comparable<K>> List<T>.binarySearchBy(key:K?,fromIndex:Int=0,toIndex:Int=size, selector:(T)->K?):Int =
    binarySearch(fromIndex,toIndex) { compareValues(selector(it),key) }

public inline fun <T> List<T>.slice(indices:Iterable<Int>):List<T> = indices.map { this[it] }
public inline fun <T> MutableList<T>.removeFirst():T {
    if(isEmpty())throw NoSuchElementException("List is empty.")
    return removeAt(0)
}
public inline fun <T> MutableList<T>.removeLast():T {
    if(isEmpty())throw NoSuchElementException("List is empty.")
    return removeAt(size-1)
}
public inline fun <T> MutableList<T>.removeLastOrNull():T? = if(isEmpty())null else removeAt(size-1)
public inline fun <T> MutableList<T>.removeFirstOrNull():T? = if(isEmpty())null else removeAt(0)
public inline fun <T> MutableList<T>.fill(value:T) {for(i in 0 until size)this[i]=value}
public inline fun <T> MutableList<T>.removeAll(predicate:(T)->Boolean):Boolean {
    val original=size
    var keep=0
    for(i in 0 until original) {
        val v=this[i]
        if(!predicate(v)) { if(i!=keep)this[keep]=v;keep++ }
    }
    while(size>keep) removeAt(size-1)
    return keep!=original
}
public inline fun <T> MutableList<T>.retainAll(predicate:(T)->Boolean):Boolean = removeAll { !predicate(it) }
public inline fun <T> MutableList<T>.shuffle(random:Random) {
    for(i in size-1 downTo 1) {
        val j=random.nextInt(i+1)
        val v=this[i]
        this[i]=this[j]
        this[j]=v
    }
}
public inline fun <T> MutableList<T>.shuffle() { shuffle(Random.Default) }
public inline fun <T> MutableList<T>.reverse() {
    for (i in 0 until size/2) {
        val j=size-i-1
        val v=this[i]
        this[i]=this[j]
        this[j]=v
    }
}

@GoIntrinsic("\$0.AsReversed()")
public fun <T> List<T>.asReversed():List<T>
@GoIntrinsic("\$0.AsReversed()")
public fun <T> MutableList<T>.asReversed():MutableList<T>
@GoIntrinsic("\$0.SubList(\$1,\$2)")
public fun <T> MutableList<T>.subList(fromIndex:Int,toIndex:Int):MutableList<T>
