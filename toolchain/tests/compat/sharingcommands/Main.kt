import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.time.Duration.Companion.milliseconds

private class Immediately : SharingStarted {
    override fun command(subscriptionCount: StateFlow<Int>): Flow<SharingCommand> =
        flowOf(SharingCommand.START)
}

fun main() = runBlocking {
    val subscribers = MutableStateFlow(0)
    println(SharingStarted.Eagerly.command(subscribers).toList())
    val wait = async(start = CoroutineStart.UNDISPATCHED) {
        SharingStarted.Lazily.command(subscribers).first()
    }
    println(wait.isCompleted)
    subscribers.value = 1
    println(wait.await())
    val thenStop = SharingStarted.WhileSubscribed(replayExpirationMillis = 0)
    val commands = thenStop.command(subscribers).onEach { value ->
        if (value == SharingCommand.START) subscribers.value = 0
    }.take(2).toList()
    println(commands)
    val timed = SharingStarted.WhileSubscribed(2.milliseconds, 8.milliseconds)
    println(timed)
    println(timed == SharingStarted.WhileSubscribed(2, 8))
    println(runCatching { SharingStarted.WhileSubscribed(-1) }.isFailure)
    val custom = SharingStarted { flowOf(SharingCommand.STOP, SharingCommand.START) }
    println(custom.command(subscribers).toList())
    val scope = CoroutineScope(coroutineContext + SupervisorJob())
    val hot = flowOf(33).shareIn(scope, Immediately(), replay = 1)
    println(hot.first())
    val state = flowOf(42).stateIn(scope, custom, 0)
    println(state.first { it == 42 })
    scope.coroutineContext.job.cancelAndJoin()
}
