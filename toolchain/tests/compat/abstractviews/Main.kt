import kotlin.properties.*
import kotlin.reflect.*

private val sample = 42
private class Limited : ObservableProperty<Int>(2) {
    override fun beforeChange(property: KProperty<*>, oldValue: Int, newValue: Int) = newValue < 10
}

private fun seesKey(map: Map<out String, *>, key: String) = map.containsKey(key)
private fun update(observer: ObservableProperty<Int>) {
    observer.setValue(null, ::sample, 4)
    observer.setValue(null, ::sample, 14)
    println(observer.getValue(null, ::sample))
}

fun main() {
    val raw = linkedMapOf("a" to 1)
    val table: Map<out String, *> = raw
    val immediate: Map<out String, *> = linkedMapOf<String, Int>("a" to 1)
    println(seesKey(table, "a"))
    println(seesKey(immediate, "a"))
    raw["b"] = 2
    println(seesKey(table, "b"))
    println(table === raw)
    val delegate = Limited()
    val base: ObservableProperty<Int> = delegate
    update(base)
    println(delegate.getValue(null, ::sample))
    println(base === delegate)
}
