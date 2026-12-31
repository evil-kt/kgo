// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package kgo.frontend

import org.jetbrains.kotlin.fir.extensions.FirExtensionRegistrar
import org.jetbrains.kotlin.KtSourceFile
import org.jetbrains.kotlin.builtins.KotlinBuiltIns
import org.jetbrains.kotlin.cli.common.prepareWasmSessions
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.config.AnalysisFlags
import org.jetbrains.kotlin.config.ReturnValueCheckerMode
import org.jetbrains.kotlin.config.ApiVersion
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.LanguageFeature
import org.jetbrains.kotlin.config.LanguageVersion
import org.jetbrains.kotlin.config.LanguageVersionSettingsImpl
import org.jetbrains.kotlin.config.languageVersionSettings
import org.jetbrains.kotlin.diagnostics.Severity as KSeverity
import org.jetbrains.kotlin.diagnostics.impl.DiagnosticsCollectorImpl
import org.jetbrains.kotlin.diagnostics.impl.BaseDiagnosticsCollector
import org.jetbrains.kotlin.diagnostics.DiagnosticContext
import org.jetbrains.kotlin.diagnostics.KtDiagnostic
import org.jetbrains.kotlin.fir.DependencyListForCliModule
import org.jetbrains.kotlin.fir.SessionConfiguration
import org.jetbrains.kotlin.fir.analysis.checkers.expression.FirGenericArrayClassLiteralSupport
import org.jetbrains.kotlin.fir.analysis.diagnostics.wasm.FirWasmErrorsDefaultMessages
import org.jetbrains.kotlin.fir.analysis.diagnostics.web.common.FirWebCommonErrors
import org.jetbrains.kotlin.fir.declarations.FirFile
import org.jetbrains.kotlin.fir.analysis.diagnostics.FirErrors
import org.jetbrains.kotlin.ir.backend.js.lower.serialization.ir.JsManglerIr
import org.jetbrains.kotlin.js.config.wasmCompilation
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.storage.LockBasedStorageManager
import java.nio.file.Path

import dev.evilkt.kmr.compiler.Diagnostic as KmrDiagnostic
import dev.evilkt.kmr.compiler.ModuleInput
import dev.evilkt.kmr.compiler.ProjectionProvider
import dev.evilkt.kmr.compiler.Source
import dev.evilkt.kmr.k2.*
import kgo.TraceNames
import kgo.lowerGoAssignments
import kgo.prepareGoSignatures
import org.jetbrains.kotlin.cli.common.SessionWithSources
import org.jetbrains.kotlin.fir.symbols.impl.FirPropertySymbol
import org.jetbrains.kotlin.ir.declarations.IrFile

internal val goParser = ParserEnvironment(EnvironmentConfigFiles.JS_CONFIG_FILES)

// Builtins come from the target's Kotlin sources, never the host JVM classpath.
private object NoDescriptorBuiltIns : KotlinBuiltIns(LockBasedStorageManager("kgo-builtins"))

/** The planner owns the physical names. In-memory hosts use logical names directly. */
internal class GoLayout(
    val physical: Map<String, String> = emptyMap(),
    val root: Path? = null,
    val publish: Boolean = false,
    val diagnostic: (Diagnostic) -> Unit = {},
)

/** Borrowed only during the KMR native callback. No FIR or IR enters a cache. */
class GoModule internal constructor(
    val ir: K2Ir,
    val sourceForms: SourceForms,
    internal val api: Map<IrFile, String>,
    internal val traceNames: Map<IrFile, TraceNames>,
) {
    val userFiles get() = ir.userFiles
    val irModule get() = ir.irModule
    val irBuiltIns get() = ir.irBuiltIns
}

/** One instance per KMR session. Only Kotlin/Go policy belongs here. */
internal class GoTarget(
    private val input: ModuleInput,
    private val headers: List<Source>,
    private val layout: GoLayout,
    override val projections: ProjectionProvider?,
) : KlibTarget<GoModule> {
    private val diagnostics = DiagnosticsCollectorImpl()
    override val reporter: BaseDiagnosticsCollector = ExternalInterfaceChecks(diagnostics)
    override val checks = PlatformChecks.AFTER_IR
    override val builtIns: KotlinBuiltIns = NoDescriptorBuiltIns
    override val mangler = JsManglerIr
    override val libraries = StdlibSources.files()
    private var users = emptyList<FirFile>()
    private var clashes = emptyList<PrivateClassClash.Clash>()
    private var drafts = emptyMap<FirPropertySymbol, SourceFormsCollector.Draft>()

    override fun compilerPath(source: Source) = layout.physical[source.path] ?: source.path

    @OptIn(CompilerConfiguration.Internals::class, SessionConfiguration::class)
    override fun createSessions(
        configuration: CompilerConfiguration, files: List<KtSourceFile>, registrars: List<FirExtensionRegistrar>
    ): List<SessionWithSources<KtSourceFile>> {
        goParser.prepareProject()
        configuration.languageVersionSettings = LanguageVersionSettingsImpl(
            LanguageVersion.LATEST_STABLE, ApiVersion.LATEST_STABLE,
            analysisFlags = mapOf(
                // 2.4 requires this explicitly to consume returnsResultOf.
                AnalysisFlags.returnValueCheckerMode to ReturnValueCheckerMode.CHECKER,
                AnalysisFlags.stdlibCompilation to true, // builtins come from the module itself
                AnalysisFlags.allowKotlinPackage to true, // stdlib sources declare `package kotlin`
                AnalysisFlags.dontWarnOnErrorSuppression to true, // bodyless stdlib stubs use @file:Suppress (Q24)
            ),
            // P-347 (ADR-0055): a `value class` is a full value class (any number of `val` properties), as in the IDE model (ADR-0010 / ADR-0026)
            specificFeatures = buildMap {
                put(LanguageFeature.FullValueClasses, LanguageFeature.State.ENABLED)
                // The common standard library uses extended contracts for
                // boolean guards, ifOrNull and conditional smart casts.
                put(LanguageFeature.HoldsInContracts, LanguageFeature.State.ENABLED)
                put(LanguageFeature.CollectionLiterals, LanguageFeature.State.ENABLED)
                put(LanguageFeature.AllowReturnsResultOfContract, LanguageFeature.State.ENABLED)
                put(LanguageFeature.ConditionImpliesReturnsContracts, LanguageFeature.State.ENABLED)
            },
        )
        configuration.wasmCompilation = true

        val moduleName = Name.special("<${input.name}>")
        val sessions = prepareWasmSessions(
            files, configuration, moduleName, emptyList(),
            DependencyListForCliModule.build(moduleName) {},
            registrars,
            { false }, { _, _ -> true }, null,
        )
        // Kotlin/Go keeps the component of generic arrays at runtime.
        // Enable K2's array literal rule only for this target. Ordinary
        // parameterized classes and unreified components remain errors.
        for (source in sessions) {
            source.session.register(FirGenericArrayClassLiteralSupport::class, FirGenericArrayClassLiteralSupport.Enabled)
        }
        return sessions
    }

    override fun beforeIr(users: List<FirFile>) {
        this.users = users
        clashes = PrivateClassClash.find(users)
        if (!hasErrors()) drafts = SourceFormsCollector.constDrafts(users)
    }

    private fun forward(d: Diagnostic, inputs: K2Inputs, report: (KmrDiagnostic) -> Unit) {
        val span = inputs.span(d.file, d.line, d.col)
        report(KmrDiagnostic(d.message, d.severity == Severity.ERROR, span, d.id.ifEmpty { null }))
        layout.diagnostic(d.copy(file = d.file?.let { displayPath(it, layout.root) }))
    }

    override fun reportDiagnostics(inputs: K2Inputs, report: (KmrDiagnostic) -> Unit) {
        val ids = clashes.mapTo(HashSet()) { it.classId }
        val messages = collect(diagnostics, users, ids) + clashes.flatMap(::clashDiagnostics)
        for (d in messages.sortedWith(compareBy({ it.file ?: "" }, { it.line }, { it.col }))) {
            forward(d, inputs, report)
        }
    }

    override fun prepare(ir: K2Ir, report: (KmrDiagnostic) -> Unit): GoModule? {
        ConstReferences.run(ir.userFiles, ir.inputs)
        val forms = SourceFormsCollector.collect(ir.userFiles, drafts)
        val marker = headers.single { it.path == "bindings/GoStruct.kt" }
        val signatures = headers.filter { it.path.startsWith("bindings/go/") }.mapTo(hashSetOf(), ::compilerPath)
        prepareGoSignatures(ir, signatures)
        // Capture public ABI and names before writeback and specialization change IR.
        val api = if (layout.publish) ir.userFiles.associateWith {
            ModuleHeader.of(it, ir.inputs.source(it.fileEntry.name).text)
        } else emptyMap()
        val traces = ir.userFiles.associateWith(::TraceNames)
        val stubs = headers.mapTo(hashSetOf(), ::compilerPath)
        if (!lowerGoAssignments(ir, stubs, compilerPath(marker)) { forward(it, ir.inputs, report) }) return null
        return GoModule(ir, forms, api, traces)
    }

    /** Wasm interop rules (`WRONG_JS_INTEROP_TYPE`, ...) come with the platform checker set; the dialect needs `external fun` (ADR-0001). */
    private fun isPlatformNoise(d: KtDiagnostic) = FirWasmErrorsDefaultMessages.MAP.containsKey(d.factory) || d.factory == FirErrors.ABSTRACT_MEMBER_NOT_IMPLEMENTED_BY_ENUM_ENTRY

    /** [isPlatformNoise], and the nullable result of a Kotlin member that implements a checked result of a Go interface method (P-315, [NilableResultOverride]). */
    private fun isDropped(d: KtDiagnostic) =
        isPlatformNoise(d) || NilableResultOverride.allows(d) ||
            d.factory == FirWebCommonErrors.UNSUPPORTED_REFLECTION_API

    override fun hasErrors() = clashes.isNotEmpty() ||
        diagnostics.diagnostics.any { it.severity == KSeverity.ERROR && !isDropped(it) }

    /**
     * The diagnostics without the Wasm noise and without the consequences of a failed destructuring in one of the user's [firFiles] ([DestructuringCascade]), with the
     * import messages and hints of [ImportDiagnostics] (P-199).
     */
    private fun collect(diagnostics: DiagnosticsCollectorImpl, firFiles: List<FirFile>, clashIds: Set<ClassId> = emptySet()): List<Diagnostic> {
        val result = ArrayList<Diagnostic>()
        for ((file, all) in diagnostics.diagnosticsByFile) {
            val fir = file?.path?.let { p -> firFiles.firstOrNull { it.sourceFile?.path == p } }
            // P-240 (GK-062): what the frontend makes of a clash of private classes is reported as the clash
            val kept = all.filterNot { isDropped(it) }.let { k -> if (clashIds.isEmpty() || fir == null) k else PrivateClassClash.consequences(fir, k, clashIds).let { dropped -> k.filterNot { it in dropped } } }
            val list = if (fir == null) kept else DestructuringCascade.consequences(fir, kept).let { dropped -> kept.filterNot { it in dropped } }
            // the import messages and hints (P-199) concern the user's files and the binding stubs, not the stdlib
            val rewritten = if (file?.path?.startsWith(StdlibSources.PREFIX) == true) list.map { it to null } else ImportDiagnostics.rewrite(fir, list)
            val text by lazy(LazyThreadSafetyMode.NONE) { runCatching { file!!.getContentsAsStream().use { it.readBytes().toString(Charsets.UTF_8) } }.getOrDefault("") }
            val shown = file?.path
            for ((d, message) in rewritten) {
                val (line, col) = d.firstRange.let { lineCol(text, it.startOffset) }
                result += Diagnostic(severity(d.severity), shown, line, col, message ?: AmbiguityMessages.render(d) ?: d.renderMessage(), d.factoryName)
            }
        }
        return result.sortedWith(compareBy({ it.file ?: "" }, { it.line }, { it.col }))
    }

    /** P-240 (GK-062): the clash [c] at each of its declarations after the first, naming the first one's file. */
    private fun clashDiagnostics(c: PrivateClassClash.Clash): List<Diagnostic> {
        val (firstFile, first) = c.declarations.first()
        val firstPath = displayPath(firstFile.sourceFile?.path ?: "", layout.root)
        return c.declarations.drop(1).filter { it.first !== firstFile }.map { (file, d) ->
            val text = runCatching { file.sourceFile!!.getContentsAsStream().use { it.readBytes().toString(Charsets.UTF_8) } }.getOrDefault("")
            val (line, col) = lineCol(text, d.source?.startOffset ?: 0)
            val path = file.sourceFile?.path.orEmpty()
            Diagnostic(Severity.ERROR, path, line, col,
                "Go packages share one namespace: ${PrivateClassClash.describe(first)} in $firstPath and ${PrivateClassClash.describe(d)} in ${displayPath(path, layout.root)} are one name in the package; rename one of them",
                "PRIVATE_CLASS_CLASH")
        }
    }

    private fun displayPath(path: String, root: Path?): String {
        if (path.startsWith(StdlibSources.PREFIX) || root == null) return path
        val p = Path.of(path).toAbsolutePath().normalize()
        return if (p.startsWith(root)) root.relativize(p).toString() else path
    }

    private fun severity(s: KSeverity) = when (s) {
        KSeverity.ERROR -> Severity.ERROR
        KSeverity.WARNING, KSeverity.FIXED_WARNING -> Severity.WARNING
        else -> Severity.INFO
    }

    private fun lineCol(text: String, offset: Int): Pair<Int, Int> {
        var line = 1
        var lineStart = 0
        for (i in 0 until minOf(offset, text.length)) if (text[i] == '\n') { line++; lineStart = i + 1 }
        return line to (offset - lineStart + 1)
    }
}

/**
 * P-322 (ADR-0001 amendment): the collector that the frontend and fir2ir report into, [inner] without the web rules that an external interface has no run-time type
 * (`CANNOT_CHECK_FOR_EXTERNAL_INTERFACE` for `x is Reader`, `UNCHECKED_CAST_TO_EXTERNAL_INTERFACE` for `x as Reader`): they are JS's, and an `external interface`
 * of the dialect is a Go interface (a binding stub), which Go's type assertion tests (S3-08). They are dropped when reported, not afterwards: an error in the
 * collector makes fir2ir leave the calls of inherited members with unbound fake-override symbols (it skips their resolution), so a later drop would not do.
 */
private class ExternalInterfaceChecks(
    private val inner: DiagnosticsCollectorImpl,
) : BaseDiagnosticsCollector() {
    override val diagnostics: List<KtDiagnostic> get() = inner.diagnostics
    override val diagnosticsByFile: Map<KtSourceFile?, List<KtDiagnostic>> get() = inner.diagnosticsByFile
    override val hasErrors: Boolean get() = inner.hasErrors
    override val hasWarningsForWError: Boolean get() = inner.hasWarningsForWError
    override fun report(diagnostic: KtDiagnostic?, context: DiagnosticContext) {
        if (diagnostic != null && (diagnostic.factory == FirWebCommonErrors.CANNOT_CHECK_FOR_EXTERNAL_INTERFACE || diagnostic.factory == FirWebCommonErrors.UNCHECKED_CAST_TO_EXTERNAL_INTERFACE)) return
        // Kotlin/Go supplies common reflection tokens and class metadata.
        // Filter this Web-only error before the collector records it.
        // fir2ir otherwise treats the entire module as invalid, including
        // unrelated files whose companion constants then remain unexpanded.
        if (diagnostic?.factory == FirWebCommonErrors.UNSUPPORTED_REFLECTION_API) return
        inner.report(diagnostic, context)
    }
}
