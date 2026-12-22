package kgo

import gokotlin.goast.*

/**
 * Bound the syntax depth of a straight-line coroutine before encoding.
 * Splitting at the midpoint makes the continuation for the second half a
 * sibling of the first one, rather than nesting the rest of the function
 * inside every resume callback. The neutral protocol keeps its depth limit.
 *
 * A Kotlin binding needed on both sides has one typed storage location.
 * Its initializer must execute at the original point, even when it throws
 * or suspends. Never lift a declaration across a use of an outer binding
 * of the same name. For inferred multi-result Go calls, split outside the
 * live range if a declaration type isn't available.
 */
internal data class StateSections(
    val shared: List<GoStmt>,
    val before: List<GoStmt>,
    val after: List<GoStmt>,
) {
    companion object {
        const val LEAF_SIZE = 32

        private data class Local(val names: List<String>, val type: GoType?, val init: List<GoExpr>)

        private fun local(s: GoStmt): Local? = when {
            s is VarStmt -> Local(listOf(s.name) + s.more, s.type, listOfNotNull(s.init))
            s is Assign && s.op == ":=" -> {
                val names = s.lhs.filterIsInstance<Ident>().map { it.name }.filter { it != "_" }
                val type = s.bindingType ?: (s.rhs.singleOrNull() as? FuncLit)?.let { GoType.Func(it.sig) }
                Local(names, type, s.rhs)
            }
            else -> null
        }

        fun split(code: List<GoStmt>): StateSections? {
            val locals = code.map(::local)
            val last = HashMap<String, Int>()
            val fixed = BooleanArray(code.size)
            for ((i, s) in code.withIndex()) {
                val binding = locals[i]
                if (binding != null) {
                    val reads = ScopeNames.of(binding.init)
                    fixed[i] = binding.type == null || binding.names.any { it in last || it in reads }
                }
                for (name in ScopeNames.of(listOf(s))) last[name] = i
            }
            // Exclude every cut that would have to move an untyped or
            // shadowing declaration. An unused binding can stay in place.
            val ends = IntArray(code.size) { i -> locals[i]?.names?.maxOfOrNull { last[it] ?: i } ?: i }
            var cut = 0
            var blocked = 0
            for (i in 1 until code.size) {
                if (fixed[i - 1]) blocked = maxOf(blocked, ends[i - 1])
                if (i > blocked && kotlin.math.abs(i * 2 - code.size) < kotlin.math.abs(cut * 2 - code.size)) cut = i
            }
            if (cut == 0) return null
            val shared = ArrayList<GoStmt>()
            val before = ArrayList<GoStmt>()
            for (i in 0 until cut) {
                val s = code[i]
                val binding = locals[i]
                if (binding == null || ends[i] < cut) {
                    before += s
                    continue
                }
                check(!fixed[i])
                shared += VarStmt(binding.names.first(), checkNotNull(binding.type), pos = s.pos,
                    more = binding.names.drop(1))
                when (s) {
                    is Assign -> before += s.copy(op = "=", bindingType = null)
                    is VarStmt -> if (s.init != null) {
                        before += Assign(listOf(Ident(s.name)), "=", listOf(s.init), s.pos)
                    }
                    else -> error("Unknown local declaration")
                }
            }
            return StateSections(shared, before, code.subList(cut, code.size))
        }
    }
}
