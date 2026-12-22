package gokotlin.backend.codegen

import gokotlin.backend.TypeMapper
import gokotlin.goast.*
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.types.classFqName
import org.jetbrains.kotlin.ir.types.classOrNull

/** Keep Kotlin's nominal protocols distinct, even though an Iterable and
 * a Sequence have the same Go method signature. A type test never opens
 * an iterator. Only a read through a projected view erases an element. */
internal object IterationAdapters {
    fun declare(c: IrClass, receiver: String, self: GoType, host: ClassHost, output: MutableList<GoDecl>) {
        if (c.modality == Modality.ABSTRACT) return
        val seen = mutableSetOf<IrClass>()
        val adapters = mutableSetOf<String>()
        fun protocols(k: IrClass) {
            if (!seen.add(k)) return
            for (type in k.superTypes) {
                when (type.classFqName?.asString()) {
                    "kotlin.collections.Iterable" -> adapters += "KgoIterableIterator"
                    "kotlin.sequences.Sequence" -> adapters += "KgoSequenceIterator"
                    "kotlin.collections.Iterator" -> adapters += "KgoIterator"
                    else -> type.classOrNull?.takeIf { it.isBound }?.owner
                        ?.takeIf { TypeMapper.userClass(type) != null }?.let(::protocols)
                }
            }
        }
        protocols(c)
        if (adapters.isEmpty()) return
        val pos = host.pos(c)
        val rt = host.importPkg(Templates.RT)
        val erased = GoType.Named(rt, "Iterator", listOf(GoType.Any()))
        val instance = Ident(receiver, pos)
        for (name in adapters) {
            val source = if (name == "KgoIterator") instance
                else Call(Selector(instance, "Iterator", pos), pos = pos)
            val value = Call(Selector(Ident(rt), "WidenIterator", pos),
                listOf(source), targs = listOf(GoType.Any()), pos = pos)
            output += FuncDecl(Receiver(receiver, self), name,
                sig = Signature(emptyList(), listOf(Param(null, erased))),
                body = Block(listOf(Return(listOf(value), pos)), pos), pos = pos)
        }
    }

    private val protocols = setOf(
        "Iterable", "Iterator", "Sequence", "ListIterator", "MutableIterator", "MutableListIterator",
        "Collection", "MutableCollection", "MutableIterable"
    )

    fun target(fq: String?): String? {
        if (fq == "kotlin.sequences.Sequence") return "Sequence"
        if (fq?.startsWith("kotlin.collections.") != true) return null
        return fq.substringAfterLast('.').takeIf { it != "Sequence" && it in protocols }
    }

    fun cast(kind: String): String = when (kind) {
        "MutableIterable" -> "CastIterable"
        "ListIterator", "MutableIterator", "MutableListIterator" -> "CastCursor"
        else -> "Cast$kind"
    }
}
