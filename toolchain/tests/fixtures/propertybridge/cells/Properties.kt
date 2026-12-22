package cells

import kotlin.reflect.KMutableProperty2
import kotlin.reflect.KProperty2

fun describe(property: KProperty2<Int, Int, Int>): String = property.name

fun readCell(property: KProperty2<Int, Int, Int>, row: Int, column: Int): Int =
    property.get(row, column)

fun writeCell(property: KMutableProperty2<Int, Int, Int>, row: Int, column: Int, value: Int) {
    property.set(row, column, value)
}

fun asFunction(property: KProperty2<Int, Int, Int>, row: Int, column: Int): Int {
    val read: (Int, Int) -> Int = property
    return read(row, column)
}

fun widened(property: KProperty2<Int, Int, Int>, row: Int, column: Int): Any {
    val wider: KProperty2<Int, Int, Any> = property
    check(property === wider)
    return wider.get(row, column)
}
