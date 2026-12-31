// A Go-only pass over resolved K2 IR. It runs before the ordinary Go lowerings.
// No source rewriting or parser changes. Only compiler-created projection
// symbols are candidates. A normal Kotlin class can have its own setter.
package kgo

import gokotlin.backend.codegen.GoStub
import gokotlin.frontend.FrontendResult
import java.nio.file.Path
import org.jetbrains.kotlin.descriptors.DescriptorVisibilities
import org.jetbrains.kotlin.ir.IrStatement
import org.jetbrains.kotlin.ir.declarations.*
import org.jetbrains.kotlin.ir.builders.declarations.buildVariable
import org.jetbrains.kotlin.ir.expressions.*
import org.jetbrains.kotlin.ir.expressions.impl.*
import org.jetbrains.kotlin.ir.symbols.IrValueSymbol
import org.jetbrains.kotlin.ir.types.classOrNull
import org.jetbrains.kotlin.ir.visitors.IrElementTransformerVoid
import org.jetbrains.kotlin.ir.visitors.transformChildrenVoid
import org.jetbrains.kotlin.ir.util.dump
import org.jetbrains.kotlin.ir.util.fqNameWhenAvailable
import org.jetbrains.kotlin.name.Name

private data class Binding(val get:IrSimpleFunction,val put:IrSimpleFunction,val native:Boolean=false)
private data class Place(val read:()->IrExpression, val replace:(IrExpression)->IrExpression)
private class Invalid(val at:IrExpression,val reason:String):Exception(reason)

fun lowerGoAssignments(fe: FrontendResult.Success, stubs: Set<Path>, markerFile: Path): Boolean =
    lowerGoAssignments(fe, stubs, markerFile) { System.err.println(it.render()) }

/** Shared IR checks for the joint compiler and in-memory analysis. */
fun lowerGoAssignments(
    fe: FrontendResult.Success,
    stubs: Set<Path>,
    markerFile: Path,
    report: (gokotlin.frontend.Diagnostic) -> Unit,
): Boolean {
    if (!checkGoTypeSets(fe, report)) return false
    linkInheritedCalls(fe.irModule)
    val files=fe.irModule.files
    val marker=files.first{it.fileEntry.name==markerFile.toString()}.declarations.filterIsInstance<IrClass>().single{it.name.asString()=="GoStruct"}
    val bindings=mutableMapOf<IrProperty,Binding>()
    val structs=mutableMapOf<IrClass,IrSimpleFunction>()
    val indexers=mutableMapOf<IrSimpleFunction,IrSimpleFunction>()
    val nativeValues=mutableMapOf<IrClass,GoStub>()
    for(f in files.filter { file ->
        file.packageFqName.asString() == "kotlin.go" || stubs.any { it.toString() == file.fileEntry.name }
    }) {
        val helpers=f.declarations.filterIsInstance<IrSimpleFunction>().associateBy{it.name.asString()}
        for (c in f.declarations.filterIsInstance<IrClass>()) {
            if (c.isExternal || c.fqNameWhenAvailable?.asString() in setOf("kotlin.go.GoMap", "kotlin.go.GoSlice")) {
                val stub=GoStub.of(c)
                if (stub!=null && stub.recv=="value" && stub.shape.isNotEmpty()) {
                    nativeValues[c]=stub
                    if (stub.shape=="struct" || stub.shape=="record") for (p in c.declarations.filterIsInstance<IrProperty>()) {
                        val read=p.getter ?: continue
                        val write=p.setter ?: continue
                        if (GoStub.of(p)!=null) bindings[p]=Binding(read,write,true)
                    }
                }
                val methods=c.declarations.filterIsInstance<IrSimpleFunction>()
                val get=methods.singleOrNull{it.name.asString()=="get" && it.isOperator}
                val set=methods.singleOrNull{it.name.asString()=="set" && it.isOperator}
                if(get!=null && set!=null) indexers[get]=set
            }
            if (!c.isValue || c.superTypes.none {it.classOrNull==marker.symbol})continue
            val n=c.name.asString()
            structs[c]=helpers.getValue("kgoMake_$n")
            for (p in c.declarations.filterIsInstance<IrProperty>().filter{it.isVar}){
                val key=n+"_"+p.name.asString()
                bindings[p]=Binding(helpers.getValue("kgoRead_$key"),helpers.getValue("kgoPut_$key"))
            }
        }
    }
    if (structs.isEmpty() && nativeValues.isEmpty()) return true
    var ok=true
    for(file in fe.userFiles) {
        try {
            file.transformChildrenVoid(object:IrElementTransformerVoid(){
                var owner:IrDeclarationParent=file
                var number=0
                val temporaries=mutableMapOf<IrValueSymbol,Place>()
                override fun visitFunction(declaration:IrFunction):IrStatement{
                    val old=owner;owner=declaration
                    try{return super.visitFunction(declaration)}finally{owner=old}
                }
                fun lower(x:IrExpression):IrExpression=x.transform(this,null)
                fun get(at:IrExpression,s:IrValueSymbol)=IrGetValueImpl(at.startOffset,at.endOffset,s.owner.type,s)
                fun call(x:IrExpression,f:IrSimpleFunction,vararg args:IrExpression):IrCall {
                    val c=IrCallImpl(x.startOffset,x.endOffset,f.returnType,f.symbol)
                    check(c.arguments.size==args.size){"wrong signature for "+f.name}
                    args.forEachIndexed{i,v->c.arguments[i]=v}
                    return c
                }
                fun save(x:IrExpression,pre:MutableList<IrStatement>):()->IrExpression {
                    val tmp=buildVariable(owner,x.startOffset,x.endOffset,IrDeclarationOrigin.IR_TEMPORARY_VARIABLE,
                        Name.identifier("kgo_saved_"+number++),x.type).apply{initializer=x}
                    pre.add(tmp)
                    return {get(x,tmp.symbol)}
                }
                // The ordinary Go setter writes into a saved value. Thread
                // that value back through the same location chain as a local
                // GoStruct, without introducing a public helper in Go.
                fun updated(b:Binding,at:IrExpression,snapshot:()->IrExpression,v:IrExpression):IrExpression {
                    val obj=snapshot()
                    val set=call(at,b.put,obj,v)
                    if (!b.native) return set
                    return IrBlockImpl(at.startOffset,at.endOffset,obj.type,null,listOf(set,snapshot()))
                }
                fun prop(x:IrCall):IrProperty?=x.symbol.owner.correspondingPropertySymbol?.owner
                // Go may retain the receiver's address. Creating a temporary
                // copy for a getter or map entry would silently change its
                // identity. Only genuine writable locations are eligible.
                fun writableAddress(x:IrExpression):Boolean {
                    if (x is IrGetValue) {
                        val variable=x.symbol.owner as? IrVariable ?: return false
                        return variable.isVar && variable.origin!=IrDeclarationOrigin.IR_TEMPORARY_VARIABLE
                    }
                    if (x !is IrCall) return false
                    val property=prop(x)
                    if (property!=null && property.getter==x.symbol.owner && property.isVar) {
                        val owner=property.parent as? IrClass
                        if (owner!=null) {
                            if (GoStub.of(owner)?.shape=="pointer") return true
                            if (owner in nativeValues) return x.arguments.firstOrNull()?.let(::writableAddress)==true
                        } else if(GoStub.of(property)!=null) return true
                    }
                    return false
                }
                fun checkAddress(x:IrCall){
                    val fn=x.symbol.owner
                    val cls=fn.parent as? IrClass ?: return
                    val native=nativeValues[cls] ?: return
                    val method=GoStub.ofFunction(fn)?.recv
                    val write=method=="pointer" || method=="address" || method=="borrow" ||
                        (native.shape=="array" && fn.name.asString()=="set" && fn.isOperator)
                    if (!write) return
                    val receiver=x.arguments.firstOrNull() ?: return
                    if (!writableAddress(receiver)) {
                        throw Invalid(receiver,"${native.name}.${fn.name} needs a writable Go address (use a var or an explicit pointer)")
                    }
                }
                fun binding(x:IrCall)=prop(x)?.let{bindings[it]}
                fun place(x:IrExpression,pre:MutableList<IrStatement>):Place {
                    if(x is IrGetValue){
                        temporaries[x.symbol]?.let{return it}
                        val v=x.symbol.owner
                        if (v !is IrVariable || !v.isVar)throw Invalid(x,"read-only binding or parameter")
                        return Place({get(x,v.symbol)},{new->IrSetValueImpl(x.startOffset,x.endOffset,fe.irBuiltIns.unitType,v.symbol,new,IrStatementOrigin.EQ)})
                    }
                    if(x is IrCall){
                        val f=x.symbol.owner
                        val p=prop(x)
                        if(p!=null&&p.getter==f){
                            val field=bindings[p]
                            if(field!=null){
                                val parent=place(x.arguments[0]!!,pre)
                                val snapshot=save(parent.read(),pre)
                                return Place({call(x,field.get,snapshot()).apply{type=x.type}},
                                    {v->parent.replace(updated(field,x,snapshot,v))})
                            }
                            val setter=p.setter
                            if(!p.isVar||setter==null||setter.visibility!=DescriptorVisibilities.PUBLIC)
                                throw Invalid(x,"property has no accessible public setter")
                            if (f.parameters.size>1 || f.typeParameters.isNotEmpty())throw Invalid(x,"unsupported property receiver")
                            val receiver=x.arguments.firstOrNull()?.let{save(lower(it),pre)}
                            return Place({if(receiver!=null)call(x,f,receiver()) else call(x,f)},
                                {v->if(receiver!=null)call(x,setter,receiver(),v) else call(x,setter,v)})
                        }
                        val classOwner=f.parent as? IrClass
                        val set=indexers[f] ?: if (classOwner?.fqNameWhenAvailable?.asString()=="kotlin.Array" &&
                            f.isOperator && f.name.asString()=="get") {
                            classOwner.declarations.filterIsInstance<IrSimpleFunction>()
                                .singleOrNull { it.name.asString()=="set" && it.isOperator }
                        } else null
                        if(set!=null && x.arguments.size==2){
                            val container=save(lower(x.arguments[0]!!),pre)
                            val key=save(lower(x.arguments[1]!!),pre)
                            return Place({call(x,f,container(),key()).apply{type=x.type}},{v->call(x,set,container(),key(),v)})
                        }
                    }
                    throw Invalid(x,"temporary result has no writable location")
                }

                // FIR2IR saves the receiver of += / ++ in a temporary. Keep its
                // read and the expression result, and attach the original store.
                override fun visitBlock(expression:IrBlock):IrExpression {
                    val tmp=expression.statements.firstOrNull() as? IrVariable
                    if(tmp==null || tmp.origin!=IrDeclarationOrigin.IR_TEMPORARY_VARIABLE || tmp.initializer==null)
                        return super.visitBlock(expression)
                    val write=expression.statements.filterIsInstance<IrCall>().firstOrNull{
                        binding(it)!=null&&prop(it)?.setter==it.symbol.owner&&
                            (it.arguments.firstOrNull() as? IrGetValue)?.symbol==tmp.symbol
                    }?:return super.visitBlock(expression)
                    val pre=mutableListOf<IrStatement>()
                    val original=place(tmp.initializer!!,pre)
                    tmp.initializer=original.read()
                    val prefix=expression.origin==IrStatementOrigin.PREFIX_INCR ||
                            expression.origin==IrStatementOrigin.PREFIX_DECR
                    // FIR2IR ends a prefix operation with a getter on the saved
                    // receiver. Make the *compiler-owned temp*, not the user binding,
                    // denote the new value before committing to the outer location.
                    if(prefix) tmp.isVar=true
                    temporaries[tmp.symbol]=Place({get(write,tmp.symbol)}){v->
                        if(!prefix) original.replace(v) else {
                            val a=write.startOffset
                            val b=write.endOffset
                            val assign=IrSetValueImpl(a,b,fe.irBuiltIns.unitType,tmp.symbol,v,IrStatementOrigin.EQ)
                            IrBlockImpl(a,b,fe.irBuiltIns.unitType,null,
                                    listOf(assign,original.replace(get(write,tmp.symbol))))
                        }
                    }
                    try { expression.transformChildrenVoid(this) } finally { temporaries.remove(tmp.symbol) }
                    expression.statements.addAll(0,pre)
                    return expression
                }
                override fun visitCall(expression:IrCall):IrExpression {
                    checkAddress(expression)
                    val b=binding(expression) ?:return super.visitCall(expression)
                    val target=expression.arguments[0]!!
                    if(prop(expression)?.getter==expression.symbol.owner) {
                        if (b.native) return super.visitCall(expression)
                        return call(expression,b.get,lower(target))
                    }
                    val pre=mutableListOf<IrStatement>()
                    val place=place(target,pre)
                    val recv=save(place.read(),pre)
                    val value=lower(expression.arguments[1]!!)
                    val updated=updated(b,expression,recv,value)
                    pre.add(place.replace(updated))
                    return IrBlockImpl(minOf(expression.startOffset,pre.minOf { it.startOffset }),expression.endOffset,fe.irBuiltIns.unitType,null,pre)
                }
                override fun visitConstructorCall(expression:IrConstructorCall):IrExpression{
                    val helper=structs[expression.symbol.owner.parent]?:return super.visitConstructorCall(expression)
                    val args=expression.arguments.map{lower(it?:throw Invalid(expression,"missing constructor argument"))}
                    return call(expression,helper,*args.toTypedArray())
                }
                override fun visitPropertyReference(expression:IrPropertyReference):IrExpression {
                    if(expression.symbol.owner in bindings)throw Invalid(expression,"projected field references require an explicit read or write")
                    return super.visitPropertyReference(expression)
                }
            })
            if(System.getenv("KGO_DUMP_IR")=="1")System.err.println(file.dump())
        }catch(bad:Invalid){
            ok=false
            val offset=bad.at.startOffset.coerceAtLeast(0)
            val f=file.fileEntry
            report(gokotlin.frontend.Diagnostic(
                gokotlin.frontend.Severity.ERROR, f.name, f.getLineNumber(offset) + 1,
                f.getColumnNumber(offset) + 1, "KGO_WRITEBACK: ${bad.reason}", "KGO_WRITEBACK",
            ))
        }
    }
    // The projection's primary fields and virtual base have no Go storage.
    // Select the backend's native by-value Go type once property accesses are gone.
    for(c in structs.keys){c.isExternal=true;c.isValue=false}
    return ok
}
