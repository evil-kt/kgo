fun main() {
    val a = Any()
    val b = Any()
    val same:Any? = a
    println(a === b)
    println(a === same)
    println(a == b)
    println(a == same)
    println(a.hashCode() == same.hashCode())
    println(a::class == Any::class)
    println(a::class.simpleName)
    val m = mutableMapOf(a to 1, b to 2)
    println(m[a])
    println(m[b])
    println(m.size)
    val keys = List(2000) { Any() }
    println(keys.toSet().size)
}
