package gokotlin.backend.codegen

import gokotlin.backend.TypeMapper
import gokotlin.goast.*
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.expressions.IrDelegatingConstructorCall
import org.jetbrains.kotlin.ir.types.IrType
import org.jetbrains.kotlin.ir.types.classFqName
import org.jetbrains.kotlin.ir.util.kotlinFqName

/** Wiring for a Kotlin subclass of a standard collection base. The generated
 * Go struct embeds its collection implementation. Method values close over
 * the new object so the user's overrides remain authoritative. */
internal object CollectionBases {
    val bases=mapOf(
        "kotlin.collections.AbstractIterator" to "AbstractIterator",
        "kotlin.collections.AbstractCollection" to "AbstractCollection",
        "kotlin.collections.AbstractMutableCollection" to "AbstractCollection",
        "kotlin.collections.HashSet" to "HashSet",
        "kotlin.collections.LinkedHashSet" to "HashSet",
        "kotlin.collections.HashMap" to "HashMap",
        "kotlin.collections.LinkedHashMap" to "HashMap",
        "kotlin.collections.AbstractSet" to "HashSet",
        "kotlin.collections.AbstractMutableSet" to "HashSet",
        "kotlin.collections.MutableMap.MutableEntry" to "MutableEntry",
        "kotlin.collections.Map.Entry" to "EntryAccess",
        "kotlin.collections.AbstractMap" to "HashMap",
        "kotlin.collections.AbstractMutableMap" to "HashMap",
        "kotlin.collections.List" to "KList",
        "kotlin.collections.MutableList" to "KList",
        "kotlin.collections.Set" to "HashSet",
        "kotlin.collections.MutableSet" to "HashSet",
        "kotlin.collections.Map" to "HashMap",
        "kotlin.collections.MutableMap" to "HashMap",
        "kotlin.collections.AbstractList" to "KList",
        "kotlin.collections.ArrayList" to "KList",
        "kotlin.collections.AbstractMutableList" to "KList",
    )
    fun base(c:IrClass)=c.superTypes.firstOrNull {it.classFqName?.asString() in bases}
    fun field(t:IrType):String? {
        val c=TypeMapper.userClass(t) ?: return null
        val base=base(c)?:return null
        return bases[base.classFqName?.asString()]
    }
    // A collection upcast keeps a view of the user object. Optional methods
    // are bound to that object, including when called from another package.
    fun bulkMember(f: IrFunction): String? {
        val cls = f.parent as? IrClass ?: return null
        if (!cls.kotlinFqName.asString().startsWith("kotlin.collections.") &&
            ((f as? IrSimpleFunction)?.isFakeOverride != true || base(cls) == null)) return null
        val arg = f.parameters.lastOrNull()?.type?.classFqName?.asString()
        return when(f.name.asString()) {
            "containsAll", "removeAll", "retainAll", "addAll" -> {
                if (arg != "kotlin.collections.Collection") return null
                when(f.name.asString()) {
                    "containsAll" -> "CollectionContainsAll"
                    "removeAll" -> "CollectionRemoveAll"
                    "retainAll" -> "CollectionRetainAll"
                    else -> if (f.parameters.size == 3) "CollectionInsertAll" else "CollectionAddAll"
                }
            }
            "putAll" -> if (arg == "kotlin.collections.Map") "MapPutAll" else null
            "containsValue" -> "MapContainsValue"
            "toArray" -> if (f.parameters.size==1) "CollectionArray" else "CollectionArrayInto"
            else -> null
        }
    }

    fun initialize(c:IrClass,recv:String,host:ClassHost,names:GoNaming,at:SourcePos?,ctor:IrDelegatingConstructorCall?):GoStmt?{
        val t=base(c)?:return null
        val owner=t.classFqName!!.asString()
        val field=bases.getValue(owner)
        val carrier = host.goType(c,t) ?: return null
        val native = ((carrier as? GoType.Pointer)?.elem ?: carrier) as? GoType.Named ?:return null
        val concrete = owner.substringAfterLast('.')
        if (concrete in TypeMapper.HASH_IMPLEMENTATIONS) {
            val linked = Ident(concrete.startsWith("Linked").toString(),at)
            val parameters = ctor?.arguments?.filterNotNull().orEmpty()
            val source = parameters.firstOrNull()
            val copy = source != null && source.type.classFqName?.asString() != "kotlin.Int"
            val arguments = parameters.map { item ->
                val value = host.expr(item) ?: return null
                CollectionBases.field(item.type)?.let { Selector(value,it,at) } ?: value
            }
            val args = if (copy) listOf(linked) + arguments else listOf(linked,
                arguments.getOrNull(0) ?: BasicLit.int(0,at), arguments.getOrNull(1) ?: BasicLit.int(1,at))
            val rt = host.importPkg(Templates.RT)
            val constructor = (if (copy) "CopyKotlin" else "NewKotlin") + field
            val storage = Call(Selector(Ident(rt),constructor,at),args,targs=native.targs,pos=at)
            val value = hashOverrides(c, field, storage, native.targs, rt, recv, names, at)
            return Assign(listOf(Selector(Ident(recv),field,at)), "=", listOf(value),at)
        }
        if (owner == "kotlin.collections.ArrayList") {
            val arg = ctor?.arguments?.singleOrNull()
            val values = if (arg == null) emptyList() else listOf(host.expr(arg) ?: return null)
            val constructor = when {
                arg == null -> "EmptyArrayList"
                arg.type.classFqName?.asString() == "kotlin.Int" -> "NewArrayList"
                else -> "CopyArrayList"
            }
            val rt = host.importPkg(Templates.RT)
            val value = Call(Selector(Ident(rt), constructor, at), values, targs=native.targs, pos=at)
            return Assign(listOf(Selector(Ident(recv),field,at)), "=", listOf(value),at)
        }
        val mutable=owner.contains("Mutable")
        val nil=Ident("nil",at)
        var missing=false
        fun callback(method:String,arity:Int=0,property:Boolean=false):GoExpr {
            val function=if(property)c.declarations.filterIsInstance<IrProperty>().singleOrNull{
                it.name.asString()==method && !it.isFakeOverride
            }?.getter else c.declarations.filterIsInstance<IrSimpleFunction>().firstOrNull {
                !it.isFakeOverride && it.name.asString()==method && it.parameters.count { p->p.kind==IrParameterKind.Regular }==arity
            }
            val name=function?.let(names::method)
            if (name==null) {
                missing=true
                host.unsupported(c,"the collection base "+owner+" needs "+method)
                return nil
            }
            return Selector(Ident(recv),name,at)
        }
        val (factory,args)=when(field){
            "AbstractIterator" -> "NewAbstractIterator" to listOf(callback("computeNext"))
            "EntryAccess" -> "NewEntryAccess" to listOf(callback("key",property=true), callback("value",property=true))
            "MutableEntry" -> "NewMutableEntry" to listOf(callback("key",property=true),
                callback("value",property=true),callback("setValue",1))
            "KList" -> "NewAbstractList" to listOf(
                callback("size",property=true),callback("get",1),
                if(mutable)callback("set",2)else nil, if(mutable)callback("add",2)else nil,
                if(mutable)callback("removeAt",1)else nil,
            )
            "HashMap" -> {
                val entries=callback("entries",property=true)
                if(mutable)"NewMutableMapBase" to listOf(entries,callback("put",2))
                else (if (names.referenceProperties) "NewReadMapBase" else "NewAbstractMap") to listOf(entries)
            }
            else -> {
                val iter=callback("iterator")
                val function=if(field=="HashSet")"NewAbstractSet" else "NewAbstractCollection"
                function to listOf(callback("size",property=true), if(mutable)nil else iter,
                    if(mutable)iter else nil,if(mutable)callback("add",1) else nil)
            }
        }
        if(missing)return null
        val rt = host.importPkg(Templates.RT)
        val methods = c.declarations.filterIsInstance<IrSimpleFunction>().mapNotNull { f ->
            if (f.isFakeOverride || f.overriddenSymbols.isEmpty()) return@mapNotNull null
            val name = f.name.asString()
            val key = when {
                field in setOf("KList", "AbstractCollection", "HashSet") && name == "toArray" &&
                    f.parameters.size == 1 -> "ToArray"
                field == "HashMap" && name == "putAll" &&
                    f.parameters.last().type.classFqName?.asString() == "kotlin.collections.Map" -> "PutAll"
                field == "HashMap" && name == "containsValue" -> "ContainsValue"
                field in setOf("HashSet", "KList", "AbstractCollection") &&
                    name == "contains" && f.parameters.size == 2 -> "Contains"
                field !in setOf("HashMap", "AbstractIterator") &&
                    f.parameters.lastOrNull()?.type?.classFqName?.asString() == "kotlin.collections.Collection" &&
                    name in setOf("containsAll", "addAll", "removeAll", "retainAll") -> {
                    if (name == "addAll" && f.parameters.size == 3) "InsertAll" else name.replaceFirstChar { it.uppercase() }
                }
                else -> return@mapNotNull null
            }
            KeyValue(Ident(key, at), Selector(Ident(recv), checkNotNull(names.method(f)), at), at)
        }
        val extra = if (methods.isEmpty()) emptyList() else {
            val table = if (field == "HashMap") "MapMethods" else "CollectionMethods"
            listOf(CompositeLit(GoType.Named(rt, table, native.targs), methods, at))
        }
        val value=Call(Selector(Ident(rt),factory,at),args+extra,targs=native.targs,pos=at)
        return Assign(listOf(Selector(Ident(recv),field,at)),"=",listOf(value),at)
    }

    /** Register just the overridden primitives on a concrete hash table.
     * Calls through the Map / Set interface then reach the Kotlin owner. */
    private fun hashOverrides(c: IrClass, field: String, storage: GoExpr, types: List<GoType>,
                              rt: String, recv: String, names: GoNaming, at: SourcePos?): GoExpr {
        val map = field == "HashMap"
        val callbacks = c.declarations.mapNotNull { d ->
            val method = when (d) {
                is IrSimpleFunction -> d
                is IrProperty -> d.getter
                else -> null
            } ?: return@mapNotNull null
            if (method.isFakeOverride || !known(method)) return@mapNotNull null
            val name = names.method(method) ?: return@mapNotNull null
            val key = when (val op = method.name.asString()) {
                "<get-size>" -> "Size"
                "containsKey" -> "Has"
                "clear", "remove" -> op.replaceFirstChar { it.uppercaseChar() }
                "get", "put", "putAll", "containsValue" -> if (map) op.replaceFirstChar { it.uppercaseChar() } else null
                "add", "contains", "containsAll", "addAll", "removeAll", "retainAll" ->
                    if (!map) op.replaceFirstChar { it.uppercaseChar() } else null
                else -> null
            } ?: return@mapNotNull null
            val callback = Selector(Ident(recv),name,at)
            val erased = if (map && key in setOf("Get","Remove","Put")) {
                val adapter = if (key == "Put") "EraseMapWrite" else "EraseMapRead"
                Call(Selector(Ident(rt),adapter,at),listOf(callback),pos=at)
            } else callback
            KeyValue(Ident(key,at),erased,at)
        }
        if (callbacks.isEmpty()) return storage
        val table = if (map) "MapMethods" else "CollectionMethods"
        val methods = CompositeLit(GoType.Named(rt,table,types),callbacks,at)
        return Call(Selector(Ident(rt),"Bind"+field,at),listOf(storage,methods),pos=at)
    }

    fun known(f:IrSimpleFunction):Boolean=f.overriddenSymbols.any {
        val parent=it.owner.parent as? IrClass
        parent?.kotlinFqName?.asString() in bases || known(it.owner)
    }
}
