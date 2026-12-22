@file:Suppress("NOTHING_TO_INLINE")
package kotlin
import kotlin.reflect.*

public inline operator fun <V> KProperty0<V>.getValue(thisRef:Any?,property:KProperty<*>):V = get()
public inline operator fun <V> KMutableProperty0<V>.setValue(thisRef:Any?,property:KProperty<*>,value:V) { set(value) }
public inline operator fun <T,V> KProperty1<T,V>.getValue(thisRef:T,property:KProperty<*>):V = get(thisRef)
public inline operator fun <T,V> KMutableProperty1<T,V>.setValue(thisRef:T,property:KProperty<*>,value:V) { set(thisRef,value) }
