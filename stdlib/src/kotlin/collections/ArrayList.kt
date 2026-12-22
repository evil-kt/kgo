@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED")
package kotlin.collections

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime

/** A growable list with constant-time indexed reads and writes. */
@GoRuntime("KList")
public open class ArrayList<E> : AbstractMutableList<E>, RandomAccess {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.EmptyArrayList[\$T0]()")
    public constructor() : super()
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewArrayList[\$T0](\$0)")
    public constructor(initialCapacity: Int) : super()
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CopyArrayList[\$T0](\$0)")
    public constructor(elements: Collection<E>) : super()

    @GoIntrinsic("\$0.Trim()")
    public fun trimToSize()
    @GoIntrinsic("\$0.EnsureCapacity(\$1)")
    public fun ensureCapacity(minCapacity: Int)
    @get:GoIntrinsic("\$0.Len()")
    public override val size: Int
    @GoIntrinsic("\$0.Len() == 0")
    public override fun isEmpty(): Boolean
    @GoIntrinsic("\$0.Contains(\$1)")
    public override operator fun contains(element: E): Boolean
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionContainsAll(\$0, \$1, false)")
    public override fun containsAll(elements: Collection<E>): Boolean
    @GoIntrinsic("\$0.Get(\$1)")
    public override operator fun get(index: Int): E
    @GoIntrinsic("\$0.IndexOf(\$1)")
    public override fun indexOf(element: E): Int
    @GoIntrinsic("\$0.LastIndexOf(\$1)")
    public override fun lastIndexOf(element: E): Int
    public override fun iterator(): MutableIterator<E>
    @GoIntrinsic("\$0.Add(\$1)")
    public override fun add(element: E): Boolean
    @GoIntrinsic("\$0.Remove(\$1)")
    public override fun remove(element: E): Boolean
    @GoIntrinsic("\$0.AddAll(\$1)")
    public override fun addAll(elements: Collection<E>): Boolean
    @GoIntrinsic("\$0.InsertAll(\$1, \$2)")
    public override fun addAll(index: Int, elements: Collection<E>): Boolean
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionRemoveAll(\$0, \$1, false)")
    public override fun removeAll(elements: Collection<E>): Boolean
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionRetainAll(\$0, \$1, false)")
    public override fun retainAll(elements: Collection<E>): Boolean
    @GoIntrinsic("\$0.Clear()")
    public override fun clear()
    @GoIntrinsic("\$0.Set(\$1, \$2)")
    public override operator fun set(index: Int, element: E): E
    @GoIntrinsic("\$0.Insert(\$1, \$2)")
    public override fun add(index: Int, element: E)
    @GoIntrinsic("\$0.RemoveAt(\$1)")
    public override fun removeAt(index: Int): E
    public override fun listIterator(): MutableListIterator<E>
    public override fun listIterator(index: Int): MutableListIterator<E>
    @GoIntrinsic("\$0.SubList(\$1, \$2)")
    public override fun subList(fromIndex: Int, toIndex: Int): MutableList<E>
    @GoIntrinsic("\$0.RemoveRange(\$1, \$2)")
    protected override fun removeRange(fromIndex: Int, toIndex: Int)
}
