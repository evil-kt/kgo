import kotlin.reflect.*

private annotation class Path(val name: String)
private annotation class Code(val number: Int)
private enum class State { FIRST, SECOND }
private annotation class Event(
    val item: Path,
    val kind: State,
    val longValue: Long = 5L,
    val code: Char = 'a',
    val fraction: Double = 0.5,
    val amount: Short = 7
)

private fun describe(obj: Any?): String = when (obj) {
    is Path -> obj.name
    is Code -> obj.number.toString()
    is Event -> obj.kind.name + "/" + obj.item.name
    is Annotation -> "annotation"
    else -> "other"
}

private fun label(v: Any): String = when (v) {
    is IntRange -> "range"
    is IntProgression -> "progression"
    is ClosedRange<*> -> "closed"
    is OpenEndRange<*> -> "open"
    else -> "other"
}

fun main() {
    val path = Path("a")
    val event = Event(path, State.SECOND)
    val entries = listOf<Any?>(path, Code(7), event, Suppress("A"), null)
    println(entries.map { describe(it) })
    println(listOf<Any>(1..2, 1..2 step 1, "a".."b", "a"..<"b", 7).map { label(it) })
    println(event.item === path)
    println(event.kind)
    println(event.longValue)
    println(event.fraction)
    println(event.amount)
    println(event.code)
    println(Path::class == Code::class)
    val cast: Any = event
    println(Code::class.safeCast(cast))
    println((cast as Event).item)
    val values = linkedSetOf<Annotation>(path, Path("a"), Path("b"), Code(1), Code(1))
    println(values.size)
    println(values.contains(Path("b")))
    try {
        Code::class.cast(cast)
    } catch (_: ClassCastException) {
        println("rejected")
    }
}
