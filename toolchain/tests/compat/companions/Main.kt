private var started = 0
class Catalog {
    companion object {
        init { started++ }
        fun key() = "ok"
    }
}
enum class Part { HEADER, BODY; companion object }
interface Factory { companion object Id }
private val Part.Companion.last get() = Part.BODY
private fun Factory.Id.answer(): Int = 42
private fun read(c: Catalog.Companion) = c.key()

fun main() {
    println(started)
    val catalog = Catalog
    println(started)
    println(read(catalog))
    println(catalog === Catalog.Companion)
    println(started)
    println(Part.last)
    val id = Factory
    println(id === Factory.Id)
    println(id.answer())
}
