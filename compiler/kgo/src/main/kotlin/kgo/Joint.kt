// Compile all local Kotlin packages together. Package edges are lowered later
// using both the resulting Go syntax and the handwritten Go files.
package kgo

import gokotlin.goast.Printer
import gokotlin.backend.GoktContext
import gokotlin.backend.GoktDiagnostics
import gokotlin.backend.IrToGo
import gokotlin.backend.Phases
import gokotlin.backend.codegen.GoPackage
import gokotlin.backend.codegen.GoStub
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import gokotlin.backend.codegen.PackageMap
import gokotlin.frontend.ModuleHeader
import gokotlin.frontend.FrontendBridge
import gokotlin.frontend.FrontendOptions
import gokotlin.frontend.FrontendResult
import java.nio.file.Files
import java.nio.file.Path
import kotlin.system.exitProcess
import org.jetbrains.kotlin.ir.util.packageFqName
import org.jetbrains.kotlin.ir.util.dump

private data class UnitSource(val pkg: String, val path: String, val name: String, val dir: Path,
                              val stub: Path, val sources: List<Path>) {
    val headers: List<Path> get() {
        val dir = stub.resolveSibling("api")
        return if (Files.isDirectory(dir)) Files.list(dir).use { paths -> paths.sorted().toList() } else emptyList()
    }
}

fun main(args: Array<String>) {
    try {
        compileModule(args)
    } catch (failure: IllegalStateException) {
        System.err.println("KGO_BACKEND: ${failure.message}")
        if (System.getenv("KGO_TRACE") == "1") failure.printStackTrace()
        exitProcess(1)
    }
}

private fun compileModule(args: Array<String>) {
    val jobs = args.drop(2).map {
        val lines = Files.readAllLines(Path.of(it))
        UnitSource(lines[0], lines[1], lines[2], Path.of(lines[3]), Path.of(lines[4]), lines.drop(5).map(Path::of))
    }
    val byName = jobs.associateBy { it.pkg }
    check(byName.size == jobs.size)
    val sources = jobs.flatMap { it.sources }
    val imports = jobs.filter {
        it.sources.isEmpty() && it.pkg.startsWith("go.") || Files.isRegularFile(it.stub.resolveSibling("model.json"))
    }.associate { it.path to it.stub }
    val headers = jobs.flatMap { it.headers }
    val bindings = ExtensionBindings.forSources(sources + headers, Path.of(args[1]).parent, imports)
    val stubs = jobs.map { it.stub }.filterNot { it in bindings.replaced } + listOf(Path.of(args[1])) + bindings.files + headers
    if (System.getenv("KGO_PRINT_PROJECTION") == "1") {
        for (file in bindings.files) System.err.println(Files.readString(file))
    }
    val fe = FrontendBridge.analyze(sources,
        FrontendOptions(root = Path.of(args.first()), stubSources = stubs))
    fe.diagnostics.filter { !it.file.orEmpty().startsWith("<stdlib>") || it.severity.name == "ERROR" }
        .forEach { System.err.println(it.render()) }
    if (fe !is FrontendResult.Success) exitProcess(1)
    prepareGoSignatures(fe, bindings.files.toSet())
    val libraries = headers.map { path -> fe.irModule.files.single { it.fileEntry.name == path.toString() } }
    val publish = Files.exists(Path.of(args[1]).resolveSibling("publish"))
    val publicApi = if (publish) fe.userFiles.associateWith { ModuleHeader.of(it) } else emptyMap()
    val traceNames = fe.userFiles.associateWith(::TraceNames)
    if (!lowerGoAssignments(fe, stubs.toSet(), Path.of(args[1]))) exitProcess(1)
    LocalDelegates(fe.irBuiltIns.unitType).lower(fe.userFiles)
    NullableSpecialization(fe.userFiles.toSet()).lower()
    LocalFunctions().lower(fe.userFiles.toList())
    val problems = GoktDiagnostics()
    fun failIfErrors() {
        if (problems.hasErrors) {
            problems.all.forEach { System.err.println(it.render()) }
            exitProcess(1)
        }
    }
    val mapping = PackageMap { key ->
        val u = byName.getValue(key)
        GoPackage(u.path, u.name)
    }
    val layouts = ClassSpecialization(fe.userFiles)
    Phases.run(fe.irModule, GoktContext(fe.irBuiltIns, problems)) {
        // Inlining can introduce a nested T?. A virtual call may turn R
        // into Unit and remove its physical result. Resolve these forms
        // before expressions are split into statements, so the effect is
        // evaluated once before supplying the Unit object to a consumer.
        NullableSpecialization(fe.userFiles.toSet(), "kgoExpanded").lower()
        layouts.lower()
        VirtualSpecialization(fe.userFiles).lower()
    }
    failIfErrors()
    if (System.getenv("KGO_DUMP_IR") == "1") fe.userFiles.forEach { System.err.println(it.dump()) }
    val testFiles = fe.userFiles.map { it.fileEntry.name }.filterTo(mutableSetOf()) { it.endsWith("_test.kt") }
    val gen = IrToGo(problems, "main", mapping, testFiles, fe.sourceForms, sourceTypes = layouts.sourceTypes)
    val go = gen.generate(fe.userFiles, libraries)
    failIfErrors()
    check(go.size == sources.size)
    val usesRuntime = go.any { file -> file.imports.any { it.path == runtimePath } }
    val reserved = gen.packageNames.toMutableSet()
    // Same-package Go globals can be absent from FIR (e.g. private vars).
    val prefix = "// kgo-reserve "
    for (job in jobs) if (job.sources.isNotEmpty()) {
        Files.newBufferedReader(job.stub).useLines { lines ->
            for (line in lines) if (line.startsWith(prefix)) reserved += line.removePrefix(prefix)
        }
    }
    for ((index, unit) in fe.userFiles.zip(go).withIndex()) {
        val (irFile, file) = unit
        val u = byName.getValue(irFile.packageFqName.asString())
        val src = Path.of(irFile.fileEntry.name)
        val out = u.dir.resolve(src.fileName.toString().removeSuffix(".kt") + ".bir")
        Files.createDirectories(u.dir)
        // The compiler already recognizes @Test declarations. Preserve
        // this file role across the private K2 cache, even for test files
        // that use Kotlin file names without Go's _test suffix.
        if (file.test) Files.writeString(out.resolveSibling(out.fileName.toString() + ".test"), "")
        if (publish && !file.test) Files.writeString(out.resolveSibling(out.fileName.toString() + ".api"), publicApi.getValue(irFile))
        val immutable = gen.immutableGlobals(irFile)
        if (immutable.isNotEmpty()) Files.write(out.resolveSibling(out.fileName.toString() + ".vals"), immutable)
        val states = StateMachines(file).lower()
        val lowered = if (usesRuntime) traceNames.getValue(irFile).attach(states, index, reserved) else states
        if (System.getenv("KGO_DUMP_AST") == "1") System.err.println(Printer().print(lowered))
        Files.writeString(out, Wire(src).encode(lowered))
    }
}

/** Go SAM types must be resolved by K2 before their external flags are restored. */
fun prepareGoSignatures(fe: FrontendResult.Success, bindingFiles: Set<Path>) {
    // K2 forbids the external modifier on fun interfaces. Resolve native
    // SAM conversions normally, then mark only binder-generated callback
    // symbols as external before any Go lowering examines them.
    val bindingPaths = bindingFiles.map { it.toString() }.toSet()
    for (file in fe.irModule.files) if (file.fileEntry.name in bindingPaths) {
        for (c in file.declarations.filterIsInstance<IrClass>()) {
            if (c.isFun && GoStub.annotation(c)?.let { GoStub.argument(it, "shape") } == "func") {
                c.isExternal = true
                for (f in c.declarations.filterIsInstance<IrSimpleFunction>()) {
                    if (GoStub.annotation(f) != null) {
                        f.isExternal = true
                        f.body = null
                    }
                }
            }
        }
    }
}
