@file:OptIn(kotlin.ExperimentalSubclassOptIn::class)

@RequiresOptIn(message = "explicit usage", level = RequiresOptIn.Level.WARNING)
@Retention(AnnotationRetention.BINARY)
private annotation class LibraryFeature

@LibraryFeature
private fun gated() = 11

@SubclassOptInRequired(LibraryFeature::class)
private open class Gate(val number: Int)

@OptIn(LibraryFeature::class)
private class Child : Gate(gated())

@OptIn(LibraryFeature::class)
fun main() {
    val policy = DeprecatedSinceKotlin(warningSince = "1.5", errorSince = "2.3", hiddenSince = "2.4")
    println(listOf(policy.warningSince, policy.errorSince, policy.hiddenSince))
    println(Child().number)
    println(gated())
    val def = RequiresOptIn("explicit usage", RequiresOptIn.Level.ERROR)
    println(def.level)
    println(def.message)
    println(OptIn(Deprecated::class).markerClass.single() == Deprecated::class)
    println(SubclassOptInRequired(Deprecated::class).markerClass.single() == Deprecated::class)
}
