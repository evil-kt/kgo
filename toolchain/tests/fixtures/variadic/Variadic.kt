import go.fmt.sprint
import go.fmt.sprintf

fun main() {
    val values = arrayOf<Int?>(7, null, 9)
    println(sprint(*values))
    println(sprintf("%v:%v:%v", *values))
    println(sprint("start=", *values, "/end"))
    val numbers = intArrayOf(10, 20, 30)
    println(Change("n", *numbers))
    println(numbers.contentToString())
    println(Change("m", 1, *numbers, 2))
    println(numbers.contentToString())
    val names = arrayOf("a","b")
    println(Count(*names))
    println(names.toList())
    println(Count(*emptyArray<String>()))
}
