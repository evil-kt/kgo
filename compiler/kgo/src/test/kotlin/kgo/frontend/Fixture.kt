package kgo.frontend

import dev.evilkt.kmr.compiler.ModuleInput
import dev.evilkt.kmr.compiler.Source
import dev.evilkt.kmr.k2.KlibCompiler
import dev.evilkt.kmr.k2.NativeFrontend
import kgo.kmr.KgoPlatform
import java.nio.file.Files
import java.nio.file.Path

/** Only diagnostics leave the scope. Inspect IR synchronously in [observe]. */
internal fun analyzeFiles(
    files: List<Path>, root: Path? = null, stubs: List<Path> = emptyList(),
    observe: (GoModule) -> Unit = {},
): List<Diagnostic> {
    val marker = Source("bindings/GoStruct.kt", "package kotlin.go\ninterface GoStruct\n")
    val diagnostics = mutableListOf<Diagnostic>()
    val layout = GoLayout(root = root, diagnostic = diagnostics::add)
    fun load(path: Path) = Source(path.toString(), Files.readString(path))
    val input = ModuleInput("test", "kgo", files.map(::load), listOf(marker) + stubs.map(::load))
    var delivered = false
    val consume: (GoModule, dev.evilkt.kmr.compiler.FrontendResult) -> Unit = { module, _ ->
        check(!delivered)
        delivered = true
        observe(module)
    }
    // The standard library check intentionally has no user program.
    val result = if (files.isEmpty()) {
        val engine = KlibCompiler { request, headers -> GoTarget(request, headers, layout, null) }
        NativeFrontend(engine, consume).analyze(input, input.bindings)
    } else KgoPlatform().frontend(layout, null, consume).analyze(input).result
    check(delivered == result.successful)
    return diagnostics
}

internal val List<Diagnostic>.errors get() = filter { it.severity == Severity.ERROR }
