import diag.left.crash
import diag.left.classify
import gokotlin.GoName

class UserFailure(message: String) : IllegalStateException(message)

@GoName("NativeHandler")
fun handleRequest() {
    throw UserFailure("request")
}

class Worker<T>(val item: T) {
    @GoName("NativeMethod")
    fun loadURL() {
        handleRequest()
    }
}

fun climb(n: Int) {
    if (n == 0) Worker(15).loadURL()
    else climb(n - 1)
}

fun fetch(n: Int) {
    throw UserFailure("int")
}
fun fetch(n: String) {
    throw UserFailure("string")
}

class DataSource {
    var token: Int
        get() = throw UserFailure("getter")
        set(value) { throw UserFailure("setter") }
}

fun main() {
    try {
        climb(2)
    } catch (err: Throwable) {
        println(err.stackTraceToString())
    }
    try {
        crash(2)
    } catch (err: Throwable) {
        println(err.stackTraceToString())
    }
    try {
        fetch(2)
    } catch (err: Throwable) {
        println(err.stackTraceToString())
    }
    try {
        fetch("x")
    } catch (err: Throwable) {
        println(err.stackTraceToString())
    }
    val source = DataSource()
    try {
        println(source.token)
    } catch (err: Throwable) {
        println(err.stackTraceToString())
    }
    try {
        source.token = 17
    } catch (err: Throwable) {
        println(err.stackTraceToString())
    }
    classify()
    println(earlyMessage)
    println(castMessage())
    println(consumeMarker())
    try {
        println(bridge.receiveHTTP(1))
    } catch (err: Throwable) {
        println(err.stackTraceToString())
    }
    try {
        println(bridge.Entity().manage())
    } catch (err: Throwable) {
        println(err.stackTraceToString())
    }
    try {
        bridge.URL()
    } catch (err: Throwable) {
        println(err.stackTraceToString())
    }
    try {
        func143()
    } catch (err: Throwable) {
        println(err.stackTraceToString())
    }
    try {
        nestedFailure()
    } catch (err: Throwable) {
        println(err.stackTraceToString())
    }
}

private fun func143() {
    throw UserFailure("numeric name")
}

@GoName("WireBase")
class ChildError : bridge.RemoteParent("inherited")

fun nestedFailure() {
    throw ChildError()
}
