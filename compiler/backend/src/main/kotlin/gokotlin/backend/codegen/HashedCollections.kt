// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package gokotlin.backend.codegen

/**
 * `Set` / `Map` whose keys a Go map cannot compare (a `List`, a class with its own `equals`, a `Double` ...) are `*rt.HashSet[E]` / `*rt.HashMap[K, V]`
 * (P-25, ADR-0043, `rt/hashmap.go`). Like the key structs of P-18 they have their own table of the operations that work: the Go form of each is a method
 * of the rt type, written in the template language of `@GoIntrinsic` so that the argument handling is the one of every other intrinsic. Any other
 * intrinsic on such a collection is reported, never generated wrong.
 */
object HashedCollections {
    /** The factories whose result is the hashed collection (there is no receiver to tell). */
    private val FACTORIES = mapOf(
        "setOf" to "`github.com/evil-kt/kgo/rt`.HashSetOf[\$T0](\$0)",
        "mutableSetOf" to "`github.com/evil-kt/kgo/rt`.HashSetOf[\$T0](\$0)",
        "hashSetOf" to "`github.com/evil-kt/kgo/rt`.HashSetOf[\$T0](\$0)",
        "emptySet" to "`github.com/evil-kt/kgo/rt`.HashSetOf[\$T0]()",
        "HashSet" to "`github.com/evil-kt/kgo/rt`.HashSetOf[\$T0]()",
        "mapOf" to "`github.com/evil-kt/kgo/rt`.HashMapOf[\$T0, \$T1](\$0)",
        "mutableMapOf" to "`github.com/evil-kt/kgo/rt`.HashMapOf[\$T0, \$T1](\$0)",
        "emptyMap" to "`github.com/evil-kt/kgo/rt`.HashMapOf[\$T0, \$T1]()",
        "HashMap" to "`github.com/evil-kt/kgo/rt`.HashMapOf[\$T0, \$T1]()",
        "LinkedHashMap" to "`github.com/evil-kt/kgo/rt`.HashMapOf[\$T0, \$T1]()",
    )

    fun isFactory(name: String): Boolean = name in FACTORIES

    private val SET = mapOf(
        "withIndex" to IntrinsicSpec("`github.com/evil-kt/kgo/rt`.IndexIterable[\$T0](\$0)",null),
        "sorted" to IntrinsicSpec("\$0.Sorted()", null),
        "asSequence" to IntrinsicSpec("\$0.All()", null),
        "toList" to IntrinsicSpec("\$0.Values()", null),
        "iterator" to IntrinsicSpec("\$0.Iterator()", null),
        "<get-size>" to IntrinsicSpec("\$0.Len()", null),
        "isEmpty" to IntrinsicSpec("\$0.Len() == 0", null),
        "contains" to IntrinsicSpec("\$0.Has(\$1)", null),
        "add" to IntrinsicSpec("\$0.Add(\$1)", null),
        "remove" to IntrinsicSpec("\$0.Remove(\$1)", null),
        "clear" to IntrinsicSpec("\$0.Clear()", null, statement = true),
    )

    private val MAP = mapOf(
        "asSequence" to IntrinsicSpec("\$0.Sequence()", null),
        "iterator" to IntrinsicSpec("\$0.Iterator()", null),
        "<get-size>" to IntrinsicSpec("\$0.Len()", null),
        "isEmpty" to IntrinsicSpec("\$0.Len() == 0", null),
        "containsValue" to IntrinsicSpec("`github.com/evil-kt/kgo/rt`.MapContainsValue(\$0, \$1, false)", null),
        "containsKey" to IntrinsicSpec("\$0.Has(\$1)", null),
        "getOrDefault" to IntrinsicSpec("\$0.GetOrDefault(\$1, \$2)", null),
        "get" to IntrinsicSpec("\$0.Lookup(\$1)", null, refTarget = "\$0.GetRef(\$1)"),
        "withDefault" to IntrinsicSpec("\$0.WithDefault(\$1)",null),
        "getValue" to IntrinsicSpec("\$0.GetValue(\$1)", null),
        "getOrZero" to IntrinsicSpec("\$0.GetRef(\$1)", null),
        "<get-keys>" to IntrinsicSpec("`github.com/evil-kt/kgo/rt`.MapKeysView(\$0)", null),
        "<get-values>" to IntrinsicSpec("`github.com/evil-kt/kgo/rt`.MapValuesView(\$0)", null),
        "<get-entries>" to IntrinsicSpec("`github.com/evil-kt/kgo/rt`.MapEntriesView(\$0)", null),
        "put" to IntrinsicSpec("\$0.Put(\$1, \$2)", null, statement = true),
        "set" to IntrinsicSpec("\$0.Put(\$1, \$2)", null, statement = true),
        "remove" to IntrinsicSpec("\$0.Remove(\$1)", null, statement = true),
        "clear" to IntrinsicSpec("\$0.Clear()", null, statement = true),
    )

    /** The spec of the member or function [name] on a hashed `Set` ([set]) or `Map`, or null when it has no hashed form. */
    fun spec(name: String, set: Boolean): IntrinsicSpec? = (if (set) SET else MAP)[name]

    /** The spec of the factory [name] (`setOf`, `mapOf`, `HashMap` ...), or null. */
    fun factory(name: String, params:Int=0, objectKeys:Boolean=false): IntrinsicSpec? =
        if (name in listOf("HashMap","LinkedHashMap") && params==1) IntrinsicSpec("\$0.Copy()",null)
        else FACTORIES[name]?.let {
            val target = if (!objectKeys) it else when (name) {
                "setOf", "emptySet" -> it.replace(".HashSetOf[",".KotlinReadOnlySetOf[")
                "mapOf", "emptyMap" -> it.replace(".HashMapOf[",".KotlinReadOnlyMapOf[")
                "hashSetOf" -> it.replace(".HashSetOf[",".KotlinHashSetOf[")
                else -> it.replace(".HashSetOf[",".KotlinSetOf[").replace(".HashMapOf[",".KotlinMapOf[")
            }
            IntrinsicSpec(target,null)
        }

    const val SUPPORTED = "supported are `m[k]`, `m[k] = v`, `k in s`, add, remove, put, containsKey, getOrDefault, getValue, size, isEmpty, clear, keys, values, entries, " +
        "the literals, for loops and everything written with them in the stdlib (toSet, distinct, groupBy, associateBy, filter, map ...)"
}
