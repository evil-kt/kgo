@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY", "NOTHING_TO_INLINE")
package kotlin.test

import gokotlin.internal.GoIntrinsic
import kotlin.contracts.*

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SameReference(\$0,\$1)")
internal fun sameTestReference(a: Any?, b: Any?): Boolean

public inline fun <T> assertSame(expected: T, actual: T, message: String? = null) {
    if (!sameTestReference(expected, actual)) fail(messagePrefix(message) + "Expected the same instance.")
}

public inline fun <T> assertNotSame(illegal: T, actual: T, message: String? = null) {
    if (sameTestReference(illegal, actual)) fail(messagePrefix(message) + "Expected distinct instances.")
}

public inline fun <reified T> assertIs(value: Any?, message: String? = null): T {
    contract { returns() implies (value is T) }
    if (value !is T) fail(messagePrefix(message) + "Value has an unexpected type.")
    return value
}

public inline fun <reified T> assertIsNot(value: Any?, message: String? = null) {
    contract { returns() implies (value !is T) }
    if (value is T) fail(messagePrefix(message) + "Value has the excluded type.")
}

public inline fun <T> expect(expected: T, block: () -> T) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    assertEquals(expected, block())
}

public inline fun <T> expect(expected: T, message: String?, block: () -> T) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    assertEquals(expected, block(), message)
}

public inline fun assertTrue(message: String? = null, block: () -> Boolean) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    assertTrue(block(), message)
}

public inline fun assertFalse(message: String? = null, block: () -> Boolean) {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    assertFalse(block(), message)
}

public inline fun <T : Any, R> assertNotNull(actual: T?, message: String? = null, block: (T) -> R): R {
    contract {
        callsInPlace(block, InvocationKind.EXACTLY_ONCE)
        returns() implies (actual != null)
    }
    return block(assertNotNull(actual, message))
}

public inline fun <T> assertContains(iterable: Iterable<T>, element: T, message: String? = null) {
    assertTrue(element in iterable, message ?: "Element is absent.")
}
public inline fun <K> assertContains(map: Map<K, *>, key: K, message: String? = null) {
    assertTrue(map.containsKey(key), message ?: "Key is absent.")
}
public inline fun assertContains(charSequence: CharSequence, char: Char, ignoreCase: Boolean = false, message: String? = null) {
    assertTrue(charSequence.contains(char, ignoreCase), message ?: "Character is absent.")
}
public inline fun assertContains(charSequence: CharSequence, other: CharSequence, ignoreCase: Boolean = false, message: String? = null) {
    assertTrue(charSequence.contains(other, ignoreCase), message ?: "Substring is absent.")
}

public inline fun <T : Throwable> assertFailsWith(
    exceptionClass: kotlin.reflect.KClass<T>,
    message: String? = null,
    block: () -> Any?
): T {
    contract { callsInPlace(block, InvocationKind.EXACTLY_ONCE) }
    val actual = assertFails(message, block)
    if (!exceptionClass.isInstance(actual)) {
        fail(messagePrefix(message) + "Unexpected exception: " + actual, actual)
    }
    @Suppress("UNCHECKED_CAST")
    return actual as T
}
