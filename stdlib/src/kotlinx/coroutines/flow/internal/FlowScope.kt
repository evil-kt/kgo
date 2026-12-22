@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT")

package kotlinx.coroutines.flow.internal

import gokotlin.internal.GoIntrinsic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.FlowCollector

/** A scope in which ordinary child cancellations cancel the operator. */
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.FlowScope(ctx,\$0)", unitTarget = "`github.com/evil-kt/kgo/rt`.FlowScopeUnit(ctx,\$0)")
internal suspend fun <R> flowScope(@BuilderInference block: suspend CoroutineScope.() -> R): R

internal class ChildCancelledException : CancellationException {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewChildCancelledException()")
    internal constructor() : super("Child of the scoped flow was cancelled")
}

internal class AbortFlowException : CancellationException {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewAbortFlowException(\$0)")
    internal constructor(owner: Any) : super("Flow was aborted")
    @get:GoIntrinsic("\$0.AbortOwner()")
    internal val owner: Any
}

@get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.NopCollector")
internal val NopCollector: FlowCollector<Any?>
