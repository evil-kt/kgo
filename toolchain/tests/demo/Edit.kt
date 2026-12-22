package geometry

fun edit(src: Point): Point {
    var p = src
    p.x = 12
    p.y += 3
    return p
}

fun construct(): Point {
    var p = Point(3, 7)
    p.x++
    return p
}

fun nest(src: Frame): Frame {
    var frame = src
    frame.anchor.x = 41
    frame.anchor.y += 1
    return frame
}

fun update(m: Index) {
    table(m)[pick()].anchor.x += delta()
}

fun previous(s: Batch): Int = s[pick()].anchor.y++

// This holder has reference identity. Its value property has a real setter.
class Holder(start: Frame) {
    var reads = 0
    var writes = 0
    private var saved = start
    var current: Frame
        get() {
            reads++
            return saved
        }
        set(v) {
            writes++
            saved = v
        }
    fun inspect(): Frame = saved
}

fun mutateProperty(start: Frame): Frame {
    val holder = Holder(start)
    holder.current.anchor.x += 2
    return holder.inspect()
}

fun direct(m: Index) {
    table(m)[pick()].anchor.x = delta()
}

fun next(s: Batch): Int = ++s[pick()].anchor.x

fun setColor(frame: Frame, c: String): Frame {
    var q = frame
    q.color = c
    return q
}

fun propertyCounts(start: Frame): Int {
    val holder = Holder(start)
    holder.current.anchor.x += 2
    return holder.reads * 10 + holder.writes
}

fun decrease(p: Point): Int {
    var q = p
    val a = q.x--
    val b = --q.x
    return a * 100 + b * 10 + q.x
}

fun moveAttribute(source: Frame): Frame {
    var f = source
    f.anchor = Point(6, 8)
    return f
}

fun compound(src: Point): Point {
    var q = src
    q.x *= 3
    q.x -= 1
    q.y /= 2
    q.y %= 3
    return q
}
