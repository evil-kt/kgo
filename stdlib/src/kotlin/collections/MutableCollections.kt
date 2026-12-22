// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED")

package kotlin.collections

import kotlin.contracts.*

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime
import gokotlin.internal.getOrZero

// Kotlin/Go keeps lists, sets and backed views as reference objects.
// ListIntrinsics and HashedCollections supply the matching object methods.
// The slice templates are also used by the standalone source backend.

public interface MutableCollection<E> : Collection<E>, MutableIterable<E> {
    public override operator fun iterator(): MutableIterator<E>
    @GoIntrinsic("\$0.Remove(\$1)")
    public fun remove(element: E): Boolean
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionAddAll(\$0, \$1, false)")
    public fun addAll(elements: Collection<E>): Boolean
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionRemoveAll(\$0, \$1, false)")
    public fun removeAll(elements: Collection<E>): Boolean
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionRetainAll(\$0, \$1, false)")
    public fun retainAll(elements: Collection<E>): Boolean

    @GoIntrinsic("\$0.Add(\$1)")
    public fun add(element:E):Boolean
    @GoIntrinsic("\$0.Clear()")
    public fun clear()
}

public interface MutableList<E> : List<E>, MutableCollection<E> {
    @GoIntrinsic("\$0.SubList(\$1, \$2)")
    public override fun subList(fromIndex: Int, toIndex: Int): MutableList<E>
    @GoIntrinsic("\$0.InsertAll(\$1, \$2)")
    public fun addAll(index: Int, elements: Collection<E>): Boolean
    @GoIntrinsic("\$0.Remove(\$1)")
    public override fun remove(element: E): Boolean
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionRemoveAll(\$0, \$1, false)")
    public override fun removeAll(elements: Collection<E>): Boolean
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionRetainAll(\$0, \$1, false)")
    public override fun retainAll(elements: Collection<E>): Boolean

    public override fun listIterator():MutableListIterator<E>
    public override fun listIterator(index:Int):MutableListIterator<E>

    @GoIntrinsic("append(\$0, \$1)", into = "\$0")
    public override fun add(element: E): Boolean

    /** Inserts [element] before the one at [index] (0..size, else a Go panic: Kotlin throws `IndexOutOfBoundsException`, P-116). */
    @GoIntrinsic("slices.Insert(\$0, \$1, \$2)", into = "\$0")
    public fun add(index: Int, element: E)

    @GoIntrinsic("append(\$0, \$1...)", into = "\$0")
    public override fun addAll(elements: Collection<E>): Boolean

    @GoIntrinsic("\$2", into = "\$0[\$1]")
    public operator fun set(index: Int, element: E): E

    @GoIntrinsic("slices.Delete(\$0, \$1, \$1 + 1)", into = "\$0")
    public fun removeAt(index: Int): E

    @GoIntrinsic("\$0[:0]", into = "\$0")
    public override fun clear()
}

public interface MutableSet<E> : Set<E>, MutableCollection<E> {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionAddAll(\$0, \$1, false)")
    public override fun addAll(elements: Collection<E>): Boolean
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionRemoveAll(\$0, \$1, false)")
    public override fun removeAll(elements: Collection<E>): Boolean
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionRetainAll(\$0, \$1, false)")
    public override fun retainAll(elements: Collection<E>): Boolean

    @GoIntrinsic("struct{}{}", into = "\$0[\$1]")
    public override fun add(element: E): Boolean

    @GoIntrinsic("delete(\$0, \$1)", statement = true)
    public override fun remove(element: E): Boolean

    @GoIntrinsic("clear(\$0)", statement = true)
    public override fun clear()
}

/** All three operations return whether membership changed. */
public inline fun <E> MutableSet<E>.addAll(elements: Collection<E>): Boolean {
    val before = size
    for (x in elements) add(x)
    return before != size
}

public inline fun <E> MutableSet<E>.removeAll(elements: Collection<E>): Boolean {
    val before = size
    for (x in elements) remove(x)
    return before != size
}

public inline fun <E> MutableSet<E>.retainAll(elements: Collection<E>): Boolean {
    val keep = HashSet(elements)
    val before = size
    for (x in this) if (x !in keep) remove(x)
    return before != size
}

public interface MutableMap<K, V> : Map<K, V> {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.MapPutAll(\$0, \$1, false)")
    public fun putAll(from: Map<out K, V>)

    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.MapKeysView(\$0)")
    public override val keys:MutableSet<K>
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.MapValuesView(\$0)")
    public override val values:MutableCollection<V>
    @GoIntrinsic("\$2", into = "\$0[\$1]")
    public fun put(key: K, value: V): V?

    @GoIntrinsic("delete(\$0, \$1)", statement = true)
    public fun remove(key: K): V?

    @GoIntrinsic("clear(\$0)", statement = true)
    public fun clear()

    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.MutableEntries(\$0)")
    public override val entries:MutableSet<MutableEntry<K,V>>

    @GoRuntime("MutableEntry")
    public interface MutableEntry<K, V> : Map.Entry<K, V>{
        @get:GoIntrinsic("\$0.CurrentKey()")
        override val key: K
        @get:GoIntrinsic("\$0.Current()")
        override val value:V
        @GoIntrinsic("\$0.SetValue(\$1)")
        public fun setValue(newValue:V):V
    }
}

@GoIntrinsic("\$2", into = "\$0[\$1]")
public operator fun <K, V> MutableMap<K, V>.set(key: K, value: V)

/** `list.remove(x)`: the first element equal to [element] by `==` (P-176). Written over `indexOf` / `removeAt`, no Go function exists. */
public inline fun <E> MutableList<E>.remove(element: E): Boolean {
    val index = indexOf(element)
    if (index >= 0) removeAt(index)
    return index >= 0
}

public inline fun <K, V> MutableMap<K, V>.getOrPut(key: K, defaultValue: () -> V): V {
    contract { callsInPlace(defaultValue, InvocationKind.AT_MOST_ONCE) }
    val previous = this[key]
    if (previous != null) return previous
    val result = defaultValue()
    this[key] = result
    return result
}

/** `ms += x` on a `val` list (Q434, P-129): `ms.add(x)`. A `var` of a read-only list keeps `plus`. */
public inline operator fun <E> MutableList<E>.plusAssign(element: E) {
    add(element)
}

public inline operator fun <E> MutableList<E>.plusAssign(elements: Collection<E>) {
    addAll(elements)
}

public inline operator fun <E> MutableList<E>.minusAssign(element: E) {
    remove(element)
}

/** Sorts the list in place by [comparator], stably (`slices.SortStableFunc`, P-129). */
@GoIntrinsic("slices.SortStableFunc(\$0, \$1.Compare)", statement = true)
public fun <T> MutableList<T>.sortWith(comparator: Comparator<T>)

// The in-place sorts of a MutableList (GK-012): the same Go calls as Array.sort (`slices.Sort`, `rt.SortInPlace` for a class with `compareTo`,
// `rt.SortInPlace` for Double / Float: NaN last) and the stable `sortStableInPlace` of sortedBy / sortedWith (Transforms.kt).

/** Sorts the list in place, in the order of `compareTo` (`slices.Sort`; a class with `compareTo` uses `rt.SortInPlace`). */
@GoIntrinsic("slices.Sort(\$0)", statement = true, unorderedTarget = "`github.com/evil-kt/kgo/rt`.SortInPlace(\$0)")
public fun <T : Comparable<T>> MutableList<T>.sort()

/** Sorts the list in place, largest first; equal elements keep their order. */
public inline fun <T : Comparable<T>> MutableList<T>.sortDescending() {
    sortStableInPlace { a, b ->
        if (a < b) 1 else if (a > b) -1 else 0
    }
}

/** Sorts the list in place by the value of [selector], smallest first; stable (equal keys keep their order). */
public inline fun <T, K : Comparable<K>> MutableList<T>.sortBy(crossinline selector: (T) -> K?) {
    sortStableInPlace { a, b ->
        val x = selector(a)
        val y = selector(b)
        compareValues(x,y)
    }
}

/** As [sortBy], with the elements of larger keys first; equal keys keep their order. */
public inline fun <T, K : Comparable<K>> MutableList<T>.sortByDescending(crossinline selector: (T) -> K?) {
    sortStableInPlace { a, b ->
        val x = selector(a)
        val y = selector(b)
        compareValues(y,x)
    }
}

// P-335 (MK-25): `addAll` of an array, a loop of `add` calls; like the set forms above it returns Unit, not Kotlin's Boolean. As in Kotlin there is one
// `Array<out E>` form: a second, invariant `addAll(Array<E>)` made `buildList { addAll(outArray) }` infer a captured `out` element type, an error (Q852).
// P-337 (MK-35): when the array's element type is the list's own (the same Go slice type), the compiler calls [appendArray] instead, one Go `append`
// (`*l = append(*l, arr...)`); an array of a subtype (`Array<Circle>` into a `MutableList<Shape>`, another Go slice type) keeps the loop, which converts
// each element.

/** The one-`append` form of `addAll(array)`, for an array of the list's own element type. Hidden: the compiler calls it (P-337, Q852). */
@Deprecated("the compiler calls this for addAll(array)", level = DeprecationLevel.HIDDEN)
@GoIntrinsic("append(\$0, \$1...)", into = "\$0")
public fun <E> MutableList<E>.appendArray(elements: Array<out E>): Boolean

/** Appends every element of [elements] to the list. */
public inline fun <E> MutableList<E>.addAll(elements: Array<out E>): Boolean {
    for (x in elements) add(x)
    return elements.isNotEmpty()
}

/** Adds every element of [elements] to the set. */
public inline fun <E> MutableSet<E>.addAll(elements: Array<out E>): Boolean {
    val before = size
    for (x in elements) add(x)
    return before != size
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ProjectedRemoveElement(\$0, \$1)")
public fun <@kotlin.internal.OnlyInputTypes T> MutableCollection<out T>.remove(element: T): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ProjectedRemoveAll(\$0, \$1)")
public fun <@kotlin.internal.OnlyInputTypes T> MutableCollection<out T>.removeAll(elements: Collection<T>): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.ProjectedRetainAll(\$0, \$1)")
public fun <@kotlin.internal.OnlyInputTypes T> MutableCollection<out T>.retainAll(elements: Collection<T>): Boolean

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.MutableMapIterator(\$0)")
public operator fun <K,V> MutableMap<K,V>.iterator():MutableIterator<MutableMap.MutableEntry<K,V>>
