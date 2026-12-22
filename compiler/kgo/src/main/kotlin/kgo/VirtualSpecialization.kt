package kgo

import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.IrStatement
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.*
import org.jetbrains.kotlin.ir.expressions.impl.IrCallImpl
import org.jetbrains.kotlin.ir.expressions.impl.IrFunctionReferenceImpl
import org.jetbrains.kotlin.ir.symbols.IrTypeParameterSymbol
import org.jetbrains.kotlin.ir.types.*
import org.jetbrains.kotlin.ir.visitors.IrElementTransformerVoid
import org.jetbrains.kotlin.ir.visitors.IrVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptVoid
import org.jetbrains.kotlin.ir.visitors.transformChildrenVoid

/**
 * Go interface methods have a fixed signature. For each concrete use of
 * a generic virtual method, specialize the entire override family with
 * the same signature. The receiver still dispatches through its interface.
 * A generic caller forwarding its own type variable participates in the
 * specialization only when the call cannot otherwise be expressed.
 */
internal class VirtualSpecialization(private val files: Collection<IrFile>) : IrElementTransformerVoid() {
    private class Family {
        val members = linkedSetOf<IrSimpleFunction>()
        val versions = linkedMapOf<List<IrType>, Map<IrSimpleFunction, IrSimpleFunction>>()
    }

    private val all = linkedSetOf<IrSimpleFunction>()
    private val families = mutableMapOf<IrSimpleFunction, Family>()
    private val originals = mutableMapOf<IrSimpleFunction, IrSimpleFunction>()
    private val specialization = FunctionSpecialization()
    private var index = 0

    private fun collect(container: IrDeclarationContainer) {
        for (d in container.declarations) when (d) {
            is IrClass -> collect(d)
            is IrSimpleFunction -> if (d.typeParameters.isNotEmpty() && !d.isInline) all += d
        }
    }

    private fun add(member: IrSimpleFunction, family: Family) {
        if (families[member] === family) return
        val previous = families[member]
        for (fn in previous?.members ?: listOf(member)) {
            family.members += fn
            families[fn] = family
        }
    }

    private fun openParameters(type: IrType?): Boolean = type is IrSimpleType &&
        (type.classifier is IrTypeParameterSymbol || type.arguments.any { it is IrTypeProjection && openParameters(it.type) })

    private fun discover() {
        files.forEach(::collect)
        for (function in all) {
            if (function.parent !is IrClass || function.dispatchReceiverParameter == null) continue
            val supers = function.overriddenSymbols.mapNotNull { if (it.isBound) it.owner.takeIf(all::contains) else null }
            if (supers.isEmpty() && (function.modality == Modality.FINAL || function.isFakeOverride ||
                        function.overriddenSymbols.isNotEmpty())) continue
            val family = families[function] ?: Family().also { add(function, it) }
            supers.forEach { add(it, family) }
        }
        // An override of a library protocol (notably CoroutineContext.get
        // and ContinuationInterceptor.interceptContinuation) has callers
        // outside the user IR. A descendant's fake override can pull such
        // a method into a user family. Keep the *whole* family on its
        // runtime ABI, including the entry used by the library.
        val external = all.filterTo(mutableSetOf()) { declaration ->
            declaration.overriddenSymbols.any { !it.isBound || it.owner !in all }
        }
        val reserved = external.mapNotNullTo(mutableSetOf()) { families[it] }
        for (family in reserved) {
            external.addAll(family.members)
            family.members.forEach { families.remove(it) }
        }
        if (families.isEmpty()) return

        // Propagate from a virtual dispatch site to the generic functions
        // that forward a type parameter to it. Concrete calls can stay put.
        val callers = mutableMapOf<IrSimpleFunction, MutableSet<IrSimpleFunction>>()
        for (function in all) {
            if (function in families || function in external) continue
            function.acceptVoid(object : IrVisitorVoid() {
                override fun visitElement(element: IrElement) { element.acceptChildren(this, null) }
                override fun visitMemberAccess(expression: IrMemberAccessExpression<*>) {
                    if (expression.symbol.isBound && expression.typeArguments.any(::openParameters)) {
                        val callee = expression.symbol.owner as? IrSimpleFunction
                        if (callee != null && callee in all) callers.getOrPut(callee) { linkedSetOf() }.add(function)
                    }
                    super.visitMemberAccess(expression)
                }
            })
        }
        val work = ArrayDeque(families.keys)
        while (work.isNotEmpty()) {
            for (caller in callers[work.removeFirst()].orEmpty()) {
                if (caller !in families) {
                    add(caller, Family())
                    work.addLast(caller)
                }
            }
        }
    }

    fun lower() {
        discover()
        if (families.isEmpty()) return
        files.forEach { it.transformChildrenVoid(this) }
        for (parent in families.keys.map { it.parent as IrDeclarationContainer }.distinct()) {
            val items = parent.declarations.listIterator()
            while (items.hasNext()) {
                val fn = items.next() as? IrSimpleFunction ?: continue
                val family = families[fn] ?: continue
                items.remove()
                family.versions.values.forEach { items.add(it.getValue(fn)) }
            }
        }
    }

    override fun visitSimpleFunction(declaration: IrSimpleFunction): IrStatement =
        if (declaration in families) declaration else super.visitSimpleFunction(declaration)

    private fun resolve(target: IrSimpleFunction, site: IrMemberAccessExpression<*>): IrSimpleFunction? {
        val declaration = originals[target] ?: target
        val family = families[declaration] ?: return null
        val types = site.typeArguments.map { it ?: error("Missing type argument for " + declaration.name) }
        check(types.size == declaration.typeParameters.size && types.none(::openParameters)) {
            "Unresolved type argument at virtual call of " + declaration.name
        }
        family.versions[types]?.let { return it.getValue(declaration) }
        val name = "kgoDispatch" + index++ + "_" + declaration.name.asString()
        val versions = family.members.associateWith { member ->
            specialization.create(member, types, name, site).also { originals[it] = member }
        }
        family.versions[types] = versions
        // Preserve the override chain (including compiler fake overrides)
        // before descending into recursive calls and calls through super.
        for ((original, version) in versions) {
            version.overriddenSymbols = original.overriddenSymbols.map { symbol ->
                if (symbol.isBound) versions[symbol.owner]?.symbol ?: symbol else symbol
            }
        }
        versions.values.forEach { it.transformChildrenVoid(this) }
        return versions.getValue(declaration)
    }

    override fun visitCall(expression: IrCall): IrExpression {
        expression.transformChildrenVoid(this)
        if (expression.typeArguments.isEmpty() || !expression.symbol.isBound) return expression
        val fn = resolve(expression.symbol.owner, expression) ?: return expression
        val call = IrCallImpl(expression.startOffset, expression.endOffset, expression.type, fn.symbol, 0,
            expression.origin, expression.superQualifierSymbol)
        for (i in expression.arguments.indices) call.arguments[i] = expression.arguments[i]
        return call
    }

    override fun visitFunctionReference(expression: IrFunctionReference): IrExpression {
        expression.transformChildrenVoid(this)
        if (expression.typeArguments.isEmpty() || !expression.symbol.isBound) return expression
        val target = expression.symbol.owner as? IrSimpleFunction ?: return expression
        val fn = resolve(target, expression) ?: return expression
        val ref = IrFunctionReferenceImpl(expression.startOffset, expression.endOffset, expression.type,
            fn.symbol, 0, fn.symbol, expression.origin)
        for (i in expression.arguments.indices) ref.arguments[i] = expression.arguments[i]
        return ref
    }
}
