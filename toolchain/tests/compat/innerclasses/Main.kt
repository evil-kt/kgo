class Owner(var value: String) {
    inner class Child(val suffix: String = "!") {
        val initial = this@Owner.value + suffix
        fun text(): String = value + suffix
        fun change(replacement: String): Owner {
            this@Owner.value = replacement
            return this@Owner
        }
        inner class Leaf {
            fun label(): String = this@Owner.value + this@Child.suffix
        }
    }
}

fun main() {
    var calls = 0
    val host = Owner("a")
    fun get(): Owner { calls++; return host }
    val c = get().Child("?")
    val other = Owner("b").Child()
    println(c.initial)
    println(c.text())
    println(c.change("c") === host)
    println(c.text())
    println(c.Leaf().label())
    println(other.text())
    println(calls)
}
