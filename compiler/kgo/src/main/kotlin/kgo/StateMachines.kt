// Kotlin/Go continuation lowering. This pass runs on structured, typed Go
// nodes, after inlining and before the language-neutral wire encoder.
package kgo

import gokotlin.goast.*

private typealias Statements = List<GoStmt>
private typealias Next = () -> Statements
private typealias Use = (GoExpr) -> Statements

internal const val runtimePath = "github.com/evil-kt/kgo/rt"

/** Recursive copier for non-suspending code and nested lambda boundaries. */
private open class Rewrite {
    open fun block(b: Block): Block = b.copy(stmts = b.stmts.map(::statement))
    open fun statement(s: GoStmt): GoStmt = when (s) {
        is Block -> block(s)
        is ExprStmt -> s.copy(expr = expression(s.expr))
        is Assign -> s.copy(lhs = s.lhs.map(::expression), rhs = s.rhs.map(::expression))
        is IncDec -> s.copy(x = expression(s.x))
        is VarStmt -> s.copy(init = s.init?.let(::expression))
        is If -> s.copy(init = s.init?.let(::statement), cond = expression(s.cond), then = block(s.then), els = s.els?.let(::statement))
        is For -> s.copy(init=s.init?.let(::statement), cond=s.cond?.let(::expression), post=s.post?.let(::statement), body=block(s.body))
        is ForRange -> s.copy(x=expression(s.x), body=block(s.body))
        is Switch -> s.copy(init=s.init?.let(::statement), tag=s.tag?.let(::expression), cases=s.cases.map { c ->
            c.copy(exprs=c.exprs?.map(::expression), body=c.body.map(::statement))
        })
        is TypeSwitch -> s.copy(init=s.init?.let(::statement), x=expression(s.x), cases=s.cases.map { c -> c.copy(body=c.body.map(::statement)) })
        is Select -> s.copy(cases=s.cases.map { c -> c.copy(comm=c.comm?.let(::statement), body=c.body.map(::statement)) })
        is Labeled -> s.copy(stmt=statement(s.stmt))
        is Go -> s.copy(call=expression(s.call) as Call)
        is Defer -> s.copy(call=expression(s.call) as Call)
        is Send -> s.copy(ch=expression(s.ch), value=expression(s.value))
        is Return -> s.copy(results=s.results.map(::expression))
        is Break, is Continue, is Goto -> s
    }

    open fun expression(e: GoExpr): GoExpr = when (e) {
        is Ident, is BasicLit, is TypeExpr -> e
        is FuncLit -> e.copy(body=block(e.body))
        is Call -> e.copy(fn=expression(e.fn), args=e.args.map(::expression))
        is Selector -> e.copy(x=expression(e.x))
        is CompositeLit -> e.copy(elts=e.elts.map(::expression))
        is Index -> e.copy(x=expression(e.x),indices=e.indices.map(::expression))
        is Slice -> e.copy(x=expression(e.x),lo=e.lo?.let(::expression),hi=e.hi?.let(::expression),max=e.max?.let(::expression))
        is TypeAssert -> e.copy(x=expression(e.x))
        is Binary -> e.copy(l=expression(e.l),r=expression(e.r))
        is Unary -> e.copy(x=expression(e.x))
        is Paren -> e.copy(x=expression(e.x))
        is Star -> e.copy(x=expression(e.x))
        is KeyValue -> e.copy(key=expression(e.key),value=expression(e.value))
        is Conversion -> e.copy(x=expression(e.x))
    }
}

/**
 * Kotlin inlining can fold the last use of a local *after* the IR read
 * analysis (e.g. onCompletion { it?.message } on the successful null path).
 * Count reads in the final lexical scopes, including captured reads. A Go
 * blank assignment retains the initializer's effects and its expected type.
 */
private class LocalUses : Rewrite() {
    private var reads = mutableSetOf<String>()
    override fun expression(e: GoExpr): GoExpr {
        if (e is Ident) reads += e.name
        return super.expression(e)
    }
    override fun block(b:Block):Block {
        val outer=reads
        reads=mutableSetOf()
        val reversed=ArrayList<GoStmt>()
        for (s in b.stmts.asReversed()) {
            val declared = when {
                s is VarStmt -> listOf(s.name) + s.more
                s is Assign && s.op==":=" -> s.lhs.mapNotNull { (it as? Ident)?.name }
                else -> emptyList()
            }
            val unused=declared.filter { it!="_" && it !in reads }
            if (unused.isNotEmpty()) reversed+=Assign(unused.map{Ident("_")},"=",unused.map{Ident(it)},s.pos)
            reads.removeAll(declared.toSet())
            reversed+=if (s is Assign && (s.op=="=" || s.op==":=")) {
                s.copy(lhs=s.lhs.map{if(it is Ident) it else expression(it)},rhs=s.rhs.map(::expression))
            }else statement(s)
        }
        outer+=reads
        reads=outer
        return b.copy(stmts=reversed.asReversed())
    }
}

private data class LoopTargets(val label: String?, val exit: Next, val advance: Next?)

internal class StateMachines(private val file: GoFile) {
    private val reserved by lazy { ScopeNames.of(file.decls) + file.decls.mapNotNull { (it as? FuncDecl)?.name } }
    private val runtime = file.imports.firstOrNull { it.path == runtimePath }
    private val rt = runtime?.alias ?: if (runtime==null) generateSequence("__kgoRt") { it+"_" }.first { it !in reserved } else "rt"
    private val contextAlias = file.imports.firstOrNull { it.path == "context" }?.alias ?: "context"
    private var used = false
    private var serial = 0
    private var pc = 0
    private fun fresh(): Ident {
        var name:String
        do { name="__kgoState"+ ++serial } while (name in reserved)
        return Ident(name)
    }
    private val frameType = GoType.Pointer(GoType.Named(rt, "Frame"))
    private val contextType = GoType.Named(contextAlias,"Context")
    private val unitType = GoType.Struct()
    private val end: Next = { emptyList() }

    private fun runtime(name: String, vararg args: GoExpr, t: GoType?=null, pos:SourcePos?=null) =
        Call(Selector(Ident(rt), name), args.toList(), targs=listOfNotNull(t),pos=pos)
    private fun method(v: GoExpr, name:String, vararg args:GoExpr, at: SourcePos?=null) =
        Call(Selector(v,name), args.toList(), pos=at)
    private fun define(name:Ident, value:GoExpr, p:SourcePos?=null) = Assign(listOf(name),":=",listOf(value),p)
    private fun stmt(e:GoExpr) = ExprStmt(e,e.pos)
    private fun lambda(code:Statements,p:SourcePos?) = FuncLit(Signature(),Block(code,p),p)
    private fun isSuspend(sig:Signature):Boolean = sig.params.any {
        it.name=="ctx" && (it.type as? GoType.Named)?.let { t -> t.pkg==contextAlias && t.name=="Context" }==true
    }

    // Transform suspend lambdas independently, even in ordinary functions.
    private val prepare = object: Rewrite() {
        override fun expression(e: GoExpr): GoExpr {
            val v=super.expression(e)
            if (v is FuncLit && isSuspend(v.sig)) return v.copy(body=machine(v.sig,v.body))
            if (v is Call && v.fn is Selector && (v.fn.x as? Ident)?.name==rt) {
                val name=when(v.fn.sel) {
                    "RunMain" -> "RunMainCPS"
                    "RunBlocking" -> "RunBlockingCPS"
                    "RunBlockingUnit" -> "RunBlockingCPSUnit"
                    else -> null
                }
                if (name!=null) return v.copy(fn=v.fn.copy(sel=name))
            }
            return v
        }
    }

    fun lower(): GoFile {
        val declarations=file.decls.map { d -> when(d) {
            is FuncDecl -> {
                val body=prepare.block(d.body)
                d.copy(body=LocalUses().block(if(isSuspend(d.sig)) machine(d.sig,body) else body))
            }
            is VarDecl -> d.copy(init=d.init?.let {LocalUses().expression(prepare.expression(it))})
            else -> d
        }}
        val imports=if(used && runtime==null) file.imports+GoImport(runtimePath,rt) else file.imports
        return file.copy(decls=declarations, imports=imports)
    }

    private fun machine(sig:Signature, body:Block):Block {
        // Interface stubs and exported error wrappers may have more than one
        // Go result. Their synchronous body delegates to the suspend entry.
        if (sig.results.size>1) return body
        val result=sig.results.singleOrNull()
        val p=body.pos
        val frame=fresh()
        val engine=Engine(frame,result?.type)
        val code=engine.body(blockingCalls(frame).block(body).stmts)
        used=true
        val start=engine.entry(code,p)
        val call=runtime(if(result==null) "MachineUnit" else "Machine",Ident("ctx"),start,t=result?.type,pos=p)
        return Block(listOf(if(result==null) stmt(call) else Return(listOf(call),p)),p)
    }

    // A direct nested runBlocking must pump the same event loop as the
    // enclosing coroutine. Ordinary escaping lambdas must never capture a
    // frame. Suspend lambdas have their own independently lowered frame.
    private fun blockingCalls(frame:Ident) = object:Rewrite() {
        override fun expression(e:GoExpr):GoExpr {
            if (e is FuncLit) return e
            val call=super.expression(e)
            if (call !is Call) return call
            val target=call.fn as? Selector ?: return call
            if ((target.x as? Ident)?.name!=rt) return call
            val params=when (target.sel) {
                "RunBlockingCPS", "RunBlockingCPSUnit" -> listOf(frame, Ident("nil"))+call.args
                "RunBlockingOn", "RunBlockingOnUnit" -> listOf(frame)+call.args
                else -> return call
            }
            val entry=if(target.sel.endsWith("Unit")) "RunBlockingFromUnit" else "RunBlockingFrom"
            return call.copy(fn=target.copy(sel=entry),args=params)
        }
    }

    /** Each transition stores a new label and a closure holding only its
     * live values. The dispatcher invokes the closure after the current
     * activation has returned. Even the loop back edge uses this trampoline. */
    private inner class Engine(private val frame:Ident, private val result:GoType?,private val unwinding:Ident?=null) {
        private val loops=ArrayList<LoopTargets>()

        fun entry(statements:Statements,p:SourcePos?):FuncLit {
            val sig=Signature(listOf(Param(frame.name,frameType)))
            // An incoming ABI context can be a transient parent frame.
            // Do not let user code capture it or pass it to another job.
            val ctx=Ident("ctx")
            val bind=listOf(define(ctx,Selector(frame,"Context"),p),Assign(listOf(Ident("_")),"=",listOf(ctx),p))
            return FuncLit(sig,Block(bind+statements,p),p)
        }

        private fun transition(next:GoExpr,p:SourcePos?):Statements =
            listOf(stmt(method(frame,"Then",BasicLit.int((++pc).toLong()),next,at=p)))

        private fun resume(code:Statements,p:SourcePos?)=transition(lambda(code,p),p)

        // Build a continuation once. An unconditional return/break can make
        // the remainder unreachable, in which case it must not be emitted.
        private fun join(next:Next,p:SourcePos?,emit:(Next)->Statements):Statements {
            val name=fresh()
            var live=false
            val prefix=emit {live=true;transition(name,p)}
            return if(live) listOf(define(name,lambda(next(),p),p))+prefix else prefix
        }

        fun body(stmts:Statements, next:Next=end):Statements {
            // Put a sibling continuation at a lexical boundary before
            // nesting one callback per call. Then schedules a turn of
            // this same frame, so an internal split does not yield.
            if (stmts.size > StateSections.LEAF_SIZE) {
                // A multi-result declaration may span the whole block,
                // e.g. the two-result Go type assertion for Kotlin as?.
                // Emit that declaration in its lexical scope, then split
                // the remaining statements inside it.
                val parts = StateSections.split(stmts) ?: return statement(stmts.first(), null) {
                    body(stmts.subList(1, stmts.size), next)
                }
                return parts.shared + join({ body(parts.after, next) }, parts.after.first().pos) { resume ->
                    body(parts.before, resume)
                }
            }
            fun from(i:Int):Statements {
                if(i==stmts.size)return next()
                return statement(stmts[i],null){from(i+1)}
            }
            return from(0)
        }

        private fun exit(label:String?, advance:Boolean):Statements {
            val target=loops.asReversed().firstOrNull {
                (label==null || it.label==label) && (!advance || it.advance!=null)
            } ?: error("Coroutine jump to unknown label $label")
            return (if(advance) target.advance!! else target.exit)()
        }

        private fun <T> within(targets:LoopTargets, make:()->T):T {
            loops.add(targets)
            return try {make()} finally {loops.removeAt(loops.lastIndex)}
        }

        private fun statement(s:GoStmt,label:String?,next:Next):Statements {
            val p=s.pos
            return when(s) {
                is Return -> if(s.results.isEmpty()) listOf(stmt(method(frame,"End",at=p)))
                    else value(s.results.single()) { v ->
                        listOf(stmt(runtime("ReturnValue",frame,v,t=result,pos=p)))
                    }
                is Assign -> values(s.rhs) { args -> listOf(s.copy(rhs=args))+next() }
                is IncDec -> listOf(s)+next()
                is VarStmt -> if (s.init==null) listOf(s)+next()
                    else value(s.init) { init -> listOf(s.copy(init=init))+next() }
                is ExprStmt -> effect(s.expr,next)
                is Block -> join(next,p) {cont->listOf(Block(body(s.stmts,cont),p))}
                is If -> join(next,p) {cont->
                    fun test()=value(s.cond) { cond ->
                        val yes=Block(body(s.then.stmts,cont),s.then.pos)
                        val no=if (s.els==null) cont() else statement(s.els,null,cont)
                        listOf(If(cond=cond,then=yes,els=if(no.isEmpty()) null else Block(no,p),pos=p))
                    }
                    if (s.init==null) test() else statement(s.init,null,::test)
                }
                is Labeled -> statement(s.stmt,s.label,next)
                is Break -> exit(s.label,false)
                is Continue -> exit(s.label,true)
                is Goto -> exit(s.label,true)
                is For -> loop(s,label,next)
                is ForRange -> range(s,label,next)
                is Defer -> handler(s.call)+next()
                is Send -> effect(runtime("NativeSend",Ident("ctx"),s.ch,s.value,pos=p).copy(suspension=0),next)
                is Go -> listOf(s)+next()
                is Switch -> join(next,p) {cont->
                    within(LoopTargets(label,cont,null)){
                        val arms=s.cases.map{it.copy(body=body(it.body,cont))}.toMutableList()
                        if (arms.none{it.exprs==null}) arms.add(CaseClause(null,cont()))
                        if(s.tag==null)listOf(s.copy(cases=arms))
                        else value(s.tag){v->listOf(s.copy(tag=v,cases=arms))}
                    }
                }
                is TypeSwitch -> join(next,p){cont->
                    within(LoopTargets(label,cont,null)){
                        val arms=s.cases.map{it.copy(body=body(it.body,cont))}.toMutableList()
                        if(arms.none{it.types==null})arms.add(TypeCase(null,cont()))
                        value(s.x){v->listOf(s.copy(x=v,cases=arms))}
                    }
                }
                is Select -> join(next,p){cont->
                    within(LoopTargets(label,cont,null)){
                        listOf(s.copy(cases=s.cases.map{ it.copy(body=body(it.body,cont)) }))
                    }
                }
            }
        }

        private fun loop(s:For, label:String?,next:Next):Statements = join(next,s.pos){done->
            val p=s.pos
            val head=fresh()
            val post=if(s.post!=null)fresh() else head
            var needsPost=false
            val again:Next={transition(head,p)}
            val advance:Next={needsPost=true;transition(post,p)}
            // Go 1.22 range/counting variables are fresh bindings per iteration.
            // Captured lambdas must see their own value after the next back edge.
            val copies = (s.init as? Assign)?.takeIf { it.op == ":=" }?.lhs.orEmpty()
                .filterIsInstance<Ident>().filter { it.name != "_" }.flatMap {
                    listOf(define(it,it,p), Assign(listOf(Ident("_")),"=",listOf(it),p))
                }
            val code=copies + within(LoopTargets(label,done,advance)) {body(s.body.stmts,advance)}
            val test=if(s.cond==null) code else value(s.cond){ c ->
                listOf(If(cond=c,then=Block(code,p),els=Block(done(),p),pos=p))
            }
            val defs=mutableListOf<GoStmt>(VarStmt(head.name,GoType.Func(Signature()),pos=p))
            if(needsPost && s.post!=null) defs+=define(post,lambda(statement(s.post,null,again),p),p)
            defs+=Assign(listOf(head),"=",listOf(lambda(test,p)),p)
            val start:Next={defs+again()}
            if(s.init!=null) statement(s.init,null,start) else start()
        }

        private fun range(s:ForRange,label:String?,next:Next):Statements {
            // A synchronous range over list.Indexed() becomes a real
            // Iterator in a suspend function. Materializing a slice would
            // lose live view updates, and iter.Pull would park a Go stack.
            val iterable = if (s.source == RangeSource.LIST) {
                val accessor = (s.x as? Call)?.fn as? Selector
                check(accessor?.sel == "Indexed") { "Missing list traversal receiver" }
                accessor.x
            } else s.x
            return rangeValue(s,label,next,iterable)
        }

        private fun rangeValue(s: ForRange, label: String?, next: Next, iterable: GoExpr): Statements = value(iterable) { collection ->
            val p=s.pos
            val x=fresh()
            val keys=fresh()
            val i=fresh()
            val prefix=mutableListOf<GoStmt>()
            val body=mutableListOf<GoStmt>()
            fun bind(id:GoExpr?,v:GoExpr) {
                if(id!=null && (id as? Ident)?.name!="_")
                    body+=Assign(listOf(id),if(s.define) ":=" else "=",listOf(v),p)
            }
            fun get(xs:GoExpr,k:GoExpr=i)=Index(xs,listOf(k),p)
            if (s.source == RangeSource.LIST) {
                prefix += define(x,method(collection,"Iterator",at=p),p)
                bind(s.key,i)
                val item = method(x,"Next",at=p)
                if (s.value==null || (s.value as? Ident)?.name == "_") body += stmt(item) else bind(s.value,item)
                val init = define(i,BasicLit.int(0),p)
                val test = method(x,"HasNext",at=p)
                prefix+loop(For(init,test,IncDec(i,true,p),Block(body+s.body.stmts,p),p),label,next)
            } else if (s.source in listOf(RangeSource.CHANNEL,RangeSource.KEYS,RangeSource.ENTRIES)) {
                val channel=s.source==RangeSource.CHANNEL
                val helper=when(s.source) {
                    RangeSource.CHANNEL -> "NewChannelIterator"
                    RangeSource.ENTRIES -> "EntriesIterator"
                    else -> "SeqIterator"
                }
                prefix+=define(x,runtime(helper,collection,pos=p),p)
                val v=method(x,"Next",at=p)
                if (s.source==RangeSource.ENTRIES) {
                    val item=fresh()
                    body+=define(item,v,p)
                    body+=Assign(listOf(Ident("_")),"=",listOf(item),p)
                    bind(s.key,Selector(item,"First",p))
                    bind(s.value,Selector(item,"Second",p))
                } else if (s.key==null || (s.key as? Ident)?.name=="_") body+=stmt(v)
                else bind(s.key,v)
                val cond=if (channel) method(x,"HasNext",Ident("ctx"),at=p).copy(suspension=0)
                         else method(x,"HasNext",at=p)
                val close=stmt(method(x,"Close",at=p))
                if(!channel) prefix+=handler(method(x,"Close",at=p))
                prefix+loop(For(cond=cond,body=Block(body+s.body.stmts,p),pos=p),label) {
                    if(channel) next() else listOf(close)+next()
                }
            } else {
                val conv=when(s.source) {
                    RangeSource.TEXT -> "StringUnits"
                    else -> null
                }
                prefix+=define(x,if(conv==null) collection else runtime(conv,collection,pos=p),p)
                var xs=x
                when(s.source) {
                    RangeSource.MAP -> {
                        prefix+=define(keys,runtime("RangeKeys",x,pos=p),p)
                        xs=keys
                        bind(s.key,get(keys))
                        bind(s.value,get(x,get(keys)))
                    }
                    RangeSource.ENTRIES -> {
                        bind(s.key,Selector(get(x),"First",p))
                        bind(s.value,Selector(get(x),"Second",p))
                    }
                    RangeSource.KEYS -> bind(s.key,get(x))
                    else -> {bind(s.key,i);bind(s.value,get(x))}
                }
                val cond=Binary("<",i,Call(Ident("len"),listOf(xs)),p)
                val init=define(i,BasicLit.int(0),p)
                prefix+loop(For(init,cond,IncDec(i,true,p),Block(body+s.body.stmts,p),p),label,next)
            }
        }

        private fun handler(call: Call): Statements {
            val p=call.pos
            val inner=Engine(fresh(),null,frame)
            val direct=call.fn as? FuncLit
            val prepareArgs=mutableListOf<GoStmt>()
            val code=if (direct!=null && direct.sig.params.isEmpty()) {
                inner.body(direct.body.stmts)
            } else {
                // Defer evaluates its arguments now, including variables that
                // may change between this statement and the coroutine's exit.
                val args=call.args.map { v ->
                    if (v is BasicLit || (v is Ident && v.name=="nil")) v
                    else fresh().also { prepareArgs+=define(it,v,p) }
                }
                inner.effect(call.copy(args=args),end)
            }
            return prepareArgs + stmt(method(frame,"OnExit",inner.entry(code,p),at=p))
        }

        private fun mayPause(e:GoExpr):Boolean = when(e) {
            is Call -> e.suspension>=0 || e.fn is FuncLit || mayPause(e.fn) || e.args.any(::mayPause)
            is Unary -> e.op=="<-" || mayPause(e.x)
            is Binary -> mayPause(e.l) || mayPause(e.r)
            is Index -> mayPause(e.x)||e.indices.any(::mayPause)
            is Slice -> listOfNotNull(e.x,e.lo,e.hi,e.max).any(::mayPause)
            is CompositeLit -> e.elts.any(::mayPause)
            is KeyValue -> mayPause(e.key)||mayPause(e.value)
            is TypeAssert -> mayPause(e.x)
            is Selector -> mayPause(e.x)
            is Conversion -> mayPause(e.x)
            is Paren -> mayPause(e.x)
            is Star -> mayPause(e.x)
            is FuncLit,is TypeExpr,is Ident,is BasicLit -> false
        }

        // Values to the left of a suspension must be evaluated *before*
        // suspension, including reads of mutable variables. Untyped Go
        // literals retain the expected type of their eventual parameter.
        private fun values(xs:List<GoExpr>,use:(List<GoExpr>)->Statements):Statements {
            fun item(i:Int,made:List<GoExpr>):Statements {
                if(i==xs.size)return use(made)
                return value(xs[i]) { v ->
                    if(xs.subList(i+1,xs.size).any(::mayPause) && v !is BasicLit && v !is TypeExpr &&
                        v !is KeyValue && !(v is Ident && v.name in listOf("true","false","nil"))) {
                        val saved=fresh()
                        listOf(define(saved,v,v.pos))+item(i+1,made+saved)
                    } else item(i+1,made+v)
                }
            }
            return item(0,emptyList())
        }

        private fun effect(x:GoExpr,next:Next):Statements {
            if(x is Call)return call(x,null,next)
            if(x is Unary && x.op=="<-")
                return call(runtime("NativeReceive",Ident("ctx"),x.x,pos=x.pos).copy(suspension=0),null,next)
            return value(x){v -> listOf(Assign(listOf(Ident("_")),"=",listOf(v),x.pos))+next()}
        }

        private fun call(x:Call,use:Use?,next:Next):Statements {
            val p=x.pos
            if(unwinding!=null && (x.fn as? Ident)?.name=="recover") {
                val e=method(unwinding,"TakeFailure",at=p)
                return use?.invoke(e) ?: (listOf(stmt(e))+next())
            }
            // A try region is emitted as an immediate function with deferred
            // handlers. Give it a child frame so that its handlers survive
            // suspension and run before the caller's continuation.
            val inlineBody=x.fn as? FuncLit
            val c=if(inlineBody!=null && !isSuspend(inlineBody.sig) && inlineBody.sig.results.size<=1) {
                val signature=inlineBody.sig.copy(params=listOf(Param("ctx",contextType))+inlineBody.sig.params)
                val fn=inlineBody.copy(sig=signature,body=machine(signature,inlineBody.body))
                x.copy(fn=fn,args=listOf(Ident("ctx"))+x.args,suspension=0)
            } else x
            return value(c.fn){fn->
                // Keep the ctx placeholder out of ordinary argument spilling.
                val params=c.args.mapIndexed {i,arg-> if (i==c.suspension) Ident("nil") else arg}
                values(params) { args ->
                    val actual=c.copy(fn=fn, args=args.mapIndexed {i,arg->if(i==c.suspension) frame else arg},suspension=-1)
                    if(c.suspension<0) {
                        if(use!=null) use(actual) else if ((fn as? Ident)?.name=="panic") listOf(stmt(actual))
                        else listOf(stmt(actual))+next()
                    } else if (use==null) {
                        listOf(stmt(actual))+resume(next(),p)
                    } else {
                        val now=fresh()
                        val received=fresh()
                        val result=define(received,runtime("FrameResult",frame,now,pos=p),p)
                        listOf(define(now,actual,p))+resume(listOf(result)+use(received),p)
                    }
                }
            }
        }

        private fun value(e:GoExpr,use:Use):Statements {
            val p=e.pos
            if (!mayPause(e) && unwinding==null) return use(e)
            return when(e) {
                is Call -> call(e,use,end)
                is Unary -> if(e.op=="<-")
                    call(runtime("NativeReceive",Ident("ctx"),e.x,pos=p).copy(suspension=0),use,end)
                    else value(e.x){ use(e.copy(x=it)) }
                is Binary -> if (e.op in listOf("&&","||") && mayPause(e.r)) {
                    val result=fresh()
                    value(e.l) { left ->
                        val set=Assign(listOf(result),"=",listOf(e.r),p)
                        val cond=if(e.op=="&&") result else Unary("!",result,p)
                        listOf(define(result,left,p))+statement(If(cond=cond,then=Block(listOf(set),p),pos=p),null){use(result)}
                    }
                } else values(listOf(e.l,e.r)){ use(e.copy(l=it[0],r=it[1])) }
                is Selector -> value(e.x){use(e.copy(x=it))}
                is CompositeLit -> values(e.elts){use(e.copy(elts=it))}
                is Index -> values(listOf(e.x)+e.indices){use(e.copy(x=it.first(),indices=it.drop(1)))}
                is Slice -> values(listOfNotNull(e.x,e.lo,e.hi,e.max)){
                    val values=it.iterator()
                    use(e.copy(x=values.next(),lo=e.lo?.let{values.next()},hi=e.hi?.let{values.next()},max=e.max?.let{values.next()}))
                }
                is TypeAssert -> value(e.x){use(e.copy(x=it))}
                is Paren -> value(e.x){use(e.copy(x=it))}
                is Star -> value(e.x){use(e.copy(x=it))}
                is KeyValue -> value(e.value){use(e.copy(value=it))}
                is Conversion -> value(e.x){use(e.copy(x=it))}
                is FuncLit,is TypeExpr,is Ident,is BasicLit -> use(e)
            }
        }
    }
}
