import kotlin.coroutines.*
import kotlin.coroutines.intrinsics.*

fun main() {
    val number = Continuation<Int>(EmptyCoroutineContext) { result -> println("value " + result.getOrThrow()) }
    val done = Continuation<Unit>(EmptyCoroutineContext) { result ->
        result.getOrThrow()
        println("finished")
    }
    val measure: suspend String.() -> Int = { length + 1 }
    val notify: suspend String.() -> Unit = { println(uppercase()) }
    val withUnit: suspend Unit.() -> Int = { 99 }
    measure.startCoroutine<String, Int>("one", number)
    notify.startCoroutine<String, Unit>("two", done)
    withUnit.startCoroutine<Unit, Int>(Unit, number)
    measure.createCoroutine<String, Int>("three", number).resume(Unit)
    notify.createCoroutine<String, Unit>("four", done).resume(Unit)
    measure.createCoroutineUnintercepted<String, Int>("five", number).resume(Unit)
    notify.createCoroutineUnintercepted<String, Unit>("six", done).resume(Unit)
    println(measure.startCoroutineUninterceptedOrReturn<String, Int>("seven", number))
    println(notify.startCoroutineUninterceptedOrReturn<String, Unit>("eight", done) === Unit)
}
