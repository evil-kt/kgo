package identity

class Token

fun sameToken(a: Token, b: Token): Boolean = a === b

interface Named {
    val label: String
}

open class Parent {
    open fun who(): String = "parent"
    fun call(): String = who()
    fun identity(): Parent = this
}

class Child(override val label: String) : Parent(), Named {
    override fun who(): String = label
}

class Counter(val id: Int, var score: Int) {
    fun increment() {
        score++
    }
}

data class User(val id: Int, var name: String)

fun sameUser(a: User, b: User): Boolean = a === b
fun equalUser(a: User, b: User): Boolean = a == b
fun duplicate(u: User): User = u.copy()
fun sameCounter(a: Counter, b: Counter): Boolean = a === b

class Ticket {
    var uses = 0
        private set

    fun use() {
        uses++
    }
}
