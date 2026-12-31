package kgo.kcore

import dev.evilkt.kcore.compiler.*
import dev.evilkt.kcore.type.*
import java.nio.charset.StandardCharsets.UTF_8

/** The planner supplies authorized source texts, keyed by the path in kgobind.
 * Never open a file named by a header received from another process. */
class GoProjections(private val files: Map<String, Source> = emptyMap()) : ProjectionProvider {
    companion object {
        val codec = PayloadCodec("go.entry", 1) { fields -> fields.getValue("mode") }
        private val marker = Regex("""(?m)^[ \t]*// go-source (.+):(\d+):(\d+) (\w+) (.*)$""")
        private val annotation = Regex("""@gokotlin\.GoName\(([^\n]*)\)""")
        private val attr = Regex("""(\w+)\s*=\s*"([^"]*)""" + '"')

        /** go/token counts bytes from 1, Kotlin and IDE documents count UTF-16 units from 0. */
        fun token(source: Source, line: Int, column: Int, name: String): Span? {
            if (line < 1 || column < 1) return null
            val text = source.text
            var start = 0
            repeat(line - 1) {
                val eol = text.indexOf('\n', start)
                if (eol == -1) return null
                start = eol + 1
            }
            val bytes = text.substring(start, text.indexOf('\n', start).takeIf { it >= 0 } ?: text.length)
                .toByteArray(UTF_8)
            if (column - 1 >= bytes.size || bytes[column - 1].toInt() and 0xc0 == 0x80) return null
            val offset = start + String(bytes, 0, column - 1, UTF_8).length
            return if (text.startsWith(name, offset)) Span(source.path, offset, offset + name.length) else null
        }
    }

    override fun project(input: ModuleInput, headers: List<Source>, result: FrontendResult): ExternalSnapshot {
        val markers = headers.associate { it.path to marker.findAll(it.text).toList() }
        val nativeOwners = mutableMapOf<Pair<String, List<String>>, List<String>>()
        val entries = mutableListOf<ExternalBinding>()
        result.forEachHeader(headers) { file, owners, item, span ->
            if (!file.path.startsWith("bindings/go/")) return@forEachHeader
            val args = annotation.find(file.text, span.start)?.takeIf { it.range.first < span.end }
                ?.groupValues?.get(1) ?: return@forEachHeader
            val attributes = attr.findAll(args).associate { it.groupValues[1] to it.groupValues[2] }
            // Carrier records have no declaration of their own in Go.
            if (attributes["shape"] in setOf("results", "record")) return@forEachHeader
            val name = attributes["name"] ?: return@forEachHeader
            val pkg = attributes["pkg"] ?: file.path.removePrefix("bindings/go/").removeSuffix(".kt")
            val owner = nativeOwners[file.path to owners] ?: owners
            if (item is ClassDeclaration) nativeOwners[file.path to (owners + item.name)] = owner + name
            val kind = when (item) {
                is ClassDeclaration -> "type"
                is PropertyDeclaration -> "field"
                else -> if (owner.isEmpty()) "function" else "method"
            }
            val mode = when {
                "asResult = true" in args -> "result"
                "error = true" in args -> "throw"
                else -> attributes["shape"] ?: "direct"
            }
            val id = ExternalId(input.target, input.environment.variant,
                LinkName(input.name, pkg, owner, kind, name))
            val locations = markers.getValue(file.path)
            val i = locations.binarySearchBy(span.start) { it.range.first }
            val match = locations.getOrNull(if (i >= 0) i else -i - 2)
            val origin = match?.groupValues?.let { m ->
                files[m[1]]?.let { token(it, m[2].toIntOrNull() ?: 0, m[3].toIntOrNull() ?: 0, name) }
            }
            // A pointer and value receiver can expose the same Go member.
            val entry = (owners + item.name + mode).joinToString("/")
            entries += ExternalBinding(BindingId(id, entry), item.name, span, DeclarationOrigin(name, origin),
                codec.payload(mapOf("mode" to mode, "receiver" to attributes["recv"].orEmpty())),
                item is PropertyDeclaration && item.writeType != null)
        }
        return ExternalSnapshot.link(result, entries)
    }
}
