package kgo

import gokotlin.backend.TypeMapper
import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.*
import org.jetbrains.kotlin.ir.symbols.IrTypeParameterSymbol
import org.jetbrains.kotlin.ir.types.*
import org.jetbrains.kotlin.ir.types.impl.buildSimpleType
import org.jetbrains.kotlin.ir.types.impl.makeTypeProjection
import org.jetbrains.kotlin.ir.util.TypeRemapper
import org.jetbrains.kotlin.ir.util.deepCopyWithSymbols
import org.jetbrains.kotlin.ir.util.remapTypes
import org.jetbrains.kotlin.ir.util.substitute
import org.jetbrains.kotlin.ir.visitors.IrVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptVoid
import org.jetbrains.kotlin.name.Name

/**
 * A closed Kotlin class may need two physical forms of a type parameter.
 * For example a decoder holds both (String) -> T and (String) -> T?.
 * When T is Int these have Go results int and *int. Select a class layout
 * after inlining, keeping the original declaration for uniform arguments.
 */
internal class ClassSpecialization(private val files: Collection<IrFile>) {
    private data class Key(val owner: IrClass, val arguments: List<IrType>)

    private class Layout(val key: Key, val copy: IrClass) {
        val functions = mutableMapOf<IrFunction, IrFunction>()
        val fields = mutableMapOf<IrField, IrField>()

        init {
            for ((old, new) in key.owner.declarations.zip(copy.declarations)) {
                when {
                    old is IrFunction && new is IrFunction -> functions[old] = new
                    old is IrField && new is IrField -> fields[old] = new
                    old is IrProperty && new is IrProperty -> {
                        old.getter?.let { functions[it] = checkNotNull(new.getter) }
                        old.setter?.let { functions[it] = checkNotNull(new.setter) }
                        old.backingField?.let { fields[it] = checkNotNull(new.backingField) }
                    }
                }
            }
        }
    }

    private val candidates = files.flatMap { it.declarations.filterIsInstance<IrClass>() }.filterTo(hashSetOf()) {
        it.kind == ClassKind.CLASS && it.modality == Modality.FINAL && !it.isValue && !it.isInner &&
            it.typeParameters.isNotEmpty() && it.declarations.none { member -> member is IrClass } &&
            TypeMapper.nullableUses(it).isNotEmpty()
    }
    private val layouts = linkedMapOf<Key, Layout>()
    private val byCopy = mutableMapOf<IrClass, Layout>()
    private val active = mutableListOf<Key>()

    // Keep the language-level classifier and its real type arguments
    // available to class literals, typeOf and dynamic class registration.
    val sourceTypes: Map<IrClass, IrType>
        get() = byCopy.mapValues { (_, layout) -> layout.key.owner.symbol.typeWith(layout.key.arguments) }

    fun lower() {
        if (candidates.isEmpty()) return
        val global = remapper(emptyMap())
        for (file in files) file.remapTypes(global)
        if (layouts.isEmpty()) return
        for ((key, layout) in layouts) (key.owner.parent as IrFile).declarations.add(layout.copy)
        for (file in files) file.acceptVoid(relink)
    }

    private fun remapper(arguments: Map<IrTypeParameterSymbol,IrType>) = object : TypeRemapper {
        override fun enterScope(irTypeParametersContainer: IrTypeParametersContainer) {}
        override fun leaveScope() {}
        override fun remapType(type: IrType): IrType =
            layoutType(if (arguments.isEmpty()) type else type.substitute(arguments))
    }

    private fun concrete(type: IrType): Boolean = type is IrSimpleType &&
        type.classifier !is IrTypeParameterSymbol &&
        type.arguments.all { it is IrTypeProjection && concrete(it.type) }

    private fun layoutType(type: IrType): IrType {
        if (type !is IrSimpleType || type.arguments.isEmpty()) return type
        val declared = type.classOrNull?.takeIf { it.isBound }?.owner
        val owner = byCopy[declared]?.key?.owner ?: declared
        val updated = type.arguments.map { p ->
            if (p !is IrTypeProjection) p else {
                val value = layoutType(p.type)
                if (value === p.type) p else makeTypeProjection(value,p.variance)
            }
        }
        if (owner != null && owner in candidates && updated.size == owner.typeParameters.size &&
            updated.all { it is IrTypeProjection && concrete(it.type) }) {
            val arguments = updated.map { (it as IrTypeProjection).type }
            if (arguments.indices.any { TypeMapper.argumentProblem(owner.typeParameters[it],arguments[it]) != null }) {
                val key = Key(owner,arguments)
                val layout = layouts[key] ?: instantiate(key)
                return type.buildSimpleType {
                    classifier = layout.copy.symbol
                    this.arguments = emptyList()
                }
            }
        }
        if (owner === declared && updated.indices.all { updated[it] === type.arguments[it] }) return type
        return type.buildSimpleType {
            if (owner != null) classifier = owner.symbol
            arguments = updated
        }
    }

    private fun instantiate(key: Key): Layout {
        val owner = key.owner
        // A cycle at a known key resolves via layouts. Growing self
        // instantiations would otherwise create an unbounded class graph.
        fun includes(t: IrType, smaller: IrType): Boolean =
            (t as? IrSimpleType)?.arguments?.any { arg ->
                arg is IrTypeProjection && (arg.type == smaller || includes(arg.type,smaller))
            } == true
        val ancestors = active.filter { it.owner === owner }
        if (ancestors.size >= 2) {
            val last = ancestors.last()
            val prior = ancestors[ancestors.lastIndex-1]
            check(key.arguments.indices.none { i ->
                includes(key.arguments[i],last.arguments[i]) && includes(last.arguments[i],prior.arguments[i])
            }) { "Expanding recursive class arguments of " + owner.name }
        }
        val copy = owner.deepCopyWithSymbols(owner.parent)
        val layout = Layout(key,copy)
        copy.name = Name.identifier(owner.name.asString()+"KgoLayout"+layouts.size)
        layouts[key] = layout
        byCopy[copy] = layout
        val mapping = copy.typeParameters.zip(key.arguments).associate { (p,t) -> p.symbol to t }
        copy.typeParameters = emptyList()
        active += key
        copy.remapTypes(remapper(mapping))
        active.removeAt(active.lastIndex)
        return layout
    }

    // Calls in the cloned body are already rebound by deepCopyWithSymbols.
    // Only uses through the original class declaration need new symbols.
    private fun instance(type: IrType?) = byCopy[type?.classOrNull?.takeIf { it.isBound }?.owner]
    private val relink = object : IrVisitorVoid() {
        override fun visitElement(element: IrElement) { element.acceptChildren(this,null) }

        override fun visitConstructorCall(expression: IrConstructorCall) {
            instance(expression.type)?.let { layout ->
                val original = expression.symbol.owner
                val replacement = layout.functions[original] as? IrConstructor
                if (replacement != null) expression.symbol = replacement.symbol
                if (replacement != null || original.parent === layout.copy) {
                    val count = expression.typeArguments.size - expression.constructorTypeArgumentsCount
                    if (count > 0) expression.typeArguments.subList(0,count).clear()
                }
            }
            super.visitConstructorCall(expression)
        }

        override fun visitCall(expression: IrCall) {
            val target = expression.symbol.owner
            if (target.dispatchReceiverParameter != null) {
                val layout = instance(expression.arguments.firstOrNull()?.type)
                val replacement = layout?.functions?.get(target) as? IrSimpleFunction
                if (replacement != null) expression.symbol = replacement.symbol
            }
            super.visitCall(expression)
        }

        override fun visitFieldAccess(expression: IrFieldAccessExpression) {
            val layout = instance(expression.receiver?.type)
            layout?.fields?.get(expression.symbol.owner)?.let { expression.symbol = it.symbol }
            super.visitFieldAccess(expression)
        }
    }
}
