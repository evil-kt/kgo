class Steps(val n:Int) : Sequence<Int> {
    var opened = 0
    var visited = 0
    override fun iterator():Iterator<Int> {
        opened++
        return object:Iterator<Int> {
            private var index = 0
            override fun hasNext():Boolean = index < n
            override fun next():Int {
                if(!hasNext()) throw NoSuchElementException()
                visited++
                return ++index
            }
        }
    }
}
fun total(s:Sequence<Int>):Int = s.sum()
fun main() {
    val source = Steps(7)
    val lazy = source.map { it * 2 }.take(3)
    println(source.opened)
    println(lazy.toList())
    println(source.visited)
    println(total(source))
    val x:Sequence<Int> = source
    val wider: Sequence<Number> = x
    println(x === source)
    println(wider === x)
    println(wider == source)
    println(wider.hashCode() == source.hashCode())
    println(x.filter { it>4 }.toList())
    println(source.mapIndexed { i,v -> i*v }.take(2).toList())
    println(source.iterator().next())
    var sum = 0
    for (n in source) sum += n
    println(sum)
    println(source.opened)
    println(source.visited)
}
