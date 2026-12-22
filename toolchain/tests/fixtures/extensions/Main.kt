import go.encoding.json.marshal
import go.os.readFile
import go.os.readFileOrThrow
import go.sort.ints
import go.strconv.atoi
import go.strconv.atoiOrThrow
import go.strings.fields
import go.strings.join
import go.strings.trimSpace
import gokotlin.GoTags
import gokotlin.GoTag
import gokotlin.concurrent.milliseconds
import gokotlin.fs.readText
import gokotlin.fs.readTextOrNull
import gokotlin.fs.withTempDir
import gokotlin.fs.writeText
import gokotlin.http.*
import gokotlin.httptest.*
import gokotlin.json.*
import gokotlin.slog.*
import gokotlin.exec.*
import gokotlin.sql.*
import gokotlin.testing.*

@GoTags("json")
class Packet(
    var id: Int = 42,
    @GoTag.Json(name = "items") var labels: List<String> = emptyList(),
    var counters: Map<String, Int> = emptyMap(),
    private val secret: String = "hidden"
)

@GoTags("json")
class WithArrays(
    var ids: Array<Int?> = arrayOf(8),
    var tags: Set<String> = emptySet(),
    var unchanged: List<Int> = listOf(4)
)

fun main() {
    // The native SDK projection remains usable when extensions load richer bindings.
    check(atoi("12").first == 12 && atoi("x").second != null)
    check(runCatching { atoiOrThrow("x") }.exceptionOrNull() is GoError)
    val arr = intArrayOf(2, 1)
    ints(arr)
    check(arr[0] == 1)
    check(join(fields("x y"), ",") == "x,y")
    check(marshal(42).first.decodeToString() == "42")
    val label = withTempDir { dir ->
        val file = "$dir/name"
        writeText(file, "   Kotlin/Go  \n")
        check(readFile(file).first.decodeToString() == readText(file))
        check(readFile(file).second == null && readFile("$dir/missing").second != null)
        check(readTextOrNull("$dir/missing") == null)
        check(readFileOrThrow(file).decodeToString() == readText(file))
        trimSpace(readText(file))
    }
    val router = newServeMux {
        get("/hello") { w, request ->
            w.text(label + " " + (request.query("who") ?: "friend"))
        }
    }
    println(router.serve("GET", "/hello?who=MixGo").bodyText())
    println(router.serve("GET", "/hello").bodyText())
    println(25.milliseconds.toString())
    val packet = """{"items":["alpha","beta"],"counters":{"x":3}}""".decodeJson(Packet())
    check(packet.id == 42)
    println(packet.labels.joinToString("/"))
    println(packet.counters["x"])
    println(packet.toJson())
    check(Packet().labels.isEmpty() && Packet().counters.isEmpty())
    val dto = WithArrays()
    val before = dto.ids
    val unchanged = dto.unchanged
    """{"ids":[0,null,3],"tags":["shared","shared"]}""".decodeJson(dto)
    check(dto.ids.contentToString() == "[0, null, 3]")
    check(before.size == 1 && before[0] == 8 && dto.unchanged === unchanged)
    check(dto.tags.size == 1 && dto.toJson().contains("[0,null,3]"))
    val empty = emptyList<String>()
    val replacement = """["ready"]""".decodeJson(empty)
    check(empty.isEmpty() && replacement.single() == "ready")
}
