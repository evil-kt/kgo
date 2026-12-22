package kgo

import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.declarations.IrTypeParametersContainer
import org.jetbrains.kotlin.ir.expressions.IrMemberAccessExpression
import org.jetbrains.kotlin.ir.types.IrSimpleType
import org.jetbrains.kotlin.ir.types.IrType
import org.jetbrains.kotlin.ir.types.IrTypeProjection
import org.jetbrains.kotlin.ir.util.TypeRemapper
import org.jetbrains.kotlin.ir.util.deepCopyWithSymbols
import org.jetbrains.kotlin.ir.util.remapTypes
import org.jetbrains.kotlin.ir.util.substitute
import org.jetbrains.kotlin.ir.visitors.IrVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptVoid
import org.jetbrains.kotlin.name.Name
import java.util.IdentityHashMap

/**
 * Track which formal parameters contribute to each argument before replacing
 * them with concrete types. Recursing from f<String> to f<Int> is finite.
 * Passing T along a path back to its own slot inside List<T> would require
 * an unbounded number of copies. Permutations and constant arguments can
 * revisit a declaration without growing any of its slots.
 */
internal class FunctionSpecialization {
    private data class Slot(val function: IrSimpleFunction, val index: Int)
    private val inputs = IdentityHashMap<IrMemberAccessExpression<*>, List<Map<Slot, Boolean>>>()

    fun create(
        declaration: IrSimpleFunction, types: List<IrType>, name: String, site: IrMemberAccessExpression<*>
    ): IrSimpleFunction {
        // A virtual call may instantiate several overrides from the same
        // site. Every override needs the same recursion provenance.
        val parent = inputs[site]
        val origins = types.indices.map { i ->
            val slot = Slot(declaration, i)
            val inherited = parent?.getOrNull(i).orEmpty()
            check(inherited[slot] != true) {
                "Expanding recursive type arguments of " + declaration.name +
                    " through " + declaration.typeParameters[i].name
            }
            inherited + (slot to false)
        }
        // Keep the original lexical parent for captured variables, including
        // variables subsequently spilled across a suspension.
        val copy = declaration.deepCopyWithSymbols(declaration.parent)
        val positions = copy.typeParameters.withIndex().associate { (i, parameter) -> parameter.symbol to i }

        fun trace(type: IrType?, nested: Boolean, result: MutableMap<Slot, Boolean>) {
            if (type !is IrSimpleType) return
            val index = positions[type.classifier]
            if (index != null) {
                for ((slot, wrapped) in origins[index]) {
                    result[slot] = nested || wrapped || result[slot] == true
                }
            }
            for (arg in type.arguments) if (arg is IrTypeProjection) trace(arg.type, true, result)
        }
        copy.acceptVoid(object : IrVisitorVoid() {
            override fun visitElement(element: IrElement) { element.acceptChildren(this, null) }
            override fun visitMemberAccess(expression: IrMemberAccessExpression<*>) {
                if (expression.typeArguments.isNotEmpty()) {
                    val args = expression.typeArguments.map { type ->
                        mutableMapOf<Slot, Boolean>().also { trace(type, false, it) }
                    }
                    if (args.any { it.isNotEmpty() }) inputs[expression] = args
                }
                super.visitMemberAccess(expression)
            }
        })
        val substitutions = copy.typeParameters.zip(types).associate { (p, t) -> p.symbol to t }
        copy.remapTypes(object : TypeRemapper {
            override fun enterScope(irTypeParametersContainer: IrTypeParametersContainer) {}
            override fun leaveScope() {}
            override fun remapType(type: IrType): IrType = type.substitute(substitutions)
        })
        copy.typeParameters = emptyList()
        copy.name = Name.identifier(name)
        return copy
    }
}
