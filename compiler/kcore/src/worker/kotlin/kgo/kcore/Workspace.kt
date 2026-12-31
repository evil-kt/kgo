package kgo.kcore

import com.google.gson.Gson
import com.google.gson.JsonParser
import dev.evilkt.kcore.compiler.*
import dev.evilkt.kcore.type.*
import java.io.File
import java.util.concurrent.CompletableFuture

private object WorkerLocation

/** Use the launcher installed alongside this exact worker, not an executable from the project. */
private fun plan(root: File, tags: List<String>, test: Boolean, edits: String): com.google.gson.JsonObject? {
    val version = File(WorkerLocation::class.java.protectionDomain.codeSource.location.toURI()).canonicalFile
        .parentFile.parentFile
    require(version.name in setOf("2.4.21", "2.5.0")) { "Invalid kgo worker installation" }
    val launcher = version.parentFile.parentFile.parentFile.resolve("kgo")
    val args = mutableListOf(launcher.path, "-C", root.path, "kgobind", "-workspace")
    if (tags.isNotEmpty()) {
        require(tags.all { it.matches(Regex("[a-zA-Z0-9_.]+")) }) { "Invalid Go build tag" }
        args += "-tags=" + tags.joinToString(",")
    }
    if (test) args += "-test"
    val proc = ProcessBuilder(args).apply {
        environment()["KGO_USE_ENGINE"] = version.name
        environment()["JAVA_HOME"] = System.getProperty("java.home")
        environment()["PATH"] = File(System.getProperty("java.home"), "bin").path +
            File.pathSeparator + environment()["PATH"].orEmpty()
    }.start()
    try {
        val errors = CompletableFuture.supplyAsync { proc.errorStream.bufferedReader().use { it.readText() } }
        val reply = CompletableFuture.supplyAsync { proc.inputStream.bufferedReader().use { it.readText() } }
        try {
            proc.outputStream.bufferedWriter().use { it.write(edits) }
        } catch (e: java.io.IOException) {
            if (proc.waitFor() == 0) throw e
        }
        if (proc.waitFor() != 0) {
            val error = Diagnostic(errors.get().trim().takeLast(4096), true, code = "KGO_PLANNING")
            println(Gson().toJson(mapOf("target" to "kgo", "diagnostics" to listOf(error),
                "declarations" to emptyList<String>(), "references" to emptyList<String>())))
            return null
        }
        return JsonParser.parseString(reply.get()).asJsonObject
    } finally {
        if (proc.isAlive) proc.destroyForcibly()
    }
}

/** Isolated IDE worker. The project selects data files, never classpaths or programs. */
fun main(args: Array<String>) {
    val config = File(args.single()).canonicalFile
    val root = config.parentFile
    val manifest = JsonParser.parseString(config.readText()).asJsonObject
    require(manifest["target"].asString == "kgo")
    fun paths(key: String) = manifest.getAsJsonArray(key)?.map { it.asString }.orEmpty()
    fun resolve(path: String): File {
        require(!File(path).isAbsolute && '\\' !in path && path.split('/').none { it in setOf("", ".", "..") })
        return root.resolve(path).canonicalFile.also { require(it.toPath().startsWith(root.toPath()) && it.isFile) }
    }
    val sources = paths("sources")
    val edits = JsonParser.parseReader(System.`in`.bufferedReader()).asJsonObject
    val foreign = paths("foreignSources")
    require(edits.keySet().all { it in sources || it in foreign })
    val go = foreign.associate { path ->
        val file = resolve(path)
        require(path.endsWith(".go"))
        file.path to Source(path, (edits[path]?.asString ?: file.readText()).replace("\r\n", "\n"))
    }
    sources.forEach { require(it.endsWith(".kt")); resolve(it) }
    val tags = paths("buildTags")
    val withTests = manifest["tests"]?.asBoolean ?: sources.any { it.endsWith("_test.kt") }
    val planned = plan(root, tags, withTests, edits.toString()) ?: return
    // The same module-wide diagnostic boundary as an ordinary build. Inactive
    // target files do not enter K2, even if the IDE has an open document for one.
    val files = planned["sources"].asJsonObject.entrySet().map { (path, value) ->
        Source(path, value.asString.replace("\r\n", "\n"))
    }
    val headers = planned["headers"].asJsonObject.entrySet().map { (path, value) ->
        require(path.endsWith(".kt") && path.split('/').none { it in setOf("", ".", "..") })
        Source("bindings/$path", value.asString)
    }
    val request = ModuleInput(manifest["name"]?.asString ?: planned["module"].asString, "kgo", files, headers,
        environment = TargetEnvironment(manifest["variant"]?.asString ?: "default",
            options = mapOf("tags" to tags.sorted().joinToString(","), "tests" to withTests.toString())))
    val result = KgoPlatform(go).frontend().analyze(request).result
    val declarations = result.files.flatMap { file -> file.declarations.map { decl ->
        val resultType = (decl as? CallableDeclaration)?.result as? ClassType
        mapOf("name" to decl.name, "origin" to result.origins[decl.id], "type" to resultType?.classifier?.key,
            "members" to (decl as? DeclarationContainer)?.declarations.orEmpty().map { it.name })
    } }
    println(Gson().toJson(mapOf("target" to "kgo", "declarations" to declarations,
        "references" to result.references, "diagnostics" to result.diagnostics, "external" to result.external,
        "headers" to headers.associate { it.path to it.text })))
}
