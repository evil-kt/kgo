import go.demo.local.demo.greeting.*

fun message() = welcome("Ada")
fun firstWord() = words()[0]
fun label() = rows()[0].label
fun count() = find()?.count
fun byName() = names()["a"]
fun parsed() = parseOrThrow("name")
fun update(): Int {
    val data = rows()
    data[0].count += 1
    return data[0].count
}
fun main() {
    println(listOf(message(), firstWord(), label(), count(), byName(), parsed(), update()))
}
