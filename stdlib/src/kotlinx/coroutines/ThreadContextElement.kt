package kotlinx.coroutines

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime
import kotlin.coroutines.CoroutineContext

/** Install state while the continuation executes. Restore the previous
 * state whenever control returns to the dispatcher. Callbacks on different
 * workers can overlap and must be thread-safe. */
@GoRuntime("ThreadContextElement", pointer = false)
public interface ThreadContextElement<S> : CoroutineContext.Element {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.UpdateThreadContext[\$R](\$0, \$1)")
    public fun updateThreadContext(context: CoroutineContext): S

    @GoIntrinsic("\$0.KgoRestoreThreadContext(\$1, \$2)", statement = true)
    public fun restoreThreadContext(context: CoroutineContext, oldState: S)
}

@ExperimentalCoroutinesApi
@DelicateCoroutinesApi
@GoRuntime("CopyableThreadContextElement", pointer = false)
public interface CopyableThreadContextElement<S> : ThreadContextElement<S> {
    @GoIntrinsic("\$0.KgoCopyForChild()")
    public fun copyForChild(): CopyableThreadContextElement<S>

    @GoIntrinsic("\$0.KgoMergeForChild(\$1)")
    public fun mergeForChild(overwritingElement: CoroutineContext.Element): CoroutineContext
}
