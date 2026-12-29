package kgo.kcore

import dev.evilkt.kcore.compiler.*
import dev.evilkt.kcore.k2.NativeCompiler
import dev.evilkt.kcore.k2.NativeFrontend
import dev.evilkt.kcore.k2.NativeSession
import gokotlin.frontend.FrontendBridge
import gokotlin.frontend.FrontendResult as GoResult
import gokotlin.frontend.Severity
import kgo.lowerGoAssignments
import kgo.prepareGoSignatures
import java.nio.file.Path

/**
 * The Go planner selects the module, the binding files and the target stdlib.
 * This provider consumes the actual Kotlin headers, including same-package
 * declarations, without translating them to JVM placeholders.
 */
class KgoPlatform(
    private val goSources: Map<String, Source> = emptyMap(),
    private val plugins: (ModuleInput) -> List<FrontendExtension> = { emptyList() }
) : PlatformWithExtensions {
    override val id = "kgo"
    override fun prepare(input: ModuleInput) = Contribution(headers = input.bindings)
    override fun extensions(input: ModuleInput) = plugins(input)

    /** The default installation is explicit so the CLI's sample provider cannot shadow it. */
    fun frontend(consume: ((GoResult.Success, FrontendResult) -> Unit)? = null) =
        Frontend(Platforms(listOf(this)), NativeFrontend(NativeCompiler { input, headers, session ->
            KgoCompiler.compile(input, headers, session, GoProjections(goSources))
        }, consume))
}

/**
 * One prepared module per request. The application supplies raw Kotlin binding
 * sources under bindings/ and may synchronously continue with the checked IR.
 * The shared snapshot never contains Go's compiler objects or its stdlib tree.
 */
object KgoCompiler : NativeCompiler<GoResult.Success> {
    override fun compile(
        input: ModuleInput, headers: List<Source>, session: NativeSession<GoResult.Success>
    ) = compile(input, headers, session, GoProjections())

    internal fun compile(input: ModuleInput, headers: List<Source>,
                         session: NativeSession<GoResult.Success>, projections: ProjectionProvider) {
        require(input.target == "kgo")
        require(input.languageVersion == null && input.apiVersion == null) {
            "The selected Go engine fixes the Kotlin language and API versions"
        }
        val all = (input.sources + headers).associateBy { it.path }
        require(all.size == input.sources.size + headers.size)
        val marker = Path.of("bindings/GoStruct.kt")
        require(headers.any { it.path == marker.toString() }) { "Missing GoStruct.kt binding" }
        fun report(d: gokotlin.frontend.Diagnostic) {
            val span = d.file?.let { all[it]?.position(d.line, d.col) }
            session.report(Diagnostic(d.message, d.severity == Severity.ERROR, span, d.id.ifEmpty { null }))
        }
        val result = FrontendBridge.analyzeSources(
            input.name,
            input.sources.associate { it.path to it.text },
            headers.associate { it.path to it.text },
            session.registrars()
        ) { files ->
            session.capture(files) { file -> file.sourceFile?.path?.let { all[it]?.path } }
            session.project(projections, input, headers)
        }
        result.diagnostics.forEach(::report)
        if (result !is GoResult.Success) return
        val stubs = headers.mapTo(mutableSetOf()) { Path.of(it.path) }
        prepareGoSignatures(result, stubs.filterTo(mutableSetOf()) { it.startsWith("bindings/go") })
        if (lowerGoAssignments(result, stubs, marker, ::report)) session.deliver(result)
    }

    // FIR and IR positions are 1-based line/column pairs. kCore uses UTF-16 half-open offsets.
    private fun Source.position(line: Int, column: Int): Span? {
        if (line < 1 || column < 1) return null
        var start = 0
        repeat(line - 1) {
            val newline = text.indexOf('\n', start)
            if (newline == -1) return null
            start = newline + 1
        }
        val end = text.indexOf('\n', start).let { if (it < 0) text.length else it }
        val offset = start + column - 1
        if (offset !in start..end) return null
        return Span(path, offset, minOf(offset + 1, end))
    }
}
