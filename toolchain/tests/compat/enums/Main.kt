import kotlin.enums.enumEntries
import kotlin.time.DurationUnit
enum class Weather { Sun, Fog, Snow }
inline fun <reified T:Enum<T>> options() = enumEntries<T>().toList()
fun main(){
    println(enumValues<Weather>().toList())
    println(options<Weather>())
    val copy=enumValues<Weather>()
    copy[0]=Weather.Snow
    println(enumEntries<Weather>().first())
    println(enumValueOf<Weather>("Fog"))
    try {enumValueOf<Weather>("rain")} catch(e:IllegalArgumentException){ println("bad") }
    println(enumValues<DurationUnit>().size)
    println(enumValueOf<DurationUnit>("SECONDS"))
    println(enumEntries<LazyThreadSafetyMode>().toList())
}
