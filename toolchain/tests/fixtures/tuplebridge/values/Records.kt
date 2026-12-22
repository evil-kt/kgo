package values

interface Supplier {
    fun current(): Pair<Int, String>
    fun inherited(): Pair<Int, String> = current()
}

class Catalog : Supplier {
    override fun current(): Pair<Int, String> = cached()
    fun maybe(present: Boolean): Pair<Int, String>? = if (present) current() else null
    @Throws(IllegalStateException::class)
    fun guard(present: Boolean): Triple<String, Int, Boolean> {
        check(present)
        return cachedTriple()
    }
}

open class Root {
    open fun current(): Pair<Int, String> = cached()
    fun viaRoot(): Pair<Int, String> = current()
}

class Actual : Root() {
    override fun current(): Pair<Int, String> = 18 to "child"
}

class Generic<T>(private val value: T) {
    fun read(): Pair<T, Int> = value to 3
}

class Factory {
    companion object : Supplier {
        override fun current(): Pair<Int, String> = cached()
        fun <T> stamp(value: T): Pair<T, Int> = value to 5
    }

    fun <T> echo(value: Pair<T, String>): Pair<T, String> = value
}
