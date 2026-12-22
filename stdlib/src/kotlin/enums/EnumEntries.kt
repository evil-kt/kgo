// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY")
package kotlin.enums

import gokotlin.internal.GoIntrinsic

/**
 * The type of `Color.entries` (S3-04): a read-only list of the entries in ordinal order. The frontend synthesizes the property when this
 * class exists; the native backend shares one read-only list for each enum type.
 */
public interface EnumEntries<E : Enum<E>> : List<E>

public inline fun <reified T : Enum<T>> enumEntries():EnumEntries<T>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.EnumList(\$0())")
internal fun <E : Enum<E>> enumEntries(entriesProvider: () -> Array<E>): EnumEntries<E>

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.EnumList(\$0)")
internal fun <E : Enum<E>> enumEntries(entries: Array<E>): EnumEntries<E>
