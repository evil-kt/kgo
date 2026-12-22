package gokotlin.backend.codegen

import gokotlin.backend.TypeMapper
import gokotlin.goast.*
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.types.classFqName

/**
 * A context contains elements with independent state types. Keep source
 * methods strongly typed and erase only the execution protocol at the
 * dispatcher boundary. Even a nullable primitive is restored at its own
 * Go type. No reflective lookup of user methods is needed.
 */
internal object ThreadContextMethods {
    fun elementType(c: IrClass): String? {
        val names = c.superTypes.mapNotNull { it.classFqName?.asString() }
        return TypeMapper.THREAD_CONTEXT_ELEMENTS.firstOrNull { it in names }?.substringAfterLast('.')
    }

    fun declare(
        c: IrClass, receiver: String, self: GoType, host: ClassHost,
        names: GoNaming, output: MutableList<GoDecl>, selfRead: (GoExpr, SourcePos?) -> GoExpr,
    ) {
        val element = elementType(c) ?: return
        val methods = c.declarations.filterIsInstance<IrSimpleFunction>()
        val ctx = TypeMapper.contextType()
        val rt = host.importPkg(Templates.RT)
        val pos = host.pos(c)
        val instance = Ident(receiver, pos)
        fun local(name: String) = if (receiver == name) name + "_" else name
        val argument = local("_kgoContext")
        val value = local("_kgoState")
        val raw = Ident(value, pos)
        val key = Ident(argument, pos)
        val contextual = listOf(Param(argument, ctx))
        fun emit(name: String, args: List<Param>, result: GoType?, arity: Int, callArgs: (IrSimpleFunction) -> List<GoExpr>) {
            val method = methods.firstOrNull { f ->
                f.name.asString() == name && f.overriddenSymbols.isNotEmpty() &&
                    f.parameters.count { it.kind == IrParameterKind.Regular } == arity
            } ?: return
            val target = names.method(method) ?: return
            val receiverValue = if (TypeMapper.isOpenClass(c) && method.modality != org.jetbrains.kotlin.descriptors.Modality.FINAL)
                selfRead(instance, pos) else instance
            val call = Call(Selector(receiverValue, target, pos), callArgs(method), pos=pos)
            val body = when {
                result == null -> listOf(ExprStmt(call, pos))
                TypeMapper.isUnit(method.returnType) -> listOf(ExprStmt(call,pos),
                    Return(listOf(CompositeLit(GoType.Struct(),emptyList(),pos)),pos))
                else -> listOf(Return(listOf(call),pos))
            }
            val methodName = "Kgo" + name.replaceFirstChar { it.uppercaseChar() }
            output += FuncDecl(Receiver(receiver, self), methodName,
                sig=Signature(args, result?.let { listOf(Param(null,it)) }.orEmpty()), body=Block(body,pos),pos=pos)
        }
        emit("updateThreadContext", contextual, GoType.Any(), 1) { listOf(key) }
        emit("restoreThreadContext", contextual + Param(value,GoType.Any()), null, 2) { method ->
            val type = TypeMapper.typeArgument(method.parameters.last().type) ?: GoType.Any()
            val saved = Call(Selector(Ident(rt), "ThreadState", pos),listOf(raw),targs=listOf(type),pos=pos)
            listOf(key,saved)
        }
        if (element == "CopyableThreadContextElement") {
            emit("copyForChild", emptyList(), GoType.Named(rt,element), 0) { emptyList() }
            emit("mergeForChild", contextual, ctx, 1) { listOf(key) }
        }
    }
}
