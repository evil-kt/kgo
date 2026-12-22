package gokotlin.backend.codegen

import gokotlin.backend.TypeMapper
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.*
import org.jetbrains.kotlin.ir.types.*
import org.jetbrains.kotlin.ir.util.kotlinFqName

/** K2 stores an interface delegate in either an existing backing field
 * (a constructor property) or a synthetic field. Use the exact receiver
 * of the generated forwarding call rather than guessing its name. */
internal class JobDelegation(val field: IrField, val type: IrType, val embedded: String) {
    companion object {
        fun find(c: IrClass): JobDelegation? {
            val supertype = c.superTypes.firstOrNull { TypeMapper.isJobType(it) } ?: return null
            val deferred = TypeMapper.isDeferred(supertype)
            for (method in c.declarations.filterIsInstance<IrSimpleFunction>()) {
                if (method.origin != IrDeclarationOrigin.DELEGATED_MEMBER) continue
                val body = method.body as? IrBlockBody ?: continue
                val last = body.statements.lastOrNull() ?: continue
                val invoke = ((last as? IrReturn)?.value ?: last) as? IrCall ?: continue
                val read = invoke.arguments.firstOrNull() as? IrGetField ?: continue
                if (!TypeMapper.isJobType(read.type) || deferred && !TypeMapper.isDeferred(read.type)) continue
                val embedded = when (TypeMapper.fqName(supertype)) {
                    "kotlinx.coroutines.CompletableDeferred" -> "CompletableDeferredRef"
                    "kotlinx.coroutines.Deferred" -> "DeferredRef"
                    else -> "Job"
                }
                return JobDelegation(read.symbol.owner, supertype, embedded)
            }
            return null
        }
    }

    fun provided(d: IrDeclaration): Boolean {
        if (d.origin != IrDeclarationOrigin.DELEGATED_MEMBER) return false
        val targets = when (d) {
            is IrSimpleFunction -> d.overriddenSymbols.map { it.owner.parent }
            is IrProperty -> d.overriddenSymbols.map { it.owner.parent }
            else -> return false
        }
        return targets.any {
            val name = (it as? IrClass)?.kotlinFqName?.asString()
            name in TypeMapper.JOB_CLASSES || name == "kotlin.coroutines.CoroutineContext" ||
                name == "kotlin.coroutines.CoroutineContext.Element"
        }
    }
}
