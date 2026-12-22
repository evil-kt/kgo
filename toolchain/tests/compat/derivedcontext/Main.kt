@file:OptIn(ExperimentalStdlibApi::class)
@file:Suppress("DEPRECATION")

import kotlin.coroutines.*

private abstract class Source : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<Source>
    override fun <E : CoroutineContext.Element> get(key: CoroutineContext.Key<E>): E? =
        getPolymorphicElement(key)
    override fun minusKey(key: CoroutineContext.Key<*>): CoroutineContext =
        minusPolymorphicKey(key)
}

private open class Tagged : Source() {
    companion object Key : AbstractCoroutineContextKey<Source, Tagged>(Source, { it as? Tagged })
}
private class Specialized : Tagged() {
    companion object Key : AbstractCoroutineContextKey<Tagged, Specialized>(Tagged, { it as? Specialized })
}
private class Unrelated : Source()

private interface Choice {
    fun <T> choose(a: T, b: T): T
}
private class Right : Choice {
    override fun <T> choose(a: T, b: T): T = b
}

private fun inspect(context: CoroutineContext) {
    println(context[Source] != null)
    println(context[Tagged] != null)
    println(context[Specialized] != null)
    println(context.minusKey(Tagged) == EmptyCoroutineContext)
}

fun main() {
    val right: Choice = Right()
    val child = Specialized()
    val other = Unrelated()
    inspect(child)
    inspect(other)
    val combined: CoroutineContext = right.choose<Source>(other, child)
    println(combined[Specialized] === child)
    println((combined + other)[Specialized] == null)
    println((other + combined)[Tagged] === child)
}
