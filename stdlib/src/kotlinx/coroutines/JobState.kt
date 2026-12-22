package kotlinx.coroutines

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime

/** The listener list and its registrations are distinct from the value
 * carried by a Deferred. An instance of either is a valid user result. */
@GoRuntime("Incomplete", pointer = false)
internal interface Incomplete {
    @get:GoIntrinsic("\$0.IsActive()")
    val isActive: Boolean
    @get:GoIntrinsic("\$0.List()")
    val list: NodeList?
}

@GoRuntime("NodeList")
internal class NodeList private constructor()
