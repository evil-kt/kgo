package kgo

import gokotlin.goast.*
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.declarations.IrDeclaration
import org.jetbrains.kotlin.ir.declarations.IrDeclarationOrigin
import org.jetbrains.kotlin.ir.declarations.IrFile
import org.jetbrains.kotlin.ir.declarations.IrProperty
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.util.packageFqName

/**
 * Preserve source spellings before specialization, nested-class lowering and
 * Go export naming. Positions include the column: several declarations may
 * be written on one line. Only Kotlin/Go consumes this table. The wire format
 * and the Go names visible to callers stay unchanged.
 */
internal class TraceNames(file: IrFile) {
    private val source = mutableMapOf<SourcePos, String>()
    private val pkg = file.packageFqName.asString()

    init {
        val entry = file.fileEntry
        fun record(f: IrSimpleFunction, name: String) {
            val offset = f.startOffset
            if (offset < 0 || f.body == null) return
            val p = SourcePos(entry.name, entry.getLineNumber(offset) + 1, entry.getColumnNumber(offset) + 1)
            source[p] = name
        }
        fun collect(declarations: List<IrDeclaration>, owner: String) {
            for (d in declarations) when (d) {
                is IrClass -> if (!d.name.isSpecial) collect(d.declarations, owner + d.name.asString() + ".")
                is IrSimpleFunction -> if (!d.name.isSpecial) record(d, owner + d.name.asString())
                is IrProperty -> {
                    // The two default accessors can share one source offset.
                    // Only custom accessors carry executable user code.
                    d.getter?.takeIf { it.origin != IrDeclarationOrigin.DEFAULT_PROPERTY_ACCESSOR }?.let { record(it, owner + it.name.asString()) }
                    d.setter?.takeIf { it.origin != IrDeclarationOrigin.DEFAULT_PROPERTY_ACCESSOR }?.let { record(it, owner + it.name.asString()) }
                }
            }
        }
        collect(file.declarations, "")
    }

    private fun symbol(f: FuncDecl): String? {
        val type = f.recv?.type ?: return f.name
        val receiver = (type as? GoType.Pointer)?.elem ?: type
        return (receiver as? GoType.Named)?.let { it.name + "." + f.name }
    }

    fun attach(file: GoFile, index: Int, packageNames: Set<String>): GoFile {
        val entries = linkedMapOf<String, String>()
        for (f in file.decls.filterIsInstance<FuncDecl>()) {
            if (f.name == "init" || f.name == "_") continue
            val name = source[f.pos] ?: continue
            val key = symbol(f) ?: continue
            // An empty label identifies a forwarding entry (@Throws or
            // array boundary), including the closure it may call via rt.Try.
            entries[key] = if (f.traceBridge) "" else name
        }
        // The Go runtime runs init functions after package variables. Make
        // source classifiers available to exceptions in property initializers.
        // Only these compiler-emitted registrations move. User initializers
        // keep their original relative order and Go dependencies.
        val (classifiers, code) = file.decls.partition {
            it is VarDecl && it.name == "_" && ((it.init as? Call)?.fn as? Selector)?.sel == "RegisterKotlinType"
        }
        if (entries.isEmpty() && classifiers.isEmpty()) return file

        val runtime = file.imports.firstOrNull { it.path == runtimePath }
        val reserved = ScopeNames.of(file.decls) + file.imports.map { it.alias ?: ImportRegistry.defaultName(it.path) }
        fun fresh(base: String) = generateSequence(base) { it + "_" }.first { it !in reserved && it !in packageNames }
        val alias = if (runtime != null) runtime.alias ?: "rt" else fresh("__kgoTrace")
        val marker = fresh("__kgoSource$index")
        val imports = if (runtime != null) file.imports else file.imports + GoImport(runtimePath, alias)
        val p = file.pos
        // Go symbols cannot contain spaces and Kotlin identifiers cannot
        // contain line breaks. One literal keeps registration constant-size
        // even in a file with thousands of functions.
        val table = entries.entries.joinToString("\n") { (symbol, name) -> "$symbol $name" }
        val args = listOf(BasicLit.string(pkg.ifEmpty { file.pkg }, p), BasicLit.string(table, p)) +
            classifiers.map { (it as VarDecl).init!! }
        val call = Call(Selector(Ident(alias), "RegisterKotlinFrames"), args, pos = p)
        val registration = VarDecl(marker, init = call, pos = p)

        // A package initializer in A.kt can call a function or constructor
        // in Z.kt before Z's variables run. Go follows references through
        // function bodies, so a blank use of this zero-sized value gives
        // the initializer a dependency on metadata only, not on user data.
        val body = code.map { d ->
            if (d !is FuncDecl || d.name == "init") d else {
                val ready = Assign(listOf(Ident("_")), "=", listOf(Ident(marker)), d.pos)
                d.copy(body = d.body.copy(stmts = listOf(ready) + d.body.stmts))
            }
        }
        return file.copy(imports = imports, decls = listOf(registration) + body)
    }
}
