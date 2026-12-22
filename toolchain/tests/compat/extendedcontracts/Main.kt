@file:OptIn(kotlin.contracts.ExperimentalContracts::class, kotlin.contracts.ExperimentalExtendedContracts::class)
import kotlin.contracts.*

private inline fun <T> T.record(action: (T) -> Unit): T {
    contract {
        callsInPlace(action, InvocationKind.EXACTLY_ONCE)
        returnsParameter(this@record)
    }
    action(this)
    return this
}

private inline fun <R> choose(flag: Boolean, first: () -> R, second: () -> R): R {
    contract {
        callsInPlace(first, InvocationKind.AT_MOST_ONCE)
        callsInPlace(second, InvocationKind.AT_MOST_ONCE)
        returnsResultOf(first)
        returnsResultOf(second)
    }
    return if (flag) first() else second()
}

private inline fun visit(matches: Boolean, action: () -> Unit) {
    contract {
        callsInPlace(action, InvocationKind.AT_MOST_ONCE)
        matches holdsIn action
    }
    if (matches) action()
}

private fun text(value: Any?): String? {
    contract {
        (value is String) implies returnsNotNull()
        returnsNotNull() implies (value is String)
    }
    return value as? String
}

private inline fun preview(block: () -> Unit) {
    contract { callsInPlace(block, InvocationKind.AT_LEAST_ONCE) }
    block()
    block()
}

private inline fun maybe(flag: Boolean, block: () -> Unit) {
    contract { callsInPlace(block, InvocationKind.UNKNOWN) }
    if (flag) block()
}

private fun inspect(value: Any?) {
    visit(value is String) { println(value.length) }
    val found = text(value)
    if (found != null) println(value.uppercase())
}

fun main() {
    val items = mutableListOf<String>()
    val assigned: Int
    val result = items.record { assigned = 2; it.add("a") }
    println(result === items)
    println(assigned)
    preview { items.add("b") }
    maybe(false) { items.clear() }
    println(choose(true, { items.joinToString() }, { "wrong" }))
    inspect("hello")
    inspect(null)
    println(InvocationKind.entries.map { it.name + "=" + it.ordinal })
    println(enumValueOf<InvocationKind>("EXACTLY_ONCE") == InvocationKind.EXACTLY_ONCE)
    println((InvocationKind.UNKNOWN as Any)::class == InvocationKind::class)
}
