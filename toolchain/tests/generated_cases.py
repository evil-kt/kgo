"""Deterministic, source-level differential probes for overload families.

The same source is built with the Kotlin/JVM reference and with Kotlin/Go.
All expressions consume a parameter, so constant folding cannot stand in
for the implementation. Override type-specific inputs in one place.
"""
from pathlib import Path

FAMILIES = {
    "Boolean": ("true, false, true, true, false", "if (x) 3 else 1"),
    "Char": ("'c', 'a', 'a', 'e', 'b'", "x.code - 96"),
    "Byte": ("3, 1, 1, 5, 2", "x.toInt()"),
    "Short": ("3, 1, 1, 5, 2", "x.toInt()"),
    "Int": ("3, 1, 1, 5, 2", "x"),
    "Long": ("3L, 1L, 1L, 5L, 2L", "x.toInt()"),
    "Float": ("3f, 1f, 1f, 5f, 2f", "x.toInt()"),
    "Double": ("3.0, 1.0, 1.0, 5.0, 2.0", "x.toInt()"),
    "UByte": ("3u, 1u, 1u, 5u, 2u", "x.toInt()"),
    "UShort": ("3u, 1u, 1u, 5u, 2u", "x.toInt()"),
    "UInt": ("3u, 1u, 1u, 5u, 2u", "x.toInt()"),
    "ULong": ("3uL, 1uL, 1uL, 5uL, 2uL", "x.toInt()"),
    "String": ('"cat", "a", "a", "clock", "by"', "x.length"),
}

HEADER = """@file:OptIn(ExperimentalUnsignedTypes::class, ExperimentalStdlibApi::class)
import kotlin.random.Random

"""

def probes(item, boxed):
    number = item not in ("Boolean", "Char", "String")
    unsigned = item.startswith("U")
    check = [
        "a.size", "a.lastIndex", "a.indices.toList()", "a.isEmpty()", "e.isEmpty()", "e.isNotEmpty()",
        "a.component1()", "a.component2()", "a.component3()", "a.component4()", "a.component5()",
        "a.first()", "a.last()", "e.firstOrNull()", "e.lastOrNull()",
        "a.first { n(it) == 1 }", "a.last { n(it) == 3 }",
        "a.find { n(it) > 1 }", "a.findLast { n(it) == 1 }",
        "a.singleOrNull()", "a.singleOrNull { n(it) == 5 }",
        "a.getOrElse(50) { a[0] }", "a.getOrNull(-1)", "a.elementAt(1)", "a.elementAtOrNull(10)",
        "a.elementAtOrElse(-2) { a[1] }", "a.indexOfFirst { n(it) > 1 }",
        "a.indexOfLast { n(it) == 1 }", "a.contains(a[0])",
        "a.any()", "e.none()", "a.any { n(it) == 4 }", "a.all { n(it) > 0 }",
        "a.none { n(it) < 0 }", "a.count()", "a.count { n(it) > 1 }",
        "a.asList()", "a.toList()", "a.toMutableList()", "a.toSet().toList()", "a.toMutableSet().toList()",
        "a.contentEquals(a.copyOf())", "a.contentEquals(e)", "a.contentToString()", "a.contentHashCode()",
        "a.copyOf(3).toList()", "a.copyOfRange(1,4).toList()", "a.slice(1..3)",
        "a.slice(listOf(1,3,1))", "a.sliceArray(1..2).toList()", "a.sliceArray(listOf(2,4)).toList()",
        "(a + a[1]).toList()", "(a + e).toList()", "(a + listOf(a[1])).toList()",
        "a.drop(2)", "a.dropLast(2)", "a.take(9)", "a.takeLast(4)", "a.take(0)",
        "a.takeWhile { n(it) < 4 }", "a.dropWhile { n(it) < 4 }",
        "a.takeLastWhile { n(it) < 4 }", "a.dropLastWhile { n(it) < 4 }",
        "a.reversed()", "a.reversedArray().toList()", "a.random(Random(17))", "e.randomOrNull(Random(18))",
        "a.filter { n(it) == 1 }", "a.filterNot { n(it) == 1 }", "a.filterIndexed { i,_ -> i%2 == 0 }",
        "a.map { n(it)*2 }", "a.mapIndexed { i,v -> n(v)+i }",
        "a.flatMap { listOf(n(it),n(it)+1) }", "a.flatMapIndexed { i,v -> listOf(i,n(v)) }",
        "a.filterTo(mutableListOf()) { n(it) > 1 }", "a.filterNotTo(mutableSetOf()) { n(it) > 1 }",
        "a.mapTo(mutableListOf()) { n(it) }", "a.mapIndexedTo(mutableListOf()) { i,v -> i+n(v) }",
        "a.flatMapTo(mutableListOf()) { listOf(n(it)) }",
        "a.distinct()", "a.distinctBy { n(it) % 2 }", "a.partition { n(it) > 1 }",
        "a.associate { it to n(it) }", "a.associateBy { n(it) % 2 }",
        "a.associateBy({ n(it) }, { n(it)*2 })", "a.associateWith { n(it)+1 }",
        "a.groupBy { n(it)%2 }", "a.groupBy({ n(it)%2 },{ n(it) })",
        "a.fold(0) { acc,x -> acc + n(x) }", "a.foldRight(0) { x,acc -> n(x) + 3*acc }",
        "a.foldIndexed(1) { i,acc,x -> acc+i+n(x) }",
        "a.foldRightIndexed(1) { i,x,acc -> i+n(x)+acc }",
        "a.reduce { x,y -> if(n(x)>n(y))x else y }", "e.reduceOrNull { x,_ -> x }",
        "a.reduceRight { _,x -> x }", "a.reduceIndexed { i,x,y -> if(i%2==0)x else y }",
        "a.reduceRightIndexed { i,x,y -> if(i%2==0)x else y }",
        "a.runningFold(1) { acc,x -> acc+n(x) }", "a.runningFoldIndexed(0){ i,acc,x -> i+acc+n(x) }",
        "a.runningReduce { x,y -> if(n(x)>n(y))x else y }",
        "a.runningReduceIndexed { i,x,y -> if(i%2==0)x else y }",
        "a.scan(1){acc,x -> acc+n(x)}", "a.scanIndexed(1){i,acc,x -> i+acc+n(x)}",
        "a.sumOf { n(it) }", "a.sumOf { n(it).toLong() }", "a.sumOf { n(it).toDouble() }",
        "a.maxBy { n(it) }", "a.minByOrNull { n(it) }", "a.minOf { n(it).toDouble() }",
        "a.maxOf { n(it) }", "e.minOfOrNull { n(it).toFloat() }",
        "a.maxWith(compareBy { n(it) })", "e.minWithOrNull(compareBy { n(it) })",
        "a.sortedBy { n(it) }", "a.sortedByDescending { n(it) }",
        "a.sortedWith(compareBy { n(it) })",
        "a.joinToString()", "a.joinToString(separator=\"|\",limit=2,truncated=\"*\")",
        "a.joinToString(prefix=\"[\",postfix=\"]\"){ n(it).toString() }",
    ]
    if item not in ("Float", "Double") or boxed:
        check += ["a.indexOf(a[1])", "a.lastIndexOf(a[1])"]
    else:
        # Primitive floating-point arrays expose no contains/indexOf on
        # Kotlin 2.5. Check IEEE predicate search (including signed zero).
        check[check.index("a.contains(a[0])")] = "a.any { it==a[0] }"
    if not unsigned:
        check += ["a.asIterable().toList()", "a.asSequence().take(2).toList()"]
    if item != "Boolean":
        check += ["a.min()", "a.maxOrNull()", "e.minOrNull()", "a.sorted()", "a.sortedDescending()",
                  "a.sortedArray().toList()", "a.sortedArrayDescending().toList()",
                  "a.sortedArray().binarySearch(a[0]) >= 0"]
    if number:
        check += ["a.sum()"]
        if not unsigned:
            check += ["a.average()", "e.average()"]
    if boxed:
        check += ["a.contentDeepEquals(a.copyOf())", "a.contentDeepHashCode()",
                  "a.contentDeepToString()", "a.mapNotNull { if(n(it)>2)it else null }"]
    else:
        check += ["a.toTypedArray().toList()"]
    return check

def arrays(t, boxed=False):
    values,score=FAMILIES[t]
    ty="Array<"+t+">" if boxed else t+"Array"
    make="arrayOf<"+t+">" if boxed else t.lower()+"ArrayOf"
    calls=probes(t,boxed)
    sections=[HEADER,f"private fun n(x:{t}):Int={score}",""]
    names=[]
    for start in range(0,len(calls),16):
        name="part"+str(start//16)
        names.append(name)
        sections.append(f"private fun {name}(a:{ty}, e:{ty}){{")
        sections.extend("    println("+expr+")" for expr in calls[start:start+16])
        sections.append("}")
    sections.extend(["fun main(){",f"    val a={make}({values})",f"    val e={make}()"])
    sections.extend(f"    {name}(a,e)" for name in names)
    sections.extend(["    val b=a.copyOf()", "    b.reverse()", "    println(b.toList())",
                     "    a.copyInto(b,1,2,4)", "    println(b.toList())",
                     "    b.fill(a[0],1,4)", "    println(b.toList())",
                     "    var count=0", "    a.forEachIndexed { i,x -> count+=i*n(x) }",
                     "    println(count)", "}", ""])
    return '\n'.join(sections)

def traversals(receiver):
    """The static receiver matters. The same inputs exercise distinct overloads."""
    seq = receiver == "Sequence"
    mutable = receiver == "MutableList"
    def factory(values):
        if seq:
            return "sequenceOf<Int>(" + values + ")"
        if mutable:
            return "mutableListOf<Int>(" + values + ")"
        if receiver == "Set":
            return "linkedSetOf<Int>(" + values + ")"
        return "listOf<Int>(" + values + ")"

    single = [
        "a.any()", "a.any { it > 7 }", "a.all { it > 0 }", "a.none { it==0 }",
        "a.first()", "a.last()", "a.first { it==2 }", "a.last { it<3 }",
        "a.firstOrNull { it>9 }", "a.lastOrNull { it>9 }", "a.find { it<3 }", "a.findLast { it>2 }",
        "a.singleOrNull()", "a.single { it==7 }", "a.elementAt(1)", "a.elementAtOrNull(-1)",
        "a.elementAtOrElse(42){it+1}", "a.indexOf(2)", "a.lastIndexOf(2)",
        "a.indexOfFirst { it>2 }", "a.indexOfLast { it>2 }", "a.contains(3)", "a.count()",
        "a.count { it%2 == 1 }", "a.fold(3) { x,y -> x-y }", "a.foldIndexed(7) { i,x,y -> (x+i)*2+y }",
        "a.reduce { x,y -> x-y }", "a.reduceIndexed { i,x,y -> x-y+i }",
        "a.reduceOrNull { x,y -> x+y }", "a.reduceIndexedOrNull { i,x,y -> x+i*y }",
        "a.sum()", "a.sumOf { it * 3 }", "a.sumOf { it.toLong() * 7 }", "a.average()",
        "a.min()", "a.max()", "a.maxOrNull()", "a.minOrNull()",
        "a.minBy { -it }", "a.maxByOrNull { -it }", "a.maxOf { it * 3 }", "a.minOfOrNull { -it }",
        "a.maxWith(compareBy { it%3 })", "a.minWithOrNull(compareByDescending { it })",
        "a.isSorted()", "a.isSortedBy { it%2 }", "a.isSortedDescending()", "a.isSortedWith(reverseOrder())",
        'a.joinToString("/",prefix="[",postfix="]",limit=3) { (it+1).toString() }',
        "a.toList()", "a.toMutableList()", "a.toSet().toList()", "a.toMutableSet().toList()",
        "a.toHashSet().size", "a.toCollection(mutableListOf(11))", "a.toCollection(mutableSetOf(11))",
        "a.mapTo(mutableListOf(10)) { it * 2 }", "a.filterTo(mutableListOf(9)) { it>2 }",
        "a.mapIndexedTo(mutableSetOf()) { i,v -> i*v }",
        "a.mapNotNullTo(mutableListOf()) { if(it%2==0) null else it }",
        "a.filterIndexedTo(mutableListOf()) { i,v -> i<v }",
        "a.filterNotTo(mutableListOf()) { it<3 }",
        "a.flatMapTo(mutableListOf(99)) { listOf(it, -it) }",
        "a.flatMapIndexedTo(mutableSetOf()) { i,v -> sequenceOf(i,v) }",
        "a.associate { it%3 to it }", "a.associateBy { it%2 }",
        "a.associateWith { -it }", "a.associateBy({it%3}) { it*it }",
        "a.associateTo(mutableMapOf()) { -it to it }", "a.associateWithTo(mutableMapOf()) { it%3 }",
        "a.groupBy { it%3 }", "a.groupBy({it%3}) { -it }", "a.groupingBy { it%3 }.eachCount()",
        "a.partition { it%2==0 }", "a.zipWithNext().toList()", "a.zipWithNext { x,y -> y-x }.toList()",
        "a.withIndex().map { it.index * it.value }.toList()",
        "e.none()", "e.firstOrNull()", "e.lastOrNull()", "e.singleOrNull()",
        "e.minOrNull()", "e.maxOrNull()", "e.sum()", "e.average()", "e.count()",
        "e.reduceOrNull { x,y -> x*y }", "e.isSorted()", "e.joinToString()",
    ]
    multi = [
        "a.map { it+1 }", "a.filter { it>2 }", "a.filterNot { it>2 }",
        "a.mapIndexed { i,x -> i+x }", "a.mapNotNull { if(it>2) it else null }",
        "a.mapIndexedNotNull { i,x -> if(i%2==0) x else null }", "a.filterIndexed { i,v -> i%2==v%2 }",
        "a.flatMap { listOf(it,it+10) }", "a.flatMapIndexed { i,x -> sequenceOf(i,x) }",
        "a.distinct()", "a.distinctBy { it%3 }", "a.sorted()", "a.sortedDescending()",
        "a.sortedBy { it%3 }", "a.sortedByDescending { it%3 }",
        "a.sortedWith(compareBy<Int> { it%2 }.thenByDescending { it })",
        "a.drop(0)", "a.take(0)", "a.take(3)", "a.drop(1)", "a.dropWhile { it>2 }", "a.takeWhile { it>2 }",
        "a.runningFold(3) { x,y -> x+y }", "a.runningReduce { x,y -> x*y }",
        "a.runningReduceIndexed { i,x,y -> x+i*y }", "a.scan(0) { x,y -> x-y }",
        "a.scanIndexed(1) { i,x,y -> x+y+i }", "a.chunked(2)", "a.chunked(3) { it.sum() }",
        "a.windowed(3, 2, true)", "a.windowed(2) { it.sum() }", "a.windowed(3,4,true)",
        "a.plusElement(6)", "a.minusElement(2)", "(a + arrayOf(8,9))", "(a - listOf(2,7))",
        "(a + sequenceOf(7,8))", "(a - arrayOf(7))", "a.onEach { check(it>0) }",
        "a.onEachIndexed { i,v -> check(i>=0 && v>0) }",
        "e.take(2)", "e.drop(3)", "e.sorted()", "e.chunked(2)", "e.runningReduce { x,y -> x+y }",
        "e.runningFold(42) { x,y -> x+y }",
    ]
    if seq:
        multi += ["a.zip(sequenceOf(8,9))", "a.zip(sequenceOf(8,9)) { x,y -> x+y }",
                  "a.ifEmpty { sequenceOf(1) }", "e.ifEmpty { sequenceOf(1) }",
                  "a.shuffled(Random(139))", "a.constrainOnce()"]
    else:
        multi += ["a.zip(listOf(8,9))", "a.zip(arrayOf(8,9)) { x,y -> x+y }",
                  "a.intersect(listOf(2,3))", "a.union(listOf(8,9))", "a.subtract(listOf(2,3))",
                  "a.shuffled(Random(139))", "a.reversed()"]
    if receiver in ("List", "MutableList"):
        single += [
            "a.lastIndex","a.indices.toList()", "a.getOrElse(99){it}", "a.getOrNull(-1)",
            "a.subList(1,3)", "a.slice(1..3)", "a.slice(listOf(2,1,2))",
            "a.containsAll(listOf(3,2))", "a.foldRight(1){x,y -> x-y}",
            "a.foldRightIndexed(2){i,x,y -> x-y+i}", "a.reduceRight { x,y -> x-y }",
            "a.reduceRightIndexed { i,x,y -> x-y+i }","a.reduceRightOrNull { x,y -> x+y }",
            "a.reduceRightIndexedOrNull { i,x,y -> x-y+i }","e.reduceRightOrNull { x,y -> x+y }",
            "a.takeLast(2)","a.dropLast(3)","a.takeLastWhile { it<4 }","a.dropLastWhile { it<4 }",
            "a.random(Random(11))","e.randomOrNull(Random(11))","a.asReversed()",
        ]
    calls = single + [x + ".toList()" for x in multi]
    ty = receiver + "<Int>"
    parts, run = [HEADER], []
    for i in range(0, len(calls), 20):
        name = "part" + str(i // 20)
        parts.append(f"private fun {name}(a:{ty},e:{ty}) {{")
        parts.extend("    println(" + expr + ")" for expr in calls[i:i+20])
        parts.append("}")
        run.append(f"    {name}(a,e)")
    parts += ["fun main() {", "    val a=" + factory("3,2,2,7,4,1"), "    val e=" + factory("")]
    return "\n".join(parts + run + ["}", ""])


INTS = ("Byte", "Short", "Int", "Long")
UINTS = ("UByte", "UShort", "UInt", "ULong")


def numeric_family(kind):
    unsigned = kind.startswith("U")
    types = UINTS if unsigned else INTS
    parts = [HEADER]
    body = []
    tests = ["x", "x.inc()", "x.dec()", "x.hashCode()"]
    for other in INTS + UINTS:
        tests.append("x.to" + other + "()")
    tests += ["x.toFloat().toBits()", "x.toDouble().toBits()"]
    for fn in ("countOneBits", "countLeadingZeroBits", "countTrailingZeroBits",
               "takeHighestOneBit", "takeLowestOneBit"):
        tests.append(f"x.{fn}()")
    if kind in ("Int", "UInt", "Long", "ULong"):
        tests += ["x.inv()", "x and y", "x or y", "x xor y"]
        for shift in ("-1", "0", "1", "31", "32", "63", "64", "127"):
            tests += [f"x shl ({shift})", f"x shr ({shift})"]
            if not unsigned:
                tests.append(f"x ushr ({shift})")
    for shift in ("-1", "1", "32", "65"):
        tests += [f"x.rotateLeft({shift})", f"x.rotateRight({shift})"]
    tests += ["x.toString(2)", "x.toString(16)", "x.toString(36)"]
    parts.append(f"private fun bits(x:{kind}, y:{kind}) {{")
    parts.extend("    println(" + call + ")" for call in tests)
    parts.append("}")
    make = lambda i: f"({i}).to{kind}()"
    for seed in (kind + ".MIN_VALUE", kind + ".MAX_VALUE", make("0"), make("-1234567")):
        body.append(f"    bits({seed}, {make('13')})")
    for other in types:
        fn = "with" + other
        tests = ["x + y", "x - y", "x * y", "x / y", "x % y",
                 "x < y", "x >= y", "x.compareTo(y).compareTo(0)"]
        if not unsigned:
            tests += ["x.floorDiv(y)", "x.mod(y)"]
        parts.append(f"private fun {fn}(x:{kind},y:{other}) {{")
        parts.extend("    println(" + expr + ")" for expr in tests)
        parts.append("}")
        body.append(f"    {fn}({kind}.MAX_VALUE, (3).to{other}())")
        body.append(f"    {fn}({kind}.MIN_VALUE, (-1).to{other}())")
        body.append(f"    {fn}({make('-23')}, (7).to{other}())")
    return "\n".join(parts + ["fun main() {"] + body + ["}", ""])


def floating_family(kind):
    is_double = kind == "Double"
    parts = [HEADER, f"private fun numbers(x:{kind}, y:{kind}) {{"]
    probes = ["x.toInt()", "x.toLong()", "x.toUInt()", "x.toULong()", "x.toBits()", "x.hashCode()",
              "x.isNaN()", "x.isFinite()", "x.isInfinite()", "x.compareTo(y)", "x==y", "x<y", "x<=y",
              "x>y", "x>=y", "x.toDouble().toBits()", "x.toFloat().toBits()",
              "(-x).toBits()", "x.toString()"]
    for op in ("+", "-", "*", "/", "%"):
        probes.append(f"(x {op} y).toBits()")
    probes += ["minOf(x,y).toBits()", "maxOf(x,y).toBits()", "x.coerceAtLeast(y).toBits()",
               "x.coerceAtMost(y).toBits()", "listOf(x).contains(y)"]
    parts.extend("    println(" + expr + ")" for expr in probes)
    parts.extend(["}", "fun main() {"])
    lit = lambda value: str(value) + ("" if is_double else "f")
    cases = [(lit("0.0"),lit("-0.0")), (lit("-0.0"), lit("0.0")),
             (kind+".NaN", kind+".NaN"), (kind+".NaN",lit("1.0")), (lit("-1.0"),kind+".NaN"),
             (kind+".POSITIVE_INFINITY", lit("1.0")), (kind+".NEGATIVE_INFINITY",lit("2.0")),
             (kind+".MAX_VALUE",lit("3.0")), (kind+".MIN_VALUE",lit("1.0")),
             (lit("-3.75"),lit("0.5")), (lit("123.875"),lit("-7.5")),
             (lit("2147483648.0"),lit("1.0")), (lit("1.0E20"),lit("-3.0"))]
    parts.extend(f"    numbers({x},{y})" for x,y in cases)
    return "\n".join(parts + ["}", ""])


def suspending_statements():
    """Long, unrolled bodies exercise frame transitions and cross-section locals."""
    lines = [
        "import kotlinx.coroutines.*",
        "",
        "private suspend fun step(n: Int): Int { yield(); return n + 1 }",
        "",
        "private class Cell(val payload: Int)",
        "private suspend fun series(input: Any): Int {",
        "    val cell = input as? Cell",
        "    var value = 0",
    ]
    lines += ["    value = step(value)"] * 128
    lines += [
        "    return value + (cell?.payload ?: 0)",
        "}",
        "",
        "private suspend fun chain(n: Int): Int {",
        "    val item0 = n",
    ]
    # Many live vals enlarge every JVM spill table. Keep this variant
    # below the class-file method size limit and unroll series separately.
    for i in range(1, 65):
        lines.append(f"    val item{i} = step(item{i-1})")
        if i == 21:
            lines.append("    val saved: () -> Int = { item21 }")
    lines += [
        "    return item64 + item36 + saved()",
        "}",
        "",
        "private suspend fun cleanup(fail: Boolean): String {",
        '    val log = mutableListOf<String>()',
        "    var value = 0",
        "    try {",
    ]
    lines += ["        value = step(value)"] * 50
    lines += [
        '        if (fail) error("stop")',
        '        log.add("kept")',
    ]
    lines += ["        value = step(value)"] * 50
    lines += [
        "    } catch (e: IllegalStateException) {",
        '        log.add(e.message ?: "error")',
        "    } finally {",
        "        yield()",
        '        log.add("released $value")',
        "    }",
        '    return log.joinToString("|")',
        "}",
        "",
        "private suspend fun captured(): Int {",
        "    val readers = mutableListOf<() -> Int>()",
        "    for (index in 0..2) {",
        "        var value = index",
        "        readers.add { value }",
    ]
    lines += ["        value = step(value)"] * 80
    lines += [
        "        if (value == 81) continue",
        "        value = step(value)",
        "    }",
        "    return readers.sumOf { it() }",
        "}",
        "",
        "fun main() = runBlocking {",
        "    println(series(Cell(5)))",
        '    println(series("missing"))',
        "    println(chain(7))",
        "    println(cleanup(false))",
        "    println(cleanup(true))",
        "    println(captured())",
        "}",
        "",
    ]
    return "\n".join(lines)


def sources():
    result={"array-"+t.lower():arrays(t) for t in FAMILIES if t!="String"}
    result["array-object"]=arrays("String",True)
    result["array-boxed"]=arrays("Int",True)
    for name in ("Iterable","Collection","List","MutableList","Set","Sequence"):
        result["walk-"+name.lower()] = traversals(name)
    for name in INTS + UINTS:
        result["num-" + name.lower()] = numeric_family(name)
    for name in ("Float", "Double"):
        result["num-" + name.lower()] = floating_family(name)
    result["suspend-statements"] = suspending_statements()
    return result

if __name__=="__main__":
    import argparse
    parser=argparse.ArgumentParser()
    parser.add_argument("directory",type=Path)
    args=parser.parse_args()
    for name,source in sources().items():
        d=args.directory/name
        d.mkdir(parents=True,exist_ok=True)
        (d/"Main.kt").write_text(source)
