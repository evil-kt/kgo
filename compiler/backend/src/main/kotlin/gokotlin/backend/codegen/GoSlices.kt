package gokotlin.backend.codegen

import gokotlin.backend.TypeMapper
import gokotlin.goast.*
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.expressions.IrTypeOperator
import org.jetbrains.kotlin.ir.expressions.IrTypeOperatorCall
import org.jetbrains.kotlin.ir.types.*
import org.jetbrains.kotlin.ir.util.kotlinFqName

/**
 * Concrete uses carry native []T, including inside another slice. A Kotlin
 * collection/Any boundary gets a lazy tagged view. A nullable concrete slice
 * is a pointer to the header, so Kotlin null never aliases Go nil.
 */
internal class GoSlices(
    private val host: ClassHost,
    private val widen: (GoExpr, IrType, IrType, IrElement) -> GoExpr,
) {
    private fun item(t: IrType) =
        ((t as? IrSimpleType)?.arguments?.singleOrNull() as? IrTypeProjection)?.type

    private fun element(t: IrType) = item(t)?.let(TypeMapper::typeArgument) ?: GoType.Any()

    private fun rt(name: String, p: SourcePos?) = Selector(Ident(host.importPkg(Templates.RT)), name, p)

    private fun erasesSliceElements(from: IrType, to: IrType): Boolean =
        TypeMapper.isObjectList(from) && item(from)?.let(TypeMapper::isGoSlice) == true &&
            (TypeMapper.isAny(to) || TypeMapper.isObjectList(to) && item(to) == null)

    fun needsView(from: IrType, to: IrType): Boolean =
        TypeMapper.isGoSlice(from) && (TypeMapper.isAny(to) || TypeMapper.isObjectList(to) ||
            TypeMapper.isAbstractCollection(to) || TypeMapper.isIterable(to) ||
            TypeMapper.isProjectedGoSlice(to) || to.classFqName?.asString() == "kotlin.collections.RandomAccess") ||
            erasesSliceElements(from, to)

    fun view(g: GoExpr, from: IrType, to: IrType, at: IrElement): GoExpr {
        val list = box(g, from, at)
        val result = when {
            erasesSliceElements(from, to) -> widen(list, from, to, at)
            TypeMapper.isAny(to) || to.classFqName?.asString() == "kotlin.collections.RandomAccess" -> list
            element(from) != element(to) -> widen(list, from, to, at)
            else -> list
        }
        // A nil pointer stored in an interface is non-null in Go.
        if (from.isMarkedNullable() && (TypeMapper.isAny(to) || TypeMapper.isAbstractCollection(to) || TypeMapper.isIterable(to))) {
            val p = host.pos(at)
            val dst = TypeMapper.map(to) ?: return result
            return Call(rt("IfaceOrNil", p), listOf(result), targs = listOf(dst), pos = p)
        }
        return result
    }

    fun boxed(e: IrExpression): GoExpr? = host.expr(e)?.let { box(it, e.type, e) }

    fun box(g: GoExpr, type: IrType, at: IrElement): GoExpr {
        if (!TypeMapper.isGoSlice(type) || TypeMapper.isProjectedGoSlice(type)) return g
        val p = host.pos(at)
        val nullable = type.isMarkedNullable()
        val t = item(type)
        // Check lazily. Go may change a shared slot after the view was made.
        t?.let(::scalarCheck)?.let { check ->
            val helper = if (nullable) "NullableCheckedGoSliceList" else "CheckedGoSliceList"
            return Call(rt(helper, p), listOf(g, rt(check, p)), pos = p)
        }
        val nested = if (t != null && TypeMapper.isGoSlice(t)) {
            val arg = Ident("row", p)
            val body = box(arg, t, at)
            FuncLit(Signature(listOf(Param(arg.name, element(type))), listOf(Param(null, GoType.Any()))),
                Block(listOf(Return(listOf(body), p)), p), p)
        } else null
        val name = when {
            nullable -> "NullableGoSliceList"
            nested != null -> "GoSliceListBy"
            else -> "GoSliceList"
        }
        val args = if (nullable || nested != null) listOf(g, nested ?: Ident("nil")) else listOf(g)
        return Call(rt(name, p), args, pos = p)
    }

    fun member(c: IrCall): GoExpr? {
        val callee = c.symbol.owner
        // Inlined List extensions can keep the interface symbol while
        // the concrete receiver has already become a native GoSlice.
        when ((callee.parent as? IrClass)?.kotlinFqName?.asString()) {
            TypeMapper.GO_SLICE, "kotlin.collections.List", "kotlin.collections.Collection",
            "kotlin.collections.Iterable" -> Unit
            else -> return null
        }
        val self = c.arguments.firstOrNull() ?: return null
        val name = callee.name.asString()
        if (name == "set") return null // statement intrinsic
        val p = host.pos(c)
        val raw = host.expr(self) ?: return null
        val projected = TypeMapper.isProjectedGoSlice(self.type)
        val args = c.arguments.drop(1).map { arg ->
            if (arg == null) return null
            val expected = when (name) {
                "contains", "indexOf", "lastIndexOf", "append" -> item(self.type)
                else -> null
            }
            if (name == "containsAll" || name == "equals") boxed(arg) ?: return null
            else host.exprAs(arg, expected) ?: return null
        }
        fun direct(fn: String) = Call(Ident(fn, p), listOf(raw) + args, pos = p)
        fun runtime(fn: String, typed: Boolean = false) =
            Call(rt(fn, p), listOf(raw) + args, targs = if (typed) listOf(element(self.type)) else emptyList(), pos = p)
        fun list() = box(raw, self.type, c)
        fun method(fn: String) = Call(Selector(list(), fn, p), args, pos = p)
        fun length() = if (projected) method("Len") else direct("len")
        return when (name) {
            "<get-size>" -> length()
            "<get-capacity>" -> if (projected) runtime("GoSliceCapacity") else direct("cap")
            "<get-isNil>" -> if (projected) runtime("GoSliceIsNil") else Binary("==", raw, Ident("nil"), p)
            "isEmpty" -> Binary("==", length(), BasicLit(LitKind.INT, "0", p), p)
            "get" -> if (projected) method("Get") else {
                val value = runtime("SliceGet")
                scalarCheck(c.type)?.let { Call(rt(it, p), listOf(value), pos = p) } ?: value
            }
            "append" -> direct("append")
            "window" -> if (projected) runtime("ProjectedSliceWindow", true) else runtime("SliceWindow")
            "iterator" -> method("Iterator")
            "listIterator" -> Call(rt("ListIteratorAt", p), listOf(list(), args.singleOrNull()
                ?: BasicLit(LitKind.INT, "0", p)), targs = listOf(element(self.type)), pos = p)
            "subList" -> method("SubList")
            "indexOf" -> method("IndexOf")
            "lastIndexOf" -> method("LastIndexOf")
            "contains" -> method("Contains")
            "containsAll" -> Call(rt("CollectionContainsAll", p), listOf(list()) + args + Ident("false"), pos = p)
            "toString" -> method("String")
            "hashCode" -> method("HashCode")
            "equals" -> method("Equals")
            else -> null
        }
    }

    fun typeOperator(e: IrTypeOperatorCall): GoExpr? {
        val t = e.typeOperand
        val arg = e.argument
        val p = host.pos(e)
        val test = e.operator == IrTypeOperator.INSTANCEOF || e.operator == IrTypeOperator.NOT_INSTANCEOF
        val safe = e.operator == IrTypeOperator.SAFE_CAST
        if (!test && !safe && e.operator != IrTypeOperator.CAST && e.operator != IrTypeOperator.IMPLICIT_CAST) return null
        if (TypeMapper.isGoSlice(t)) {
            val value = boxed(arg) ?: return null
            val args = listOf(value, BasicLit.string("GoSlice", p), Ident(t.isMarkedNullable().toString()))
            if (test) {
                val check = Call(rt("IsCollectionType", p), args, pos = p)
                return if (e.operator == IrTypeOperator.NOT_INSTANCEOF) Unary("!", check, p) else check
            }
            val types = listOf(element(t))
            return when {
                TypeMapper.isProjectedGoSlice(t) -> Call(rt("CastKList", p), args + Ident(safe.toString()), targs = types, pos = p)
                safe || t.isMarkedNullable() -> Call(rt("CastGoSliceOrNil", p), listOf(value, Ident(safe.toString())), targs = types, pos = p)
                else -> Call(rt("CastGoSlice", p), listOf(value), targs = types, pos = p)
            }
        }
        if (!test && erasesSliceElements(arg.type, t) && (TypeMapper.isAny(t) ||
                t.classFqName?.asString() == "kotlin.collections.List"))
            return view(host.expr(arg) ?: return null, arg.type, t, e)
        if (!TypeMapper.isGoSlice(arg.type)) return null
        val kind = t.classFqName?.asString().orEmpty().removePrefix("kotlin.collections.")
        if (!test && kind !in setOf("MutableList", "ArrayList", "MutableCollection", "MutableIterable")) {
            if (needsView(arg.type, t)) return view(host.expr(arg) ?: return null, arg.type, t, e)
            return null
        }
        val args = listOf(boxed(arg) ?: return null, BasicLit.string(kind, p), Ident(t.isMarkedNullable().toString()))
        if (test && kind in setOf("List","Iterable","Collection","MutableList","MutableIterable","MutableCollection","ArrayList","RandomAccess")) {
            val check = Call(rt("IsCollectionType", p), args, pos = p)
            return if (e.operator == IrTypeOperator.NOT_INSTANCEOF) Unary("!", check, p) else check
        }
        if (!test) {
            val cast = when (kind) {
                "MutableIterable" -> "CastIterable"
                "MutableCollection" -> "CastMutableCollection"
                else -> "CastKList"
            }
            return Call(rt(cast, p), args + Ident(safe.toString()), targs = listOf(element(t)), pos = p)
        }
        return null
    }
}
