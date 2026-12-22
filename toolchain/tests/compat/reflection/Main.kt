import kotlin.reflect.*

class Widget(val n:Int)
fun name(type:KClass<*>):String? = type.qualifiedName
inline fun <reified T> token() = typeOf<T>()

fun main(){
    val kind=Widget::class
    val item=Widget(9)
    val erased:Any=item
    println(name(kind))
    println(name(String::class))
    println(Int::class.simpleName)
    println(erased::class.qualifiedName)
    println(erased::class == kind)
    println(kind.isInstance(item))
    println(kind.isInstance(42))
    println(kind.isInstance(null))
    println(kind.cast(erased).n)
    println(kind.safeCast("hi")?.n)
    println(Int::class.safeCast(42))
    println(Int::class.safeCast(42L))
    println(String::class.cast("abc"))
    try {println(String::class.cast(33))} catch(e:ClassCastException){println("bad cast")}
    val t=token<Map<String,List<Int?>>?>()
    println(t.isMarkedNullable)
    println(t.arguments.size)
    println(t.arguments[0].type?.classifier == String::class)
    println(t.arguments[1].type?.arguments?.first()?.type?.isMarkedNullable)
    println(t.arguments[1].variance)
    println(t==typeOf<Map<String,List<Int?>>?>())
    println(typeOf<List<*>>().arguments.first() == KTypeProjection.STAR)
    println(KTypeProjection.covariant(typeOf<String>()).variance)
    println(KTypeProjection.contravariant(typeOf<String>()).type?.classifier == String::class)
}
