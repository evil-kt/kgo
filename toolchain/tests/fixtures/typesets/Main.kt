package main

import go.sample.test.sets.api.*
import go.sample.test.sets.bounds.Code
import go.slices.max as maximum
import go.slices.contains as containsValue
import kotlin.go.*

fun main() {
    check(choose<Int>() == 0 && choose("ok", "other") == "ok")
    val enabled: Boolean = choose()
    check(!enabled && choose(true))
    check(maximum(arrayOf(1, 5, 3).asGoSlice()) == 5)
    check(containsValue(arrayOf("a","b").asGoSlice(), "b"))
    val buffer = "abc".encodeToByteArray().asGoSlice()
    check(choose(buffer).decodeToString() == "abc" && bytes(buffer).size == 3)
    check(keep(9L) == 9L && strict(1.5) == 1.5)
    val code = Code(42)
    check(keep(code).toInt() == 42 && exact(code).toInt() == 42)
    val (a,b) = both(42,"yes")
    check(a == 42 && b == "yes")
    check(slot("kgo").value == "kgo")
    val (value, error) = load(true, 9)
    check(value == 9 && error != null)
    check(loadOrThrow(false, "ok") == "ok" && loadResult(true, 7).isFailure)
    check(first(arrayOf(42, 1).asGoSlice()) == 42)
    check(width(41.toGoInt32()).toInt() == 41)
    check(same(1, 1) && !same("a", "b") && same(code, code))
    println("type sets ok")
}
