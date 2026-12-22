// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package kotlin.contracts

// These symbols describe facts consumed by FIR. The contract block itself
// disappears before executable IR, including for the extended effects.
@RequiresOptIn
public annotation class ExperimentalContracts
@RequiresOptIn
public annotation class ExperimentalExtendedContracts

public enum class InvocationKind { AT_MOST_ONCE, AT_LEAST_ONCE, EXACTLY_ONCE, UNKNOWN }
public interface Effect
public interface ConditionalEffect : Effect
public interface SimpleEffect : Effect {
    public infix fun implies(booleanExpression:Boolean):ConditionalEffect
}
public interface Returns:SimpleEffect
public interface ReturnsNotNull:SimpleEffect
public interface CallsInPlace:Effect
public interface HoldsIn:Effect

public interface ContractBuilder {
    public fun returns(): Returns
    public fun returns(value:Any?):Returns
    public fun returnsNotNull():ReturnsNotNull
    public fun <R> callsInPlace(lambda:Function<R>, kind:InvocationKind=InvocationKind.UNKNOWN):CallsInPlace
    public infix fun Boolean.implies(value:ReturnsNotNull)
    public infix fun <R> Boolean.holdsIn(lambda:Function<R>):HoldsIn
    public fun <R> returnsResultOf(lambda:Function<R>)
    public fun <R> returnsParameter(value:R)
}

public inline fun contract(builder:ContractBuilder.()->Unit) {}
