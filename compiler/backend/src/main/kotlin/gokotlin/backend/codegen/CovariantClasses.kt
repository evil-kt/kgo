package gokotlin.backend.codegen

import gokotlin.backend.TypeMapper
import gokotlin.goast.*
import org.jetbrains.kotlin.descriptors.ClassKind
import org.jetbrains.kotlin.descriptors.Modality
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.types.IrSimpleType
import org.jetbrains.kotlin.ir.types.IrType
import org.jetbrains.kotlin.ir.types.classFqName
import org.jetbrains.kotlin.ir.types.isMarkedNullable
import org.jetbrains.kotlin.types.Variance

/**
 * Kotlin permits Box<out T> to cross a call boundary at a wider T. Go
 * instantiations have distinct types. For immutable, homogeneous carriers
 * expose typed reads and a constructor-free view factory in the declaring
 * package. The adapter preserves Kotlin identity in the runtime.
 */
internal object CovariantClasses {
    private fun fields(c: IrClass): List<IrProperty>? {
        val tp = c.typeParameters.singleOrNull() ?: return null
        if (tp.variance != Variance.OUT_VARIANCE || c.kind != ClassKind.CLASS ||
            c.modality != Modality.FINAL || c.isInner || c.isValue || c.isExternal ||
            c.superTypes.any { it.classFqName?.asString() != "kotlin.Any" }) return null
        val fields = c.declarations.filterIsInstance<IrProperty>().filter { !it.isFakeOverride && it.backingField != null }
        if (fields.isEmpty() || fields.any { property ->
            val type = property.backingField!!.type
            property.isVar || property.isDelegated || type.isMarkedNullable() ||
                (type as? IrSimpleType)?.classifier != tp.symbol
        }) return null
        return fields
    }

    fun adapts(from: IrType, to: IrType): Boolean {
        val cls = TypeMapper.userClass(from) ?: return false
        return cls == TypeMapper.userClass(to) && fields(cls) != null &&
            !TypeMapper.isErased(from) && !TypeMapper.isErased(to) && TypeMapper.map(from) != TypeMapper.map(to)
    }

    fun install(c: IrClass, recv: String, self: GoType.Pointer, host: ClassHost, names: GoNaming,
                storage: MutableList<Field>, methods: MutableList<GoDecl>) {
        if (!names.referenceProperties) return
        val fields = fields(c)?.map { checkNotNull(names.field(it)) } ?: return
        val at = host.pos(c)
        val view = GoType.Named(host.importPkg(Templates.RT), "ClassView")
        val values = GoType.Slice(GoType.Named(null,names.typeParam(c.typeParameters.single())))
        storage += Field(null,view)
        val receiver = Receiver(recv,self)
        val read = CompositeLit(values, fields.map { Selector(Ident(recv), it, at) }, at)
        methods += FuncDecl(receiver, "KgoValues", sig=Signature(results=listOf(Param(null,values))),
            body=Block(listOf(Return(listOf(read),at)),at),pos=at)
        val original = if (recv == "_source") "_original" else "_source"
        val data = if (recv == "_data") "_items" else "_data"
        val entries = listOf(KeyValue(Ident("ClassView"),Ident(original),at)) + fields.mapIndexed { i, name ->
            KeyValue(Ident(name), Index(Ident(data),listOf(BasicLit.int(i.toLong(),at)),at),at)
        }
        val instance = Unary("&",CompositeLit(self.elem,entries,at),at)
        methods += FuncDecl(receiver,"KgoView",
            sig=Signature(listOf(Param(original,view),Param(data,values)),listOf(Param(null,self))),
            body=Block(listOf(Return(listOf(instance),at)),at),pos=at)
    }
}
