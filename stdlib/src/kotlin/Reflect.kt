// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY","NON_ABSTRACT_FUNCTION_WITH_NO_BODY","MUST_BE_INITIALIZED_OR_BE_ABSTRACT","MUST_BE_INITIALIZED")
package kotlin.reflect

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime

@GoRuntime("KProperty",pointer=false)
public interface KCallable<out R> {
    @get:GoIntrinsic("\$0.Name()")
    public val name:String
}
public interface KFunction<out R> : KCallable<R>, kotlin.Function<R>
@GoRuntime("KProperty",pointer=false)
public interface KProperty<out V> : KCallable<V>
@GoRuntime("KProperty",pointer=false)
public interface KMutableProperty<V> : KProperty<V>
@GoRuntime("Property0")
public interface KProperty0<out V>: KProperty<V>, () -> V {
    @GoIntrinsic("\$0.Get()")
    public fun get():V
    @GoIntrinsic("\$0.Get()")
    public override operator fun invoke():V
}
@GoRuntime("Property1")
public interface KProperty1<T,out V>: KProperty<V>, (T) -> V {
    @GoIntrinsic("\$0.Get(\$1)")
    public fun get(receiver:T):V
    @GoIntrinsic("\$0.Get(\$1)")
    public override operator fun invoke(receiver:T):V
}
@GoRuntime("Property2")
public interface KProperty2<D,E,out V>: KProperty<V>, (D,E) -> V {
    @GoIntrinsic("\$0.Get(\$1,\$2)")
    public fun get(receiver1:D,receiver2:E):V
    @GoIntrinsic("\$0.Get(\$1,\$2)")
    public override operator fun invoke(receiver1:D,receiver2:E):V
}
@GoRuntime("Property0")
public interface KMutableProperty0<V> : KProperty0<V>, KMutableProperty<V> {
    @GoIntrinsic("\$0.Set(\$1)")
    public fun set(value:V)
}
@GoRuntime("Property1")
public interface KMutableProperty1<T,V> : KProperty1<T,V>, KMutableProperty<V> {
    @GoIntrinsic("\$0.Set(\$1,\$2)")
    public fun set(receiver:T,value:V)
}
@GoRuntime("Property2")
public interface KMutableProperty2<D,E,V> : KProperty2<D,E,V>, KMutableProperty<V> {
    @GoIntrinsic("\$0.Set(\$1,\$2,\$3)")
    public fun set(receiver1:D,receiver2:E,value:V)
}
