package gokotlin.frontend

import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.types.*
import org.jetbrains.kotlin.ir.util.fqNameWhenAvailable
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.name.render
import org.jetbrains.kotlin.psi.*
import org.jetbrains.kotlin.types.Variance
import java.nio.file.Files
import java.nio.file.Path

/**
 * Private source ABI for separately compiled Kotlin/Go modules. Use PSI
 * ranges (including backticks, annotations and default arguments) and
 * resolved K2 types, before platform lowering. Consumers see signatures,
 * constants and inline bodies. Only the owning module emits Go units.
 */
object ModuleHeader {
    fun of(file: IrFile): String {
        val src = Path.of(file.fileEntry.name)
        val text = Files.readString(src).replace("\r\n", "\n")
        val kt = KtPsiFactory(Pipeline.environment.project, false).createFile(src.fileName.toString(), text)
        return Writer(text, file).emit(kt)
    }

    private class Writer(val text: String, val file: IrFile) {
        private data class Edit(val start: Int, val end: Int, val value: String)
        private val edits = mutableListOf<Edit>()

        fun emit(kt: KtFile): String {
            visit(kt.declarations, file.declarations)
            val out = StringBuilder(text)
            var right = text.length
            for ((a, b, s) in edits.sortedByDescending { it.start }) {
                check(b <= right) { "overlapping module header edit in "+file.fileEntry.name }
                out.replace(a, b, s)
                right = a
            }
            // A stripped body can leave imports of this library's own
            // internals behind. Only generated library files may resolve
            // those private siblings. No suppression is applied to users.
            val hiddenImports = listOf("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER", "UNUSED_IMPORT")
            val original = kt.annotationEntries.firstOrNull {
                it.shortName?.asString() == "Suppress" && it.useSiteTarget?.text == "file"
            }?.valueArgumentList
            val codes = hiddenImports.joinToString { "\"$it\"" }
            if (original != null) {
                out.insert(original.textRange.startOffset + 1, codes + if (original.arguments.isEmpty()) "" else ", ")
            } else {
                out.insert(0, "@file:Suppress($codes)\n")
            }
            return out.toString()
        }

        private fun replace(node: PsiElement, body: String) {
            edits += Edit(node.textRange.startOffset, node.textRange.endOffset, body)
        }

        private fun visibility(d: KtModifierListOwner) {
            // These headers are not friends of the consuming module.
            // File-private declarations still resolve in the file's own
            // API (for instance in the initializer of another constant).
            d.modifierList?.getModifier(KtTokens.INTERNAL_KEYWORD)?.let { replace(it, "private") }
        }

        private inline fun <reified T: IrDeclarationWithName> lookup(
            d: KtNamedDeclaration, children: List<IrDeclaration>,
        ): T? {
            val candidates = children.filterIsInstance<T>().filter { it.name.asString() == d.name }
            return candidates.singleOrNull() ?: candidates.firstOrNull {
                it.startOffset in d.textRange.startOffset until d.textRange.endOffset
            }
        }

        private fun visit(decls: List<KtDeclaration>, children: List<IrDeclaration>) {
            for (d in decls) {
                visibility(d)
                when (d) {
                    is KtNamedFunction -> {
                        if (d.hasModifier(KtTokens.INLINE_KEYWORD)) continue
                        val body = d.bodyExpression ?: continue
                        if (d.hasBlockBody()) replace(body, "{ kotlin.TODO() }")
                        else {
                            if (d.typeReference == null) {
                                val fn = lookup<IrSimpleFunction>(d, children)
                                val type = fn?.returnType?.let(::signature)
                                    ?: error("cannot export inferred return type of "+d.name+" from "+file.fileEntry.name)
                                replace(checkNotNull(d.equalsToken), ": $type =")
                            }
                            replace(body, "kotlin.TODO()")
                        }
                    }
                    is KtProperty -> {
                        if (d.hasModifier(KtTokens.CONST_KEYWORD) || d.hasModifier(KtTokens.INLINE_KEYWORD)) continue
                        val ir = lookup<IrProperty>(d, children)
                        val body = d.initializer
                        if (d.typeReference == null && (body != null || d.getter != null)) {
                            val type = ir?.getter?.returnType?.let(::signature)
                                ?: error("cannot export inferred type of "+d.name+" from "+file.fileEntry.name)
                            val id = checkNotNull(d.nameIdentifier)
                            replace(id, id.text + ": " + type)
                        }
                        if (body != null) replace(body, "kotlin.TODO()")
                        for (a in d.accessors) {
                            visibility(a)
                            a.bodyExpression?.let { replace(it, if (a.hasBlockBody()) "{ kotlin.TODO() }" else "kotlin.TODO()") }
                        }
                    }
                    is KtClassOrObject -> {
                        val cls = lookup<IrClass>(d, children) ?: continue
                        d.primaryConstructor?.let(::visibility)
                        for (p in d.primaryConstructorParameters) visibility(p)
                        visit(d.declarations, cls.declarations)
                    }
                    is KtSecondaryConstructor -> d.bodyExpression?.let { replace(it, "{ kotlin.TODO() }") }
                }
            }
        }
    }

    private fun signature(type: IrType): String? {
        val t = type as? IrSimpleType ?: return null
        val base = when (val c = t.classifier.owner) {
            is IrTypeParameter -> c.name.render()
            is IrClass -> c.fqNameWhenAvailable?.render() ?: return null
            else -> return null
        }
        val args = t.arguments.map { arg ->
            when (arg) {
                is IrStarProjection -> "*"
                is IrTypeProjection -> {
                    val prefix = when (arg.variance) {
                        Variance.IN_VARIANCE -> "in "
                        Variance.OUT_VARIANCE -> "out "
                        else -> ""
                    }
                    prefix + (signature(arg.type) ?: return null)
                }
            }
        }
        val nullable = if (t.isMarkedNullable()) "?" else ""
        if (args.isNotEmpty() && (base.matches(Regex("kotlin.Function\\d+")) ||
                base.matches(Regex("kotlin.coroutines.SuspendFunction\\d+")))) {
            val prefix = if (base.contains("SuspendFunction")) "suspend " else ""
            return "($prefix(" + args.dropLast(1).joinToString(", ") + ") -> " + args.last() + ")" + nullable
        }
        return base + (if (args.isEmpty()) "" else args.joinToString(", ", "<", ">")) + nullable
    }
}
