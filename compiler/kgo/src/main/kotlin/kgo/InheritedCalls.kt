package kgo

import org.jetbrains.kotlin.ir.declarations.IrModuleFragment
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.symbols.impl.IrFunctionFakeOverrideSymbol
import org.jetbrains.kotlin.ir.visitors.IrElementTransformerVoid
import org.jetbrains.kotlin.ir.visitors.transformChildrenVoid

// Some inherited declarations still use K2's temporary fake-override
// symbols after FIR-to-IR. Their owner accessor deliberately throws. Keep
// virtual dispatch and the call's instantiated types, but use the linked
// declaration for the symbol lookup in subsequent lowerings.
internal fun linkInheritedCalls(module:IrModuleFragment) {
    var linked=0
    for (file in module.files) file.transformChildrenVoid(object:IrElementTransformerVoid() {
        override fun visitCall(expression: IrCall):IrExpression {
            val inherited=expression.symbol as? IrFunctionFakeOverrideSymbol
            if(inherited!=null) {
                val original=inherited.originalSymbol
                check(original.isBound) { "unbound inherited declaration at "+file.fileEntry.name }
                linked++
                expression.symbol=original
            }
            return super.visitCall(expression)
        }
    })
    if(linked>0 && System.getenv("KGO_TRACE")=="1") System.err.println("kgo: resolved $linked inherited calls")
}
