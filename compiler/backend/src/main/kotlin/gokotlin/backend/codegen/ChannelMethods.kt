package gokotlin.backend.codegen

import gokotlin.backend.TypeMapper
import gokotlin.goast.*
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.types.IrSimpleType
import org.jetbrains.kotlin.ir.types.IrTypeProjection
import org.jetbrains.kotlin.ir.types.classFqName

/** A Kotlin implementation keeps the identity of the original object.
 * Its send/receive methods, including generated interface delegates, stay
 * virtual. Construct the narrow view at the point a native call needs it. */
internal object ChannelMethods {
    private const val CHANNEL = "kotlinx.coroutines.channels.Channel"
    private const val SEND = "kotlinx.coroutines.channels.SendChannel"
    private const val RECEIVE = "kotlinx.coroutines.channels.ReceiveChannel"
    val types = setOf(CHANNEL, SEND, RECEIVE)

    fun declare(c: IrClass, receiver: String, self: GoType, host: ClassHost, naming: GoNaming, output: MutableList<GoDecl>) {
        if (c.modality == Modality.ABSTRACT) return
        val bases = c.superTypes.filter { it.classFqName?.asString() in types }
        val base = bases.firstOrNull() as? IrSimpleType ?: return
        val item = (base.arguments.singleOrNull() as? IrTypeProjection)?.type?.let(TypeMapper::typeArgument) ?: return
        val names = bases.map { it.classFqName?.asString() }
        val pos = host.pos(c)
        val rt = Ident(host.importPkg(Templates.RT), pos)
        val instance = Ident(receiver, pos)
        val send = if (SEND in names || CHANNEL in names) instance else Ident("nil", pos)
        val receive = if (RECEIVE in names || CHANNEL in names) instance else Ident("nil", pos)
        // ReceiveChannel also has a binary-compatibility cancel(Throwable?)
        // overload. Bind the source-level method by symbol, not Go spelling.
        val cancel = if (RECEIVE in names || CHANNEL in names) {
            val fn = c.declarations.filterIsInstance<IrSimpleFunction>().firstOrNull {
                it.name.asString() == "cancel" && it.parameters.size == 2 &&
                    it.parameters.last().type.classFqName?.shortName()?.asString() == "CancellationException"
            } ?: return
            Selector(instance, naming.method(fn) ?: return, pos)
        } else Ident("nil", pos)
        val call = Call(Selector(rt, "UserChannel", pos), listOf(instance, send, receive, cancel),
            targs = listOf(item), pos = pos)
        output += FuncDecl(Receiver(receiver, self), "KgoChannel",
            sig = Signature(emptyList(), listOf(Param(null, GoType.Any()))),
            body = Block(listOf(Return(listOf(call), pos)), pos), pos = pos)
    }
}
