@file:Suppress("NOTHING_TO_INLINE")
package kotlin.sequences

public inline fun <T,R> Sequence<Pair<T,R>>.unzip():Pair<List<T>,List<R>>{
    val first=mutableListOf<T>()
    val second=mutableListOf<R>()
    for(pair in this){first.add(pair.first);second.add(pair.second)}
    return first to second
}
public inline fun <C:MutableCollection<in T>,T:Any> Sequence<T?>.filterNotNullTo(destination:C):C{
    for(v in this)if(v!=null)destination.add(v)
    return destination
}
public inline fun <reified R,C:MutableCollection<in R>> Sequence<*>.filterIsInstanceTo(destination:C):C{
    for(v in this) if(v is R)destination.add(v)
    return destination
}
