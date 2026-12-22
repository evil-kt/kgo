@file:OptIn(org.jetbrains.kotlin.psi.KtExperimentalApi::class)
// Parse declarations without a JVM classpath or assumptions about source formatting.
import java.io.File
import org.jetbrains.kotlin.cli.create
import java.util.zip.ZipFile
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.moduleName
import org.jetbrains.kotlin.diagnostics.impl.DiagnosticsCollectorImpl
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*

private fun String.flat():String = replace(Regex("\\s+")," ").trim()
private fun KtModifierListOwner.hidden(keepProtected: Boolean = false):Boolean = hasModifier(KtTokens.PRIVATE_KEYWORD) ||
        hasModifier(KtTokens.INTERNAL_KEYWORD) || (!keepProtected && hasModifier(KtTokens.PROTECTED_KEYWORD)) ||
        annotationEntries.any { it.shortName?.asString()=="Deprecated" && "HIDDEN" in it.text }

private fun declarations(origin:String,path:String, pkg:String,owner:String, decls:List<KtDeclaration>) {
    fun line(kind:String,name:String,d:KtDeclaration, receiver:String="",args:List<KtParameter> = emptyList(),
             result:String="", typeParams:List<KtTypeParameter> = emptyList(), impl:String="") {
        val params=args.joinToString("|"){ (if(it.isVarArg) "vararg " else "") + it.typeReference?.text.orEmpty() }
        val defaults=args.joinToString("|"){it.defaultValue?.text.orEmpty()}
        val names=args.joinToString("|"){it.name.orEmpty()}
        val types=typeParams.joinToString("|"){it.text}
        val mods=d.modifierList?.text.orEmpty()
        // Protected target overrides explain a common declaration with
        // inherited visibility. Keep them outside public shape counts.
        val scope = if (origin == "go" && d.hasModifier(KtTokens.PROTECTED_KEYWORD)) "go-protected" else origin
        println(listOf(scope,path,pkg,owner,kind,name,receiver,types,params,names,result,defaults,mods,impl).joinToString("\t"){it.flat()})
    }
    for(d in decls) {
        if(d.hidden(keepProtected = origin=="go" && d is KtCallableDeclaration)) continue
        val name=(d as? KtNamedDeclaration)?.name.orEmpty()
        when(d) {
            is KtEnumEntry -> line("entry",name,d)
            is KtClassOrObject -> {
                val id=if(d is KtObjectDeclaration && d.isCompanion()) "Companion" else name
                val own=if(owner.isEmpty()) id else "$owner.$id"
                line(when {
                    d is KtObjectDeclaration -> "object"
                    d is KtClass && d.isInterface() -> "interface"
                    d is KtClass && d.isAnnotation() -> "annotation"
                    d is KtClass && d.isEnum() -> "enum"
                    else -> "class"
                },id,d,typeParams=d.typeParameters,result=d.superTypeListEntries.joinToString("|"){it.text})
                d.primaryConstructor?.takeUnless {it.hidden()}?.let { ctor ->
                    line("ctor",id,ctor,args=ctor.valueParameters)
                }
                for(v in d.primaryConstructorParameters) if(v.hasValOrVar()&&!v.hidden()) {
                    println(listOf(origin,path,pkg,own,"val",v.name.orEmpty(),"","","","",v.typeReference?.text.orEmpty(),"","","").joinToString("\t"){it.flat()})
                }
                declarations(origin,path,pkg,own,d.declarations)
                // A Kotlin companion block is not a KtObjectDeclaration.
                // Include its static declarations in the same API scope.
                for (block in d.body?.companionBlocks.orEmpty()) {
                    declarations(origin,path,pkg,"$own.Companion",block.declarations)
                }
            }
            is KtSecondaryConstructor -> line("ctor",owner.substringAfterLast('.'),d,args=d.valueParameters)
            is KtNamedFunction -> line("fun",name,d,d.receiverTypeReference?.text.orEmpty(),d.valueParameters,d.typeReference?.text.orEmpty(),d.typeParameters,if(d.hasBody())"body" else "")
            is KtProperty -> line(if(d.isVar)"var" else "val",name,d,d.receiverTypeReference?.text.orEmpty(),result=d.typeReference?.text.orEmpty(),typeParams=d.typeParameters,impl=if(d.hasInitializer()||d.getter?.hasBody()==true)"body" else "")
            is KtTypeAlias -> line("alias",name,d,result=d.getTypeReference()?.text.orEmpty(),typeParams=d.typeParameters)
        }
    }
}

fun main(args:Array<String>) {
    val state=Disposer.newDisposable()
    try {
        val configuration=CompilerConfiguration.create(DiagnosticsCollectorImpl(),MessageCollector.NONE)
        configuration.moduleName="kgo-api"
        val environment=KotlinCoreEnvironment.createForProduction(state,configuration,EnvironmentConfigFiles.JS_CONFIG_FILES)
        val psi=KtPsiFactory(environment.project,false)
        fun scan(origin:String,path:String,text:String){
            val f=psi.createFile(path.substringAfterLast('/'),text)
            declarations(origin,path,f.packageFqName.asString(),"",f.declarations)
        }
        ZipFile(args[0]).use { src ->
            for(entry in src.entries()) if(entry.name.startsWith("commonMain/") && entry.name.endsWith(".kt")) {
                scan("ref",entry.name,src.getInputStream(entry).bufferedReader().use{it.readText()})
            }
        }
        val std=File(args[1])
        for(f in File(std,"src").walkTopDown().filter{it.extension=="kt"}.sortedBy{it.path}) {
            val path=f.relativeTo(File(std,"src")).invariantSeparatorsPath
            val override=File(std,"kgo/$path")
            scan("go",path,(if(override.exists()) override else f).readText())
        }
    }finally {Disposer.dispose(state)}
}
