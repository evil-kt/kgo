package gokotlin.backend.codegen

import gokotlin.backend.TypeMapper
import gokotlin.goast.*
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.types.*

/** A Kotlin class is itself the Flow. Extract a callable at collection
 * time so a widening or an Any round-trip retains the object's identity.
 * AbstractFlow additionally checks context and exception transparency. */
internal object FlowMethods {
    fun declare(c: IrClass, receiver: String, self: GoType, host: ClassHost, names: GoNaming, output: MutableList<GoDecl>) {
        if (c.modality == Modality.ABSTRACT) return
        for (base in c.superTypes.filter { it.classFqName?.asString() in TypeMapper.FLOW_BASES }) {
            val sink = TypeMapper.isFlowCollector(base)
            val guarded = base.classFqName?.asString() == TypeMapper.ABSTRACT_FLOW
            val operation = when {
                sink -> "emit"
                guarded -> "collectSafely"
                else -> "collect"
            }
            val method = c.declarations.filterIsInstance<IrSimpleFunction>()
                .firstOrNull { it.name.asString() == operation && it.isSuspend && it.parameters.size == 2 }
                ?.let(names::method) ?: continue
            val item = ((base as? IrSimpleType)?.arguments?.singleOrNull() as? IrTypeProjection)
                ?.type?.let(TypeMapper::typeArgument) ?: GoType.Any()
            val pos = host.pos(c)
            val rt = host.importPkg(Templates.RT)
            val instance = Ident(receiver, pos)
            val bound = Selector(instance, method, pos)
            fun result(name: String, type: GoType, value: GoExpr) {
                output += FuncDecl(Receiver(receiver, self), name, sig = Signature(emptyList(), listOf(Param(null,type))),
                    body = Block(listOf(Return(listOf(value),pos)),pos), pos = pos)
            }
            if (sink) {
                val context = if (receiver == "_kgoContext") "_kgoContext_" else "_kgoContext"
                val value = if (receiver == "_kgoValue") "_kgoValue_" else "_kgoValue"
                val args = listOf(Param(context,TypeMapper.contextType()),Param(value,GoType.Any()))
                val converted = Call(Selector(Ident(rt), "Widen", pos), listOf(Ident(value,pos)), targs = listOf(item), pos = pos)
                val invoke = Call(bound,listOf(Ident(context,pos),converted),pos=pos)
                output += FuncDecl(Receiver(receiver,self), "KgoEmit",sig=Signature(args,emptyList()),
                    body=Block(listOf(ExprStmt(invoke,pos)),pos),pos=pos)
                continue
            }
            val factory = if (guarded) "NewFlowRef" else "UserFlow"
            val callable = Call(Selector(Ident(rt),factory,pos),listOf(bound),pos=pos)
            result("KgoFlow", GoType.Named(rt,"Flow",listOf(item)), callable)
            val value = Call(Selector(instance,"KgoFlow",pos),pos=pos)
            result("KgoFlowView",GoType.Named(rt,"Flow",listOf(GoType.Any())),
                Call(Selector(Ident(rt),"WidenFlow",pos),listOf(value),targs=listOf(GoType.Any()),pos=pos))
            if (guarded) {
                output += FuncDecl(Receiver(receiver,self),"KgoAbstractFlow",sig=Signature(),
                    body=Block(emptyList(),pos),pos=pos)
                // collectSafely is also callable through AbstractFlow<T> or
                // a star projection. Preserve the original sink, bypassing
                // only the wrapper that the final collect method installs.
                result("KgoCollectSafely", GoType.Named(rt, "AbstractFlowBody"),
                    Call(Selector(Ident(rt), "AbstractBodyOf", pos), listOf(bound), pos = pos))
            }
        }
    }
}
