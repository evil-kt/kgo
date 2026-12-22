// A constructor in Types.kt must supply its Kotlin name even while Go is
// still evaluating package variables in this file.
val earlyMessage = castMessage()

fun castMessage(): String {
    val value: Any = SourceItem()
    return try {
        (value as DestItem).toString()
    } catch (e: ClassCastException) {
        e.message ?: "missing message"
    }
}
