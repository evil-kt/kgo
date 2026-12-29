package kgo

import com.google.gson.GsonBuilder
import dev.evilkt.kcore.compiler.*
import dev.evilkt.kcore.type.*
import kgo.kcore.KgoPlatform
import java.io.File

private fun runCase(folder: File) {
    val test = folder.name
    val source = Source("Main.kt", folder.resolve("Main.kt").readText())
    val headers = folder.resolve("bindings").walkTopDown().filter { it.extension == "kt" }.sortedBy { it.path }
        .map { Source(it.relativeTo(folder).invariantSeparatorsPath, it.readText()) }.toList()
    var deliveries = 0
    val files = folder.canonicalFile.walkTopDown().filter { it.extension == "go" }
        .associate { it.path to Source(it.relativeTo(folder.canonicalFile).invariantSeparatorsPath, it.readText()) }
    var observed: ExternalSnapshot? = null
    val frontend = KgoPlatform(files).frontend { ir, model ->
        observed = model.external
        check(++deliveries == 1 && model.successful)
        check(ir.userFiles.single().fileEntry.name == source.path)
        check(ir.irModule.files.containsAll(ir.userFiles))
    }
    val analysis = frontend.analyze(ModuleInput("demo", "kgo", listOf(source), headers))
    val result = analysis.result
    val errors = result.diagnostics.filter { it.error }
    val expected = when (test) {
        "invalid" -> "KGO_WRITEBACK"
        "badType" -> "ASSIGNMENT_TYPE_MISMATCH"
        "partial" -> "UNRESOLVED_REFERENCE"
        else -> null
    }
    check(result.successful == (expected == null)) { "$test: $errors" }
    check(deliveries == if (expected == null) 1 else 0)
    if (expected != null) {
        check(errors.any { it.code == expected && it.span?.path == source.path }) { "$test: $errors" }
        val token = when (test) {
            // K2 locates an assignment mismatch on the assignment operator.
            "badType" -> "= \"oops\""
            "partial" -> "notHere"
            else -> "row.count"
        }
        val offset = source.text.indexOf(token)
        check(offset >= 0 && errors.any { it.span?.start in offset until offset + token.length }) { "$test: $errors" }
    }
    val refs = result.references.filter { it.use.path == source.path && it.target.path.startsWith("bindings/") }
    check(refs.isNotEmpty()) { "$test: no references to actual Go declarations" }
    val functions = result.files.single { it.id == source.path }.declarations.filterIsInstance<FunctionDeclaration>()
    val types = functions.associate { it.name to it.result }
    val string = ClassType(SymbolId("kotlin", "kotlin.String"))
    val int = ClassType(SymbolId("kotlin", "kotlin.Int"))
    if (test == "interop") {
        check(types["fromGo"] == string && types["fromKotlin"] == string)
        check(refs.any { it.target.path.endsWith("greeting.kt") })
    } else {
        check(types["message"] == string)
        if (test == "local") check(refs.any { it.target.path.contains("GoDecls") })
        else {
            check(types["label"] == string && types["parsed"] == int && types["byName"] == int)
            if (test == "valid") check(types["firstWord"] == string && types["update"] == int)
        }
    }
    if (result.successful) check(observed == result.external)
    if (test == "valid") {
        val parse = result.external.bindings.filter { it.origin.spelling == "Parse" }
        check(parse.map { it.name }.toSet() == setOf("parse", "parseOrThrow", "parseResult")) { parse }
        check(parse.map { it.id.source }.distinct().size == 1 && parse.map { it.id }.distinct().size == 3)
        val target = parse.map { requireNotNull(it.origin.location) }.distinct().single()
        check(files.values.single { it.path == target.path }.text.substring(target.start, target.end) == "Parse")
        val use = requireNotNull(result.external.bindingAt("Main.kt", source.text.indexOf("parseOrThrow")))
        check(use.name == "parseOrThrow" && use.payload.fields["mode"] == "throw")
        check(PayloadRegistry(kgo.kcore.GoProjections.codec).restore(result.external) != null)
        val unicode = Source("source.go", "// 中文\n/*🌊*/ Parse")
        check(kgo.kcore.GoProjections.token(unicode, 2, 10, "Parse")?.start == unicode.text.indexOf("Parse"))
        println("PASS Parse -> parse, parseOrThrow, parseResult with one UTF-16 origin")
    }
    val facts = mapOf("external" to result.external, "types" to types, "references" to refs, "calls" to result.calls,
        "errors" to errors.map { it.code to it.span }, "deliveries" to deliveries)
    folder.resolve("result.json").writeText(GsonBuilder().disableHtmlEscaping().create().toJson(facts))
    println("PASS $test refs=${refs.size} IR=$deliveries diagnostics=${errors.map { it.code }}")
}

fun main(args: Array<String>) = args.forEach { runCase(File(it)) }
