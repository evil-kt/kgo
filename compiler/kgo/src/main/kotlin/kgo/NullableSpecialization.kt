package kgo

import gokotlin.backend.TypeMapper
import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.ir.util.fileOrNull
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.expressions.impl.IrCallImpl
import org.jetbrains.kotlin.ir.symbols.IrTypeParameterSymbol
import org.jetbrains.kotlin.ir.types.*
import org.jetbrains.kotlin.ir.visitors.IrElementTransformerVoid
import org.jetbrains.kotlin.ir.visitors.transformChildrenVoid

/**
 * In Go, List<T?> and List<T> have different element types for a scalar T.
 * Resolve the representation on the Kotlin IR, before the regular backend
 * selects concrete storage. Keep one body per declaration and concrete set
 * of arguments. Calls using the uniform generic representation stay generic.
 */
internal class NullableSpecialization(private val files: Set<IrFile>, private val prefix: String = "kgoNullable") : IrElementTransformerVoid() {
    private data class Key(val declaration: IrSimpleFunction, val arguments: List<IrType>)
    private val copies = linkedMapOf<Key, IrSimpleFunction>()
    private val original = mutableMapOf<IrSimpleFunction, IrSimpleFunction>()
    private val specialization = FunctionSpecialization()

    fun lower() {
        for (file in files) file.transformChildrenVoid(this)
        for ((key, copy) in copies) (key.declaration.parent as IrDeclarationContainer).declarations.add(copy)
    }

    private fun concrete(type: IrType): Boolean = type is IrSimpleType &&
        type.classifier !is IrTypeParameterSymbol &&
        type.arguments.all { it is IrTypeProjection && concrete(it.type) }

    override fun visitCall(expression: IrCall): IrExpression {
        expression.transformChildrenVoid(this)
        if (expression.typeArguments.isEmpty() || !expression.symbol.isBound) return expression
        val target = expression.symbol.owner
        val fn = original[target] ?: target
        if (fn.parent !is IrFile && (fn.parent !is IrClass || fn.modality != Modality.FINAL ||
                fn.overriddenSymbols.isNotEmpty() || fn.dispatchReceiverParameter == null)) return expression
        if (fn.fileOrNull !in files || fn.isInline || fn.body == null || fn.typeParameters.isEmpty()) return expression
        val types = expression.typeArguments.map { it ?: return expression }
        if (types.size != fn.typeParameters.size) return expression
        // deepCopyWithSymbols redirects a recursive call to the copy being
        // built. If this call uses the generic ABI, restore the original
        // symbol and retain its own type arguments.
        fun generic(): IrCall {
            if (target === fn) return expression
            val call = IrCallImpl(expression.startOffset, expression.endOffset, expression.type,
                fn.symbol, types.size, expression.origin, expression.superQualifierSymbol)
            for (i in types.indices) call.typeArguments[i] = types[i]
            for (i in expression.arguments.indices) call.arguments[i] = expression.arguments[i]
            return call
        }
        if (!types.all(::concrete)) return generic()
        // A generic callback that returns T has a result slot even if
        // Kotlin infers T=Unit. A concrete () -> Unit has no Go return slot.
        fun callbackUnit(type: IrType, parameter: IrTypeParameterSymbol): Boolean {
            if (type !is IrSimpleType) return false
            val name = type.classFqName?.asString().orEmpty()
            if (name.startsWith("kotlin.Function") || name.startsWith("kotlin.coroutines.SuspendFunction")) {
                val result = (type.arguments.lastOrNull() as? IrTypeProjection)?.type as? IrSimpleType
                if (result?.classifier == parameter) return true
            }
            return type.arguments.any { it is IrTypeProjection && callbackUnit(it.type, parameter) }
        }
        // An erased []T cannot say whether it was a primitive Kotlin
        // array or a GoSlice. Retain the actual Kotlin classifier across
        // a generic call before lowering its is/as and Any boundaries.
        if (types.indices.none { i ->
                TypeMapper.isGoSlice(types[i]) ||
                    TypeMapper.argumentProblem(fn.typeParameters[i], types[i]) != null ||
                    TypeMapper.isUnit(types[i]) && fn.parameters.any { callbackUnit(it.type, fn.typeParameters[i].symbol) }
            }) return generic()
        val key = Key(fn, types)
        val version = copies[key] ?: run {
            val copy = specialization.create(fn, types, prefix + copies.size + "_" + fn.name.asString(), expression)
            copy.visibility = if (fn.visibility == DescriptorVisibilities.PRIVATE) fn.visibility else DescriptorVisibilities.INTERNAL
            copies[key] = copy
            original[copy] = fn
            copy.transformChildrenVoid(this)
            copy
        }
        val call = IrCallImpl(expression.startOffset, expression.endOffset, expression.type,
            version.symbol, 0, expression.origin, expression.superQualifierSymbol)
        for (i in expression.arguments.indices) call.arguments[i] = expression.arguments[i]
        return call
    }
}
