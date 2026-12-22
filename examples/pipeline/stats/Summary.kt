@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package stats

import go.strconv.atoi
import go.strings.cut
import go.strings.trimSpace
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private data class Sample(val key: String, val count: Int)

private suspend fun parse(line: String): Sample {
    val (name, value, found) = cut(line, ":")
    require(found && name.isNotBlank()) { "Expected a nonempty category and a count" }
    yield()
    val (count, failure) = atoi(trimSpace(value))
    if (failure != null) throw failure
    return Sample(trimSpace(name), count)
}

/** For Go clients that only want the final report. */
@Throws(IllegalArgumentException::class, GoError::class)
fun summarize(lines: Array<String>): String = summarizeBatches(lines, 64).second

/**
 * Each group launches at most window children. All must complete before
 * the next group starts. awaitAll keeps the results in input order.
 * A failed child cancels its siblings. Go receives an error after cleanup.
 */
@Throws(IllegalArgumentException::class, GoError::class)
fun summarizeBatches(lines: Array<String>, window: Int): Pair<Int, String> = runBlocking {
    require(window > 0) { "window must be positive" }
    val workers = Dispatchers.Default.limitedParallelism(window, "sample readers")
    val totals = linkedMapOf<String, Int>()
    var processed = 0
    lines.asFlow().chunked(window).collect { batch ->
        val records = batch.map { line -> async(workers) { parse(line) } }.awaitAll()
        val partial = records.groupingBy { it.key }.fold(0) { total, item -> total + item.count }
        for ((key, count) in partial) {
            totals[key] = (totals[key] ?: 0) + count
        }
        processed += records.size
    }
    processed to totals.entries.joinToString(", ") { entry -> entry.key + "=" + entry.value }
}
