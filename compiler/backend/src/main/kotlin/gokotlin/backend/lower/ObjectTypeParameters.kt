package gokotlin.backend.lower

import gokotlin.backend.GoktOrigins
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.IrConstructorCall
import org.jetbrains.kotlin.ir.expressions.impl.IrConstructorCallImpl
import org.jetbrains.kotlin.ir.expressions.impl.fromSymbolOwner
import org.jetbrains.kotlin.ir.symbols.IrTypeParameterSymbol
import org.jetbrains.kotlin.ir.types.*
import org.jetbrains.kotlin.ir.types.impl.buildSimpleType
import org.jetbrains.kotlin.ir.types.impl.makeTypeProjection
import org.jetbrains.kotlin.ir.util.TypeRemapper
import org.jetbrains.kotlin.ir.util.copyTypeParameters
import org.jetbrains.kotlin.ir.util.remapTypes
import org.jetbrains.kotlin.ir.util.substitute

/** Moving an anonymous object to its file moves it out of the lexical
 * scope of the enclosing type parameters. Rebind the ones actually used
 * by its fields, methods or supertypes, including dependencies in bounds. */
internal class ObjectTypeParameters {
    private val captured = mutableMapOf<IrClass, List<IrType>>()

    fun bind(c: IrClass, call: IrConstructorCall): IrConstructorCall {
        val enclosing = mutableListOf<IrTypeParameter>()
        var parent: IrDeclarationParent = c.parent
        while (parent is IrDeclaration) {
            if (parent is IrTypeParametersContainer) enclosing.addAll(0, parent.typeParameters)
            parent = parent.parent
        }
        if (enclosing.isEmpty()) return call
        val needed = mutableSetOf<IrTypeParameterSymbol>()
        fun collect(type: IrType) {
            if (type !is IrSimpleType) return
            val symbol = type.classifier as? IrTypeParameterSymbol
            if (symbol != null && needed.add(symbol) && symbol.isBound) symbol.owner.superTypes.forEach(::collect)
            for (argument in type.arguments) if (argument is IrTypeProjection) collect(argument.type)
        }
        c.remapTypes(object : TypeRemapper {
            override fun enterScope(irTypeParametersContainer: IrTypeParametersContainer) {}
            override fun leaveScope() {}
            override fun remapType(type: IrType): IrType = type.also(::collect)
        })
        val used = enclosing.filter { it.symbol in needed }
        if (used.isEmpty()) return call
        val outer = used.map { it.defaultType }
        val local = c.copyTypeParameters(used, GoktOrigins.ANONYMOUS_OBJECT).map { it.defaultType }
        val mapping = used.zip(local).associate { (p, t) -> p.symbol to t }
        captured[c] = outer
        c.remapTypes(object : TypeRemapper {
            override fun enterScope(irTypeParametersContainer: IrTypeParametersContainer) {}
            override fun leaveScope() {}
            override fun remapType(type: IrType) = expand(type, c, local).substitute(mapping)
        })
        val result = IrConstructorCallImpl.fromSymbolOwner(call.startOffset, call.endOffset, c.symbol.typeWith(outer), call.symbol)
        result.origin = call.origin
        for ((i, argument) in call.arguments.withIndex()) result.arguments[i] = argument
        for ((i, type) in outer.withIndex()) result.typeArguments[i] = type
        return result
    }

    // An inferred variable type can also mention an anonymous class.
    fun updateUses(file: IrFile) {
        if (captured.isEmpty()) return
        file.remapTypes(object : TypeRemapper {
            override fun enterScope(irTypeParametersContainer: IrTypeParametersContainer) {}
            override fun leaveScope() {}
            override fun remapType(type: IrType) = expand(type, null, emptyList())
        })
    }

    private fun expand(type: IrType, self: IrClass?, local: List<IrType>): IrType {
        if (type !is IrSimpleType) return type
        val owner = type.classOrNull?.takeIf { it.isBound }?.owner
        if (owner != null && type.arguments.isEmpty()) {
            val args = if (owner === self) local else captured[owner] ?: return type
            return type.buildSimpleType { arguments = args }
        }
        val args = type.arguments.map {
            if (it !is IrTypeProjection) it else {
                val value = expand(it.type, self, local)
                if (value === it.type) it else makeTypeProjection(value, it.variance)
            }
        }
        if (args.indices.all { args[it] === type.arguments[it] }) return type
        return type.buildSimpleType { arguments = args }
    }
}
