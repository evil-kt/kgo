@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY","NON_MEMBER_FUNCTION_NO_BODY","MUST_BE_INITIALIZED_OR_BE_ABSTRACT","MUST_BE_INITIALIZED","NOTHING_TO_INLINE")
package kotlinx.coroutines.flow

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime
import kotlinx.coroutines.*

import kotlin.time.Duration

public enum class SharingCommand { START, STOP, STOP_AND_RESET_REPLAY_CACHE }

@GoRuntime("SharingPolicy")
public fun interface SharingStarted {
    @GoIntrinsic("\$0.Command(\$1)")
    public fun command(subscriptionCount: StateFlow<Int>): Flow<SharingCommand>

    public companion object {
        @get:GoIntrinsic("(`github.com/evil-kt/kgo/rt`.SharingEagerly)")
        public val Eagerly: SharingStarted
        @get:GoIntrinsic("(`github.com/evil-kt/kgo/rt`.SharingLazily)")
        public val Lazily: SharingStarted

        public inline fun WhileSubscribed(
            stopTimeoutMillis: Long = 0, replayExpirationMillis: Long = Long.MAX_VALUE
        ): SharingStarted = whilePolicy(stopTimeoutMillis, replayExpirationMillis) { subscribers ->
            subscribers.transformLatest<Int, SharingCommand> { count ->
                if (count > 0) emit(SharingCommand.START) else {
                    if (stopTimeoutMillis > 0) delay(stopTimeoutMillis)
                    if (replayExpirationMillis > 0) {
                        emit(SharingCommand.STOP)
                        delay(replayExpirationMillis)
                    }
                    emit(SharingCommand.STOP_AND_RESET_REPLAY_CACHE)
                }
            }.dropWhile { it != SharingCommand.START }.distinctUntilChanged()
        }
    }
}

public inline fun SharingStarted.Companion.WhileSubscribed(
    stopTimeout: Duration = Duration.ZERO, replayExpiration: Duration = Duration.INFINITE
): SharingStarted = WhileSubscribed(stopTimeout.inWholeMilliseconds, replayExpiration.inWholeMilliseconds)

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SharingWhileWithCommands(\$0,\$1,\$2)")
internal fun whilePolicy(
    stop: Long, expire: Long, command: (StateFlow<Int>) -> Flow<SharingCommand>
): SharingStarted

@PublishedApi
@GoIntrinsic("\$0.Mode")
internal fun sharingMode(policy: SharingStarted): Int

@PublishedApi
@GoRuntime("SharingConfig")
internal class SharingConfig<T> {
    @get:GoIntrinsic("\$0.Source")
    val source: Flow<T>
    @get:GoIntrinsic("\$0.Context")
    val context: kotlin.coroutines.CoroutineContext
    @get:GoIntrinsic("\$0.Extra")
    val extra: Int
    @get:GoIntrinsic("\$0.Overflow")
    val overflow: kotlinx.coroutines.channels.BufferOverflow
}

@PublishedApi
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ConfigureSharing(\$0,\$1)")
internal fun <T> Flow<T>.sharingConfig(replay: Int): SharingConfig<T>

@PublishedApi
internal inline fun <T> SharingConfig<T>.share(
    scope: CoroutineScope, started: SharingStarted, target: MutableSharedFlow<T>, crossinline reset: () -> Unit
) {
    val upstream = source
    when (sharingMode(started)) {
        0 -> scope.launch(context) { upstream.collect { target.emit(it) } }
        1 -> scope.launch(context, start = CoroutineStart.UNDISPATCHED) {
            target.subscriptionCount.first { it > 0 }
            upstream.collect { target.emit(it) }
        }
        else -> scope.launch(context, start = CoroutineStart.UNDISPATCHED) {
            started.command(target.subscriptionCount).distinctUntilChanged().collectLatest { command ->
                when (command) {
                    SharingCommand.START -> upstream.collect { target.emit(it) }
                    SharingCommand.STOP -> Unit
                    SharingCommand.STOP_AND_RESET_REPLAY_CACHE -> reset()
                }
            }
        }
    }
}

public inline fun <T> Flow<T>.shareIn(
    scope:CoroutineScope, started:SharingStarted, replay:Int=0
): SharedFlow<T> {
    val config = sharingConfig(replay)
    val result = MutableSharedFlow<T>(replay, config.extra, config.overflow)
    config.share(scope,started,result) { result.resetReplayCache() }
    return result.asSharedFlow()
}
public inline fun <T> Flow<T>.stateIn(
    scope:CoroutineScope, started:SharingStarted, initialValue:T
): StateFlow<T> {
    val result=MutableStateFlow(initialValue)
    sharingConfig(1).share(scope,started,result) { result.value=initialValue }
    return result.asStateFlow()
}
public suspend inline fun <T> Flow<T>.stateIn(scope:CoroutineScope): StateFlow<T> {
    val first=CompletableDeferred<StateFlow<T>>()
    val config = sharingConfig(1)
    val source = config.source
    val worker = scope.launch(config.context) {
        var current:MutableStateFlow<T>? = null
        try {
            source.collect { v ->
                val state=current
                if (state==null) {
                    val initial=MutableStateFlow(v)
                    current=initial
                    first.complete(initial.asStateFlow())
                } else state.value=v
            }
            if (current == null && !legacyCoroutineApi()) {
                first.completeExceptionally(NoSuchElementException("Flow is empty"))
            }
        } catch (failure: Throwable) {
            first.completeExceptionally(failure)
            throw failure
        }
    }
    worker.invokeOnCompletion { failure -> if(failure!=null)first.completeExceptionally(failure) }
    return first.await()
}
