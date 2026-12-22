import go.shapes.test.geo.*
import go.shapes.test.geo as shapes
import go.io.Reader
import kotlin.go.GoSlice
import kotlin.go.toGoSlice

class Holder(var frame: Frame)

fun values() {
    var p: Alias = new(1, 2)
    p.x = 4
    p.y += 5
    check(p.y == 7)
    var a = aliasOf(p)
    a.inc()
    move(a.address(), 3)
    check(a.y == 11 && p.y == 7 && p != a)
    val h = Holder(Frame())
    h.frame.p = p
    h.frame.p.y++
    check(h.frame.p.y == 8 && p.y == 7)
    val b = wrap(p)
    check(unwrap(b) == p && b.item.x == 4)
    val d = apply(p) { it.plus(8) }
    check(d.y == 15)
    val f = Hook { n -> n + 1 }
    check(f(1) == 2 && f.twice(2) == 4)
    check(run(f, 5) == 6)
    check(shapes.generic(42) == 42)
}

fun addresses() {
    var point = new(-1, 41)
    val address = point.address()
    val read = saved(address)!!
    check(read() == 41)
    val x = readX(address)!!
    check(x.value == -1)
    x.value = 7
    check(point.x == 7)
    val y = readY(address)!!
    check(deref(y) == 41)
    y.set(42)
    check(point.y == 42 && read() == 42)
    check(readX(null) == null && readY(null) == null)
}

fun isNull(r: Reader?) = isNil(r)

fun interfaces() {
    val empty = nil()
    val typed = typedNil()
    check(empty == null && typed != null)
    check(isNull(empty) && !isNull(typed))
}

class Reverse : Transformer {
    override fun transform(items: GoSlice<String>): GoSlice<String> = items.reversed().toGoSlice()
}

fun containers() {
    check(dispatch(Reverse(), names()).joinToString(",") == "y,x")
    check(dispatchNil(Reverse()).isEmpty())
    val (texts, error) = namesPair(true)
    check(error == null && texts[1] == "y")
    check(namesPairResult(true).getOrThrow()[0] == "x")
    val p = new(3, 4)
    val items = points(p)
    check(first(items) == p)
    changePoints(items)
    check(p.x == 3 && items[0].x == 4 && pointsCount(items) == 1)
    items[0].x += 1
    check(first(items).x == 5)
    val places = places(p)
    var calls = 0
    fun key(): String { calls += 1; return "first" }
    places[key()].y++
    check(y(places) == 5 && calls == 1)
    places["other"].y = 8
    check(places["other"].y == 8)
    val t = table()
    check(total(t) == 2)
    check(t.size == 1 && !t.isNil && t["key"] == 2 && t["missing"] == 0)
    check("key" in t && "missing" !in t)
    t["key"] = 11
    check(total(t) == 11)
    val view = t.asMutableMap()
    check(view["key"] == 11)
    view["key"] = 42
    check(total(t) == 42)
    t.remove("key")
    check(t.size == 0)
    check(names().joinToString(",") == "x,y")
}

fun errors() {
    val (num, err) = parse(false)
    check(num == 7 && err != null)
    // Real Go declarations keep their names on a generated helper collision.
    check(parseOrThrow_(true) == 42)
    check(parseResult_(true).getOrThrow() == 42)
    check(parseResult_(false).isFailure)
    check(parseOrThrow() == "real" && parseResult() == 11)
    val (x, y, error) = produce()
    check(x == 1 && y == 4 && error == null)
    val (a, b) = produceOrThrow()
    check(a + b == 5 && produceResult().getOrThrow().first == 1)
}

fun main() {
    values()
    addresses()
    interfaces()
    containers()
    errors()
    println("OK")
}
