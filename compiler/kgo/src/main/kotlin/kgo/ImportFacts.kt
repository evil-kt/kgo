package kgo

import gokotlin.frontend.SourceNames
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64

/** Resolve syntactic dependencies that cannot be read from import directives.
 * Use the Kotlin parser without FIR, retaining references inside templates
 * and ignoring documentation, literal strings, comments and imports.
 */
fun main() {
    val input = System.`in`.bufferedReader()
    val roots = input.readLine().split('\t').toSet()
    val encoder = Base64.getEncoder()
    input.lineSequence().forEachIndexed { index, path ->
        val names = SourceNames.of(Files.readString(Path.of(path)),roots)
        fun emit(kind: String, name: String) {
            println("$index\t$kind\t${encoder.encodeToString(name.toByteArray())}")
        }
        for (name in names.qualified) {
            if (name.names.first() != "go" || name.names.size >= 3) emit("qualified", name.toString())
        }
        val aliases = names.imports.filter { it.toString() == "gokotlin.GoBlankImport" }.mapNotNull { it.alias }
        for (ann in names.fileAnnotations) {
            if (ann.type.lastOrNull() == "GoBlankImport" || ann.type.singleOrNull() in aliases) {
                val value = ann.arguments.singleOrNull()?.string
                    ?: error("$path:${ann.line}: GoBlankImport needs a literal path for dependency discovery")
                emit("blank",value)
            }
        }
    }
}
