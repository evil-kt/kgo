package gokotlin.backend.codegen

import gokotlin.backend.TypeMapper
import gokotlin.goast.GoType
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.types.*

/**
 * A separately compiled Kotlin generic has no body at the call site.
 * Retain a nominal slice type for its Go type parameter, so that erase(T)
 * can distinguish GoSlice<Int> from IntArray without looking at the data.
 * Plain Go functions and the concrete ABI continue to use []E.
 */
internal object GoSliceSlots {
    private fun mentions(t: IrType, tp: IrTypeParameter): Boolean =
        t is IrSimpleType && (t.classifier == tp.symbol ||
            t.arguments.any { it is IrTypeProjection && mentions(it.type, tp) })

    private fun bare(t: IrType, tp: IrTypeParameter): Boolean =
        (t as? IrSimpleType)?.classifier == tp.symbol && !t.isMarkedNullable()

    fun parameter(t: IrType): IrTypeParameter? {
        if (t !is IrSimpleType || t.classFqName?.asString() !in setOf(TypeMapper.GO_SLICE, "kotlin.collections.List"))
            return null
        val element = (t.arguments.singleOrNull() as? IrTypeProjection)?.type ?: return null
        return TypeMapper.typeParameter(element)?.takeIf { !element.isMarkedNullable() }
    }

    // An instantiation must agree at *every* occurrence of T. Avoid
    // changing nested generic layouts whose ABI has no view conversion.
    private fun supports(tp: IrTypeParameter): Boolean {
        fun direct(t: IrType) = !mentions(t, tp) || bare(t, tp)
        fun callable(fn: IrFunction, classMember: Boolean): Boolean {
            if (fn !is IrConstructor && !direct(fn.returnType)) return false
            return fn.parameters.all { p ->
                p.kind == IrParameterKind.DispatchReceiver || direct(p.type) ||
                    !classMember && !p.type.isMarkedNullable() && parameter(p.type) == tp
            }
        }
        return when (val owner = tp.parent) {
            is IrFunction -> callable(owner, false)
            is IrClass -> owner.declarations.all { member ->
                when (member) {
                    is IrFunction -> callable(member, true)
                    is IrProperty -> member.getter?.let { direct(it.returnType) } != false
                    is IrField -> direct(member.type)
                    else -> true
                }
            }
            else -> false
        }
    }

    fun carrier(tp: IrTypeParameter, type: IrType): GoType? {
        if (!TypeMapper.isGoSlice(type) || type.isMarkedNullable() ||
            TypeMapper.isProjectedGoSlice(type) || !supports(tp)) return null
        val slice = TypeMapper.map(type) as? GoType.Slice ?: return null
        return GoType.Named("rt", "SliceValue", listOf(slice.elem))
    }
}
