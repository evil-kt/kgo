// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY")

package kotlin.io

import gokotlin.internal.GoIntrinsic

@GoIntrinsic("fmt.Println")
public fun println(message: Any?)

@GoIntrinsic("fmt.Println")
public fun println()

@GoIntrinsic("fmt.Print")
public fun print(message: Any?)

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Readln()")
public fun readln():String
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ReadlnOrNull()")
public fun readlnOrNull():String?
