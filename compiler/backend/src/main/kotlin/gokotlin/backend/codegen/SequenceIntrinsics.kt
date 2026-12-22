package gokotlin.backend.codegen

/**
 * The source backend can use iter.Seq directly. The typed backend must
 * retain iterator factories for operations that observe creation of an
 * iterator. Match runtime targets, not user functions with similar names.
 * Unlisted operations consume the Go traversal returned by All().
 */
object SequenceIntrinsics {
    private val replacements = mapOf(
        "SeqFromFactory" to "KSequenceFromFactory",
        "IteratorSequence" to "KIteratorSequence",
        "SeqOnce" to "KSequenceOnce",
        "EmptySequence" to "EmptyKSequence",
        "NewSequence" to "NewKSequence",
        "IndexIterable" to "KIndexIterable",
        "IndexArray" to "KIndexArray",
        "IndexIterator" to "KIndexIterator",
    ) + listOf(
        "SeqOfIterable", "SeqAsIterable", "SeqIfEmpty", "SeqAny", "SeqPlus", "SeqAppend",
        "SeqMap", "SeqMapIndexed", "SeqFilter", "SeqFilterNot", "SeqFilterIndexed",
        "SeqOnEach", "SeqOnEachIndexed", "SeqDistinctBy", "SeqIndexedValues",
        "SeqTake", "SeqDrop", "SeqTakeWhile", "SeqDropWhile",
        "SeqFlatMap", "SeqFlatten", "SeqZip", "SeqZipWith",
    ).associateWith { "K$it" }

    private const val PREFIX = "`${Templates.RT}`."

    fun typed(spec: IntrinsicSpec): IntrinsicSpec? {
        if (spec.target == "\$0.YieldAll(ctx, \$1)")
            return IntrinsicSpec("\$0.YieldSequence(ctx, \$1)", null, statement = true)
        if (!spec.target.startsWith(PREFIX)) return null
        val suffix = spec.target.removePrefix(PREFIX)
        val name = suffix.substringBefore('(').substringBefore('[')
        if (name == "IndexedValue") return IntrinsicSpec("&" + spec.target, null)
        if (name == "SeqIterator") return IntrinsicSpec("\$0.Iterator()", null)
        val next = replacements[name] ?: return null
        return IntrinsicSpec(PREFIX + next + suffix.removePrefix(name), spec.into, spec.statement)
    }
}
