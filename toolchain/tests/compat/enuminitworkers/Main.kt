import kotlinx.coroutines.*

private val initialized = mutableListOf<String>()

private enum class Work(val id: Int) {
    FIRST(2), SECOND(7);
    val checksum = id * 3
    init { initialized.add("$id:$checksum") }
}

fun main() = runBlocking {
    println(initialized.size)
    val answers = (1..64).map { i ->
        async(Dispatchers.Default) {
            yield()
            when (i % 4) {
                0 -> Work.FIRST.checksum
                1 -> Work.entries.last().checksum
                2 -> Work.valueOf("FIRST").checksum
                else -> enumValues<Work>()[1].checksum
            }
        }
    }.awaitAll()
    println(answers.sum())
    println(initialized)
}
