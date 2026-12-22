package gokotlin.backend.codegen

import gokotlin.backend.PairResults
import gokotlin.goast.*
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.types.IrSimpleType
import org.jetbrains.kotlin.ir.types.IrType
import org.jetbrains.kotlin.ir.types.IrTypeProjection
import org.jetbrains.kotlin.ir.types.classFqName
import org.jetbrains.kotlin.ir.types.isMarkedNullable

/**
 * Direct reference arrays crossing a Go function boundary remain slices.
 * A Kotlin call (including one from another package) targets the typed
 * entry so object identity and projected views survive the call.
 */
internal object ArrayBoundary {
    // Go represents these unrelated Kotlin classifiers with the same
    // interface type. Attach a leaf tag only where the carrier loses
    // information, including nested arrays and public Go entry points.
    fun componentTag(type: IrType?, rt: String, p: SourcePos?): List<GoExpr> {
        var leaf = type
        while (leaf?.classFqName?.asString() == "kotlin.Array") {
            leaf = ((leaf as? IrSimpleType)?.arguments?.singleOrNull() as? IrTypeProjection)?.type
        }
        val tag = when (leaf?.classFqName?.asString()) {
            "kotlin.Number" -> "NumberComponent"
            "kotlin.CharSequence" -> "CharSequenceComponent"
            "kotlin.Comparable" -> "ComparableComponent"
            else -> return emptyList()
        }
        return listOf(Selector(Ident(rt), tag, p))
    }

    private fun component(t: GoType, rt: String): GoType? =
        ((t as? GoType.Pointer)?.elem as? GoType.Named)
            ?.takeIf { it.pkg == rt && it.name == "KArray" }?.targs?.singleOrNull()

    fun bridge(declaration: IrSimpleFunction, body: FuncDecl, name: String, rt: String): FuncDecl {
        val p = body.pos
        val parameters = body.sig.params
        val results = body.sig.results
        val taken = body.tparams.map { it.name }.toMutableSet()
        taken += body.name
        fun local(base: String): String = generateSequence(base) { it + "_" }.first { taken.add(it) }
        val prefix = if (declaration.isSuspend) 1 else 0
        val incoming = parameters.mapIndexed { i, param ->
            val element = component(param.type,rt)
            val n = local(param.name?.takeUnless { it == "_" } ?: "arg$i")
            if (element==null || body.sig.variadic && i==parameters.lastIndex)
                Param(n,param.type) else Param(n,GoType.Slice(element))
        }
        val arguments = incoming.mapIndexed { i, param ->
            val value = Ident(param.name!!,p)
            if (param.type == parameters[i].type) value else {
                val type = declaration.parameters.getOrNull(i-prefix)?.type
                val nullable = type?.isMarkedNullable() == true
                val wrap = if (nullable) "ReferenceArray" else "VarargArray"
                Call(Selector(Ident(rt),wrap,p),listOf(value) + componentTag(type,rt,p),pos=p)
            }
        }
        val outgoing = results.map { result ->
            val component = component(result.type,rt)
            Param(null,component?.let { GoType.Slice(it) } ?: result.type)
        }
        val types = body.tparams.map { GoType.Named(null,it.name) }
        val call = Call(Ident(body.name,p), arguments, ellipsis=body.sig.variadic, targs=types, pos=p)
        PairResults.boundary(declaration)?.let { shape ->
            return TupleBoundary.bridge(body, name, incoming, call, shape, ::local)
        }
        val statements = when {
            outgoing.isEmpty() -> listOf(ExprStmt(call,p))
            outgoing.indices.all { outgoing[it].type == results[it].type } -> listOf(Return(listOf(call),p))
            else -> {
                val slots = results.indices.map { Ident(local("out$it"),p) }
                val exposed = slots.mapIndexed { i, slot ->
                    if (outgoing[i].type == results[i].type) slot
                    else Call(Selector(slot,"Values",p),pos=p)
                }
                listOf(Assign(slots,":=",listOf(call),p),Return(exposed,p))
            }
        }
        return FuncDecl(null,name,body.tparams,Signature(incoming,outgoing,body.sig.variadic),
            Block(statements,p),p,body.doc)
    }
}
