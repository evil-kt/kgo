import go.sample.local.interop.values.*
import go.strconv.parseComplexOrThrow
import go.strconv.formatComplex
import kotlin.go.complex64
import kotlin.go.complex128
fun main() {
    check(find() == null && find()?.count == null)
    check(newItem().count == 7)
    check(maybeOrThrow() == null)
    check(newItem().next(2) == null)
    check(poll() == null)
    check(newProtected().name == "kept")
    val envelope = envelopePtrValue()
    envelope.guard.set("shared")
    check(envelope.guard.name == "shared")
    val z = parseComplexOrThrow("3+4i", 128)
    check(z.real == 3.0 && z.imaginary == 4.0)
    check(c64(complex64(2.0f,-3.5f)).imaginary == -3.5f)
    val row = read(true)
    check(row.n == 5 && row.bits == 8 && row.text == "partial" && row.item == null && row.error != null)
    val (a,b,c,d,e) = read(false)
    check(a == 6 && b == "okay" && c == 9 && d?.count == 7 && e == null)
    check(readOrThrow(false).text == "okay")
    check(readResult(true).isFailure)
    check(readResult(false).getOrThrow().n == 6)
    check(runCatching { readOrThrow(true) }.isFailure)
    val (w,x,y,v) = four()
    check(w==1 && x==2 && y && v=="z")
    check(count() == 6)
    check(formatComplex(complex128(1.0, -2.0), 103u, -1, 128) == "(1-2i)")
    check(complexRows()[0].imaginary == 3.0)
    check(echo(42) == 42 && echo("kgo") == "kgo" && number(1.25) == 1.25)
    val result = newItem().many()
    check(result.twice == 14 && result.name == "ok" && result.error == null)
    check(newItem().manyOrThrow().valid && newItem().manyResult().isSuccess)
    var record = fields()
    val original = record
    record.name = "after"
    check(consume(record) == "after" && original.name == "before" && record.value == 42)
    val items = nested()["test"]
    check(items[0] == null && items[1]?.count == 7 && sized()["answer"].toInt() == 42)
    println("OK")
}
