@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY", "UNUSED_PARAMETER")
package kotlin.coroutines

import gokotlin.internal.GoIntrinsic

/** An alternative lookup key for a more specific context element. */
public abstract class AbstractCoroutineContextKey<B : CoroutineContext.Element, E : B>(
    baseKey: CoroutineContext.Key<B>,
    safeCast: (element: CoroutineContext.Element) -> E?
) : CoroutineContext.Key<E>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.PolymorphicElement[\$T0](\$0, \$1)")
public fun <E : CoroutineContext.Element> CoroutineContext.Element.getPolymorphicElement(
    key: CoroutineContext.Key<E>
): E?

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.MinusPolymorphicKey(\$0, \$1)")
public fun CoroutineContext.Element.minusPolymorphicKey(
    key: CoroutineContext.Key<*>
): CoroutineContext
