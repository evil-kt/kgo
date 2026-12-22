package gokotlin.backend.codegen

import gokotlin.backend.TypeMapper
import gokotlin.goast.*
import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.IrExpression
import org.jetbrains.kotlin.ir.types.*
import org.jetbrains.kotlin.ir.util.kotlinFqName

/**
 * A Kotlin class may satisfy an anonymous Go interface without opting in
 * to a synthetic Kotlin supertype. Do not edit the class or change the ABI
 * seen by its other users. Prefer its real method set. Generate a local
 * forwarding type only for renamed methods and representation conversions.
 */
internal class StructuralAdapters(
    private val host: ClassHost, private val file: IrFile, private val names: GoNaming
) {
    private val interfaces by lazy {
        file.module.files.asSequence().flatMap { it.declarations.asSequence() }
            .filterIsInstance<IrClass>().mapNotNull { c ->
                val stub = GoStub.of(c) ?: return@mapNotNull null
                when (stub.shape) {
                    "anonymous" -> stub.name to c
                    "interface" -> stub.pkg + "." + stub.name to c
                    else -> null
                }
            }.toMap()
    }
    private val built = mutableMapOf<Pair<IrClass, IrClass>, String>()
    val declarations = mutableListOf<GoDecl>()

    private fun arguments(f: IrSimpleFunction) =
        f.parameters.filter { it.kind == IrParameterKind.Regular }

    private fun accepts(target: IrType, value: IrType): Boolean {
        if (target == value) return true
        if (value.isMarkedNullable() && !target.isMarkedNullable()) return false
        if (target.classOrNull != value.classOrNull || TypeMapper.map(target) != TypeMapper.map(value)) return false
        if (TypeMapper.isTuple(target)) {
            val expected = (target as IrSimpleType).arguments
            val actual = (value as IrSimpleType).arguments
            return expected.size == actual.size && expected.indices.all { i ->
                val t = (expected[i] as? IrTypeProjection)?.type ?: return false
                val v = (actual[i] as? IrTypeProjection)?.type ?: return false
                accepts(t, v)
            }
        }
        return target.makeNotNull() == value.makeNotNull()
    }

    private fun matches(f: IrSimpleFunction, required: IrSimpleFunction, method: GoStub): Boolean {
        // The PSI pass offers explicitly declared methods. Inherited stubs
        // such as Any.toString() have no corresponding Go method here.
        if (f.isFakeOverride || f.visibility != DescriptorVisibilities.PUBLIC || f.isSuspend || f.typeParameters.isNotEmpty() ||
            f.parameters.any { it.kind != IrParameterKind.Regular && it.kind != IrParameterKind.DispatchReceiver } ||
            f.correspondingPropertySymbol != null || names.throwsBody(f) != null) return false
        if (f.name != required.name && f.name.asString() != method.name &&
            !(method.name == "String" && StdlibMembers.anyGoName(f) == "String")) return false
        val params = arguments(f)
        val original = arguments(required)
        return params.size == original.size && params.indices.all { i ->
            val p = params[i]
            val o = original[i]
            (p.varargElementType == null) == (o.varargElementType == null) &&
                accepts(p.varargElementType ?: p.type, o.varargElementType ?: o.type)
        } && accepts(required.returnType, f.returnType)
    }

    fun argument(value: IrExpression, type: IrType, shape: String): GoExpr? {
        val pos = host.pos(value)
        fun reject(reason: String): Nothing? {
            host.problem(value, "KGO_INTERFACE: ${TypeMapper.describe(type)} cannot implement $shape: $reason")
            return null
        }
        val contract = interfaces[shape] ?: return reject("missing Go method set")
        val owner = TypeMapper.userClass(type) ?: return reject("a concrete Kotlin class is required")
        val methods = contract.declarations.filterIsInstance<IrSimpleFunction>().mapNotNull { method ->
            val stub = GoStub.of(method)?.takeIf { it.recv == "interface" } ?: return@mapNotNull null
            val candidates = owner.declarations.filterIsInstance<IrSimpleFunction>().filter { matches(it, method, stub) }
            // string() and an explicit toString() may coexist. If the owner
            // already exports String(), use the same method as a Go caller.
            if (candidates.isEmpty()) return reject("expected public ${method.name}(${arguments(method).joinToString { TypeMapper.describe(it.type) }}): ${TypeMapper.describe(method.returnType)}")
            val impl = candidates.singleOrNull() ?: candidates.singleOrNull { names.method(it) == stub.name }
                ?: return reject("ambiguous methods for ${stub.name}: ${candidates.joinToString { it.name.asString() }}. Use @GoName to disambiguate the exported method.")
            val name = names.method(impl) ?: return reject("missing exported method ${method.name}")
            Triple(impl, stub, name)
        }
        if (methods.isEmpty() || methods.size != GoStub.of(contract)?.methodCount) return reject("incomplete method set")
        val arg = host.expr(value) ?: return null
        if (methods.all { (f, m, name) -> name == m.name && GoImplements.isDirect(f, m) }) return arg
        val key = owner to contract
        val name = built[key] ?: run {
            val sourceName = file.fileEntry.name.substringAfterLast('/')
            val input = "$sourceName:${owner.kotlinFqName}:$shape".toByteArray()
            val id = java.security.MessageDigest.getInstance("SHA-256").digest(input)
                .take(8).joinToString("") { "%02x".format(it) }
            var candidate = "__kgoInterface_$id"
            while (candidate in names.packageNamesFor(file) || candidate in built.values) candidate += "_"
            val target = host.goType(value, type) ?: return null
            val carrier = GoType.Named(null, candidate)
            val adapter = GoInterfaces(host) { self, at -> Selector(self, "client", at) }
            val wrappers = methods.map { (f, m, methodName) ->
                val recv = generateSequence("__receiver") { it + "_" }.first { n ->
                    arguments(f).none { p -> p.name.asString() == n }
                }
                adapter.wrapper(f, m, recv, carrier, methodName, viaSelf = true) ?: return null
            }
            declarations += TypeDecl(candidate, type = GoType.Struct(listOf(Field("client", target))), pos = pos)
            declarations.addAll(wrappers)
            built[key] = candidate
            candidate
        }
        return CompositeLit(GoType.Named(null, name), listOf(arg), pos)
    }
}
