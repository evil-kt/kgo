import gokotlin.GoTags
import gokotlin.http.*
import gokotlin.httptest.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@GoTags("json")
class Batch(var numbers: List<Int> = emptyList())

@GoTags("json")
class Summary(val count: Int, val total: Int)

private suspend fun summarize(batch: Batch): Summary = coroutineScope {
    val count = async { batch.numbers.size }
    val total = batch.numbers.asFlow().onEach { yield() }.fold(0) { sum, n -> sum + n }
    Summary(count.await(), total)
}

fun main() {
    val handler = newServeMux {
        post("/sum") { response, request ->
            try {
                val batch = request.json(Batch(), maxBytes = 4096L)
                response.json(runBlocking { summarize(batch) })
            } catch (e: GoError) {
                response.text("invalid batch", 400)
            }
        }
    }
    // Drive a real Go ServeMux without opening a port.
    val ok = handler.serve("POST", "/sum", """{"numbers":[1,2,3,4]}""")
    check(ok.code == 200)
    println(ok.bodyText().trim())
    val bad = handler.serve("POST", "/sum", "{")
    check(bad.code == 400)
    println(bad.bodyText())
}
