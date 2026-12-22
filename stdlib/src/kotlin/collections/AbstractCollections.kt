@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY","MUST_BE_INITIALIZED_OR_BE_ABSTRACT","MUST_BE_INITIALIZED")
package kotlin.collections

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime

@GoRuntime("AbstractIterator")
public abstract class AbstractIterator<T> : Iterator<T> {
    @GoIntrinsic("\$0.HasNext()")
    public final override fun hasNext(): Boolean
    @GoIntrinsic("\$0.Next()")
    public final override fun next(): T
    protected abstract fun computeNext()
    @GoIntrinsic("\$0.SetNext(\$1)")
    protected fun setNext(value:T)
    @GoIntrinsic("\$0.Done()")
    protected fun done()
}

@GoRuntime("AbstractCollection")
public abstract class AbstractCollection<out E> protected constructor():Collection<E>{
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionContainsAll(\$0, \$1, false)")
    public override fun containsAll(elements: Collection<@UnsafeVariance E>): Boolean

    @get:GoIntrinsic("\$0.Len()")
    public abstract override val size:Int
    public abstract override fun iterator():Iterator<E>
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionArray(\$0)")
    protected open fun toArray(): Array<Any?>
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionArrayInto(\$0, \$1)")
    protected open fun <T> toArray(array: Array<T>): Array<T>
    @GoIntrinsic("\$0.Len() == 0")
    public override fun isEmpty():Boolean
    @GoIntrinsic("\$0.Contains(\$1)")
    public override fun contains(element:@UnsafeVariance E):Boolean
    @GoIntrinsic("\$0.String()")
    public override fun toString():String
}

@GoRuntime("AbstractCollection")
public abstract class AbstractMutableCollection<E> protected constructor():AbstractCollection<E>(),MutableCollection<E>{
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionAddAll(\$0, \$1, false)")
    public override fun addAll(elements: Collection<E>): Boolean
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionRemoveAll(\$0, \$1, false)")
    public override fun removeAll(elements: Collection<E>): Boolean
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionRetainAll(\$0, \$1, false)")
    public override fun retainAll(elements: Collection<E>): Boolean

    @get:GoIntrinsic("\$0.Len()")
    public abstract override val size:Int
    public abstract override fun iterator():MutableIterator<E>
    @GoIntrinsic("\$0.Add(\$1)")
    public abstract override fun add(element:E):Boolean
    @GoIntrinsic("\$0.Clear()")
    public override fun clear()
    @GoIntrinsic("\$0.Remove(\$1)")
    public override fun remove(element:E):Boolean
}

@GoRuntime("KList")
public abstract class AbstractList<out E> protected constructor():AbstractCollection<E>(),List<E>{
    internal companion object {
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NextListCapacity(\$0, \$1)")
        internal fun newCapacity(oldCapacity: Int, minCapacity: Int): Int
    }

    @get:GoIntrinsic("\$0.Len()")
    public abstract override val size:Int
    @GoIntrinsic("\$0.Get(\$1)")
    public abstract override operator fun get(index:Int):E
    @GoIntrinsic("\$0.Iterator()")
    public override fun iterator():Iterator<E>
    @GoIntrinsic("\$0.IndexOf(\$1)")
    public override fun indexOf(element:@UnsafeVariance E):Int
    @GoIntrinsic("\$0.LastIndexOf(\$1)")
    public override fun lastIndexOf(element:@UnsafeVariance E):Int
    public override fun listIterator():ListIterator<E>
    public override fun listIterator(index:Int):ListIterator<E>
    @GoIntrinsic("\$0.SubList(\$1,\$2)")
    public override fun subList(fromIndex:Int,toIndex:Int):List<E>
    @GoIntrinsic("\$0.Equals(\$1)")
    public override fun equals(other:Any?):Boolean
    @GoIntrinsic("\$0.HashCode()")
    public override fun hashCode():Int
}

@GoRuntime("KList")
public abstract class AbstractMutableList<E> protected constructor():AbstractList<E>(),MutableList<E>{
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionRemoveAll(\$0, \$1, false)")
    public override fun removeAll(elements: Collection<E>): Boolean
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionRetainAll(\$0, \$1, false)")
    public override fun retainAll(elements: Collection<E>): Boolean

    @get:GoIntrinsic("\$0.Len()")
    public abstract override val size:Int
    @GoIntrinsic("\$0.Get(\$1)")
    public abstract override operator fun get(index:Int):E
    @GoIntrinsic("\$0.Set(\$1, \$2)")
    public abstract override operator fun set(index:Int,element:E):E
    @GoIntrinsic("\$0.Insert(\$1, \$2)")
    public abstract override fun add(index:Int,element:E)
    @GoIntrinsic("\$0.RemoveAt(\$1)")
    public abstract override fun removeAt(index:Int):E
    @GoIntrinsic("\$0.Add(\$1)")
    public override fun add(element:E):Boolean
    @GoIntrinsic("\$0.AddAll(\$1)")
    public override fun addAll(elements:Collection<E>):Boolean
    @GoIntrinsic("\$0.InsertAll(\$1,\$2)")
    public override fun addAll(index:Int,elements:Collection<E>):Boolean
    @GoIntrinsic("\$0.Clear()")
    public override fun clear()
    @GoIntrinsic("\$0.Remove(\$1)")
    public override fun remove(element:E):Boolean
    public override fun iterator():MutableIterator<E>
    public override fun listIterator():MutableListIterator<E>
    public override fun listIterator(index:Int):MutableListIterator<E>
    @GoIntrinsic("\$0.SubList(\$1,\$2)")
    public override fun subList(fromIndex:Int,toIndex:Int):MutableList<E>
    protected open fun removeRange(fromIndex:Int,toIndex:Int) {
        var n=toIndex-fromIndex
        while(n-->0)removeAt(fromIndex)
    }
}

@GoRuntime("HashSet")
public abstract class AbstractSet<out E> protected constructor():AbstractCollection<E>(),Set<E>{
    @GoIntrinsic("\$0.Has(\$1)")
    public override fun contains(element:@UnsafeVariance E):Boolean
    @GoIntrinsic("\$0.Equals(\$1)")
    public override fun equals(other:Any?):Boolean
    @GoIntrinsic("\$0.HashCode()")
    public override fun hashCode():Int
}

@GoRuntime("HashSet")
public abstract class AbstractMutableSet<E> protected constructor():AbstractSet<E>(),MutableSet<E>{
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionAddAll(\$0, \$1, false)")
    public override fun addAll(elements: Collection<E>): Boolean
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionRemoveAll(\$0, \$1, false)")
    public override fun removeAll(elements: Collection<E>): Boolean
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CollectionRetainAll(\$0, \$1, false)")
    public override fun retainAll(elements: Collection<E>): Boolean

    @get:GoIntrinsic("\$0.Len()")
    public abstract override val size:Int
    public abstract override fun iterator():MutableIterator<E>
    @GoIntrinsic("\$0.Add(\$1)")
    public abstract override fun add(element:E):Boolean
    @GoIntrinsic("\$0.Remove(\$1)")
    public override fun remove(element:E):Boolean
    @GoIntrinsic("\$0.Clear()")
    public override fun clear()
}

@GoRuntime("HashMap")
public abstract class AbstractMap<K,out V> protected constructor() : Map<K,V>{
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.MapContainsValue(\$0, \$1, false)")
    public override fun containsValue(value: @UnsafeVariance V): Boolean

    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.MapEntriesView(\$0)")
    public abstract override val entries:Set<Map.Entry<K,V>>
    @get:GoIntrinsic("\$0.Len()")
    public override val size:Int
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.MapKeysView(\$0)")
    public override val keys:Set<K>
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.MapValuesView(\$0)")
    public override val values:Collection<V>
    @GoIntrinsic("\$0.Len() == 0")
    public override fun isEmpty():Boolean
    @GoIntrinsic("\$0.Has(\$1)")
    public override fun containsKey(key:K):Boolean
    @GoIntrinsic("\$0.Lookup(\$1)",refTarget="\$0.GetRef(\$1)")
    public override operator fun get(key:K):V?
    @GoIntrinsic("\$0.GetOrDefault(\$1,\$2)")
    public override fun getOrDefault(key:K,defaultValue:@UnsafeVariance V):V
    @GoIntrinsic("\$0.Equals(\$1)")
    public override fun equals(other:Any?):Boolean
    @GoIntrinsic("\$0.HashCode()")
    public override fun hashCode():Int
    @GoIntrinsic("\$0.String()")
    public override fun toString():String
}

@GoRuntime("HashMap")
public abstract class AbstractMutableMap<K,V> protected constructor() : AbstractMap<K,V>(),MutableMap<K,V>{
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.MapPutAll(\$0, \$1, false)")
    public override fun putAll(from: Map<out K, V>)

    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.MutableEntries(\$0)")
    public abstract override val entries:MutableSet<MutableMap.MutableEntry<K,V>>
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.MapKeysView(\$0)")
    public override val keys:MutableSet<K>
    @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.MapValuesView(\$0)")
    public override val values:MutableCollection<V>
    @GoIntrinsic("\$2", into = "\$0[\$1]")
    public abstract override fun put(key:K,value:V):V?
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ProjectedLookup[\$R](\$0, \$1, true)")
    public override fun remove(key:K):V? {
        val old=this[key]
        keys.remove(key)
        return old
    }
    @GoIntrinsic("\$0.Clear()")
    public override fun clear()
}
