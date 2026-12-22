package gokotlin.backend.lower

import org.jetbrains.kotlin.ir.expressions.IrConstKind
import org.jetbrains.kotlin.ir.expressions.impl.IrConstImpl
import org.jetbrains.kotlin.ir.types.IrType

internal fun makeConst(a: Int, b: Int, type: IrType, k: IrConstKind, value: Any?): IrConstImpl =
    when (k) {
        IrConstKind.Boolean -> IrConstImpl.boolean(a, b, type, value as Boolean)
        IrConstKind.Byte -> IrConstImpl.byte(a, b, type, value as Byte)
        IrConstKind.Short -> IrConstImpl.short(a, b, type, value as Short)
        IrConstKind.Int -> IrConstImpl.int(a, b, type, value as Int)
        IrConstKind.Long -> IrConstImpl.long(a, b, type, value as Long)
        IrConstKind.Char -> IrConstImpl.char(a, b, type, value as Char)
        IrConstKind.String -> IrConstImpl.string(a, b, type, value as String)
        IrConstKind.Float -> IrConstImpl.float(a, b, type, value as Float)
        IrConstKind.Double -> IrConstImpl.double(a, b, type, value as Double)
        IrConstKind.Null -> IrConstImpl.constNull(a, b, type)
    }
