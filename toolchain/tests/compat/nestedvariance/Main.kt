interface NamedThing { val name:String }
class Label(override val name:String): NamedThing
class NamedIterator(private val name:String):Iterator<Label>{
    var available=true
    override fun hasNext()=available
    override fun next():Label { if(!available)throw NoSuchElementException();available=false;return Label(name) }
}

fun main(){
    val storage=mutableListOf(Label("a"))
    val readable:List<NamedThing> = storage
    val stream:Iterable<NamedThing> = storage
    println(storage===readable)
    println(stream===storage)
    println(storage===readable.subList(0,1))
    val nest=mutableListOf(storage)
    val lists: List<List<NamedThing>> = nest
    println(lists===nest)
    println(lists.first()===storage)
    storage.add(Label("b"))
    println(lists.first().map { it.name })
    nest.add(mutableListOf(Label("c")))
    println(lists.flatten().map { it.name })
    val data = listOf(NamedIterator("x"),NamedIterator("y"))
    val widened:List<Iterator<NamedThing>> = data
    println(widened.map { it.next().name })
    println(widened.first()===data.first())
}
