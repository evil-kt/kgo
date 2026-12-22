@file:OptIn(kotlin.ExperimentalMultiplatform::class, kotlin.ExperimentalVersionOverloading::class, kotlin.ExperimentalSubclassOptIn::class)
import kotlin.annotation.*
import kotlin.reflect.*
import kotlin.concurrent.Volatile

private annotation class Step(val order: Int, val names: Array<String> = ["go", "kotlin"])
private annotation class Route(
    val path: String,
    val step: Step = Step(1),
    val active: Boolean = true,
    val type: KClass<*> = String::class,
    val note: String = ""
)
private annotation class Items(vararg val entries: Route)
private annotation class Codes(val ids: IntArray)
private annotation class Flag
private annotation class OtherFlag

private fun repeated(): Route {
    val number = 2
    return Route("/items", Step(number, arrayOf("a", "b")), note = "test")
}

private fun inspect(value: Any) {
    println(listOf(value is Annotation, value is Route, value is Items, value is Flag, value is OtherFlag))
    println(listOf(Annotation::class.isInstance(value), Route::class.isInstance(value), Flag::class.isInstance(value)))
    println((value as? Route)?.path)
    println((value as? Flag) != null)
    println(Items::class.safeCast(value)?.entries?.size)
}

fun main() {
    val first = repeated()
    val second = repeated()
    val other = Route("/other")
    println(first.path)
    println(first.step.order)
    println(first.step.names.joinToString())
    println(other.step.names.joinToString())
    println(first.active)
    println(first.type == String::class)
    println(first.note)
    println(listOf(first == second, first !== second, first.hashCode() == second.hashCode(), first != other))
    println(listOf(Flag() == Flag(), (Flag() as Annotation) != OtherFlag()))
    val bundle = Items(first, other)
    println(bundle.entries[1].path)
    println(bundle == Items(first, other))
    val ids = intArrayOf(2, 4, 5)
    val codes = Codes(ids)
    println(codes.ids.contentToString())
    println(codes == Codes(intArrayOf(2, 4, 5)))
    println(codes != Codes(intArrayOf(2, 4, 6)))
    println(codes.hashCode() == Codes(ids.copyOf()).hashCode())
    val input = arrayOf("first", "second")
    val original = Step(9, input)
    val exposed = original.names
    println(listOf(input === exposed, exposed === original.names))
    input[0] = "changed"
    println(original.names.toList())
    exposed[1] = "last"
    println(original.names.toList())
    println(original.hashCode())
    println(codes.hashCode())
    println(Flag().toString().substringAfterLast('.'))
    println(original.toString().substringAfterLast('.'))
    println(Deprecated("old").message)
    inspect(first)
    inspect(bundle)
    inspect(Flag())
    inspect("other")
    val ref: Annotation = first
    println(ref::class == Route::class)
    println(Route::class.cast(ref) === first)
    val dep = Deprecated("old", ReplaceWith("new()", "pkg.new"), DeprecationLevel.WARNING)
    println(dep.message)
    println(dep.replaceWith.expression)
    println(dep.replaceWith.imports.joinToString())
    println(dep.level)
    println(Deprecated("old").replaceWith.expression)
    println(Deprecated("old") == Deprecated("old"))
    println(DeprecatedSinceKotlin(errorSince = "2.3").errorSince)
    println(Suppress("A", "B").names.toList())
    println(ParameterName("p").name)
    println(SinceKotlin("2.2").version)
    println(kotlin.annotation.Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION).allowedTargets.toList())
    println(kotlin.annotation.Retention().value)
    println(Throws(IllegalStateException::class).exceptionClasses.single() == IllegalStateException::class)
    println(Volatile() == Volatile())
    println(ContextFunctionTypeParams(2).count)
    println(kotlin.IntroducedAt("2.5").version)
    println(kotlin.EqualityBound(String::class).bound == String::class)
}
