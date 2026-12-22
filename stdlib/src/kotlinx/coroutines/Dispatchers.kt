@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY", "NON_ABSTRACT_FUNCTION_WITH_NO_BODY")
package kotlinx.coroutines

import gokotlin.internal.GoIntrinsic

/** Dispatcher provided by the platform's main event loop. */
public abstract class MainCoroutineDispatcher : CoroutineDispatcher() {
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.ImmediateDispatcher(\$0)")
    public abstract val immediate: MainCoroutineDispatcher

    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.MainLimited(\$0, \$1)")
    public override fun limitedParallelism(parallelism: Int): CoroutineDispatcher

    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NamedLimitedDispatcher(\$0, \$1, \$2)")
    public override fun limitedParallelism(parallelism: Int, name: String?): CoroutineDispatcher
}

public abstract class CloseableCoroutineDispatcher : CoroutineDispatcher(), AutoCloseable {
    @GoIntrinsic("\$0.Close()", statement = true)
    public abstract override fun close()
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.MainScope()")
public fun MainScope(): CoroutineScope

@DelicateCoroutinesApi
@ExperimentalCoroutinesApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewFixedDispatcher(1, \$0)")
public fun newSingleThreadContext(name: String): CloseableCoroutineDispatcher

@DelicateCoroutinesApi
@ExperimentalCoroutinesApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewFixedDispatcher(\$0, \$1)")
public fun newFixedThreadPoolContext(nThreads: Int, name: String): CloseableCoroutineDispatcher

public suspend inline operator fun <T> CoroutineDispatcher.invoke(
    noinline block: suspend CoroutineScope.() -> T
): T = withContext(this, block)
