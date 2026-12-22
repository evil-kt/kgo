// An explicit node protocol, not Go text. Positions are 1-based byte offsets.
// No Printer, gofmt or source parser is used for Kotlin nodes.
package kgo

import gokotlin.goast.*
import java.nio.file.Files
import java.nio.file.Path

private typealias Obj = Map<String, Any?>
private fun json(o: Any?): String = when (o) {
    null -> "null"
    is String -> buildString {
        append('"')
        for(c in o) when(c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            else -> if(c.code<32) append("\\u"+c.code.toString(16).padStart(4,'0')) else append(c)
        }
        append('"')
    }
    is Boolean, is Number -> o.toString()
    is List<*> -> o.joinToString(",", "[", "]") { json(it) }
    is Map<*,*> -> o.entries.filter { it.value!=null }.joinToString(",", "{", "}") { json(it.key)+":"+json(it.value) }
    else -> error("Unexpected record value: "+o.javaClass)
}

class Wire(private val src: Path) {
    private val raw = Files.readAllBytes(src)
    private val lines = buildList<Int> {
        add(0)
        raw.forEachIndexed { i, b -> if (b.toInt()==10 && i+1<raw.size) add(i+1) }
    }
    private val text = raw.decodeToString().split('\n')
    private fun pos(x: GoNode, fallback:Int): Int {
        val p = x.pos ?: return fallback
        if (p.line !in 1..lines.size || p.col<1) return fallback
        val width = text[p.line-1].take(p.col-1).encodeToByteArray().size
        return 1+minOf(raw.size,lines[p.line-1]+width)
    }
    private fun emit(op: String, p: Int, text: String = "", kids: List<Obj?> = emptyList(), end: Int = 0) =
        mapOf("op" to op, "at" to p, "text" to text.ifEmpty { null },
            "args" to kids.takeIf { it.isNotEmpty() }, "end" to end.takeIf { it != 0 })

    private fun id(name: String, p: Int) = emit("name", p, name)
    private fun names(items: List<String>, p: Int) = emit("names", p, kids = items.map { id(it, p) })
    private fun params(items: List<Obj>, p: Int) = emit("params", p, kids = items)
    private fun field(name: String?, type: Obj, p: Int) =
        emit("param", p, kids = listOf(names(listOfNotNull(name), p), type))
    private fun typeParams(items: List<TypeParam>, p: Int) =
        params(items.map { field(it.name, node(it.constraint, p), p) }, p)

    private fun sig(f: Signature, p: Int, generics: List<TypeParam> = emptyList()): Obj {
        fun fields(items: List<Param>, spread: Boolean = false) = params(items.mapIndexed { i, v ->
            val t = node(v.type, p)
            field(v.name, if (spread && i == items.lastIndex) emit("rest", p, kids = listOf(t)) else t, p)
        }, p)
        return emit("signature", p, kids = listOf(typeParams(generics, p), fields(f.params, f.variadic), fields(f.results)))
    }
    // Lowering puts synthetic branches and braces out of source order.
    // Go's DWARF writer requires monotonically ordered lexical scope marks
    // within a function. Keep expression positions for Kotlin diagnostics.
    private var lastScope = 1
    private fun scopeAt(offset: Int): Int {
        lastScope = maxOf(offset, lastScope)
        return lastScope
    }
    private fun bodyOf(body: Block?, p: Int): Obj? {
        val saved = lastScope
        lastScope = 1
        return try { body?.let { node(it, p) } } finally { lastScope = saved }
    }
    private fun node(x: GoNode, at: Int): Obj {
        val original = pos(x, at)
        val p = when (x) {
            // Go rewrites branch/return statements inside range-over-func
            // into new blocks at the branch position. They must be ordered
            // like explicit blocks, even if an inlined lambda jumped backwards
            // in the Kotlin source. Expression offsets are kept separately.
            is If, is For, is ForRange, is Switch, is TypeSwitch, is Select,
            is Break, is Continue, is Goto, is Return, is Labeled -> scopeAt(original)
            else -> original
        }
        fun n(v: GoNode?) = v?.let { node(it, p) }
        fun ns(xs: List<GoNode>) = xs.map { node(it, p) }
        fun values(xs: List<GoNode>) = emit("values", p, kids = ns(xs))
        fun op(tag: String, vararg kids: Obj?, text: String = "") = emit(tag, p, text, kids.toList())
        fun index(base: Obj?, args: List<GoNode>) = op("index", base, values(args))
        fun use(base: Obj?, args: List<GoNode>): Obj? = if (args.isEmpty()) base else index(base, args)
        fun binding(name: String, more: List<String>, t: GoType?, init: GoExpr?, kind: String) =
            op("bind", names(listOf(name) + more, p), n(t), values(listOfNotNull(init)), text = kind)
        fun arm(test: Obj?, body: List<GoStmt>, communication: Boolean = false): Obj {
            val at = scopeAt(body.firstOrNull()?.let { pos(it, p) } ?: p)
            return emit(if (communication) "comm" else "case", at, kids=listOf(test, node(Block(body), at)))
        }
        return when (x) {
            is FuncDecl -> {
                val receiver = x.recv?.let { params(listOf(field(it.name, node(it.type, p), p)), p) }
                op("fn", receiver, sig(x.sig, p, x.tparams), bodyOf(x.body, p), text = x.name)
            }
            is TypeDecl -> {
                if (x.tparams.isEmpty()) op(if (x.alias) "alias" else "type", n(x.type), text = x.name)
                else op(if (x.alias) "generic-alias" else "generic", typeParams(x.tparams,p), n(x.type), text=x.name)
            }
            is VarDecl -> {
                check(x.directives.isEmpty())
                binding(x.name, x.more, x.type, x.init, "var")
            }
            is ConstGroup -> emit("constants", p, kids = x.specs.map { spec ->
                op("constant", names(listOf(spec.name), p), n(spec.type), values(listOfNotNull(spec.value)))
            })
            is ConstDecl -> binding(x.name, emptyList(), x.type, x.value, "const")
            is GoType.Named -> {
                val ref = x.pkg?.let { op("member", id(it, p), text = x.name) } ?: id(x.name, p)
                use(ref, x.targs)!!
            }
            is GoType.Any -> id("any", p)
            is GoType.Struct -> op("record", params(x.fields.map {
                val tag = it.tag
                if (tag == null) field(it.name, node(it.type,p), p)
                else op("tagged", names(listOfNotNull(it.name),p), n(it.type), n(BasicLit.string(tag)))
            }, p))
            is GoType.Interface -> op("interface", params(
                x.embeds.map { field(null, node(it, p), p) } + x.methods.map { field(it.name, sig(it.sig, p), p) }, p))
            is TypeAssert -> op("cast", n(x.x), n(x.type))
            is FuncLit -> op("lambda", sig(x.sig, p), bodyOf(x.body, p))
            is Slice -> op("slice", n(x.x), n(x.lo), n(x.hi), n(x.max))
            is GoType.Func -> sig(x.sig, p)
            is GoType.Pointer -> op("indirect", n(x.elem))
            is GoType.Slice -> op("array", null, n(x.elem))
            is GoType.Array -> op("array", n(x.len) ?: op("rest", null), n(x.elem))
            is GoType.Chan -> op("channel", n(x.elem), text = when (x.dir) {
                ChanDir.BOTH -> "both"
                ChanDir.SEND -> "send"
                ChanDir.RECV -> "receive"
            })
            is GoType.Union -> x.terms.map {
                if (it.tilde) op("unary", n(it.type), text = "~") else node(it.type, p)
            }.reduce { left,right -> op("binary", left, right, text="|") }
            is GoType.Map -> op("map", n(x.key), n(x.value))
            is Block -> {
                val floor = lastScope
                val children = ns(x.stmts)
                val start = (children.map { it["at"] as Int } + p).min()
                val end = (children.map { (it["end"] ?: it["at"]) as Int } + p).max()
                emit("block", maxOf(floor, start), kids = children, end = scopeAt(end))
            }
            is If -> op("if", n(x.init), n(x.cond), n(x.then), n(x.els))
            is Return -> emit("return", p, kids = ns(x.results))
            is ExprStmt -> op("effect", n(x.expr))
            is Assign -> op("assign", values(x.lhs), values(x.rhs), text = x.op)
            is IncDec -> op("step", n(x.x), text = if (x.inc) "++" else "--")
            is VarStmt -> op("local", binding(x.name, x.more, x.type, x.init, "var"))
            is For -> op("loop", n(x.init), n(x.cond), n(x.post), n(x.body))
            is ForRange -> op("each", n(x.key), n(x.value), n(x.x), n(x.body), text = if (x.define) ":=" else "=")
            is Switch -> emit("switch", p, kids = listOf(n(x.init), n(x.tag),
                emit("cases", p, kids = x.cases.map { arm(it.exprs?.let(::values), it.body) })), end=lastScope)
            is TypeSwitch -> emit("type-switch", p, kids = listOf(n(x.init), x.bind?.let { id(it,p) }, n(x.x),
                emit("cases", p, kids = x.cases.map { arm(it.types?.let(::values), it.body) })), end=lastScope)
            is Select -> emit("select", p, kids=x.cases.map { arm(n(it.comm), it.body, true) }, end=lastScope)
            is Send -> op("send", n(x.ch), n(x.value))
            is Break -> op("branch", x.label?.let { id(it,p) }, text="break")
            is Continue -> op("branch", x.label?.let { id(it,p) }, text="continue")
            is Labeled -> op("label", n(x.stmt), text=x.label)
            is Goto -> op("goto", text=x.label)
            is Defer -> op("defer", n(x.call))
            is Go -> op("spawn", n(x.call))
            is BasicLit -> emit(if (x.kind == LitKind.FLOAT) "real" else x.kind.name.lowercase(), p, x.value)
            is Ident -> id(x.name, p)
            is Binary -> op("binary", n(x.l), n(x.r), text = x.op)
            is Unary -> op("unary", n(x.x), text = x.op)
            is Call -> op("apply", use(n(x.fn), x.targs), values(x.args), text = if (x.ellipsis) "spread" else "plain")
            is CompositeLit -> op("construct", n(x.type), values(x.elts))
            is Selector -> op("member", n(x.x), text = x.sel)
            is Index -> index(n(x.x), x.indices)
            is KeyValue -> op("pair", n(x.key), n(x.value))
            is Paren -> op("group", n(x.x))
            is Star -> op("indirect", n(x.x))
            is Conversion -> op("apply", n(x.type), values(listOf(x.x)), text = "plain")
            is TypeExpr -> node(x.type, p)
            else -> error("Unsupported target operation "+x.javaClass.simpleName+" in "+src+" at offset "+p)
        }
    }
    fun encode(file: GoFile): String {
        check(file.buildConstraint == null) { "Build tags unsupported" }
        val deps = file.imports.map { mapOf("path" to it.path, "alias" to it.alias) }
        return json(mapOf("format" to 1, "source" to src.toAbsolutePath().toString(),
            "bytes" to raw.size, "lines" to lines, "package" to file.pkg,
            "imports" to deps, "decls" to file.decls.map { node(it, 1) }))
    }
}
