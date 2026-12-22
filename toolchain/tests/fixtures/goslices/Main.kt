import kotlin.go.*
import go.example.test.slices.native.*
import go.io.Reader

fun readViews(items: Collection<Any>, iterable: Iterable<Any>, list: List<Any?>) {
    check(items.size == 2 && items.first() == "one")
    check(iterable.first() == "one")
    check(list[0] == "one")
    check(items is GoSlice<*> && iterable is GoSlice<*> && list is GoSlice<*>)
}

fun matrixView(items: List<List<String>>): String = items[0][0]
fun wide(items: List<List<Any>>): List<Any> = items[0]

fun erased(x: Any?): Boolean {
    if (x !is GoSlice<*>) return false
    check(x.size == 2 && x.capacity == 4 && !x.isNil)
    check(x.window(0, 1)[0] == "one")
    check(x[1] == "two")
    return true
}

fun classification(x: Any) {
    check(x is Iterable<*>)
    check(x is Collection<*>)
    check(x is List<*>)
    check(x !is MutableList<*>)
    check(x !is MutableCollection<*>)
    check(x !is MutableIterable<*>)
    check(x !is ArrayList<*>)
    check(x is RandomAccess)
    check(x as? MutableList<*> == null)
    check(GoSlice::class.isInstance(x))
    check(x::class == GoSlice::class)
    check(x::class.simpleName == "GoSlice")
    check(x::class.qualifiedName == "kotlin.go.GoSlice")
}

fun listView(v: List<String>): GoSlice<*> {
    check(v is GoSlice<*>)
    return v as GoSlice<*>
}

@Suppress("UNCHECKED_CAST")
fun retype(v: Any?): GoSlice<String>? = v as? GoSlice<String>

fun api() {
    val x = words()
    x[0] = "one"
    x[1] = "two"
    val list: List<Any> = x
    val out: GoSlice<out Any> = x
    val any: Any = x
    readViews(x,x,x)
    classification(any)
    classification(list)
    check(x === list && list === x)
    check(sliceClass(x) == "slice" && sliceClass(listOf(1)) != "slice")
    check(acceptAny(x) && acceptAny(list) && acceptAny(any))
    check(erased(x) && erased(list) && erased(listView(x)))
    check(!erased(listOf("one", "two")) && !erased(arrayOf("one","two")) && !erased(null))
    check(!GoSlice::class.isInstance(intArrayOf(0)))
    check(retype(any)!![1] == "two" && retype(listOf("x")) == null)
    val saved = x.subList(0,2)
    capitalize(x)
    check(list[0]=="ONE" && out[0]=="ONE" && saved[0]=="ONE")
    retype(any)!![0] = "first"
    check(x[0] == "first")
    check(x.isNotEmpty() && x.first()=="first" && x.last()=="two")
    check("two" in x && x.containsAll(listOf("two")))
    check(x.indexOf("two")==1 && x.lastIndexOf("first")==0)
    check(x.iterator().next()=="first" && x.listIterator(2).previous()=="two")
    check(x.iterator() !is MutableIterator<*> && x.listIterator() !is MutableListIterator<*>)
    check(x.map { it.length }.sum()==8)
    check(x.filter { it.length<4 }.single()=="two")
    check(x.joinToString("-")=="first-two")
    check(x.toString()=="[first, two]" && "$x"=="[first, two]")
    val ordinary = listOf("first","two")
    check(x==ordinary && ordinary==x && x.hashCode()==ordinary.hashCode())
    val copied = ordinary.toGoSlice()
    copied[0] = "copy"
    check(ordinary[0]=="first")
    val longer = x.append("new")
    check(x.size==2 && longer.size==3 && x.window(1,3)[1]=="new")
    check(try { x[2]; false } catch (e: IndexOutOfBoundsException) { true })
    check(try { x.subList(0,3); false } catch (e: IndexOutOfBoundsException) { true })
    val detached = longer.append("four").append("five")
    detached[0] = "other"
    check(x[0]=="first")
    var loop = ""
    for ((i,v) in x.withIndex()) loop+=i.toString()+v
    check(loop=="0first1two")
}

fun nestedViews() {
    val mapped: GoSlice<Int> = collectOrThrow(RowFunc<Int> { (it * 2) to null })
    check(mapped.single() == 42)
    val first=goSliceOf("hi")
    val rows=goSliceOf(first, nilGoSlice())
    val live:List<List<String>> = rows
    val widened:List<Any> = rows
    check(rowsAlias(rows,first) && countRows(rows)==2)
    check(widened[1] is GoSlice<*> && (widened[1] as GoSlice<*>).isNil)
    check(matrixView(rows)=="hi" && wide(rows)[0]=="hi")
    val star:Any = rows
    val inner=(star as GoSlice<*>)[0]
    check(inner is GoSlice<*> && inner[0]=="hi")
    rows[0][0]="first"
    check(live[0][0]=="first")
    record(rows)
    check(live[1][0]=="via Go")
    rows[0]=goSliceOf("new")
    check(live[0][0]=="new" && first[0]=="first")
    check(rows==listOf(listOf("new"),listOf("via Go")))
    check(rows.indexOf(goSliceOf("new"))==0 && rows.lastIndexOf(goSliceOf("via Go"))==1)
    check(goSliceOf("new") in rows)
    check(nested(rows)[1][0]=="via Go")
    val (partial, err) = partial()
    check(err != null && partial[0].isNil && partial[1][0]=="row")
    check(process(rows) { it.append("end") }[1][1]=="end")
}

fun slots() {
    val nil=nilGoSlice<String>()
    val empty=emptyGoSlice<String>()
    check(hasNil(nil) && !hasNil(empty) && nil.isEmpty())
    check(nil==empty && nil.hashCode()==empty.hashCode())
    val optional:GoSlice<String>? = nil
    check(optional!=null && optional.isNil)
    check((nil as Any) is GoSlice<*>)
    check(goSliceWithCapacity<String>(3).capacity==3)
    val map=table()
    check(map["nil"].isNil && map.containsKey("nil"))
    check(map["missing"].isNil && !map.containsKey("missing"))
    check(!map["empty"].isNil)
    map["a"][0]="changed"
    check(map["a"][0]=="changed" && localMap()["a"][0]=="b")
    val values=rows()
    values[0].count++
    check(values[0].count==2)
    val ptrs: GoSlice<RowPtr?> = pointers()
    check(ptrs[0]==null && ptrs[1]?.count==2)
    ptrs[0]=ptrs[1]
    ptrs[1]=null
    check(ptrs[1]==null && ptrs[0]?.name=="two")
    val rs:GoSlice<Reader?> = readers()
    check(rs[0]==null && rs[1]!=null && rs[2]!=null)
    val p: Ptr<GoSlice<String>>?=header(true)
    check(header(false)==null && deref(p!!).isNil && deref(localPtr()!!).isNil)
    p.set(goSliceOf("p"))
    check(deref(p)[0]=="p")
}

fun layouts() {
    val i = small()
    val u = unsigned()
    val a = addresses()
    check(i[0].toInt()==-2 && u[0].toUInt()==42u && a[0].toULong()==12uL)
    i[0]=9.toGoInt32()
    u[0]=4u.toGoUInt32()
    a[0]=3uL.toGoUintptr()
    check(validate(i,u,a))
    val labels = named()
    val view = labels.asGoSlice()
    view[0]="live"
    check(labels.first()=="live" && labels[0]=="live" && !labels.isNil && labels.capacity>=2)
    val array=arrayOf("x")
    val slice=array.asGoSlice()
    slice[0]="y"
    check(array[0]=="y")
    val roundTrip: Array<String> = sameWords(array).asArray()
    roundTrip[0]="linked"
    check(slice[0]=="linked" && array[0]=="linked")
    check(nilGoSlice<String>().asArray().isEmpty())
    val buf=byteArrayOf(0,1)
    val bytes=bytes(buf)
    check(bytes[0]==255u.toUByte() && buf[0].toInt()==-1)
    bytes[1]=7u
    check(buf[1].toInt()==7)
    bytes.asByteArray()[0]=42
    check(bytes[0].toInt()==42)
}

private fun <T> genericValue(x: T): Any? = x
private fun <T> genericTest(x: T): Boolean = x is GoSlice<*>
private fun <T> genericView(xs: GoSlice<T>): List<Any?> = xs
private fun <T> readList(xs: List<T>): List<Any?> = xs

fun erasedValues() {
    val x = goSliceOf(1, 2)
    val nil = nilGoSlice<Int>()
    val missing: GoSlice<Int>? = null
    check(genericTest(x) && !genericTest(intArrayOf(1, 2)))
    check(sliceClass(genericValue(x)) == "slice")
    check((genericValue(nil) as GoSlice<*>).isNil)
    check((genericView(goSliceOf(x, nil))[1] as GoSlice<*>).isNil)
    val list = listOf(x, nil)
    check((list as List<*>)[0] is GoSlice<*>)
    check((readList(list)[1] as GoSlice<*>).isNil)
    val erasedList: Any = list
    check(((erasedList as List<*>)[1] as GoSlice<*>).isNil)
    check(genericValue(missing) == null)
    check(try { (x as Any) as MutableList<*>; false } catch (e: ClassCastException) { true })
}

private fun localFields() {
    val labels = localLabels()
    check(labels.size == 2 && !labels.isNil && labels.capacity >= 2)
    labels.asGoSlice()[0] = "updated"
    check(labels.head() == "updated")
    var t = LocalTable("table", labels.asGoSlice(), goSliceOf(goSliceOf("value")), 1)
    val before = t
    t.columns[0] = "shared"
    check(before.columns[0] == "shared" && labels.head() == "shared")
    t.data = goSliceOf(goSliceOf("replaced"))
    check(localFirst(t) == "replaced" && localFirst(before) == "value")
}

fun main() {
    localFields()
    erasedValues()
    api()
    nestedViews()
    slots()
    layouts()
    println("OK")
}
