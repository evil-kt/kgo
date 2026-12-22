package kgo

import BindPackage
import generateStubs
import parseBindPackage
import gokotlin.frontend.ExtSources
import gokotlin.frontend.SourceNames
import java.io.File
import java.nio.file.Files
import java.nio.file.Path

// User imports and extensions share one type graph. Project dependencies
// are loaded in the selected module. Additional SDK-only dependencies are
// queried separately in an offline module without user replacements.
internal class ExtensionBindings(val files: List<Path>, val replaced: Set<Path> = emptySet()) {
    companion object {
        fun forSources(sources: List<Path>, scratch: Path, imports: Map<String, Path>): ExtensionBindings {
            val names = sources.flatMap { source ->
                val text = Files.readString(source)
                if ("gokotlin" in text) ExtSources.usedBy(SourceNames.of(text)) else emptyList()
            }.toSet()
            val models = imports.mapNotNull { (name, stub) ->
                val model = stub.resolveSibling("model.json")
                if (Files.isRegularFile(model)) name to parseBindPackage(Files.readString(model)).also {
                    check(it.path == name && it.native != null) { "Invalid native binding for $name" }
                } else null
            }.toMap()
            if (names.isEmpty() && models.isEmpty()) return ExtensionBindings(emptyList())
            val extensions = ExtSources.sources().filter { it.name in names }
            val work = Files.createDirectory(scratch.resolve("extensions"))
            val binder = SdkBinder(work)
            val packages = extensions.flatMap { it.goPackages }.toSortedSet()
            val qualifiers = imports.filterValues { Files.exists(it.resolveSibling("qualifier")) }.keys.toList()
            val model = models.values.toMutableList()
            val additional = packages - models.keys
            if (additional.isNotEmpty()) model.addAll(binder.read(additional))
            packages.addAll(models.keys)
            // Go interfaces inherit methods across packages, for example
            // http.ResponseWriter needs io.Writer even without a direct import.
            val signatureTypes = model.flatMap { it.dependencies }.flatMap { p ->
                p.types.map { p.path + "." + it.name }
            }.toSet()
            val parents = model.flatMap { it.types }.filter { it.kind == "interface" }
                .flatMap { it.implements }.filter { it.iface !in signatureTypes }.map { it.iface.substringBeforeLast('.') }
                .filter { it !in packages && binder.isSdkPackage(it) }.toSortedSet()
            if (parents.isNotEmpty()) {
                packages.addAll(parents)
                model.addAll(binder.read(parents))
                model.sortBy { it.path }
            }
            val trace = System.getenv("KGO_TRACE") == "1"
            if (trace) {
                val context = if (names.isEmpty()) "" else " for ${names.sorted().joinToString()}"
                System.err.println("kgo: binding ${packages.joinToString()}$context")
            }
            val stubs = generateStubs(model, emptyList(), qualifiers, structuralClients(sources, model)) { if (trace) System.err.println("kgo: $it") }
            fun write(relative: String, text: String): Path {
                val file = work.resolve(relative).normalize()
                check(file.startsWith(work))
                Files.createDirectories(file.parent)
                Files.writeString(file, text)
                return file
            }
            val sdkFiles = stubs.map { write(it.path, it.text) }
            val extensionFiles = extensions.map { write(it.path, it.text) }
            val replaced = models.filterValues { it.kotlinPackage == null }.keys.map { imports.getValue(it) }.toSet()
            return ExtensionBindings(sdkFiles + extensionFiles, replaced)
        }
    }
}

private class SdkBinder(private val work: Path) {
    private val output = work.resolve("api")
    private val tool = Path.of(System.getenv("KGO_EXTENSION_BIND") ?: error("Missing Kotlin/Go binding tool"))
    private val sdk = Path.of(System.getenv("KGO_EXTENSION_SDK") ?: error("Missing selected SDK"))
    private val segment = Regex("[A-Za-z0-9_][A-Za-z0-9_-]*")

    init {
        check(tool.isAbsolute && Files.isExecutable(tool)) { "Build the Kotlin/Go binding tool with --amigo-only" }
        Files.writeString(work.resolve("go.mod"), "module kgo.local/bindings\n\ngo 1.26.0\n")
    }

    fun isSdkPackage(path: String): Boolean {
        val parts = path.split('/')
        return parts.all { it.matches(segment) && it != "internal" } &&
            parts.first() !in setOf("vendor", "cmd") && Files.isDirectory(sdk.resolve("src").resolve(path))
    }

    fun read(paths: Set<String>): List<BindPackage> {
        check(paths.isNotEmpty() && paths.all(::isSdkPackage)) { "Invalid SDK packages in extension bindings: $paths" }
        val command = mutableListOf(tool.toString(), "-native", "-dir", work.toString(), "-out", output.toString())
        val tags = System.getenv("KGO_EXTENSION_TAGS").orEmpty()
        if (tags.isNotEmpty()) command.addAll(listOf("-tags", tags))
        command.addAll(paths)
        val process = ProcessBuilder(command).directory(work.toFile()).redirectErrorStream(true)
        process.environment().apply {
            put("GOROOT", sdk.toString())
            put("GOTOOLCHAIN", "local")
            put("GOWORK", "off")
            put("GOFLAGS", "")
            put("GOPROXY", "off")
            put("PATH", sdk.resolve("bin").toString() + File.pathSeparator + get("PATH").orEmpty())
        }
        val proc = process.start()
        val log = proc.inputStream.bufferedReader().use { it.readText() }
        check(proc.waitFor() == 0) { "Go extension bindings failed\n" + log.take(2000) }
        return paths.map { path ->
            parseBindPackage(Files.readString(output.resolve(path.replace("/", "_") + ".json"))).also {
                check(it.path == path) { "Expected binding for $path, got ${it.path}" }
            }
        }
    }
}
