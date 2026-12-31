import go.demo.test.interop.api.*
import go.demo.test.interop.peer.person

class Local(private val base: Int) {
    fun text(): String = "local"
    fun add(n: Int): Int = base + n
    fun adjust(a: Int,b: Int) = a+b
    fun split(n: Int): Pair<Int,String> = (n+1) to "ok"
    fun part(n: Int): Pair<Int,GoError?> = (n+1) to null
}

class TextMethod {
    fun string(): String = "declared"
}

class KotlinText {
    override fun toString(): String = "override"
}

class DualText {
    @gokotlin.GoName("Plain")
    fun string(): String = "other"
    override fun toString(): String = "go"
}

fun increment(v: Int) = v+1

fun checkAliases() {
    val t = mapping()
    t["a"][0] = "changed"
    check(first(t) == "changed")
    val r = newRow()!!
    check(r.value == 1 && next(r) == null)
    r.value = 7
    check(plus(r, 35) == 42)
    check(name(valueRow()) == "record")
    check(getName(r) == "record")
    check(newBox()!!.item == 42)
}

fun checkInterfaces() {
    val storage = checkNotNull(store())
    storage.putOrThrow("answer", 42)
    check(storage.putResult("answer", 0).isFailure)
    val p = person()
    check(plus(p, 35) == 42 && getName(p) == "worker")
    check(again(p)!!.add(1) == 8)
    check(both(p) == 13 && direct(p) == 8)
    val c = Local(2)
    check(name(c) == "local" && plus(c,40) == 42)
    check(getName(c) == "local")
    check(combine(c,c) == 7 && combine(p,c) == 12 && combine(c,p) == 8)
    check(getName(asSibling(p)) == "worker")
    check(getName(asAnonymous(p)) == "worker")
    check(name(usingReader(p)) == "worker")
    check(again(c)!!.add(40) == 42)
    check(direct(c) == 3 && both(c) == 7)
    check(narrow(c,20,22) == 42)
    check(parts(c,41) == "42ok")
    check(failedOrThrow(c,41) == 42 && c.part(41).first == 42)
    check(empty(null))
    check(describe(TextMethod()) == "declared")
    check(describe(KotlinText()) == "override")
    check(describe(DualText()) == "go" && DualText().string() == "other")
}

fun checkFunctions() {
    val visitor: Visitor = { if (it == 42) null else sentinel }
    check(callVisitor(visitor))
    check(callVisitors(visitor, visitor))
    val offset = 2
    check(twice({ it+offset }, 38) == 42)
    val f: (Int)->Int = { it*2 }
    check(twice(f, 3) == 12)
    check(twice(::increment,40)==42)
    check(Owner().run(40) { it + offset } == 42)
    check(back { it+1 }!!.twice(40)==42)
    check(back(Scale { it+1 })!!(41)==42)
    check(!has(null) && absent()==null && back(null)==null)
    check(try { absent()!!; false } catch(e: NullPointerException) { true })
    check(many(7) == 7)
    check(many(41) { it+1 } == 42)
    check(many(20, { it+1 }, { it*2 }) == 42)
    check(collectOrThrow<Int> { (it*2) to null }.single()==42)
    check(collectOrThrow(Action<Int> { it to null }).single()==21)
    val (rows,error) = collect<Int> { it to sentinel }
    check(rows[0]==21 && error != null)
    check(check { sentinel })
    check(count { it+44 }==42)
    val pair = metrics { a, b -> (a+1u) to (b+1uL) }
    check(pair.first==2u && pair.second==3uL)
    check(format { prefix, words -> prefix+words.joinToString("") }=="pab")
    check(total { values -> values.sum() }==42)
}

fun updated(n: Int) = n + 1

fun checkLocal() {
    check(localRoundTrip(41) == 42)
    check(message(Local(2)) == "local")
    check(message(Label(4)) == "from-Go")
    check(WorkIt { it + 1 } == 22)
    val f = Identity { it+1 }
    check(f!!.both(40) == 42)
    check(DoOrThrow<Int> { (it*2) to null } == 42)
}

fun main() {
    checkLocal()
    checkAliases()
    checkInterfaces()
    checkFunctions()
    println("OK")
}
