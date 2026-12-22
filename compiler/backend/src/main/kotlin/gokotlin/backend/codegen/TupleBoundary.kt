package gokotlin.backend.codegen

import gokotlin.backend.PairResults
import gokotlin.goast.*
import org.jetbrains.kotlin.ir.declarations.IrClass
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction

/**
 * Keep Kotlin tuples intact until an actual Go call crosses the package
 * boundary. Rebuilding a tuple from its components on every Kotlin return
 * would lose the identity of an argument, captured value or cached object.
 *
 * Nullable results keep the existing Go calling convention. A required
 * reference component can signal absence by nil. Without one we return
 * an additional bool. An @Throws error, if present, is always last.
 */
internal object TupleBoundary {
    private val components = listOf("First", "Second", "Third")

    private fun outward(signature: Signature, shape: PairResults.Shape): Signature {
        val pair = (signature.results.first().type as GoType.Pointer).elem as GoType.Named
        require(pair.targs.size == shape.arity && signature.results.size in 1..2)
        val outputs = pair.targs.map { Param(null, it) } +
            listOfNotNull(if (shape.ok) Param(null, GoType.Named(null, "bool")) else null) +
            signature.results.drop(1).map { Param(null, it.type) }
        return signature.copy(results = outputs)
    }

    /** Emit the companion Go signature on abstract contracts and
     * delegate the Go method to the concrete Kotlin entry. Inherited
     * implementations are already promoted by the embedded Go receiver. */
    fun members(c: IrClass, names: GoNaming, declarations: MutableList<GoDecl>, first: Int) {
        val functions = c.declarations.filterIsInstance<IrSimpleFunction>()
        val packages = functions.mapNotNull { f ->
            val exported = names.boundaryExport(f) ?: return@mapNotNull null
            val internal = names.top(f) ?: return@mapNotNull null
            val shape = PairResults.boundary(f) ?: return@mapNotNull null
            internal to (exported to shape)
        }.toMap()
        val boundaries = functions.mapNotNull { f ->
            val method = if (c.isCompanion) {
                f.overriddenSymbols.firstOrNull { names.tupleExport(it.owner) != null }?.owner
                    ?: return@mapNotNull null
            } else f
            val exported = names.tupleExport(method) ?: return@mapNotNull null
            val internal = names.method(method) ?: return@mapNotNull null
            val shape = PairResults.boundary(f) ?: return@mapNotNull null
            internal to (exported to shape)
        }.toMap()
        if (boundaries.isEmpty() && packages.isEmpty()) return
        val owner = if (c.isCompanion) names.companionType(c) else names.type(c)
        val base = names.baseType(c)
        for (index in first until declarations.size) {
            when (val declaration = declarations[index]) {
                is TypeDecl -> {
                    val contract = declaration.type as? GoType.Interface ?: continue
                    if (declaration.name != owner) continue
                    val more = contract.methods.mapNotNull { method ->
                        val (name, shape) = boundaries[method.name] ?: return@mapNotNull null
                        Method(name, outward(method.sig, shape), method.doc)
                    }
                    if (more.isNotEmpty()) declarations[index] = declaration.copy(
                        type = contract.copy(methods = contract.methods + more))
                }
                is FuncDecl -> {
                    val receiver = declaration.recv
                    val entries = if (receiver == null) packages else boundaries
                    val (name, shape) = entries[declaration.name] ?: continue
                    val taken = declaration.tparams.map { it.name }.toMutableSet()
                    taken += declaration.name
                    fun local(hint: String) = generateSequence(hint) { it + "_" }.first { taken.add(it) }
                    val p = declaration.pos
                    val body = if (receiver == null) declaration else {
                        val target = ((receiver.type as? GoType.Pointer)?.elem ?: receiver.type) as? GoType.Named
                        if (target == null || target.name != owner && target.name != base) continue
                        taken += target.targs.filterIsInstance<GoType.Named>().map { it.name }
                        val self = local(receiver.name?.takeUnless { it == "_" } ?: "receiver")
                        declaration.copy(recv = receiver.copy(name = self))
                    }
                    val destination = body.recv?.name?.let { Selector(Ident(it, p), body.name, p) }
                        ?: Ident(body.name, p)
                    val params = body.sig.params.mapIndexed { i, parameter ->
                        Param(local(parameter.name?.takeUnless { it == "_" } ?: "arg$i"), parameter.type)
                    }
                    val call = Call(destination, params.map { Ident(it.name!!, p) },
                        ellipsis = body.sig.variadic, targs = body.tparams.map { GoType.Named(null, it.name) }, pos = p)
                    declarations += bridge(body, name, params, call, shape, ::local)
                }
                else -> Unit
            }
        }
    }

    fun bridge(
        body: FuncDecl,
        name: String,
        incoming: List<Param>,
        call: Call,
        shape: PairResults.Shape,
        local: (String) -> String,
    ): FuncDecl {
        val p = body.pos
        val results = body.sig.results
        val pair = (results.first().type as GoType.Pointer).elem as GoType.Named
        val types = pair.targs
        val tuple = Ident(local("tuple"), p)
        val error = if (results.size == 2) Ident(local("failure"), p) else null
        val signature = outward(body.sig, shape).copy(params = incoming)
        val bodyStatements = mutableListOf<GoStmt>()
        bodyStatements += Assign(listOfNotNull(tuple, error), ":=", listOf(call), p)
        fun tail(ok: Boolean) = listOfNotNull(if (shape.ok) Ident(ok.toString(), p) else null, error)
        if (shape.nullable || error != null) {
            // Named variables work for all Go zero values including generic
            // type parameters, struct components and nil interfaces.
            val zeros = types.indices.map { Ident(local("zero$it"), p) }
            val missing = types.mapIndexed { i, t -> VarStmt(zeros[i].name, t, pos = p) } +
                Return(zeros + tail(false), p)
            bodyStatements += If(null, Binary("==", tuple, Ident("nil", p), p), Block(missing, p), null, p)
        }
        val values = types.indices.map { Selector(tuple, components[it], p) }
        bodyStatements += Return(values + tail(true), p)
        return FuncDecl(body.recv, name, body.tparams, signature,
            Block(bodyStatements, p), p, body.doc)
    }
}
