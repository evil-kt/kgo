@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED")
package kotlinx.coroutines.internal

import gokotlin.internal.GoIntrinsic
import kotlinx.coroutines.CoroutineScope
import kotlin.coroutines.CoroutineContext
import gokotlin.internal.GoRuntime

/** A failed onUndeliveredElement callback keeps the original cause. */
internal class UndeliveredElementException : RuntimeException {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewUndeliveredElementException(\$0, \$1)")
    internal constructor(message: String, cause: Throwable) : super(message, cause)
}

/** Unlike the public factory, this view never inserts a default Job. */
@GoRuntime("Scope")
internal class ContextScope : CoroutineScope {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ContextScope(\$0)")
    internal constructor(context: CoroutineContext)
    @get:GoIntrinsic("\$0.Context()")
    override val coroutineContext: CoroutineContext
}
