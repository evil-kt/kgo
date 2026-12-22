import kotlin.enums.enumEntries
import kotlin.reflect.*

private enum class Paint {
    RED, GREEN, BLUE;
    override fun toString() = "color " + ordinal
}

private fun report(entry: Enum<*>) {
    println(entry.name)
    println(entry.ordinal)
    println(entry.toString())
    println(entry.equals(entry))
    println(entry.hashCode() == entry.hashCode())
}

private fun compare(first: Enum<Paint>, second: Paint) = first.compareTo(second)
private fun inspect(x: Any?) {
    println(x is Enum<*>)
    println(x is Enum<*>?)
    println(Enum::class.isInstance(x))
    println((x as? Enum<*>)?.name)
    if (x is Enum<*>) println(x.ordinal)
}

fun main() {
    report(Paint.RED)
    report(DeprecationLevel.HIDDEN)
    report(AnnotationRetention.RUNTIME)
    report(AnnotationTarget.PROPERTY_GETTER)
    println(compare(Paint.RED, Paint.BLUE))
    println(enumEntries<DeprecationLevel>().joinToString())
    println(AnnotationRetention.entries.joinToString { it.name })
    println(AnnotationTarget.entries.joinToString())
    println(AnnotationTarget.valueOf("TYPEALIAS").ordinal)
    println(RequiresOptIn.Level.WARNING)
    println(RequiresOptIn.Level.ERROR)
    println((Paint.BLUE as Any)::class == Paint::class)
    println((AnnotationTarget.PROPERTY as Any)::class == AnnotationTarget::class)
    inspect(null)
    inspect(2)
    inspect("RED")
    inspect(Paint.GREEN)
    inspect(LazyThreadSafetyMode.PUBLICATION)
    val text = "kotlin"
    val other: Any? = "kotlin"
    println(text.equals(other))
    println(text.toString())
}
