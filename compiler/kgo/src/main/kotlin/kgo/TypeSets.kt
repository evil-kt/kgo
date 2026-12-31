package kgo

import gokotlin.backend.TypeMapper
import gokotlin.backend.codegen.GoStub
import gokotlin.frontend.Diagnostic
import gokotlin.frontend.FrontendResult
import gokotlin.frontend.Severity
import gokotlin.goast.GoType
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.*
import org.jetbrains.kotlin.ir.types.*
import org.jetbrains.kotlin.ir.visitors.IrVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptVoid
import org.jetbrains.kotlin.types.Variance

// Kotlin has no upper bound for a disjunction of unrelated types. Check
// resolved arguments after K2 has inferred them, before specializing calls.
// Both the CLI and the kCore worker reach this pass.
private data class NativeType(val identity: String, val underlying: String = identity)

private fun nativeType(type: IrType): NativeType? {
    if (type !is IrSimpleType || type.isMarkedNullable()) return null
    if (TypeMapper.isPrimitive(type)) {
        val go = TypeMapper.map(type) as? GoType.Named ?: return null
        return NativeType(if (go.name == "rune") "int32" else go.name)
    }
    fun part(i: Int): String? {
        val arg = type.arguments.getOrNull(i) as? IrTypeProjection ?: return null
        if (arg.variance != Variance.INVARIANT) return null
        return nativeType(arg.type)?.identity
    }
    when (type.classFqName?.asString()) {
        "kotlin.go.GoSlice" -> return NativeType("[]" + (part(0) ?: return null))
        "kotlin.go.GoMap" -> return NativeType("map[${part(0) ?: return null}]${part(1) ?: return null}")
    }
    if (type.arguments.isNotEmpty()) return null
    val cls = type.classOrNull?.owner ?: return null
    val stub = GoStub.of(cls) ?: return null
    if (stub.pkg.isEmpty() || stub.name.isEmpty()) return null
    val key = "${stub.pkg}.${stub.name}"
    if (stub.shape == "pointer") return NativeType("*$key")
    val base = GoStub.annotation(cls)?.let { GoStub.argument(it, "underlying") as? String }
    return NativeType(key, base ?: key)
}

// Go checks the instantiated representation, not kotlin.Comparable. The
// latter would wrongly reject booleans, pointers and many value structs.
// For layouts that depend on type arguments leave the final proof to Go.
private fun nonComparable(type: IrType): Boolean {
    val cls = type.classOrNull?.owner
    val stub = cls?.let { GoStub.of(it) }
    if (stub != null && stub.shape.isNotEmpty()) {
        if (stub.shape == "interface" || stub.shape == "pointer") return false
        if (stub.shape in setOf("slice", "map", "func")) return true
        return cls.typeParameters.isEmpty() && !stub.comparable
    }
    return when (TypeMapper.map(type)) {
        is GoType.Func, is GoType.Slice, is GoType.Map -> true
        else -> false
    }
}

private fun IrTypeParameter.alternatives(): List<String>? {
    val ann = annotations.firstOrNull { it.type.classFqName?.asString() == "gokotlin.GoTypeSet" } ?: return null
    return (GoStub.argument(ann, "terms") as? String)?.split('|')
}

internal fun checkGoTypeSets(fe: FrontendResult.Success, report: (Diagnostic) -> Unit): Boolean {
    var valid = true
    for (file in fe.userFiles) {
        val seen = mutableSetOf<Pair<Int, IrTypeParameter>>()
        fun check(at: IrElement, owner: IrDeclarationWithName, parameters: List<IrTypeParameter>, args: List<IrType?>) {
            for ((i, param) in parameters.withIndex()) {
                val terms = param.alternatives() ?: continue
                val actual = args.getOrNull(i) ?: continue
                if (terms.singleOrNull() == "comparable") {
                    if (!nonComparable(actual)) continue
                } else {
                    val native = nativeType(actual)
                    if (native != null && terms.any { it == native.identity || it == "~${native.underlying}" }) continue
                }
                val offset = at.startOffset.coerceAtLeast(0)
                if (!seen.add(offset to param)) continue
                val entry = file.fileEntry
                val message = "KGO_TYPE_SET: ${owner.name} type argument ${param.name} = ${TypeMapper.describe(actual)}" +
                    " does not satisfy Go constraint ${terms.joinToString(" | ")}"
                report(Diagnostic(Severity.ERROR, entry.name, entry.getLineNumber(offset) + 1,
                    entry.getColumnNumber(offset) + 1, message, "KGO_TYPE_SET"))
                valid = false
            }
        }
        fun checkUse(at: IrElement, type: IrType) {
            if (type !is IrSimpleType || type.arguments.isEmpty()) return
            val args = type.arguments.map { (it as? IrTypeProjection)?.type }
            val cls = type.classOrNull?.owner
            if (cls != null && cls.isExternal) check(at, cls, cls.typeParameters, args)
            for (arg in args) if (arg != null) checkUse(at, arg)
        }
        file.acceptVoid(object : IrVisitorVoid() {
            override fun visitElement(element: IrElement) {
                when (element) {
                    is IrExpression -> checkUse(element, element.type)
                    is IrValueDeclaration -> checkUse(element, element.type)
                    is IrFunction -> checkUse(element, element.returnType)
                    is IrField -> checkUse(element, element.type)
                }
                element.acceptChildren(this, null)
            }

            override fun visitMemberAccess(expression: IrMemberAccessExpression<*>) {
                val target = expression.symbol.owner as? IrSimpleFunction
                if (target != null && target.typeParameters.isNotEmpty() && GoStub.ofFunction(target) != null)
                    check(expression, target, target.typeParameters, expression.typeArguments)
                for (arg in expression.typeArguments) if (arg != null) checkUse(expression, arg)
                super.visitMemberAccess(expression)
            }
        })
    }
    return valid
}
