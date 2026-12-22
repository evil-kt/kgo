interface Shape { val name:String }
class Circle(override val name:String):Shape
fun main() {
    val storage=arrayOf(Circle("a"),Circle("b"))
    val items:Array<out Shape> = storage
    val view=items.asList()
    val copy=items.toList()
    val mutable=items.toMutableList()
    storage[0]=Circle("c")
    println(view.map{it.name})
    println(copy.map{it.name})
    println(mutable.map{it.name})
    items.forEach { println(it.name) }
    val inline:Array<out Shape> = arrayOf(Circle("x"), Circle("y"))
    println(inline.map { it.name })
    val text=inline.asList()
    println(text[0].name)
    println(text.last().name)
}
