package bridge

import gokotlin.GoName

class RemoteFailure : RuntimeException("bridge")

@Throws(RemoteFailure::class)
@GoName("Exchange")
fun receiveHTTP(depth: Int): Int {
    if (depth == 0) throw RemoteFailure()
    return receiveHTTP(depth - 1)
}

class Entity {
    @Throws(RemoteFailure::class)
    fun manage(): Int {
        throw RemoteFailure()
    }
}

fun URL() {
    throw RemoteFailure()
}

open class RemoteParent(message: String) : RuntimeException(message)
