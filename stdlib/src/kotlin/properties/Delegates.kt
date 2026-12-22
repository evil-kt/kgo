@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY","NON_ABSTRACT_FUNCTION_WITH_NO_BODY")
package kotlin.properties

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime
import kotlin.reflect.KProperty

@GoRuntime("ReadOnlyProperty",pointer=false)
public interface ReadOnlyProperty<in T,out V> {
    @GoIntrinsic("\$0.GetValue(\$1,\$2)")
    public operator fun getValue(thisRef:T,property:KProperty<*>):V
}
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ReadOnlyFunc[\$T0,\$T1](\$0)")
public fun <T,V> ReadOnlyProperty(block:(T,KProperty<*>)->V):ReadOnlyProperty<T,V>

@GoRuntime("ReadWriteProperty",pointer=false)
public interface ReadWriteProperty<in T,V> : ReadOnlyProperty<T,V> {
    @GoIntrinsic("\$0.GetValue(\$1,\$2)")
    public override operator fun getValue(thisRef:T,property:KProperty<*>):V
    @GoIntrinsic("\$0.SetValue(\$1,\$2,\$3)")
    public operator fun setValue(thisRef:T,property:KProperty<*>,value:V)
}

@GoRuntime("PropertyDelegateProvider",pointer=false)
public fun interface PropertyDelegateProvider<in T,out D> {
    @GoIntrinsic("\$0.ProvideDelegate(\$1,\$2)")
    public operator fun provideDelegate(thisRef:T, property:KProperty<*>):D
}
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.DelegateProviderFunc[\$T0,\$T1](\$0)")
public fun <T,D> PropertyDelegateProvider(block:(T,KProperty<*>)->D):PropertyDelegateProvider<T,D>

@GoRuntime("DelegateFactory",singleton="Delegates")
public object Delegates {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewUninitialized[\$T0]()")
    public fun <T:Any> notNull():ReadWriteProperty<Any?,T>
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewObservable[\$T0](\$1,nil,\$2)")
    public fun <T> observable(initialValue:T,onChange:(property:KProperty<*>,oldValue:T,newValue:T)->Unit):ReadWriteProperty<Any?,T>
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewObservable[\$T0](\$1,\$2,nil)")
    public fun <T> vetoable(initialValue:T,onChange:(property:KProperty<*>,oldValue:T,newValue:T)->Boolean):ReadWriteProperty<Any?,T>
}

@GoRuntime("ObservableProperty")
public abstract class ObservableProperty<V>(initialValue:V) : ReadWriteProperty<Any?,V> {
    protected open fun beforeChange(property:KProperty<*>,oldValue:V,newValue:V):Boolean = true
    protected open fun afterChange(property:KProperty<*>,oldValue:V,newValue:V) {}
    @GoIntrinsic("\$0.GetValue(\$1,\$2)")
    public override fun getValue(thisRef:Any?,property:KProperty<*>):V
    @GoIntrinsic("\$0.SetValue(\$1,\$2,\$3)")
    public override fun setValue(thisRef:Any?,property:KProperty<*>,value:V)
    @GoIntrinsic("\$0.String()")
    public override fun toString():String
}
