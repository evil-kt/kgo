package kgo

import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.ir.IrStatement
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.*
import org.jetbrains.kotlin.ir.expressions.impl.IrCallImpl
import org.jetbrains.kotlin.ir.expressions.impl.IrFunctionReferenceImpl
import org.jetbrains.kotlin.ir.types.IrType
import org.jetbrains.kotlin.ir.visitors.IrElementTransformerVoid
import org.jetbrains.kotlin.ir.visitors.transformChildrenVoid

/** Go permits type parameters on package functions, but not on closures.
 * Specialize each reachable local body per type argument list, then install
 * the resulting functions at the original declaration position. */
internal class LocalFunctions : IrElementTransformerVoid() {
    private val copies = mutableMapOf<IrSimpleFunction, MutableMap<List<IrType>, IrSimpleFunction>>()
    private val originals = mutableMapOf<IrSimpleFunction, IrSimpleFunction>()
    private val specialization = FunctionSpecialization()
    private var index = 0

    private fun eligible(fn: IrSimpleFunction) = fn.visibility == DescriptorVisibilities.LOCAL &&
        fn.typeParameters.isNotEmpty() && fn.body != null && fn.parent !is IrClass && !fn.name.isSpecial

    fun lower(files: List<IrFile>) {
        files.forEach { it.transformChildrenVoid(this) }
        if (copies.isEmpty()) return
        val install = object : IrElementTransformerVoid() {
            private fun replace(statements: MutableList<IrStatement>) {
                if (statements.none { it is IrSimpleFunction && it in copies }) return
                val result = ArrayList<IrStatement>()
                for (s in statements) {
                    if (s is IrSimpleFunction && s in copies) result.addAll(copies.getValue(s).values)
                    else result.add(s)
                }
                statements.clear()
                statements.addAll(result)
            }

            override fun visitBlockBody(body: IrBlockBody): IrBody {
                replace(body.statements)
                body.transformChildrenVoid(this)
                return body
            }
            override fun visitContainerExpression(expression: IrContainerExpression): IrExpression {
                replace(expression.statements)
                expression.transformChildrenVoid(this)
                return expression
            }
        }
        files.forEach { it.transformChildrenVoid(install) }
    }

    override fun visitSimpleFunction(declaration: IrSimpleFunction): IrStatement {
        if (!eligible(declaration)) return super.visitSimpleFunction(declaration)
        // Scan the body only when instantiating it. Otherwise a nested
        // invocation could carry a type parameter from an already erased scope.
        if (declaration !in copies) copies[declaration] = linkedMapOf()
        return declaration
    }

    private fun resolve(target: IrSimpleFunction, site: IrMemberAccessExpression<*>): IrSimpleFunction? {
        val arguments = site.typeArguments
        val fn = originals[target] ?: target
        if (!eligible(fn)) return null
        val types = arguments.map { it ?: error("Missing type argument for local function " + fn.name) }
        check(types.size == fn.typeParameters.size) { "Cannot infer arguments of local function " + fn.name }
        val variants = copies.getOrPut(fn) { linkedMapOf() }
        variants[types]?.let { return it }
        val implementation = specialization.create(fn, types, "local" + index++ + "_" + fn.name.asString(), site)
        variants[types] = implementation
        originals[implementation] = fn
        implementation.transformChildrenVoid(this)
        return implementation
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
