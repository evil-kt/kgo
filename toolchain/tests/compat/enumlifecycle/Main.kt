import kotlin.enums.enumEntries

private val events = mutableListOf<String>()

private fun record(label: String): Int {
    events.add(label)
    return events.size
}

private enum class Batch(val identity: Int) {
    SMALL(record("arg-small")),
    LARGE(record("arg-large")) {
        override fun label() = "big-$identity"
    };

    val first = record("first-$identity")
    init { record("init-$first") }
    val second = record("second-$identity")

    open fun label() = "$name-$second"
    companion object { val ready = record("companion") }
}

private enum class DeferredInit {
    ACTIVE;
    init { record("deferred") }
}

private enum class Broken {
    ERROR;
    init {
        record("broken")
        error("bad entry")
    }
}

private inline fun <reified T : Enum<T>> readEntries() = enumEntries<T>().map { it.name }

fun main() {
    println(events)
    println(Batch.ready)
    println(events)
    println(Batch.values().map { it.label() })
    println(Batch.valueOf("SMALL").identity)
    println(enumValueOf<Batch>("LARGE").second)
    println(readEntries<Batch>())
    println(events)
    println(readEntries<DeferredInit>())
    println(events)
    repeat(2) {
        try {
            println(Broken.ERROR)
        } catch (failure: Error) {
            println(failure::class.simpleName)
            if (it == 0) println(failure.cause?.message)
        }
    }
    println(events)
}
