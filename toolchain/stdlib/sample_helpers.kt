// Small concrete instances for abstract common API receivers.
private class SampleCollection : AbstractCollection<Int>() {
    private val data = listOf(3, 1, 2, 1)
    override val size: Int get() = data.size
    override fun iterator(): Iterator<Int> = data.iterator()
}

private class SampleMutableCollection : AbstractMutableCollection<Int>() {
    private val data = mutableListOf(3, 1, 2, 1)
    override val size: Int get() = data.size
    override fun iterator(): MutableIterator<Int> = data.iterator()
    override fun add(element: Int): Boolean = data.add(element)
}

private class SampleList : AbstractList<Int>() {
    private val data = listOf(3, 1, 2, 1)
    override val size: Int get() = data.size
    override fun get(index: Int): Int = data[index]
}

private class SampleMutableList : AbstractMutableList<Int>() {
    private val data = mutableListOf(3, 1, 2, 1)
    override val size: Int get() = data.size
    override fun get(index: Int): Int = data[index]
    override fun add(index: Int, element: Int) { data.add(index, element) }
    override fun set(index: Int, element: Int): Int = data.set(index, element)
    override fun removeAt(index: Int): Int = data.removeAt(index)
}

private class SampleSet : AbstractSet<Int>() {
    private val data = linkedSetOf(3, 1, 2)
    override val size: Int get() = data.size
    override fun iterator(): Iterator<Int> = data.iterator()
}

private class SampleMutableSet : AbstractMutableSet<Int>() {
    private val data = linkedSetOf(3, 1, 2)
    override val size: Int get() = data.size
    override fun iterator(): MutableIterator<Int> = data.iterator()
    override fun add(element: Int): Boolean = data.add(element)
}

private class SampleMap : AbstractMap<String, Int>() {
    private val data = linkedMapOf("a" to 3, "b" to 1)
    override val entries: Set<Map.Entry<String, Int>> get() = data.entries
}

private class SampleMutableMap : AbstractMutableMap<String, Int>() {
    private val data = linkedMapOf("a" to 3, "b" to 1)
    override val entries: MutableSet<MutableMap.MutableEntry<String, Int>> get() = data.entries
    override fun put(key: String, value: Int): Int? = data.put(key, value)
}

private class SampleOpenByte : OpenEndRange<Byte> {
    override val start: Byte = 1
    override val endExclusive: Byte = 5
}

private class SampleClosedByte : ClosedRange<Byte> {
    override val start: Byte = 1
    override val endInclusive: Byte = 5
}

private class SampleOpenShort : OpenEndRange<Short> {
    override val start: Short = 1
    override val endExclusive: Short = 5
}

private class SampleClosedShort : ClosedRange<Short> {
    override val start: Short = 1
    override val endInclusive: Short = 5
}

private class SampleFloatBounds : ClosedFloatingPointRange<Int> {
    override val start: Int = 1
    override val endInclusive: Int = 5
    override fun lessThanOrEquals(a: Int, b: Int): Boolean = a <= b
}

private class SampleContext : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<CoroutineContext.Element>
}

private val sampleMark = TestTimeSource().markNow()

private val a = 2

private class SampleIterator : AbstractIterator<Int>() {
    private var cursor = 0
    override fun computeNext() {
        if (cursor == 3) done() else setNext(++cursor)
    }
}

private class SampleProperty : ReadWriteProperty<Int, Int> {
    private var number = 5
    override fun getValue(thisRef: Int, property: KProperty<*>): Int = number
    override fun setValue(thisRef: Int, property: KProperty<*>, value: Int) { number = value }
}

private class SampleObservable : ObservableProperty<Int>(3)

private var sampleProperty = 3
private var Int.sampleExtension: Int
    get() = this + sampleProperty
    set(value) { sampleProperty = value - this }

private class SampleParameter {
    fun <Element : CharSequence> argument(): KTypeParameter =
        typeOf<List<Element>>().arguments.single().type!!.classifier as KTypeParameter
}

private class SampleInterceptor : AbstractCoroutineContextElement(ContinuationInterceptor), ContinuationInterceptor {
    var interceptions = 0
    var releases = 0
    override fun <T> interceptContinuation(continuation: Continuation<T>): Continuation<T> {
        interceptions++
        return continuation
    }
    override fun releaseInterceptedContinuation(continuation: Continuation<*>) { releases++ }
}
