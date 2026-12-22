package gokotlin.backend.lower

import gokotlin.backend.GoktContext
import gokotlin.backend.GoktOrigins
import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.ir.IrStatement
import org.jetbrains.kotlin.ir.builders.declarations.buildField
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.*
import org.jetbrains.kotlin.ir.expressions.impl.IrGetFieldImpl
import org.jetbrains.kotlin.ir.expressions.impl.IrGetValueImpl
import org.jetbrains.kotlin.ir.expressions.impl.IrSetFieldImpl
import org.jetbrains.kotlin.ir.visitors.IrElementTransformerVoid
import org.jetbrains.kotlin.name.Name

/**
 * An inner constructor already receives its outer instance as argument
 * zero. Keep that argument in place, including its evaluation order, but
 * store it like a constructor property before Kotlin initializers run.
 * Member bodies then walk the enclosing fields for qualified this.
 */
internal class InnerClassLowering(private val ctx: GoktContext) {
    private class Link(val target: IrClass, val field: IrField)

    fun lower(file: IrFile) {
        for (c in file.declarations.filterIsInstance<IrClass>()) visit(c, emptyList())
    }

    private fun visit(owner: IrClass, ancestors: List<Link>) {
        for (child in owner.declarations.filterIsInstance<IrClass>()) {
            if (!child.isInner) {
                visit(child, emptyList())
                continue
            }
            if (owner.typeParameters.isNotEmpty() || owner.isInner) continue
            val self = child.thisReceiver ?: continue
            val constructors = child.declarations.filterIsInstance<IrConstructor>()
            if (constructors.isEmpty() || constructors.any { it.parameters.firstOrNull()?.kind != IrParameterKind.DispatchReceiver }) continue
            val first = constructors.first().parameters.first()
            val field = ctx.irBuiltIns.irFactory.buildField {
                origin = GoktOrigins.OUTER_RECEIVER
                name = Name.identifier("kgoOuter")
                startOffset = child.startOffset
                endOffset = child.endOffset
                type = first.type
                visibility = DescriptorVisibilities.PRIVATE
                isFinal = true
            }.also { it.parent = child }
            child.declarations.add(0, field)
            child.isInner = false
            val chain = listOf(Link(owner, field)) + ancestors
            for (ctor in constructors) {
                val param = ctor.parameters.first()
                param.kind = IrParameterKind.Regular
                val used = ctor.parameters.drop(1).map { it.name.asString() }.toSet()
                param.name = Name.identifier(generateSequence("kgoOuter") { it + "_" }.first { it !in used })
                val body = ctor.body as? IrBlockBody ?: continue
                val initializer = body.statements.indexOfFirst { it is IrInstanceInitializerCall }
                if (initializer < 0) continue // delegating this(...), already initialized
                val a = ctor.startOffset
                val b = ctor.endOffset
                val set = IrSetFieldImpl(a, b, field.symbol,
                    IrGetValueImpl(a, b, self.type, self.symbol, null),
                    IrGetValueImpl(a, b, param.type, param.symbol, null), ctx.irBuiltIns.unitType, null, null)
                body.statements.add(initializer, set)
            }
            child.transformChildren(object : IrElementTransformerVoid() {
                private var receiver = self
                private var parameter: IrValueParameter? = null
                override fun visitClass(declaration: IrClass): IrStatement =
                    if (declaration.parent === child) declaration else super.visitClass(declaration)

                override fun visitConstructor(declaration: IrConstructor): IrStatement {
                    val saved = parameter
                    if (declaration.parent === child) parameter = declaration.parameters.first()
                    try { return super.visitConstructor(declaration) } finally { parameter = saved }
                }

                override fun visitSimpleFunction(declaration: IrSimpleFunction): IrStatement {
                    val saved = receiver
                    if (declaration.parent === child)
                        receiver = declaration.parameters.firstOrNull { it.kind == IrParameterKind.DispatchReceiver } ?: self
                    try { return super.visitSimpleFunction(declaration) } finally { receiver = saved }
                }

                override fun visitGetValue(expression: IrGetValue): IrExpression {
                    val last = chain.indexOfFirst { it.target.thisReceiver?.symbol == expression.symbol }
                    if (last < 0) return expression
                    val at = expression.startOffset
                    val end = expression.endOffset
                    val initial = parameter ?: receiver
                    var result: IrExpression = IrGetValueImpl(at, end, initial.type, initial.symbol, null)
                    val start = if (parameter == null) 0 else 1
                    for (i in start..last) {
                        val link = chain[i].field
                        result = IrGetFieldImpl(at, end, link.symbol, link.type, result)
                    }
                    return result
                }
            }, null)
            visit(child, chain)
        }
    }
}
