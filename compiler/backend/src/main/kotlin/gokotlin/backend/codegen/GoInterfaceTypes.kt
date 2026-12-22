package gokotlin.backend.codegen

import gokotlin.backend.TypeMapper
import gokotlin.goast.GoType
import gokotlin.goast.Method
import gokotlin.goast.Param
import gokotlin.goast.Signature
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.declarations.IrParameterKind
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.types.IrType

/** A synthetic classifier is a K2/PSI name only. Emit the structural type
 * in Go signatures, including multi-result methods and real Go errors. */
internal object GoInterfaceTypes {
    fun literal(c: IrClass, count: Int): GoType.Interface? {
        val methods = mutableListOf<Method>()
        for (f in c.declarations.filterIsInstance<IrSimpleFunction>()) {
            if (f.isFakeOverride) continue
            val stub = GoStub.of(f)?.takeIf { it.recv == "interface" } ?: continue
            val args = f.parameters.filter { it.kind == IrParameterKind.Regular }
            val params = args.mapIndexed { i, p ->
                val t = p.varargElementType ?: p.type
                Param(null, physical(t, stub.params.getOrNull(i).orEmpty()) ?: return null)
            }
            val results = GoImplements.resultTypes(f, stub).mapIndexed { i, t ->
                Param(null, physical(t, stub.returns.getOrNull(i).orEmpty()) ?: return null)
            }
            if (results.size != stub.results || stub.error) return null
            methods.add(Method(stub.name, Signature(params, results, args.lastOrNull()?.varargElementType != null)))
        }
        // A partly mappable method set must never degrade into interface{}.
        return if (count > 0 && methods.size == count) GoType.Interface(methods) else null
    }

    private fun physical(t: IrType, token: String): GoType? = when (token) {
        "error", "int32", "uint32", "uintptr" -> GoType.Named(null, token)
        "" -> TypeMapper.typeArgument(t)
        else -> null
    }
}
