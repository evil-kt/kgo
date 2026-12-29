// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package gokotlin.frontend

import java.nio.file.Path
import org.jetbrains.kotlin.KtIoFileSourceFile
import org.jetbrains.kotlin.fir.declarations.FirFile
import org.jetbrains.kotlin.fir.extensions.FirExtensionRegistrar

data class FrontendOptions(
    /** Diagnostic and dump paths are rendered relative to this directory when the file lies below it. */
    val root: Path? = null,
    val moduleName: String = "main",
    /** Analyse the stdlib alone (verification only): `sources` may be empty. */
    val includeStdlib: Boolean = true,
    /**
     * Generated Go binding stubs (S5-04, the `.kt` files under `build/gokt/bindings/go`): analysed together with the program like the stdlib, but they are not
     * user files (no Go is generated for them) and their diagnostics are reported with the path of the stub.
     */
    val stubSources: List<Path> = emptyList(),

)

/** Single entry point over the Kotlin compiler frontend (ADR-0001). Thread-confined: call from one thread at a time. */
object FrontendBridge {
    /**
     * Parses and resolves `sources` together with the gokotlin stdlib sources and converts them to IR.
     * Frontend errors (including internal compiler failures) are returned as [FrontendResult.Failure], never thrown.
     */
    @Synchronized
    fun analyze(sources: List<Path>, options: FrontendOptions = FrontendOptions()): FrontendResult =
        Pipeline.run(
            sources.map { KtIoFileSourceFile(it.toFile()) },
            options.stubSources.map { KtIoFileSourceFile(it.toFile()) },
            options,
        )

    /**
     * Analyze a prepared Go module with the same stdlib, checkers and IR path
     * as a normal build. The callback borrows resolved FIR for this call only.
     * Sources and headers use distinct logical paths, never temporary files.
     */
    @Synchronized
    fun analyzeSources(
        module: String,
        sources: Map<String, String>,
        headers: Map<String, String>,
        registrars: List<FirExtensionRegistrar> = emptyList(),
        resolved: (List<FirFile>) -> Unit,
    ): FrontendResult {
        require(sources.keys.none { it in headers }) { "Conflicting source and binding paths" }
        return Pipeline.run(
            sources.map { (file, text) -> TextSourceFile(file, text) },
            headers.map { (file, text) -> TextSourceFile(file, text) },
            FrontendOptions(moduleName = module), registrars, resolved,
        )
    }
}
