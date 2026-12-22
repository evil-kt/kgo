@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "NOTHING_TO_INLINE")

package kotlinx.coroutines.selects

import kotlin.contracts.*

import gokotlin.internal.GoIntrinsic
import kotlin.time.Duration

public sealed interface SelectClause
public sealed interface SelectClause0 : SelectClause
public sealed interface SelectClause1<out Q> : SelectClause
public sealed interface SelectClause2<in P, out Q> : SelectClause

public interface SelectBuilder<in R> {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.SelectRegister0(\$0, \$1, \$2)")
    public operator fun SelectClause0.invoke(block: suspend () -> R)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.SelectRegister1(\$0, \$1, \$2)")
    public operator fun <Q> SelectClause1<Q>.invoke(block: suspend (Q) -> R)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.SelectRegister2(\$0, \$1, \$2, \$3)")
    public operator fun <P, Q> SelectClause2<P, Q>.invoke(param: P, block: suspend (Q) -> R)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.SelectRegister2(\$0, \$1, nil, \$2)")
    public operator fun <P, Q> SelectClause2<P?, Q>.invoke(block: suspend (Q) -> R)
}

/** Registers the clauses once and resumes only the winning clause on the caller's dispatcher. */
public suspend inline fun <R> select(@BuilderInference noinline builder: SelectBuilder<R>.() -> Unit): R {
    contract { callsInPlace(builder, InvocationKind.EXACTLY_ONCE) }
    return nativeSelect(builder)
}

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Select(ctx, false, \$0)")
internal suspend fun <R> nativeSelect(builder: SelectBuilder<R>.() -> Unit): R

public suspend inline fun <R> selectUnbiased(@BuilderInference noinline builder: SelectBuilder<R>.() -> Unit): R {
    contract { callsInPlace(builder, InvocationKind.EXACTLY_ONCE) }
    return nativeSelectUnbiased(builder)
}

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Select(ctx, true, \$0)")
internal suspend fun <R> nativeSelectUnbiased(builder: SelectBuilder<R>.() -> Unit): R

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SelectTimeout(\$0, \$1, \$2)")
public fun <R> SelectBuilder<R>.onTimeout(timeMillis: Long, block: suspend () -> R)

public inline fun <R> SelectBuilder<R>.onTimeout(timeout: Duration, noinline block: suspend () -> R) {
    onTimeout(timeout.delayMillis(), block)
}

public suspend inline fun whileSelect(noinline builder: SelectBuilder<Boolean>.() -> Unit) {
    while (select(builder)) { }
}

// Source compatibility for the former entry points; all configurations
// use the same atomic select reservation.
internal suspend inline fun <R> selectOld(@BuilderInference noinline builder: SelectBuilder<R>.() -> Unit): R =
    select(builder)
internal suspend inline fun <R> selectUnbiasedOld(@BuilderInference noinline builder: SelectBuilder<R>.() -> Unit): R =
    selectUnbiased(builder)
