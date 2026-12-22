// Discover original test bodies through Kotlin PSI, retaining their source positions.
// The checkout is read-only. All generated copies live in the runner's temporary tree.
import java.io.File
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.cli.create
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.moduleName
import org.jetbrains.kotlin.diagnostics.impl.DiagnosticsCollectorImpl
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*

private data class Owner(
    val name: String,
    val parents: List<String>,
    val abstract: Boolean,
    val ignored: Boolean,
    val singleton: Boolean,
    val file: String,
    val pkg: String,
)

private data class Test(val owner: Owner, val name: String, val ignored: Boolean, val line: Int)

private fun inspect(psi: KtPsiFactory, relative: String, owners: MutableList<Owner>, tests: MutableList<Test>, omitted: Set<String>) {
    val source = File(relative)
    val text = source.readText()
    val file = psi.createFile(source.name, text)
    val copy = StringBuilder(text)
    // Blank annotations in place to preserve diagnostic line numbers.
    fun erase(element: KtElement) {
        for (i in element.textRange.startOffset until element.textRange.endOffset) {
            if (copy[i] != '\n') copy[i] = ' '
        }
    }
    for (directive in file.importDirectives) {
        if (directive.importedFqName?.asString() in setOf("kotlin.test.Test", "kotlin.test.Ignore")) erase(directive)
    }
    val path = relative.removePrefix("test/").removeSuffix(".kt")
    val root = Owner("", emptyList(), false, false, true, path, file.packageFqName.asString())
    owners.add(root)
    fun collect(items: List<KtDeclaration>, parent: Owner) {
        for (item in items) {
            val name = (item as? KtNamedDeclaration)?.name ?: continue
            val annotations = item.annotationEntries.map { it.shortName?.asString() }
            val ignored = parent.ignored || "Ignore" in annotations
            for (entry in item.annotationEntries) {
                if (entry.shortName?.asString() in setOf("Test", "Ignore")) erase(entry)
            }
            if (item is KtClassOrObject) {
                val full = if (parent == root) name else parent.name + "." + name
                val supers = item.superTypeListEntries.mapNotNull {
                    (it.typeReference?.typeElement as? KtUserType)?.referencedName
                }
                val owner = Owner(full, supers, item.hasModifier(KtTokens.ABSTRACT_KEYWORD), ignored, item is KtObjectDeclaration, path, root.pkg)
                owners.add(owner)
                collect(item.declarations, owner)
            } else if (item is KtNamedFunction && "Test" in annotations) {
                require(item.valueParameters.isEmpty() && item.receiverTypeReference == null && !item.hasModifier(KtTokens.SUSPEND_KEYWORD)) {
                    "Unknown test signature in $relative for $name"
                }
                val line = text.take(item.textOffset).count { it == '\n' } + 1
                // Keep the full index. An opt-in suite may omit one test
                // declaration from the compiled copy when it depends on
                // implementation-only helpers. Never change a selected body.
                if ("$path#${parent.name}.$name" in omitted) erase(item)
                tests.add(Test(parent, name, ignored, line))
            }
        }
    }
    collect(file.declarations, root)
    val target = File("prepared", relative.removePrefix("test/"))
    target.parentFile.mkdirs()
    target.writeText(copy.toString())
}

// The stdlib suite keeps concrete and abstract tests in the same file.
// kotlinx.coroutines places several concrete variants in sibling files.
// Resolve inherited methods within a package and prefer explicit overrides.
private fun emit(owners: List<Owner>, tests: List<Test>) {
    fun inherits(child: Owner, target: Owner): Boolean =
        child == target || child.parents.any { parent ->
            owners.any { it.pkg == child.pkg && it.name == parent && inherits(it, target) }
        }
    val seen = mutableSetOf<Pair<Owner, String>>()
    for (test in tests.sortedBy { it.owner.abstract }) {
        val concrete = if (test.owner.abstract) owners.filter { !it.abstract && inherits(it, test.owner) }
            else listOf(test.owner)
        check(concrete.isNotEmpty()) { "Missing concrete test owner in ${test.owner.file} for $test" }
        for (owner in concrete) {
            if (!seen.add(owner to test.name)) continue // explicit override
            val prefix = when {
                owner.name.isEmpty() -> ""
                owner.singleton -> owner.name + "."
                else -> owner.name + "()."
            }
            val call = prefix + "`" + test.name + "`()"
            val status = when {
                test.ignored || owner.ignored -> "ignored"
                test.owner == owner -> "direct"
                else -> "inherited"
            }
            val origin = if (owner.file == test.owner.file) test.owner.name else test.owner.file + "#" + test.owner.name
            println(listOf(owner.file, owner.pkg, owner.name, test.name, call, status, test.line, origin).joinToString("\t"))
        }
    }

}

fun main(arguments: Array<String>) {
    val state = Disposer.newDisposable()
    try {
        val config = CompilerConfiguration.create(DiagnosticsCollectorImpl(), MessageCollector.NONE)
        config.moduleName = "kgo-upstream"
        val environment = KotlinCoreEnvironment.createForProduction(state, config, EnvironmentConfigFiles.JS_CONFIG_FILES)
        val psi = KtPsiFactory(environment.project, false)
        val acrossFiles = arguments.firstOrNull() == "--across-files"
        val omitted = arguments.filter { it.startsWith("--omit=") }.map { it.removePrefix("--omit=") }.toSet()
        val files = arguments.filterNot { it.startsWith("--") }
        require(acrossFiles || omitted.isEmpty())
        val groups = if (acrossFiles) listOf(files) else files.map { listOf(it) }
        for (group in groups) {
            val owners = mutableListOf<Owner>()
            val tests = mutableListOf<Test>()
            group.forEach { inspect(psi, it, owners, tests, omitted) }
            emit(owners, tests)
        }
    } finally {
        Disposer.dispose(state)
    }
}
