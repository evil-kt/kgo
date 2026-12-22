package kgo

import org.jetbrains.kotlin.ir.IrStatement
import org.jetbrains.kotlin.ir.declarations.IrFile
import org.jetbrains.kotlin.ir.declarations.IrLocalDelegatedProperty
import org.jetbrains.kotlin.ir.expressions.impl.IrCompositeImpl
import org.jetbrains.kotlin.ir.types.IrType
import org.jetbrains.kotlin.ir.visitors.IrElementTransformerVoid
import org.jetbrains.kotlin.ir.visitors.transformChildrenVoid
import org.jetbrains.kotlin.name.Name

/** The frontend has already selected getValue/setValue/provideDelegate.
 * Keep the single delegate initializer and the frontend's accessor bodies
 * as lexical declarations. All calls and captures retain their symbols. */
internal class LocalDelegates(private val unit: IrType) : IrElementTransformerVoid() {
    private var id = 0

    fun lower(files: Collection<IrFile>) {
        for (file in files) file.transformChildrenVoid(this)
    }

    override fun visitLocalDelegatedProperty(declaration: IrLocalDelegatedProperty): IrStatement {
        declaration.transformChildrenVoid(this)
        val prefix = "kgoLocalProperty" + id++ + "_"
        val result = IrCompositeImpl(declaration.startOffset, declaration.endOffset, unit)
        declaration.delegate?.let { variable ->
            variable.name = Name.identifier(prefix + "delegate")
            result.statements.add(variable)
        }
        declaration.getter.name = Name.identifier(prefix + "get")
        result.statements.add(declaration.getter)
        declaration.setter?.let { setter ->
            setter.name = Name.identifier(prefix + "set")
            setter.parameters.last().name = Name.identifier("value")
            result.statements.add(setter)
        }
        return result
    }
}
