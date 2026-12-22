@file:Suppress("NOTHING_TO_INLINE","UNCHECKED_CAST")
package kotlin.collections
import kotlin.reflect.KProperty

public inline operator fun <V,V1:V> Map<in String,V>.getValue(thisRef:Any?,property:KProperty<*>):V1 =
    getValue(property.name) as V1
public inline operator fun <V,V1:V> MutableMap<in String,out V>.getValue(thisRef:Any?,property:KProperty<*>):V1 =
    getValue(property.name) as V1
public inline operator fun <V> MutableMap<in String,in V>.setValue(thisRef:Any?,property:KProperty<*>,value:V) {
    this[property.name]=value
}
