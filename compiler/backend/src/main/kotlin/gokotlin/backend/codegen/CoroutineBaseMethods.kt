package gokotlin.backend.codegen

import gokotlin.backend.TypeMapper
import gokotlin.goast.*
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.IrDelegatingConstructorCall
import org.jetbrains.kotlin.ir.types.*

/** Bind lifecycle overrides before opening a job to parent cancellation.
 * The Go carrier embeds a Job and implements the continuation directly. */
internal object CoroutineBaseMethods {
    const val BASE = "kotlinx.coroutines.AbstractCoroutine"

    fun argument(c: IrClass): GoType? {
        val parent = c.superTypes.singleOrNull { it.classFqName?.asString() == BASE } as? IrSimpleType ?: return null
        return (parent.arguments.singleOrNull() as? IrTypeProjection)?.type?.let(TypeMapper::typeArgument)
    }

    fun initialize(c: IrClass, receiver: String, virtual: Boolean, first: IrDelegatingConstructorCall,
                   args: List<GoExpr>, host: ClassHost, names: GoNaming): GoStmt? {
        val position = host.pos(first)
        val instance = Ident(receiver, position)
        val owner = if (virtual) Selector(instance, "self", position) else instance
        val slot = Unary("&", Selector(instance, "CoroutineBase", position), position)
        val item = argument(c) ?: return null
        val methods = c.declarations.filterIsInstance<IrSimpleFunction>().filterNot { it.isFakeOverride }
        val handlers = listOf("onStart", "onCancelling", "onCompleted", "onCancelled").map { target ->
            val fn = methods.singleOrNull { it.name.asString() == target && it.overriddenSymbols.isNotEmpty() }
            val name = fn?.let(names::method)
            if (name == null) Ident("nil", position) else Selector(owner, name, position)
        }
        val init = Selector(Ident(host.importPkg(Templates.RT)), "AttachCoroutine", position)
        return ExprStmt(Call(init, listOf(slot, owner) + args + handlers, targs = listOf(item), pos = position), position)
    }
}
