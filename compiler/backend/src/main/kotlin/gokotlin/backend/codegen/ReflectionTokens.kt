package gokotlin.backend.codegen

import gokotlin.backend.TypeMapper
import gokotlin.goast.*
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.util.fileOrNull
import org.jetbrains.kotlin.ir.types.*
import org.jetbrains.kotlin.ir.util.kotlinFqName
import org.jetbrains.kotlin.types.Variance

/** Emit common Kotlin reflection metadata. Code which never asks for
 * reflection has no registry to initialize and no metadata dependencies. */
internal class ReflectionTokens(
    private val imports: ImportRegistry,
    private val sourceTypes: Map<IrClass,IrType>,
) {
    private fun source(type:IrType):IrType =
        type.classOrNull?.takeIf { it.isBound }?.owner?.let(sourceTypes::get) ?: type
    private fun function(name:String,p:SourcePos?)=Selector(Ident(imports.use(Templates.RT),p),name,p)

    fun klass(type:IrType,p:SourcePos?):GoExpr {
        val plain=type.makeNotNull()
        val name=source(plain).classOrNull?.takeIf { it.isBound }?.owner?.let {
            if(it.name.isSpecial) "" else it.kotlinFqName.asString()
        } ?: TypeMapper.describe(plain)
        if (TypeMapper.isReferenceArray(plain)) {
            val element = TypeMapper.arraySlice(plain)?.elem ?: GoType.Any()
            return Call(function("ArrayClassToken", p),
                ArrayBoundary.componentTag(plain, imports.use(Templates.RT), p), targs = listOf(element), pos = p)
        }
        val carrier=TypeMapper.typeArgument(plain)
        val label=listOf(BasicLit.string(name,p))
        return if(carrier!=null) Call(function("ClassToken",p),label,targs=listOf(carrier),pos=p)
               else Call(function("ErasedClass",p),label,pos=p)
    }

    fun type(type: IrType, p: SourcePos?): GoExpr = type(type, p, emptyMap())

    private fun type(type: IrType, p: SourcePos?, active: Map<IrTypeParameter, GoExpr>): GoExpr {
        val parameter = TypeMapper.typeParameter(type)?.takeUnless { it.isReified }
        val classifier = when {
            parameter == null -> klass(type, p)
            parameter in active -> active.getValue(parameter)
            else -> parameterToken(parameter, p, active)
        }
        val values = mutableListOf(classifier, Ident(type.isMarkedNullable().toString(), p))
        for (arg in (source(type) as? IrSimpleType)?.arguments.orEmpty()) {
            if (arg !is IrTypeProjection) {
                values += function("StarProjection", p)
                continue
            }
            values += Call(function("ProjectType", p),
                listOf(BasicLit.int(variance(arg.variance), p), type(arg.type, p, active)), pos = p)
        }
        return Call(function("TypeToken", p), values, pos = p)
    }

    private fun variance(value: Variance): Long = when (value) {
        Variance.IN_VARIANCE -> 1L
        Variance.OUT_VARIANCE -> 2L
        else -> 0L
    }

    /** A nested type argument in typeOf<List<T>>() describes T's
     * declaration. Use a local factory for bounds so a recursive bound
     * such as T : Comparable<T> points back to the same parameter. */
    private fun parameterToken(parameter: IrTypeParameter, p: SourcePos?, active: Map<IrTypeParameter, GoExpr>): GoExpr {
        val owner = parameter.parent as IrDeclaration
        val qualified = parameter.parent.kotlinFqName.asString()
        val file = owner.fileOrNull?.fileEntry?.name?.substringAfterLast('/')?.substringAfterLast('\\').orEmpty()
        val key = "$qualified@$file#${owner.startOffset}.${parameter.index}"
        val rt = imports.use(Templates.RT)
        val local = Ident("__kgoParameter${active.size}", p)
        val parameterType = GoType.Pointer(GoType.Named(rt, "KTypeParameter"))
        val boundsType = GoType.Slice(GoType.Pointer(GoType.Named(rt, "KType")))
        val scope = active + (parameter to local)
        val bounds = parameter.superTypes.map { type(it, p, scope) }
        val signature = Signature(listOf(Param(local.name, parameterType)), listOf(Param(null, boundsType)))
        val build = FuncLit(signature, Block(listOf(Return(listOf(CompositeLit(boundsType, bounds, p)), p)), p), p)
        return Call(function("ParameterToken", p), listOf(BasicLit.string(key, p),
            BasicLit.string(parameter.name.asString(), p), BasicLit.int(variance(parameter.variance), p),
            Ident(parameter.isReified.toString(), p), build), pos = p)
    }

    fun dynamic(value:GoExpr,p:SourcePos?)=Call(function("DynamicClass",p),listOf(value),pos=p)
}
