@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY")
package kotlin.collections

import gokotlin.internal.GoIntrinsic

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.StartBuilding(\$0)")
internal fun <B> startBuilding(value: B): B

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FinishBuilding(\$0)")
internal fun <B> finishBuilding(value: B): B
