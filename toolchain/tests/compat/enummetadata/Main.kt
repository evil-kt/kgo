private val events = mutableListOf<String>()

private enum class Names {
    FIRST, SECOND;
    init { events.add("names") }
}

private enum class Ordinals {
    FIRST, SECOND;
    init { events.add("ordinals") }
}

private enum class Strings {
    FIRST, SECOND;
    init { events.add("strings") }
    override fun toString() = "custom"
}

private enum class Dynamic {
    FIRST, SECOND;
    init { events.add("dynamic") }
}

private fun label(value: Names) = value.name

fun main() {
    println(events)
    println(Names.FIRST.name)
    println(events)
    println(Ordinals.SECOND.ordinal)
    println(events)
    println(Strings.SECOND.name)
    println(events)
    println(Strings.SECOND.toString())
    println(events)
    val instance = Dynamic.SECOND
    println(instance.name)
    println(events)
    println(label(Names.SECOND))
    println(Ordinals.values().size)
    println(events)
}
