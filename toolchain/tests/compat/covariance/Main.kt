interface Identified { val id: Int }
class Item(override val id: Int) : Identified

fun callback(f:()->MutableList<Item>):()->Iterable<Identified> = f
fun observer(f:()->List<Item>):()->Collection<Identified> = f

fun main() {
    val items = mutableListOf(Item(1))
    val each = callback { items }
    val size = observer { items }
    val list:List<Identified> = items
    val asCollection:Collection<Identified> = items
    items.add(Item(7))
    println(each().map { it.id })
    println(size().size)
    println(list.last().id)
    println(asCollection.size)
    val first:Item? = null
    val rest:List<Item?> = listOf(first, Item(2))
    val result = mutableListOf<Identified?>()
    println(result.addAll(rest))
    println(result.size)
    println(result.first()==null)
    println(result.last()?.id)
    val fallback:Collection<Item?> = rest
    result.addAll(fallback)
    println(result.map { it?.id })
}
