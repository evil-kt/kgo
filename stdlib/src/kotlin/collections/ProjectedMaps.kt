@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY", "EXTENSION_SHADOWED_BY_MEMBER")
package kotlin.collections

import gokotlin.internal.GoIntrinsic
import kotlin.internal.OnlyInputTypes

// A projected key can have a wider static type than the underlying map.
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ProjectedLookup[\$R](\$0, \$1, false)")
public operator fun <@OnlyInputTypes K, V> Map<out K, V>.get(key: K): V?

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ProjectedHas(\$0, \$1)")
public fun <@OnlyInputTypes K> Map<out K, *>.containsKey(key: K): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ProjectedLookup[\$R](\$0, \$1, true)")
public fun <@OnlyInputTypes K, V> MutableMap<out K, V>.remove(key: K): V?
