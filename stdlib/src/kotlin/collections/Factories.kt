@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY","NON_MEMBER_FUNCTION_NO_BODY","NOTHING_TO_INLINE")
package kotlin.collections

import kotlin.contracts.*

public inline fun <K,V> linkedMapOf(vararg pairs:Pair<K,V>):LinkedHashMap<K,V> {
    val map = LinkedHashMap<K,V>()
    for(p in pairs) map[p.first]=p.second
    return map
}
public inline fun <K,V> hashMapOf(vararg pairs:Pair<K,V>):HashMap<K,V> {
    val map = HashMap<K,V>()
    for(p in pairs) map[p.first]=p.second
    return map
}
public inline fun <E> linkedSetOf(vararg elements:E):LinkedHashSet<E>{
    val set=LinkedHashSet<E>()
    for(e in elements)set.add(e)
    return set
}
public inline fun <T:Any> setOfNotNull(vararg elements:T?):Set<T>{
    val set=mutableSetOf<T>()
    for(e in elements) if(e!=null)set.add(e)
    return set
}
public inline fun <T:Any> listOfNotNull(vararg elements:T?):List<T>{
    val result=mutableListOf<T>()
    for(e in elements)if(e!=null)result.add(e)
    return result
}
public inline fun <T> buildSet(builderAction:MutableSet<T>.()->Unit):Set<T>{
    contract { callsInPlace(builderAction, InvocationKind.EXACTLY_ONCE) }
    val set=startBuilding(mutableSetOf<T>())
    set.builderAction()
    return finishBuilding(set)
}
public inline fun <T> buildSet(capacity:Int,builderAction:MutableSet<T>.()->Unit):Set<T>{
    contract { callsInPlace(builderAction, InvocationKind.EXACTLY_ONCE) }
    require(capacity>=0)
    return buildSet(builderAction)
}
public inline fun <T> buildList(capacity:Int,builderAction:MutableList<T>.()->Unit):List<T>{
    contract { callsInPlace(builderAction, InvocationKind.EXACTLY_ONCE) }
    require(capacity>=0)
    val result=startBuilding(ArrayList<T>(capacity))
    result.builderAction()
    return finishBuilding(result)
}
public inline fun <K,V> buildMap(capacity:Int,builderAction:MutableMap<K,V>.()->Unit):Map<K,V>{
    contract { callsInPlace(builderAction, InvocationKind.EXACTLY_ONCE) }
    require(capacity>=0)
    return buildMap(builderAction)
}
public inline fun <E> Collection<E>?.isNullOrEmpty():Boolean {
    contract { returns(false) implies (this@isNullOrEmpty != null) }
    return this==null || this.isEmpty()
}
public inline fun <K,V> Map<out K,V>?.isNullOrEmpty():Boolean {
    contract { returns(false) implies (this@isNullOrEmpty != null) }
    return this==null || this.isEmpty()
}
public inline fun <T> List<T>?.orEmpty():List<T> = this ?: emptyList()
public inline fun <T> Set<T>?.orEmpty():Set<T> = this ?: emptySet()
public inline fun <K,V> Map<K,V>?.orEmpty():Map<K,V> = this ?: emptyMap()
public inline fun <T> Collection<T>?.orEmpty():Collection<T> = this ?: emptyList()
public inline fun <reified T> Array<out T>?.orEmpty():Array<out T> =
    this ?: emptyArray<T>()
