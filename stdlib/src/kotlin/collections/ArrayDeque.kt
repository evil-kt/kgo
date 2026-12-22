@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY","NON_MEMBER_FUNCTION_NO_BODY","MUST_BE_INITIALIZED_OR_BE_ABSTRACT","MUST_BE_INITIALIZED")
package kotlin.collections

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime

@GoRuntime("Deque")
public class ArrayDeque<E> : AbstractMutableList<E> {
    @GoIntrinsic("\$0.SubList(\$1, \$2)")
    public override fun subList(fromIndex: Int, toIndex: Int): MutableList<E>
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionContainsAll(\$0, \$1, false)")
    public override fun containsAll(elements: Collection<E>): Boolean

    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewDeque[\$T0](0)")
    public constructor() : super()
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewDeque[\$T0](\$0)")
    public constructor(initialCapacity: Int) : super()
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.DequeFrom(\$0)")
    public constructor(elements: Collection<E>) : super()

    @get:GoIntrinsic("\$0.Len()")
    public override val size: Int
    @GoIntrinsic("\$0.Len() == 0")
    public override fun isEmpty(): Boolean
    @GoIntrinsic("\$0.Edge(false,false)")
    public fun first(): E
    @GoIntrinsic("\$0.EdgeOrNil(false,false)", refTarget = "\$0.EdgeRef(false,false)")
    public fun firstOrNull(): E?
    @GoIntrinsic("\$0.Edge(true,false)")
    public fun last(): E
    @GoIntrinsic("\$0.EdgeOrNil(true,false)", refTarget = "\$0.EdgeRef(true,false)")
    public fun lastOrNull(): E?
    @GoIntrinsic("\$0.AddFirst(\$1)")
    public fun addFirst(element: E)
    @GoIntrinsic("\$0.AddLast(\$1)")
    public fun addLast(element: E)
    @GoIntrinsic("\$0.Edge(false,true)")
    public fun removeFirst(): E
    @GoIntrinsic("\$0.EdgeOrNil(false,true)", refTarget = "\$0.EdgeRef(false,true)")
    public fun removeFirstOrNull(): E?
    @GoIntrinsic("\$0.Edge(true,true)")
    public fun removeLast(): E
    @GoIntrinsic("\$0.EdgeOrNil(true,true)", refTarget = "\$0.EdgeRef(true,true)")
    public fun removeLastOrNull(): E?
    @GoIntrinsic("\$0.AddLast(\$1)")
    public override fun add(element: E): Boolean
    @GoIntrinsic("\$0.Insert(\$1,\$2)")
    public override fun add(index: Int, element: E)
    @GoIntrinsic("\$0.AddAll(\$1)")
    public override fun addAll(elements: Collection<E>): Boolean
    @GoIntrinsic("\$0.InsertAll(\$1,\$2)")
    public override fun addAll(index: Int, elements: Collection<E>): Boolean
    @GoIntrinsic("\$0.Get(\$1)")
    public override operator fun get(index: Int): E
    @GoIntrinsic("\$0.Set(\$1,\$2)")
    public override operator fun set(index: Int, element: E): E
    @GoIntrinsic("\$0.Contains(\$1)")
    public override operator fun contains(element: E): Boolean
    @GoIntrinsic("\$0.IndexOf(\$1,false)")
    public override fun indexOf(element: E): Int
    @GoIntrinsic("\$0.IndexOf(\$1,true)")
    public override fun lastIndexOf(element: E): Int
    @GoIntrinsic("\$0.Remove(\$1)")
    public override fun remove(element: E): Boolean
    @GoIntrinsic("\$0.RemoveAt(\$1)")
    public override fun removeAt(index: Int): E
    @GoIntrinsic("\$0.Filter(\$1,false)")
    public override fun removeAll(elements: Collection<E>): Boolean
    @GoIntrinsic("\$0.Filter(\$1,true)")
    public override fun retainAll(elements: Collection<E>): Boolean
    @GoIntrinsic("\$0.Clear()")
    public override fun clear()
    @GoIntrinsic("\$0.RemoveRange(\$1, \$2)")
    protected override fun removeRange(fromIndex: Int, toIndex: Int)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionArray(\$0)")
    public override fun toArray(): Array<Any?>
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionArrayInto(\$0, \$1)")
    public override fun <T> toArray(array: Array<T>): Array<T>
    public override fun iterator(): MutableIterator<E>
    public override fun listIterator(): MutableListIterator<E>
    public override fun listIterator(index:Int): MutableListIterator<E>
    @GoIntrinsic("\$0.Values()")
    public fun toList(): List<E>
    @GoIntrinsic("\$0.String()")
    public override fun toString(): String

    // Also used by platform-independent collection invariants.
    @GoIntrinsic("\$0.Structure(\$1)")
    internal fun internalStructure(structure: (head: Int, elements: Array<Any?>) -> Unit)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionArray(\$0)")
    internal fun testToArray(): Array<Any?>
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionArrayInto(\$0, \$1)")
    internal fun <T> testToArray(array: Array<T>): Array<T>
    @GoIntrinsic("\$0.RemoveRange(\$1, \$2)")
    internal fun testRemoveRange(fromIndex: Int, toIndex: Int)
}
