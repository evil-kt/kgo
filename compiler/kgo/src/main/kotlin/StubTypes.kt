// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

import go.unicode.toLower

/**
 * P-253: Go name -> Kotlin name and Go type -> Kotlin type of the native stub generator, ported from the JVM's `stubgen/NameMapper.kt` and
 * `TypeMapper.kt` (removed in P-260; docs/spec/06-go-interop.md#stub-mapping, ADR-0009). The stubs were byte-identical to the JVM generator's, and the JVM compiler reads them as
 * Kotlin source, so the character classes stay the JVM's: a `Char` of the JVM is a UTF-16 code unit, and a code point above U+FFFF is two surrogates, none of them a letter or a digit ([jvmLetter], ...).
 */

/** A method that exists for Go's own machinery (encoders call it), not for the program: a named type with only these is still an alias (P-14). */
fun isGoHook(name: String): Boolean = name.startsWith("Marshal") || name.startsWith("Unmarshal") || name == "GoString"

/** `Character.isLetter` of the UTF-16 units of [c]. */
fun jvmLetter(c: Char): Boolean = c.code < 0x10000 && c.isLetter()

fun jvmLetterOrDigit(c: Char): Boolean = c.code < 0x10000 && c.isLetterOrDigit()

fun jvmDigit(c: Char): Boolean = c.code < 0x10000 && c.isDigit()

fun jvmUpper(c: Char): Boolean = c.code < 0x10000 && c.isUpperCase()

fun jvmLower(c: Char): Boolean = c.code < 0x10000 && c.isLowerCase()

/** The UTF-16 units of [c]: 2 above U+FFFF. */
fun utf16Units(c: Char): Int = if (c.code >= 0x10000) 2 else 1

/** `String.lowercase()` of the JVM (`Locale.ROOT`): per code point, `İ` is `i̇` and a final capital sigma is `ς`. */
fun jvmLowercase(s: String): String {
    val cs = s.toCharArray()
    val sb = StringBuilder()
    for (k in cs.indices) {
        val c = cs[k]
        if (c.code == 0x130) {
            sb.append("i̇")
        } else if (c.code == 0x3A3 && k > 0 && isCased(cs[k - 1]) && (k + 1 >= cs.size || !isCased(cs[k + 1]))) {
            sb.append('ς')
        } else {
            sb.append(toLower(c))
        }
    }
    return sb.toString()
}

private fun isCased(c: Char): Boolean = jvmLetter(c) && (c.isUpperCase() || c.isLowerCase() || go.unicode.isTitle(c))

/** The Kotlin hard keywords (`NameMapper.KEYWORDS`). */
val STUB_KEYWORDS = listOf(
    "as", "break", "class", "continue", "do", "else", "false", "for", "fun", "if", "in", "interface", "is", "null", "object", "package", "return",
    "super", "this", "throw", "true", "try", "typealias", "typeof", "val", "var", "when", "while",
)

private val BUILTIN_TYPES = listOf(
    "Int", "Long", "Short", "Byte", "UInt", "ULong", "UShort", "UByte", "Float", "Double", "Boolean", "Char", "String", "Any", "Unit", "Nothing",
    "Pair", "Triple", "List", "Map", "Set", "Result", "Array", "ByteArray", "Comparable", "GoError",
)

/** The Go keywords (`GoNames.KEYWORDS`). */
private val GO_KEYWORDS = listOf(
    "break", "case", "chan", "const", "continue", "default", "defer", "else", "fallthrough", "for", "func", "go", "goto", "if", "import", "interface", "map", "package", "range",
    "return", "select", "struct", "switch", "type", "var",
)

/** A type parameter of a stub (P-26, Q404): a Go name that is a Kotlin type gets a trailing `_`. */
fun stubTypeParam(name: String): String = stubEscape(if (name in BUILTIN_TYPES) name + "_" else name)

/** A name as an identifier: a keyword or a name with a character Kotlin does not allow is written in backticks. */
fun stubEscape(name: String): String {
    var plain = name.isNotEmpty() && name !in STUB_KEYWORDS && name != "_"
    if (plain) {
        val first = name[0]
        if (!(jvmLetter(first) || first == '_')) plain = false
        for (c in name) if (!(jvmLetterOrDigit(c) || c == '_')) plain = false
    }
    return if (plain) name else "`" + name.replace("`", "_") + "`"
}

/** `ServeHTTP` -> `serveHTTP`, `URL` -> `url`, `HTTPServer` -> `httpServer`: the leading run of capitals is lowered, except its last when a lower-case letter follows. */
fun stubLowerCamel(name: String): String {
    if (name.isEmpty()) return name
    val cs = name.toCharArray()
    if (!jvmUpper(cs[0])) return name
    var run = 0
    while (run < cs.size && jvmUpper(cs[run])) run++
    val lower = if (run == cs.size) run else if (run == 1) 1 else if (jvmLetter(cs[run]) || jvmDigit(cs[run])) run - 1 else run
    val head = StringBuilder()
    val tail = StringBuilder()
    for (k in cs.indices) if (k < lower) head.append(cs[k]) else tail.append(cs[k])
    return jvmLowercase(head.toString()) + tail.toString()
}

/** A parameter name: blank (`""`, `_`) names are `p<index>`; a keyword is escaped. */
fun stubParam(name: String, index: Int): String = if (name.isEmpty() || name == "_") "p$index" else stubEscape(name)

/** The Kotlin package of a Go import path: `net/http` -> `go.net.http`. */
const val ANONYMOUS_INTERFACES = "@interfaces"

fun stubKotlinPackage(importPath: String): String =
    if (importPath == ANONYMOUS_INTERFACES) "kotlin.go.interfaces"
    else "go." + importPath.split("/").joinToString(".") { seg -> seg.split(".").joinToString(".") { part -> stubEscape(stubSanitize(part)) } }

/**
 * P-303: the names of the Kotlin package of a Go import path as a source writes them, without backticks: `gopkg.in/yaml.v3` -> `go`, `gopkg`, `in`, `yaml`, `v3`. An import whose
 * names ([ScanName.names]) are these is the import of the package as a qualifier (`import go.gopkg.in.yaml.v3 as yaml`), not of a member.
 */
fun stubKotlinNames(importPath: String): List<String> {
    val out = arrayListOf("go")
    for (seg in importPath.split("/")) for (part in seg.split(".")) out.add(stubSanitize(part))
    return out
}

/** Characters that are not allowed in an identifier become `_` (each UTF-16 unit); a leading digit gets a `_` in front. */
fun stubSanitize(part: String): String {
    val sb = StringBuilder()
    for (c in part) {
        if (jvmLetterOrDigit(c) || c == '_') sb.append(c) else if (utf16Units(c) == 2) sb.append("__") else sb.append('_')
    }
    val s = sb.toString()
    return if (s.isEmpty() || jvmDigit(s[0])) "_$s" else s
}

/** `go.net.url.URL` (a type of another package), or the bare name inside its own package. */
fun stubQualified(pkg: String, name: String, from: String?): String = if (pkg == from) stubEscape(name) else stubKotlinPackage(pkg) + "." + stubEscape(name)

/** The package name Go guesses from an import path (`ImportRegistry.defaultName`): the last element, skipping a `/vN` suffix. */
fun goDefaultPackageName(path: String): String {
    val parts = path.split("/")
    var last = parts[parts.size - 1]
    if (parts.size > 1 && isMajorVersion(last)) last = parts[parts.size - 2]
    val sb = StringBuilder()
    for (c in last) {
        if (jvmLetterOrDigit(c) || c == '_') sb.append(c) else if (utf16Units(c) == 2) sb.append("__") else sb.append('_')
    }
    val cleaned = sb.toString()
    val ident = if (cleaned.isEmpty() || jvmDigit(cleaned[0])) "_$cleaned" else cleaned
    return if (ident in GO_KEYWORDS) "${ident}_" else ident
}

/** `v[0-9]+` */
private fun isMajorVersion(s: String): Boolean {
    if (s.length < 2 || s[0] != 'v') return false
    for (k in 1 until s.length) if (s[k] < '0' || s[k] > '9') return false
    return true
}

/** A Go type with no Kotlin form: the API that mentions it is omitted with this reason, never reported as an error. */
class Unmappable(val reason: String) : Exception(reason)

/** Where a Go type is written (`stubgen.Pos`): decides nullability and the collection kind. */
const val POS_PARAM = 0
const val POS_ELEMENT = 1
const val POS_RECEIVED = 2
const val POS_RESULT = 3
const val POS_FIELD = 4

class StructuralClient(val name: String, val alias: String)

/** What the generator knows of the packages it was given: a declaration by import path and name. */
class PackageIndex(packages: List<BindPackage>, val clients: Map<String, List<StructuralClient>> = emptyMap()) {
    private val byPath = HashMap<String, BindPackage>()
    private val types = HashMap<String, BindType>()
    private val facts = HashMap<String, NativeTypeInfo>()
    private val pointerNames = HashMap<String, String>()
    private val pointerTargets = HashMap<String, String>()

    fun fact(path: String, name: String): NativeTypeInfo? = facts["$path $name"]
    fun native(path: String): Boolean = byPath[path]?.native != null
    fun pointerTarget(path: String, name: String): String? = pointerTargets["$path $name"]

    fun pointerName(path: String, name: String): String {
        val id = "$path $name"
        val old = pointerNames[id]
        if (old != null) return old
        var fresh = name + "Ptr"
        while (type(path, fresh) != null || fact(path, fresh) != null || pointerTarget(path, fresh) != null) fresh += "_"
        pointerNames[id] = fresh
        pointerTargets["$path $fresh"] = name
        return fresh
    }

    /** P-66: a type (`syscall.Signal`) to the bound interfaces it satisfies (`os.Signal`), sorted and distinct. */
    private val satisfied = HashMap<String, MutableList<String>>()
    private val equivalent = HashMap<String, MutableList<String>>()

    fun equivalents(iface: String): List<String> = equivalent[iface].orEmpty()

    init {
        for (p in packages) {
            byPath[p.path] = p
            for (f in p.native.orEmpty()) {
                val id = f.path + " " + f.name
                if (p.path == f.path || facts[id] == null) facts[id] = f
            }
            for (t in p.types) types[p.path + " " + t.name] = t
        }
        for (p in packages) for (t in p.types) {
            for (impl in t.implementedBy) satisfied.getOrPut(impl) { ArrayList() }.add(p.path + "." + t.name)
            if (p.native == null || t.kind != "interface" || t.methods.isEmpty()) continue
            for (impl in t.implements) {
                if (impl.iface.startsWith("$ANONYMOUS_INTERFACES.")) continue
                val other = type(impl.iface) ?: continue
                if (t.methods.size == other.methods.size)
                    equivalent.getOrPut(impl.iface) { arrayListOf() }.add(
                        if (p.kotlinPackage != null) stubEscape(t.name) else stubQualified(p.path, t.name, null)
                    )
            }
        }
    }

    fun interfacesSatisfiedBy(qualified: String): List<String> =
        satisfied[qualified]?.distinct()?.sortedWith { a, b -> a.compareTo(b) } ?: emptyList()

    fun pkg(path: String): BindPackage? = byPath[path]

    fun type(pkg: String, name: String): BindType? = types[pkg + " " + name]

    fun type(qualified: String): BindType? {
        val dot = qualified.lastIndexOf(".")
        return if (dot < 0) null else type(qualified.substring(0, dot), qualified.substring(dot + 1))
    }
}

/** The named types that the stubs mention without a declaration: they become opaque classes. Sorted by package and name (JVM string order). */
class OpaqueTypes {
    private val found = HashMap<String, Int>()
    private val keys = ArrayList<Pair<String, String>>()
    private val names = HashMap<String, String>()

    fun add(pkg: String, name: String, typeArgs: Int, pkgName: String) {
        val k = pkg + " " + name
        val was = found[k]
        if (was == null) {
            keys.add(Pair(pkg, name))
            found[k] = typeArgs
        } else if (typeArgs > was) {
            found[k] = typeArgs
        }
        if (pkgName.isNotEmpty()) names[pkg] = pkgName
    }

    /** The package clause name of an unbound package that the bind data of a reference carried (empty: what the import path suggests). */
    fun packageName(pkg: String): String = names[pkg] ?: ""

    fun inPackage(pkg: String): List<Pair<String, Int>> =
        keys.filter { it.first == pkg }.sortedWith { a, b -> a.second.compareTo(b.second) }.map { Pair(it.second, found[it.first + " " + it.second]!!) }

    val packages: List<String> get() = keys.map { it.first }.distinct().sortedWith { a, b -> a.compareTo(b) }
}

/**
 * Go type -> Kotlin type text (the table of plan section S5.3, `stubgen.TypeMapper`). A type of another stub package is written with its package; a Kotlin standard type is
 * written bare unless the package declares a type of the same name, then fully qualified.
 */
class TypeMapper(private val index: PackageIndex, private val pkg: String, private val shadowed: Set<String>, private val opaque: OpaqueTypes) {
    var literal: ((TypeRef) -> String)? = null
    /** The type parameters in scope: a `typeparam` reference is one of them. */
    var typeParams: Set<String> = emptySet()

    /** P-26: the type parameters that a Kotlin signature writes as their core type: a reference to one is the mapped core type. */
    var substitutions: Map<String, TypeRef> = emptyMap()

    fun std(name: String, qualifier: String = "kotlin"): String = if (name in shadowed) "$qualifier.$name" else name

    fun map(t: TypeRef, pos: Int): String {
        val k = t.kind
        if (k == "basic") return basic(t.name)
        if (k == "named") return named(t, pos)
        if (k == "typeparam") {
            val s = substitutions[t.name]
            return if (s != null) map(s, pos) else stubTypeParam(t.name)
        }
        if (k == "pointer") return pointer(t, pos)
        if (k == "slice") return slice(t, pos)
        if (k == "array") {
            if (arrayToken(t) == "!") return "${std("Array")}<${map(t.elem!!, POS_ELEMENT)}>"
            if (isByte(t.elem!!)) return std("ByteArray")
            return "${std("List", "kotlin.collections")}<${map(t.elem, POS_ELEMENT)}>"
        }
        if (k == "map") {
            if (index.native(pkg)) return "kotlin.go.GoMap<${sliceElement(t.key!!)}, ${sliceElement(t.elem!!)}>"
            val kind = if (pos == POS_FIELD) "MutableMap" else "Map"
            return "${std(kind, "kotlin.collections")}<${map(t.key!!, POS_ELEMENT)}, ${map(t.elem!!, POS_ELEMENT)}>"
        }
        if (k == "chan") {
            val name = if (t.dir == "recv") (if (conv(t.elem!!) == "val") "RecvValChan" else "RecvChan") else if (t.dir == "send") "SendChan" else "Chan"
            return nullable("${std(name)}<${map(t.elem!!, POS_ELEMENT)}>", pos)
        }
        if (k == "func") return function(t, pos)
        if (k == "interface") {
            if (t.sealed) throw Unmappable("an interface with unexported methods")
            if (t.projection.isNotEmpty() && index.native(pkg)) {
                val projected = index.type(ANONYMOUS_INTERFACES, t.projection)
                    ?: throw Unmappable("missing method set of an anonymous interface")
                val name = stubQualified(ANONYMOUS_INTERFACES, projected.name, pkg)
                return if (pos == POS_RECEIVED) name else "$name?"
            }
            if (t.methods.isEmpty() && t.embeds.isEmpty() && t.unions.isEmpty()) return "${std("Any")}?"
            throw Unmappable("an interface type written in place")
        }
        if (k == "struct") {
            if (t.sealed || t.fields.any { it.embedded }) throw Unmappable("an anonymous struct with private or embedded fields")
            if (t.fields.isEmpty()) return std("Unit")
            return literal?.invoke(t) ?: throw Unmappable("an anonymous struct type")
        }
        throw Unmappable("type kind '${t.kind}'")
    }

    /** P-160 (ADR-0048): the non-null Kotlin type of the result [t] when the stub declares it non-null, or null when [t] has no `nil` that means "absent" there. */
    fun nonNullResult(t: TypeRef): String? {
        val eligible = if (t.kind == "pointer") {
            val e = t.elem
            e != null && ((e.kind == "named" && e.pkg.isNotEmpty()) || e.kind == "slice")
        } else if (t.kind == "named") {
            t.pkg.isNotEmpty() && !isIterator(t)
        } else {
            t.kind == "func" || t.kind == "chan"
        }
        if (!eligible) return null
        if (t.kind == "func") return function(t, POS_ELEMENT)
        val m = map(t, POS_RESULT)
        return if (m.endsWith("?")) m.removeSuffix("?") else null
    }

    /** P-236: the Kotlin type of the slice result [t] with non-null elements when they can be nil in Go (an interface element), else null. */
    fun nonNullElements(t: TypeRef): String? {
        if (index.native(pkg) || t.kind != "slice") return null
        val e = t.elem ?: return null
        if (isByte(e)) return null
        if (!map(e, POS_ELEMENT).endsWith("?")) return null
        val element = nonNullResult(e) ?: return null
        return "${std("List", "kotlin.collections")}<$element>"
    }

    private fun nullable(text: String, pos: Int): String = if (pos == POS_ELEMENT || pos == POS_RECEIVED || pos == POS_PARAM) text else "$text?"

    private fun nullablePointer(text: String, pos: Int): String = if (pos == POS_ELEMENT || pos == POS_RECEIVED) text else "$text?"

    private fun basic(name: String): String {
        if (name == "bool" || name == "untyped bool") return std("Boolean")
        if (name == "string" || name == "untyped string") return std("String")
        if (name == "int" || name == "int32" || name == "untyped int" || name == "untyped rune") return std("Int")
        if (name == "int8") return std("Byte")
        if (name == "int16") return std("Short")
        if (name == "int64") return std("Long")
        if (name == "uint" || name == "uint32") return std("UInt")
        if (name == "uint8" || name == "byte") return std("UByte")
        if (name == "uint16") return std("UShort")
        if (name == "uint64" || name == "uintptr") return std("ULong")
        if (name == "float32") return std("Float")
        if (name == "float64" || name == "untyped float") return std("Double")
        if (name == "rune") return std("Char")
        if (name == "complex64") return "kotlin.go.GoComplex64"
        if (name == "complex128" || name == "untyped complex") return "kotlin.go.GoComplex128"
        if (name == "unsafe.Pointer") throw Unmappable("unsafe.Pointer has no Kotlin type")
        throw Unmappable("basic type '$name'")
    }

    private fun named(t: TypeRef, pos: Int): String {
        if (t.pkg.isEmpty()) {
            if (t.name == "error") return "${std("GoError")}?"
            if (t.name == "any") return "${std("Any")}?"
            if (t.name == "comparable") return std("Any")
            throw Unmappable("predeclared type '${t.name}'")
        }
        if (isIterator(t)) {
            val args = t.args.map { map(it, POS_ELEMENT) }
            return "${std("Sequence", "kotlin.sequences")}<${if (args.size == 2) "${std("Pair")}<${args[0]}, ${args[1]}>" else args[0]}>"
        }
        val decl = index.type(t.pkg, t.name)
        if (index.native(pkg) && index.fact(t.pkg, t.name)?.noCopy == true)
            throw Unmappable("${t.pkg}.${t.name} contains a lock or noCopy marker; use a pointer")
        if (decl == null) opaque.add(t.pkg, t.name, t.args.size, t.pkgName)
        val args = if (t.args.isEmpty()) "" else t.args.joinToString(", ", "<", ">") { map(it, POS_ELEMENT) }
        val text = stubQualified(t.pkg, t.name, pkg) + args
        val nilable = decl != null && pos != POS_RECEIVED && ((isNilable(decl) && !isEmptyInterface(decl)) || (isFuncType(decl) && pos != POS_ELEMENT))
        return if (nilable) "$text?" else text
    }

    /** A named empty interface, or an alias of one: `Any?` in Kotlin, which needs no `?` of its own (P-105). */
    private fun isEmptyInterface(decl: BindType): Boolean {
        if (decl.isEmptyInterface) return true
        if (decl.kind != "alias") return false
        val u = decl.underlying ?: return false
        if (u.kind != "named" || u.pkg.isEmpty()) return false
        val d = index.type(u.pkg, u.name) ?: return false
        return isEmptyInterface(d)
    }

    private fun isNilable(decl: BindType): Boolean {
        if (decl.kind == "interface") return true
        if (decl.kind != "alias") return false
        val u = decl.underlying ?: return false
        if (u.kind == "interface" || index.native(pkg) && u.kind == "pointer") return true
        if (u.kind != "named" || u.pkg.isEmpty()) return false
        val d = index.type(u.pkg, u.name) ?: return false
        return isNilable(d)
    }

    /** P-154: a defined Go func type or an alias of one, or of a func type. */
    private fun isFuncType(decl: BindType): Boolean {
        if (decl.kind == "named") return decl.underlying?.kind == "func"
        if (decl.kind != "alias") return false
        val u = decl.underlying ?: return false
        if (u.kind == "func") return true
        if (u.kind != "named" || u.pkg.isEmpty()) return false
        val d = index.type(u.pkg, u.name) ?: return false
        return isFuncType(d)
    }

    // Type aliases are transparent to Go, including across several
    // packages. Preserve their spelling in Kotlin but select the physical
    // pointer and the scalar carrier using the fully applied target.
    private fun underlying(t: TypeRef): TypeRef {
        if (!index.native(pkg) || t.kind != "named") return t
        var current = t
        val seen = mutableSetOf<String>()
        while (current.kind == "named" && current.pkg.isNotEmpty()) {
            val d = index.type(current.pkg, current.name) ?: break
            if (d.kind != "alias") break
            if (!seen.add(current.pkg + " " + current.name)) throw Unmappable("cyclic type alias")
            val rhs = d.underlying ?: throw Unmappable("alias without target")
            if (d.typeParams.size != current.args.size) throw Unmappable("wrong number of alias arguments")
            current = if (d.typeParams.isEmpty()) rhs
                else substituteAlias(rhs, d.typeParams.map { it.name }.zip(current.args).toMap())
        }
        return current
    }

    private fun substituteAlias(t: TypeRef, arguments: Map<String,TypeRef>): TypeRef {
        if (t.kind == "typeparam") return arguments[t.name] ?: t
        fun sub(r: TypeRef) = substituteAlias(r, arguments)
        fun params(list: List<BindParam>) = list.map { BindParam(it.name, sub(it.type)) }
        return TypeRef(t.kind, t.name, t.pkg, t.pkgName, t.args.map(::sub), t.elem?.let(::sub),
            t.key?.let(::sub), t.len, t.dir, t.variadic, params(t.params), params(t.results),
            t.fields, t.methods, t.embeds, t.unions, t.sealed, t.projection)
    }

    fun contract(t: TypeRef): String? {
        val base = underlying(t)
        if (base.projection.isNotEmpty()) return base.projection
        if (base.kind != "named" || base.args.isNotEmpty()) return null
        val d = index.type(base.pkg, base.name) ?: return null
        if (d.kind != "interface" || d.isEmptyInterface || d.underlying?.sealed == true) return null
        return base.pkg + "." + base.name
    }

    private fun pointer(t: TypeRef, pos: Int): String {
        val e = underlying(t.elem!!)
        if (index.native(pkg) && (e.kind == "basic" || e.kind == "typeparam")) {
            val target = when (e.name) {
                "int32" -> "kotlin.go.Int32Ptr"
                "uint32" -> "kotlin.go.UInt32Ptr"
                "uintptr" -> "kotlin.go.UintptrPtr"
                else -> "kotlin.Ptr<${map(e, POS_ELEMENT)}>"
            }
            return nullablePointer(target, pos)
        }
        if (index.native(pkg) && e.kind == "named" && e.pkg.isNotEmpty()) {
            val target = index.type(e.pkg, e.name)
            if (target?.kind == "provided") return nullablePointer("kotlin.Ptr<${stubEscape(e.name)}>", pos)
            if (target?.kind == "interface" || index.fact(e.pkg, e.name)?.kind == "interface")
                throw Unmappable("pointer to an interface")
            val pointer = index.pointerName(e.pkg, e.name)
            if (target == null) opaque.add(e.pkg, pointer, e.args.size, e.pkgName)
            val args = if (e.args.isEmpty()) "" else e.args.joinToString(", ", "<", ">") { map(it, POS_ELEMENT) }
            return nullablePointer(stubQualified(e.pkg, pointer, pkg) + args, pos)
        }
        if (e.kind == "basic") return map(e, POS_ELEMENT) + "?"
        if (index.native(pkg) && e.kind in setOf("slice", "map", "struct", "pointer"))
            return nullablePointer("kotlin.Ptr<${map(e, POS_RESULT)}>", pos)
        if (e.kind == "slice") return nullablePointer("${std("MutableList", "kotlin.collections")}<${map(e.elem!!, POS_ELEMENT)}>", pos)
        if (e.kind == "named") {
            if (e.pkg.isEmpty()) throw Unmappable("pointer to the predeclared type '${e.name}'")
            val decl = index.type(e.pkg, e.name)
            if (decl != null && decl.kind == "interface") throw Unmappable("pointer to an interface")
            if (decl != null && decl.kind == "alias") throw Unmappable("pointer to the alias ${e.name}")
            return nullablePointer(map(e, POS_ELEMENT).removeSuffix("?"), pos)
        }
        if (e.kind == "typeparam") return nullablePointer(map(e, POS_ELEMENT), pos)
        throw Unmappable("pointer to a ${e.kind} type")
    }

    // A native slice holds actual Go values. Use result nullability for
    // each slot (e.g. []*T), and keep scalar widths in the backing array.
    fun sliceElement(element: TypeRef): String {
        val raw = underlying(element)
        val e = if (raw.kind == "basic" && raw.name in setOf("int32", "uint32", "uintptr")) raw else element
        return when {
            e.kind == "named" && index.type(e.pkg, e.name) == null &&
                index.fact(e.pkg, e.name)?.kind in setOf("interface", "func") ->
                map(e, POS_RESULT).removeSuffix("?") + "?"
            e.kind != "basic" -> map(e, POS_RESULT)
            e.name == "int32" -> "kotlin.go.GoInt32"
            e.name == "uint32" -> "kotlin.go.GoUInt32"
            e.name == "uintptr" -> "kotlin.go.GoUintptr"
            else -> basic(e.name)
        }
    }

    private fun slice(t: TypeRef, pos: Int): String {
        if (index.native(pkg)) return "kotlin.go.GoSlice<${sliceElement(t.elem!!)}>"
        if (isByte(t.elem!!)) return std("ByteArray")
        val kind = if (pos == POS_FIELD) "MutableList" else "List"
        return "${std(kind, "kotlin.collections")}<${map(t.elem, POS_ELEMENT)}>"
    }

    /**
     * Compatibility overloads for existing Kotlin arrays. The second item
     * describes only input adaptation. A returned slice always has the new
     * projection. Nested reference arrays need an outer array of headers.
     */
    fun arrayInput(type: TypeRef): Pair<String, String>? {
        val t = if (type.kind == "typeparam") substitutions[type.name] ?: return null else type
        if (!index.native(pkg) || t.kind != "slice" || conv(t).isNotEmpty()) return null
        val e = t.elem!!
        if (isByte(e)) return std("ByteArray") to "bytes"
        if (e.kind == "basic" && e.name in setOf("int", "int8", "int16", "int64", "uint", "uint16", "uint64", "float32", "float64", "bool", "rune"))
            return std(basic(e.name).substringAfterLast('.') + "Array") to ""
        if (e.kind == "slice") {
            val inner = arrayInput(e) ?: return null
            val conversion = when (inner.second) {
                "bytes" -> "byteSlices"
                "slice" -> "sliceRows"
                "" -> "slice"
                else -> return null
            }
            return "${std("Array")}<${inner.first}>" to conversion
        }
        return "${std("Array")}<${sliceElement(e)}>" to "slice"
    }

    /** P-47: `bytes[N]` for `[N]byte`, `arr[N]` for an array of a primitive type that Kotlin has as it is, else `!`. */
    private fun arrayToken(t: TypeRef): String {
        val e = t.elem!!
        val n = t.len ?: return "!"
        if (isByte(e)) return "bytes[$n]"
        if (e.kind == "basic" && conv(e).isEmpty()) return "arr[$n]"
        return "!"
    }

    fun isByte(t: TypeRef): Boolean = t.kind == "basic" && (t.name == "uint8" || t.name == "byte")

    /** `func(A, B) R` is `(A, B) -> R`; a Go result list of 2 or 3 is a `Pair` / `Triple`. */
    private fun function(t: TypeRef, pos: Int): String {
        val params = t.params.joinToString(", ") { map(it.type, POS_RECEIVED) }
        val ret = tuple(t.results.map { map(it.type, POS_RESULT) })
        val text = "($params) -> $ret"
        return if (pos == POS_PARAM || pos == POS_ELEMENT || pos == POS_RECEIVED) text else "($text)?"
    }

    /** The Kotlin return type for [values]: `Unit`, the type, a `Pair` or a `Triple`. */
    fun tuple(values: List<String>): String {
        if (values.size == 0) return std("Unit")
        if (values.size == 1) return values[0]
        if (values.size == 2) return "${std("Pair")}<${values.joinToString(", ")}>"
        if (values.size == 3) return "${std("Triple")}<${values.joinToString(", ")}>"
        throw Unmappable("${values.size} results (Kotlin has Pair and Triple)")
    }

    /** How the Kotlin form of the Go type [t] differs from the Go type (S5-07, the `params` / `returns` of `@GoName`); see `TypeMapper.conv`. */
    fun conv(t: TypeRef): String {
        val k = t.kind
        if (k == "basic") {
            val n = t.name
            if (n == "int32" || n == "uint32" || n == "uintptr") return n
            if (n in PLAIN_BASICS) return ""
            return "!"
        }
        if (k == "named") return namedConv(t)
        if (k == "pointer") {
            val e = t.elem!!
            if (e.kind == "named" && e.pkg.isNotEmpty() && e.args.isEmpty()) {
                val d = index.type(e.pkg, e.name)
                return if (index.native(pkg) || d == null || d.kind == "struct") "" else "!"
            }
            if (e.kind == "named" && e.pkg.isNotEmpty() && isGenericStruct(e) && plainArguments(e)) return ""
            if (e.kind == "basic") {
                if (index.native(pkg)) return ""
                val c = conv(e)
                return if (c.isEmpty()) "" else "!*" + e.name
            }
            if (e.kind == "slice" || index.native(pkg) && e.kind in setOf("map", "struct", "pointer")) return if (conv(e).isEmpty()) "" else "!"
            if (e.kind == "typeparam") return ""
            return "!"
        }
        if (k == "slice") {
            val e = underlying(t.elem!!)
            if (index.native(pkg)) {
                if (e.kind == "basic" && e.name in setOf("int32", "uint32", "uintptr")) return ""
                // A slice is passed by header. Its elements must already have
                // their native layout, including slices nested in other types.
                return if (conv(e).isEmpty()) "" else "!"
            }
            if (isByte(e)) return "bytes"
            if (e.kind == "slice" && isByte(e.elem!!)) return "bytes2"
            val c = conv(e)
            if (c.isEmpty()) return ""
            if (c == "val") return "vals"
            return "!"
        }
        if (k == "map") {
            fun stored(x: TypeRef) = conv(x).isEmpty() ||
                index.native(pkg) && x.kind == "basic" && x.name in setOf("int32", "uint32", "uintptr")
            return if (stored(t.key!!) && stored(t.elem!!)) "" else "!"
        }
        if (k == "chan") return if (conv(t.elem!!).isEmpty() || (t.dir == "recv" && conv(t.elem) == "val")) "" else "!"
        if (k == "func") return funcConv(t)
        if (k == "array") return arrayToken(t)
        if (k == "typeparam") {
            val s = substitutions[t.name]
            return if (s != null) conv(s) else ""
        }
        if (k == "interface" || k == "struct") return ""
        return "!"
    }

    /** A Go function type: `""` when Kotlin's function type is the same Go type, `fn:<params>><result>` (P-65) when a lambda needs a wrapper, else `!`. */
    private fun funcConv(t: TypeRef): String {
        if (t.results.size > 3 || t.variadic) return "!"
        val ps = t.params.map { conv(it.type) }
        val rs = t.results.map { conv(it.type) }
        if (t.results.size < 2 && ps.all { it.isEmpty() } && rs.all { it.isEmpty() }) return ""
        val supported = if (index.native(pkg)) setOf("", "error", "int32", "uint32", "uintptr")
            else setOf("", "error", "bytes", "val")
        if (ps.any { it !in supported } || rs.any { it !in supported && it != "vals" }) return "!"
        return "fn:" + ps.joinToString(";") + ">" + rs.joinToString(";")
    }

    /**
     * P-287: the `fn:` conversion of the defined Go func type [decl] that the stub writes as a `typealias` of its Kotlin function type although a lambda needs the wrapper of P-65
     * (an `error` parameter or result: `fs.WalkDirFunc` is `(String, DirEntry, GoError?) -> GoError?`): not generic, not variadic, no methods but Go-side hooks, at most one
     * result, and `error` the only conversion. P-314: also the results `(T, error)` with a `T` without a conversion (`jwt.Keyfunc`, `func(*Token) (any, error)`): the token's
     * result part is `;thrown` (`fn:>;thrown`), Kotlin's function type is `(Token?) -> Any?` ([thrownFunction]) and the `error` is the exception it throws. Null for any other
     * type, also for a func type that needs no conversion (the plain alias of P-14); a func type with three results, an `error` among several results that is not the last,
     * a converted `T`, or a `[]byte` / struct-by-value parameter stays a class that can be called.
     */
    fun funcAliasConv(decl: BindType): String? {
        val u = decl.underlying ?: return null
        if (decl.kind != "named" || u.kind != "func" || decl.typeParams.isNotEmpty() || u.variadic || u.results.size > 2 || !decl.methods.all { isGoHook(it.name) }) return null
        // P-304 (GK-112): a signature that names an unexported Go type (`type Opt func(*clientConfig) error`) stays the class of v0.7.1: no lambda can be written for it outside its
        // package (the wrapper would name `*clientConfig`), and a value that Go made goes back to Go as it is, an opaque value
        if (namesUnexported(u)) return null
        val c = funcConv(u)
        if (!c.startsWith("fn:")) return null
        val params = c.removePrefix("fn:").substringBefore(">").split(";")
        val results = c.substringAfter(">").split(";")
        if (!params.all { it == "" || it == "error" }) return null
        if (results.size == 1) return if (results[0] == "" || results[0] == "error") c else null
        // P-314: `(T, error)` (`jwt.Keyfunc`): a value without a conversion and the `error` last; Kotlin's function returns the `T` and throws for the error (the token `thrown`)
        if (results[0] == "" && results[1] == "error") return c.substringBefore(">") + ">;thrown"
        return null
    }

    /**
     * P-314: the Kotlin function type of the alias of the named Go func type [decl] whose results are `(T, error)` ([funcAliasConv] ends with `;thrown`): `(Token?) -> Any?` for
     * `func(*Token) (any, error)`, the `error` is what the function throws, not a value of a `Pair`. Null for any other type (its alias is [map] of the underlying type).
     */
    fun thrownFunction(decl: BindType): String? {
        if (funcAliasConv(decl)?.endsWith(";thrown") != true) return null
        val u = decl.underlying!!
        val params = u.params.joinToString(", ") { map(it.type, POS_RECEIVED) }
        return "($params) -> ${map(u.results[0].type, POS_RESULT)}"
    }

    /**
     * P-304: [t] names a Go type that is not exported (`*clientConfig`), anywhere in it: an element, a key, a type argument, a parameter or result of a func type, a field or a method
     * (or its name) of a struct or interface literal. Go code outside the type's package cannot write such a type.
     */
    fun namesUnexported(t: TypeRef): Boolean {
        if (t.kind == "named" && t.pkg.isNotEmpty() && !isExportedName(t.name)) return true
        if (t.kind == "struct" && t.fields.any { (!it.embedded && !isExportedName(it.name)) || namesUnexported(it.type) }) return true
        if (t.kind == "interface" && t.methods.any { m -> !isExportedName(m.name) || m.params.any { namesUnexported(it.type) } || m.results.any { namesUnexported(it.type) } }) return true
        if (t.elem != null && namesUnexported(t.elem)) return true
        if (t.key != null && namesUnexported(t.key)) return true
        return t.args.any { namesUnexported(it) } || t.params.any { namesUnexported(it.type) } || t.results.any { namesUnexported(it.type) } || t.embeds.any { namesUnexported(it) }
    }

    /** Go's rule of an exported identifier: its first letter is an upper-case letter (`token.IsExported`). */
    private fun isExportedName(name: String): Boolean = name.isNotEmpty() && go.unicode.isUpper(name.first())

    /** `iter.Seq[V]` and `iter.Seq2[K, V]` (P-80). */
    fun isIterator(t: TypeRef): Boolean = t.pkg == "iter" && ((t.name == "Seq" && t.args.size == 1) || (t.name == "Seq2" && t.args.size == 2))

    private fun namedConv(t: TypeRef): String {
        if (t.pkg.isEmpty()) return if (t.name == "error") "error" else ""
        if (isIterator(t)) {
            if (t.name == "Seq" && conv(t.args[0]) == "val") return "seqvals"
            if (t.name == "Seq" && conv(t.args[0]) == "bytes") return "seqbytes"
            if (t.args.any { conv(it).isNotEmpty() }) return "!"
            if (t.name == "Seq2") return "seq2"
            return ""
        }
        if (index.native(pkg) && index.type(t.pkg, t.name)?.kind == "alias")
            return conv(underlying(t))
        if (t.args.isNotEmpty()) {
            if (!plainArguments(t)) return "!"
            val d = index.type(t.pkg, t.name) ?: return "!"
            if (d.kind == "struct") return if (index.native(pkg)) "" else "val"
            if (d.kind == "interface") return ""
            // Native defined types already have their named Go carrier.
            // This covers both slices of a defined generic type and a
            // named callback passed alongside a generic slice result.
            if (index.native(pkg) && d.kind == "named") return ""
            return "!"
        }
        val decl = index.type(t.pkg, t.name) ?: return if (index.native(pkg) && index.fact(t.pkg,t.name) != null) "" else "!?${t.pkg}.${t.name}"
        if (decl.kind == "struct") return if (index.native(pkg)) "" else "val"
        // P-287: a defined func type that the stub writes as the alias of its Kotlin function type although a lambda needs a wrapper (`fs.WalkDirFunc`)
        val aliased = if (index.native(pkg)) null else funcAliasConv(decl)
        if (aliased != null) return aliased
        if (decl.kind == "alias") {
            val u = decl.underlying ?: return "!"
            return conv(u)
        }
        return ""
    }

    private fun isGenericStruct(t: TypeRef): Boolean = t.args.isNotEmpty() && index.type(t.pkg, t.name)?.kind == "struct"

    /** P-108: the type arguments of the instance [t] of a generic Go type are ones whose Kotlin type is the same Go type as the argument. */
    private fun plainArguments(t: TypeRef): Boolean {
        for (a in t.args) {
            val ok = if (a.kind == "typeparam") {
                true
            } else if (a.kind == "slice" || a.kind == "basic") {
                conv(a).isEmpty()
            } else if (a.kind == "pointer") {
                val e = a.elem
                e != null && e.kind == "named" && e.args.isEmpty() && e.pkg.isNotEmpty() && conv(a).isEmpty()
            } else if (a.kind == "named") {
                a.args.isEmpty() && (a.pkg.isEmpty() || (index.type(a.pkg, a.name)?.kind?.let { it != "struct" || index.native(pkg) } ?: false)) && conv(a).isEmpty()
            } else {
                false
            }
            if (!ok) return false
        }
        return true
    }

    /** `Result<R>` for the `fResult` twin of a function that can fail. */
    fun resultOf(value: String): String = "${std("Result")}<$value>"

    fun unit(): String = std("Unit")

    fun goError(): String = std("GoError")
}

private val PLAIN_BASICS = listOf(
    "int", "int8", "int16", "int64", "uint", "uint8", "byte", "uint16", "uint64", "float32", "float64", "rune", "bool", "string", "untyped int", "untyped rune", "untyped float",
    "untyped string", "untyped bool", "complex64", "complex128",
)
