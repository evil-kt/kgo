package main

import go.github.com.google.uuid.UUID
import go.github.com.google.uuid.parse
import go.github.com.google.uuid.parseOrThrow
import go.github.com.google.uuid.parseResult
import go.io.Reader
import kotlin.go.GoSlice
import kotlin.go.asGoSlice
import go.io.eof
import go.io.readOrThrow
import go.io.readResult
import go.net.url.URL
import go.net.url.URLPtr
import go.net.url.parseOrThrow as parseUrl

fun decode(text: String): UUID = parseOrThrow(text)
fun valid(text: String) = parseResult(text).isSuccess
fun failsWithGoError(text: String): Boolean = try {
    parseOrThrow(text)
    false
} catch (err: GoError) {
    true
}

fun observed(text: String): String {
    val (id, err) = parse(text)
    return id.string() + "|" + (err != null)
}

fun edit(first: String, second: String): String {
    val original = decode(first)
    var copy = original
    copy.unmarshalTextOrThrow(second.encodeToByteArray())
    return original.string() + "|" + copy.string()
}

fun withFirstByte(id: UUID): UUID {
    var next = id
    check(next.size == 16)
    next[0] = 7u
    return next
}

fun same(a: UUID, b: UUID) = a == b

fun viaAddress(text: String): UUID {
    var value = UUID()
    val address = value.address()
    check(address.unmarshalText(text.encodeToByteArray()) == null)
    return value
}

fun openUrl(text: String): URLPtr = parseUrl(text)

fun withHost(url: URL, host: String): URL {
    var copy = url
    copy.host = host
    return copy
}

fun changeHost(url: URLPtr, host: String) {
    url.host = host
}

fun readChunk(input: Reader): String {
    val buffer = ByteArray(32)
    val (n, err) = input.read(buffer.asGoSlice())
    return buffer.decodeToString(0, n) + "|" + (err != null)
}

// A Kotlin implementation only supplies the real Go method. The two
// convenience views are generated inline extensions of the interface.
class LastByte : Reader {
    override fun read(p: GoSlice<UByte>): Pair<Int, GoError?> {
        if (p.isEmpty()) return 0 to eof
        p[0] = 65u
        return 1 to eof
    }
}

fun createReader(): Reader = LastByte()

fun checkViews(reader: Reader): Boolean {
    val result = reader.readResult(ByteArray(1).asGoSlice())
    val failed = try {
        reader.readOrThrow(ByteArray(1).asGoSlice())
        false
    } catch (e: GoError) {
        true
    }
    return result.isFailure && failed
}
