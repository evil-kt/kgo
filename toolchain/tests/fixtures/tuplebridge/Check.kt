import values.*

fun verifyTuples(): Boolean {
    val direct = cached()
    val factory: Supplier = Factory
    check(factory.inherited() === direct)
    check(Factory.current() === direct)
    check(Factory().echo(direct) === direct)
    val catalog = Catalog()
    val contract: Supplier = catalog
    check(catalog.current() === direct && contract.inherited() === direct)
    check(catalog.guard(true) === cachedTriple())
    val function = ::cached
    check(direct === cached())
    check(direct === function())
    check(direct === checked(1))
    check(cachedTriple() === conditional(1))
    check(conditional(0) == null)
    check(choose("x", false) == null)
    val (text, n) = choose("x", true)!!
    check(text == "x" && n == 7)
    val (count, joined) = dimensions(arrayOf("a", "b"))
    check(count == 2 && joined == "a, b")
    try {
        checked(-2)
    } catch (failure: IllegalArgumentException) {
        return failure.message == "negative"
    }
    return false
}
