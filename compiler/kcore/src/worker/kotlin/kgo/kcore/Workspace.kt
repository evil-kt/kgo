package kgo.kcore

import com.google.gson.Gson
import com.google.gson.JsonParser
import dev.evilkt.kcore.compiler.*
import dev.evilkt.kcore.type.*
import java.io.File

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
    require(edits.keySet().all { it in sources })
    val files = sources.map { path ->
        val file = resolve(path)
        require(path.endsWith(".kt"))
        Source(path, edits[path]?.asString ?: file.readText().replace("\r\n", "\n"))
    }
    val go = paths("foreignSources").associate { path ->
        val file = resolve(path)
        require(path.endsWith(".go"))
        file.path to Source(path, file.readText().replace("\r\n", "\n"))
    }
    val headers = paths("bindings").flatMap { path ->
        val declarations = JsonParser.parseString(resolve(path).readText()).asJsonObject
        declarations.entrySet().map { (key, value) ->
            require(key.endsWith(".kt") && key.split('/').all { it.matches(Regex("[a-zA-Z0-9_.-]+")) && it !in setOf(".", "..") })
            Source("bindings/$key", value.asString)
        }
    }
    val request = ModuleInput(manifest["name"]?.asString ?: root.name, "kgo", files, headers,
        environment = TargetEnvironment(manifest["variant"]?.asString ?: "default"))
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
