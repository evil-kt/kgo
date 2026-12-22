"""Small reproducible values for the common API probes.

Both compilers see the same Kotlin wrappers, argument construction and
observations. These tests use the common reflection API only.
"""
import re
from dataclasses import dataclass

from sample_coroutines import continuation, suspension

SCALARS = {"Byte", "Short", "Int", "Long", "UByte", "UShort", "UInt", "ULong",
           "Float", "Double", "Char", "Boolean"}
ARRAYS = {s + "Array" for s in SCALARS}
RANGES = {"Int", "Long", "UInt", "ULong", "Char", "CodePoint"}
MUTABLE = {"MutableList", "MutableSet", "MutableMap", "ArrayDeque", "MutableCollection", "ArrayList",
           "LinkedHashMap", "HashMap", "HashSet", "LinkedHashSet", "StringBuilder", "Array"} | ARRAYS
CONTAINERS = {
    "List", "Set", "ArrayList", "Collection", "MutableList", "MutableCollection", "MutableSet", "ArrayDeque",
    "Map", "MutableMap", "HashMap", "LinkedHashMap", "LinkedHashSet", "HashSet", "Pair", "Triple",
    "IndexedValue", "Map.Entry", "Map.MutableEntry", "Result", "EnumEntries",
}
TEXT = {"String", "StringBuilder", "CharSequence", "Duration", "DurationUnit", "Instant", "Uuid", "CodePoint",
        "KotlinVersion", "CharCategory", "CharDirectionality", "RegexOption", "Regex", "MatchGroup", "Unit",
        "AnnotationRetention", "AnnotationTarget", "DeprecationLevel", "LazyThreadSafetyMode", "KVariance",
        "Base64.PaddingOption", "TestKind", "Any"}
EXCEPTIONS = {"Error", "Throwable", "Exception", "AssertionError", "NotImplementedError",
              "OutOfMemoryError", "NoWhenBranchMatchedException", "UninitializedPropertyAccessException"}
INDEX = {"index": 1, "fromIndex": 0, "toIndex": 3, "startIndex": 0, "endIndex": 3, "start": 0, "end": 3,
         "endExclusive": 3, "destinationOffset": 0, "offset": 0, "length": 2, "radix": 10, "size": 3,
         "capacity": 4, "initialCapacity": 4, "newSize": 3, "step": 2, "limit": 2, "count": 2,
         "bitCount": 3, "n": 2, "newLength": 3, "prefixLength": 1, "decimals": 2, "seed": 42,
         "from": 0, "until": 3, "minimumValue": 0, "maximumValue": 3, "fromOffset": 0, "toOffset": 3}


class Skip(ValueError):
    """A declaration without a deterministic representative input or observation."""


def split_top(text):
    parts = []
    depth = start = 0
    for i, token in enumerate(text):
        if token in "(<":
            depth += 1
        elif token in ")>" and (i == 0 or text[i - 1] != "-"):
            depth -= 1
        elif token == "," and depth == 0:
            parts.append(text[start:i].strip())
            start = i + 1
    if text[start:].strip():
        parts.append(text[start:].strip())
    return parts


def base(t):
    return t.partition("<")[0].rstrip("?")


def clean(t):
    return re.sub(r"(?<!\w)(?:out|in)\s+", "", t).strip()


def parts(t):
    t = t.removesuffix("?")
    return split_top(t[t.index("<") + 1:-1]) if "<" in t else []


def scalar(t, i):
    if t == "Boolean":
        return "true" if i % 2 else "false"
    if t == "Char":
        return "'" + "dabcd"[i % 5] + "'"
    if t in ("String", "CharSequence"):
        return '"' + "dabcd"[i % 5] + '"'
    if t == "CodePoint":
        return f"CodePoint({97 + i})"
    if t in SCALARS:
        suffix = {"Float": ".0f", "Double": ".0", "Long": "L", "ULong": "uL", "UInt": "u",
                  "UByte": "u.toUByte()", "UShort": "u.toUShort()", "Byte": ".toByte()", "Short": ".toShort()"}
        return str(i) + suffix.get(t, "")
    raise Skip("value:" + t)


def sequence_values(t, ordered=False):
    values = [1, 1, 2, 3] if ordered else [3, 1, 2, 1]
    return ", ".join(value(t, i=i, nested=True) for i in values)


def numeric(expr, t):
    t = t.rstrip("?")
    if t == "CoroutineContext.Element":
        return "(if (" + expr + ".key == SampleContext.Key) 3 else 0)"
    if t == "MatchResult":
        return expr + ".value.length"
    if t == "Int":
        return expr
    if t == "Char":
        return expr + ".code"
    if t == "Boolean":
        return "(if (" + expr + ") 1 else 0)"
    if t in SCALARS:
        return expr + ".toInt()"
    return expr + ".toString().length"


def function(t):
    actions = {
        "MutableList<Int>.() -> Unit": "{ add(7); add(9) }",
        "MutableSet<Int>.() -> Unit": "{ add(7); add(7); add(9) }",
        "MutableMap<String, Int>.() -> Unit": '{ put("a", 7); put("b", 9) }',
        "StringBuilder.() -> Unit": '{ append("sample") }',
        "Int.() -> Int": "{ this + 7 }",
        "Int.() -> Unit": "{ check(this > 0) }",
        "suspend SequenceScope<Int>.() -> Unit": "{ yield(2); yieldAll(listOf(4, 6)) }",
        "suspend DeepRecursiveScope<Int, Int>.(Int) -> Int":
            "{ n -> if (n == 0) 0 else 1 + callRecursive(n - 1) }",
        "HexFormat.Builder.() -> Unit": "{ upperCase = true }",
        "HexFormat.BytesHexFormat.Builder.() -> Unit": '{ bytePrefix = "@" }',
        "HexFormat.NumberHexFormat.Builder.() -> Unit": '{ prefix = "0x" }',
        "() -> Iterator<Int>": "{ listOf(2, 1).iterator() }",
        "() -> Array<Int>": "{ arrayOf(7) }",
        "() -> Map<String, Int>": '{ mapOf("x" to 2) }',
    }
    if t in actions:
        return actions[t]
    if t.startswith("context(") and t.endswith("() -> Int"):
        return "{ 31 }"
    if t.startswith("((") and t.endswith(")?"):
        t = t[1:-2]
    if ") -> " not in t or not t.startswith("("):
        raise Skip("callback:" + t)
    signature, result = t.split(") -> ", 1)
    args = [v.partition(": ")[2] or v for v in split_top(signature[1:])]
    names = ["p" + str(i) for i in range(len(args))]
    sources = [numeric(v, ty) for v, ty in zip(names, args) if not ty.endswith("?") and "->" not in ty]
    number = "(" + " + ".join(sources) + ")" if sources else "2"
    if result == "Boolean":
        body = number + " % 2 == 1"
    elif result in ("Int", "Int?", "Any?", "Any", "Comparable<*>?"):
        body = number + " + 1"
    elif result in ("String", "String?", "CharSequence"):
        body = number + ".toString()"
    elif result == "Pair<String, Int>":
        body = "Pair(" + number + ".toString(), " + number + ")"
    elif result == "Unit":
        body = "Unit"
    elif result == "Char":
        body = "'x'"
    elif result in SCALARS:
        body = number + ".to" + result + "()"
    elif result in ("Iterable<Int>", "Sequence<Int>", "List<Int>"):
        body = ("sequenceOf" if result.startswith("Sequence") else "listOf") + "(" + number + ", 2)"
    else:
        raise Skip("callback-result:" + result)
    return "{ " + (", ".join(names) + " -> " if names else "") + body + " }"


def specialized(site, ty, label):
    row, name = site.api, site.api.name
    raw = clean(ty)
    key = base(raw)
    if raw in ("ClosedRange<Float>", "ClosedRange<Double>", "OpenEndRange<Double>"):
        if raw == "ClosedRange<Float>":
            return "1.0f..4.0f"
        return "1.0..<4.0" if key == "OpenEndRange" else "1.0..4.0"
    if key in ("KProperty0", "KMutableProperty0", "KCallable"):
        return "::sampleProperty"
    if key in ("KProperty1", "KMutableProperty1"):
        return "Int::sampleExtension"
    # The JVM's text for a concrete KType depends on the presence
    # of kotlin-reflect. A star has the same public spelling on both.
    if key == "KTypeProjection" and name == "toString":
        return "KTypeProjection.STAR"
    if key == "KTypeParameter":
        return "SampleParameter().argument<String>()"
    if key == "StackTraceRecoverable":
        return "CopyableProblem()"
    if key in {kind + "Iterator" for kind in SCALARS}:
        primitive = key.removesuffix("Iterator")
        return value(primitive + "Array") + ".iterator()"
    if key == "Long" and name == "fromBits":
        return "0x3ff8000000000000L"
    if key == "Int" and name == "fromBits":
        return "0x3fc00000"
    if name == "generateSequence":
        if raw == "() -> Int?":
            return "{ if (counter < 4) ++counter else null }"
        if raw == "(Int) -> Int?":
            return "{ n -> if (n < 6) n + 1 else null }"
    if name == "ifEmpty" and not label:
        if raw == "Array<Int>":
            return "emptyArray<Int>()"
        if raw == "Map<String, Int>":
            return "emptyMap<String, Int>()"
    if key == "HexFormat.Builder" or key.endswith("HexFormat.Builder"):
        return "this"
    if key == "AutoCloseable":
        return "AutoCloseable { closed++ }"
    if name == "AutoCloseable":
        return "{ closed++ }"
    if key == "TimeSource.Monotonic.ValueTimeMark" or (key == "ComparableTimeMark" and row.owner.endswith("ValueTimeMark")):
        return "originMark"
    if name == "get" and key == "String" and row.owner.startswith("Match"):
        return '"letter"'
    if key in {"Abstract" + prefix + shape for prefix in ("", "Mutable")
               for shape in ("Collection", "Set", "List", "Map")}:
        return "Sample" + key.removeprefix("Abstract") + "()"
    if raw in {"OpenEndRange<Byte>", "ClosedRange<Byte>", "OpenEndRange<Short>", "ClosedRange<Short>"}:
        return "Sample" + ("Open" if key == "OpenEndRange" else "Closed") + parts(raw)[0] + "()"
    if raw == "ClosedFloatingPointRange<Int>":
        return "SampleFloatBounds()"
    if name == "component5" and not label:
        if key == "List":
            return "listOf(3, 1, 2, 1, 4)"
        if key == "Array":
            return "arrayOf(3, 1, 2, 1, 4)"
        if key in ARRAYS:
            return key + "(5) { " + scalar(key.removesuffix("Array"), 2) + " }"
    if key == "IntRange" and label:
        return "1..2"
    if row.owner == "Base64" and name.startswith("decode"):
        if label == "source":
            return '"QUJD"' + (".encodeToByteArray()" if key == "ByteArray" else "")
        if label == "endIndex":
            return "4"
    if row.owner == "Uuid.Companion":
        if "parse" in name.lower() and raw == "String":
            text = "01234567-89ab-4def-a123-456789abcdef"
            return '"' + (text.replace("-", "") if "Hex" in name and "Dash" not in name else text) + '"'
        if raw in ("ByteArray", "UByteArray"):
            return raw + "(16) { it.to" + raw.removesuffix("Array") + "() }"
    if row.owner == "Instant.Companion" and name.startswith("parse"):
        return '"2024-02-29T11:45:06.123Z"'
    if row.owner == "Duration.Companion" and name.startswith("parse"):
        return '"PT1.25S"' if "Iso" in name else '"1.25s"'
    if key == "CodePoint" and name.startswith("toSurrogate"):
        return "CodePoint(0x1f642)"
    if key == "Char" and label in ("highSurrogate", "high"):
        return "0xD83D.toChar()"
    if key == "Char" and label in ("lowSurrogate", "low"):
        return "0xDE42.toChar()"
    if key == "Char" and name.startswith("digitTo"):
        return "'5'"
    if key == "String" and "hexTo" in name:
        return '"2B"'
    if key == "String" and name.startswith("toBoolean"):
        return '"true"'
    if key == "MatchResult.Destructured":
        return 'Regex("(a)(b)(c)(d)(e)(f)(g)(h)(i)(j)").find("abcdefghij")!!.destructured'
    if "Exception" in name or name.endswith("Error") or name in {"Throwable", "Exception"}:
        if raw == "Throwable?":
            return "null"
    return value(ty, index=label, name=name, ordered=name.startswith("binarySearch"))


def value(t, *, index="", i=2, nested=False, ordered=False, name=""):
    t = clean(t)
    if "->" in t:
        return function(t)
    inner = t.rstrip("?")
    if inner in SCALARS and not nested:
        i = INDEX.get(index, i)
    if inner in SCALARS or inner == "CodePoint" or nested and inner in ("String", "CharSequence"):
        return scalar(inner, i)
    if inner in ("String", "CharSequence"):
        if index in {"prefix", "postfix", "delimiter", "separator", "suffix", "truncated"}:
            return '"|"'
        if index and index not in ("value", "string"):
            return '"a"'
        if "Hex" in name or "hex" in name:
            return '"AB12"'
        if name.startswith(("to", "parse")) and name not in {"toList", "toSet", "toCharArray", "toMutableList"}:
            return '"123"'
        return '"cab1"'
    if inner in ARRAYS:
        ty = inner.removesuffix("Array")
        return ty.lower() + "ArrayOf(" + sequence_values(ty, ordered) + ")"
    fixed = {
        "AbstractIterator<Int>": "SampleIterator()", "IndexedValue<Int>": "IndexedValue(3, 8)",
        "String.Companion": "String", "Double.Companion": "Double", "Float.Companion": "Float",
        "Comparable<Int>": "3", "LazyThreadSafetyMode": "LazyThreadSafetyMode.SYNCHRONIZED",
        "Lazy<Int>": "lazy { 17 }", "Base64.PaddingOption": "Base64.PaddingOption.ABSENT",
        "DeepRecursiveFunction<Int, Int>": "DeepRecursiveFunction<Int, Int> { v -> v + 5 }",
        "CharCategory": "CharCategory.LOWERCASE_LETTER",
        "MatchGroup": 'Regex("(a)(b)").find("ab")!!.groups[1]!!',
        "MatchGroupCollection": 'Regex("(?<letter>a)(b)").find("ab")!!.groups',
        "MatchNamedGroupCollection": 'Regex("(?<letter>a)(b)").find("ab")!!.groups as MatchNamedGroupCollection',
        "ReadOnlyProperty<Int, Int>": "ReadOnlyProperty { self, _ -> self + 1 }",
        "ReadWriteProperty<Int, Int>": "SampleProperty()",
        "ObservableProperty<Int>": "SampleObservable()",
        "PropertyDelegateProvider<Int, Int>": "PropertyDelegateProvider<Int, Int> { ref, _ -> ref + 3 }",
        "Clock": "TestTimeSource().asClock(Instant.fromEpochMilliseconds(1234))",
        "TimeSource": "TestTimeSource()", "TimeSource.WithComparableMarks": "TestTimeSource()",
        "TimeSource.Monotonic": "TimeSource.Monotonic", "AbstractLongTimeSource": "TestTimeSource()",
        "TimedValue<Int>": "TimedValue(4, 2.toDuration(DurationUnit.SECONDS))",
        "KTypeProjection": "KTypeProjection.invariant(typeOf<String>())", "KVariance": "KVariance.OUT",
        "Enum<TestKind>": "TestKind.TEST", "KClass<Int>": "Int::class",
        "KProperty<*>": "::a", "TestTimeSource": "TestTimeSource()",
        "TimeMark": "sampleMark", "ComparableTimeMark": "sampleMark",
        "CodePointIndexedIterator": '"cab1".codePointIterator(1)',
        "CodePointSequence": '"cab1".asCodePointSequence()',
        "CoroutineContext": "SampleContext()", "CoroutineContext.Element": "SampleContext()",
        "CoroutineContext.Key<SampleContext>": "SampleContext.Key",
        "EmptyCoroutineContext": "EmptyCoroutineContext",
        "Unit": "Unit", "Any": '"sample"', "Random": "Random(326)", "IntRange": "1..4",
        "LongRange": "1L..4L", "UIntRange": "1u..4u", "ULongRange": "1uL..4uL", "CharRange": "'a'..'d'",
        "CodePointRange": "CodePoint(97)..CodePoint(100)", "HexFormat": "HexFormat.Default",
        "HexFormat.BytesHexFormat": "HexFormat.Default.bytes", "HexFormat.NumberHexFormat": "HexFormat.Default.number",
        "Regex": 'Regex("(a)(b)")', "RegexOption": "RegexOption.IGNORE_CASE", "StringBuilder": 'StringBuilder("cab1")',
        "Appendable": 'StringBuilder("cab1")', "Throwable": 'IllegalStateException("sample")',
        "Exception": 'IllegalArgumentException("sample")', "Number": "2", "DurationUnit": "DurationUnit.MILLISECONDS",
        "Duration": "1250.toDuration(DurationUnit.MILLISECONDS)", "Instant": "Instant.fromEpochMilliseconds(1250)",
        "Uuid": 'Uuid.parse("01234567-89ab-4def-a123-456789abcdef")', "Base64": "Base64.Default",
        "KotlinVersion": "KotlinVersion(2, 5, 0)", "Result<Int>": "Result.success(2)", "AtomicInt": "AtomicInt(2)",
        "AtomicLong": "AtomicLong(2L)", "AtomicBoolean": "AtomicBoolean(true)", "AtomicReference<Int>": "AtomicReference(2)",
        "AtomicIntArray": "AtomicIntArray(4) { it + 1 }", "AtomicLongArray": "AtomicLongArray(4) { it.toLong() + 1L }",
        "AtomicArray<Int>": "AtomicArray(4) { it + 1 }", "Grouping<Int, String>": "listOf(3, 1, 2, 1).groupingBy { it.toString() }",
        "MatchResult": 'Regex("(a)(b)").find("ab")!!', "MatchResult.Destructured": 'Regex("(a)(b)").find("ab")!!.destructured',
        "KClass<*>": "String::class", "KType": "typeOf<String>()", "ClosedCallRange": "ClosedCallRange()",
        "OpenCallRange": "OpenCallRange()", "TestKind": "TestKind.TEST",
    }
    if inner in fixed:
        return fixed[inner]
    kind = base(inner)
    args = parts(inner)
    if kind.endswith("Progression") and kind[:-11] in RANGES:
        return "(" + fixed[kind[:-11] + "Range"] + ") step 2"
    if kind in ("ClosedRange", "OpenEndRange") and args[0] in RANGES:
        return fixed[args[0] + "Range"].replace("..", "..<" if kind == "OpenEndRange" else "..")
    if kind == "Comparator":
        if args[0] in SCALARS or args[0] == "String":
            return "naturalOrder<" + args[0] + ">()"
        if args[0] == "Map.Entry<String, Int>":
            return 'compareBy<Map.Entry<String, Int>> { it.key }'
        raise Skip("comparator:" + t)
    if kind in ("Pair", "Triple"):
        return kind + "(" + ", ".join(value(item, i=i, nested=True) for item in args) + ")"
    if kind in ("Array", "List", "MutableList", "ArrayList", "Set", "MutableSet", "HashSet", "LinkedHashSet",
                "Iterable", "MutableIterable", "Collection", "MutableCollection", "Sequence", "ArrayDeque", "Iterator", "ListIterator",
                "MutableIterator", "MutableListIterator"):
        factory = {
            "Array": "arrayOf", "List": "listOf", "Set": "linkedSetOf", "MutableSet": "linkedSetOf", "HashSet": "hashSetOf",
            "LinkedHashSet": "linkedSetOf", "Sequence": "sequenceOf", "ArrayList": "arrayListOf",
        }.get(kind, "mutableListOf")
        element = args[0].replace("*", "Int")
        content = "" if index == "destination" and kind != "Array" else sequence_values(element, ordered)
        literal = factory + "<" + element + ">(" + content + ")"
        if kind == "ArrayDeque":
            return "ArrayDeque(" + literal + ")"
        if kind.endswith("Iterator"):
            return literal + (".listIterator()" if "List" in kind else ".iterator()")
        return literal
    if kind in ("Map", "MutableMap", "HashMap", "LinkedHashMap"):
        key, item = (("Int" if it == "*" else it) for it in args)
        factory = "hashMapOf" if kind == "HashMap" else "linkedMapOf"
        init = ""
        if index != "destination":
            init = ", ".join("Pair(" + value(key, i=n, nested=True) + ", " +
                              value(item, i=n, nested=True) + ")" for n in (3, 1, 2))
        return factory + "<" + key + ", " + item + ">(" + init + ")"
    if kind in ("Map.Entry", "MutableMap.MutableEntry", "Map.MutableEntry"):
        return value("MutableMap<" + ", ".join(args) + ">") + ".entries.first()"
    raise Skip("input:" + t)


def observe(t, expr):
    """Represent unordered containers and arrays by contents, never by identity."""
    key = base(t)
    dot = "?." if t.endswith("?") else "."
    if key == "Array":
        return expr + dot + "contentDeepToString().toString()"
    if key in ARRAYS:
        return expr + dot + "contentToString().toString()"
    if key in ("Sequence", "CodePointSequence"):
        return expr + dot + "take(12).toList().toString()"
    if key == "Iterable":
        return expr + dot + "toList().toString()"
    if key == "Grouping":
        return expr + ".eachCount().toString()"
    if key in ("Iterator", "ListIterator", "MutableIterator", "MutableListIterator"):
        return expr + ".asSequence().take(12).toList().toString()"
    if key == "Comparator":
        ty = clean(parts(t)[0])
        a, b = value(ty, i=1, nested=True), value(ty, i=3, nested=True)
        return expr + ".compare(" + a + ", " + b + ").compareTo(0).toString()"
    if key in ("HashSet", "HashMap", "Set", "MutableSet"):
        return expr + (".entries" if key == "HashMap" else "") + ".map { it.toString() }.sorted().toString()"
    if key == "Random":
        return expr + ".nextInt().toString()"
    if key == "CopyableProblem":
        return "(" + expr + " == null).toString()"
    if key in {"AtomicInt", "AtomicLong", "AtomicBoolean", "AtomicReference"}:
        return expr + ".load().toString()"
    if key == "Lazy":
        return expr + ".value.toString()"
    if key == "RequiresOptIn.Level":
        return expr + ".name"
    if key == "DeepRecursiveFunction":
        return expr + "(9).toString()"
    if key == "HexFormat":
        return "255.toHexString(" + expr + ")"
    if key in {"HexFormat.BytesHexFormat", "HexFormat.BytesHexFormat.Builder"}:
        return expr + ".bytePrefix"
    if key in {"HexFormat.NumberHexFormat", "HexFormat.NumberHexFormat.Builder"}:
        return expr + ".minLength.toString()"
    if key == "MatchGroupCollection":
        return expr + "[1]?.value.toString()"
    if key == "MatchResult.Destructured":
        return expr + ".toList().toString()"
    if key == "KType":
        return "(" + expr + dot + "classifier == Int::class).toString()"
    if key == "KClassifier":
        return "(" + expr + " == String::class).toString()"
    if key == "Clock":
        return expr + ".now().toString()"
    if key == "TimedValue":
        return expr + ".value.toString() + (" + expr + ".duration >= Duration.ZERO)"
    if key == "kotlin.collections.Iterator":
        return expr + ".asSequence().toList().toString()"
    if key == "Appendable":
        return expr + ".toString()"
    if key in {"TimeMark", "ComparableTimeMark"}:
        return expr + ".elapsedNow().toString()"
    if key in {"Base64"}:
        return expr + ".encode(byteArrayOf(1, -1, -3, 2))"
    if key in {"AtomicIntArray", "AtomicLongArray", "AtomicArray"}:
        return expr + ".toString()"
    if key == "CodePointIndexedIterator":
        return expr + ".nextIndex().toString()"
    if key in {"CharIterator", "IntIterator", "ByteIterator", "ShortIterator", "LongIterator",
               "FloatIterator", "DoubleIterator", "BooleanIterator", "CodePointIterator"}:
        return expr + ".asSequence().take(12).toList().toString()"
    if key == "KTypeProjection":
        return expr + ".variance.toString()"
    if key == "CoroutineContext":
        return expr + '.fold(0) { n, _ -> n + 1 }.toString()'
    if key == "MatchResult":
        return expr + dot + "value.toString()"
    if key in EXCEPTIONS or key.endswith("Exception"):
        return expr + dot + "message.toString()"
    if key == "KClass":
        return expr + dot + "simpleName.toString()"
    if key in SCALARS | TEXT | CONTAINERS or key.endswith(("Range", "Progression")):
        if "Array" in t and key not in ARRAYS | {"Array", "ArrayList", "ArrayDeque"}:
            raise Skip("nested-array:" + t)
        return expr + ".toString()"
    raise Skip("result:" + t)


@dataclass(frozen=True)
class Sample:
    index: int
    body: str = ""
    exclusion: str = ""


def sample(site):
    api = site.api
    if site.reason:
        return Sample(site.index, exclusion=site.reason)
    try:
        if api.package == "kotlin.io":
            if api.name in ("print", "println"):
                return Sample(site.index, site.name + ('("hello")' if site.inputs else "()"))
            if api.name in ("readln", "readlnOrNull"):
                return Sample(site.index, site.name + "().toString()")
            raise Skip("unsupported-console")
        if api.package in {"kotlin.coroutines", "kotlin.coroutines.intrinsics"} or api.name == "suspend":
            run = suspension(site) or continuation(site)
            if run:
                return Sample(site.index, run)
        if api.name == "contextOf":
            return Sample(site.index, f'context(12) {{ {site.name}() }}.toString()')
        if api.owner == "SequenceScope":
            arg = value(site.inputs[0])
            return Sample(site.index, f'sequence<Int> {{ {site.name}({arg}) }}.toList().toString()')
        if api.owner == "DeepRecursiveScope":
            inner = "other, n - 1" if len(site.inputs) == 2 else "n - 1"
            body = ('val other = DeepRecursiveFunction<Int, Int> { n -> n + 3 }\n' if len(site.inputs) == 2 else '')
            body += ('val test = DeepRecursiveFunction<Int, Int> { n -> '
                     f'if (n < 1) 0 else 1 + {site.name}({inner}) }}\ntest(5).toString()')
            return Sample(site.index, body)
        if "suspend" in api.modifiers.split() or site.code.startswith(("context(", "suspend ")):
            raise Skip("context-or-suspension")
        if api.owner in {"KProperty2", "KMutableProperty2"}:
            raise Skip("two-receiver-property")
        if api.owner == "TimeSource.Monotonic" and api.name == "toString":
            raise Skip("platform-clock-description")
        unseeded = "Random" not in site.inputs
        default_random = api.package == "kotlin.random" and unseeded and api.name.startswith("next")
        if default_random and not site.inputs and api.name not in {"nextDouble", "nextFloat"}:
            raise Skip("unbounded-random")
        if api.name in {"exitProcess", "identityHashCode"}:
            raise Skip("external-effect")
        if site.result == "Nothing":
            data = ", ".join(value(t) for t in site.inputs)
            return Sample(site.index, f"{site.name}({data})")
        labels = api.names.split("|") if api.names else []
        if len(labels) < len(site.inputs):
            labels.insert(0, "")
        if len(labels) != len(site.inputs):
            raise Skip("implicit-call")
        lines = []
        closeable = any("AutoCloseable" in arg for arg in site.inputs) or site.result == "AutoCloseable"
        if closeable:
            lines.append("var closed = 0")
        if api.name == "generateSequence" and "() -> Int?" in site.inputs:
            lines.append("var counter = 0")
        if any("ValueTimeMark" in ty for ty in site.inputs):
            lines.append("val originMark = TimeSource.Monotonic.markNow()")
        if site.inputs and base(site.inputs[0]) in {"KProperty0", "KProperty1", "KMutableProperty0", "KMutableProperty1", "KCallable"}:
            lines.append("sampleProperty = 3")
        arguments = []
        observations = []
        for i, (ty, label) in enumerate(zip(site.inputs, labels)):
            expression = specialized(site, ty, label)
            name = "a" + str(i)
            lines.append(f"val {name}: {ty} = {expression}")
            arguments.append(name)
            if base(ty) in MUTABLE and site.result == "Unit":
                observations.append(observe(ty, name))
        call = site.name + "(" + ", ".join(arguments) + ")"
        if site.result == "Unit" and unseeded and api.name == "shuffle":
            lines.append(call)
            observations = ['a0.toList().map { it.toString() }.sorted().toString()']
        elif site.result == "Unit":
            lines.append(call)
            if closeable:
                observations.append("closed.toString()")
            if site.inputs and base(site.inputs[0]) in ("KMutableProperty0", "KMutableProperty1"):
                observations.append("sampleProperty.toString()")
            if api.owner in {"ReadWriteProperty", "ObservableProperty"} and api.name == "setValue":
                observations.append("a0.getValue(a1, a2).toString()")
            if site.inputs and site.inputs[0] == "HexFormat.Builder":
                observations.append("a0.bytes.bytePrefix + a0.number.prefix")
            if not observations:
                observations.append('"Unit"')
        else:
            lines.append("val result = " + call)
            if api.name == "upperBounds" and api.owner == "KTypeParameter":
                observations.append("(result.single().classifier == CharSequence::class).toString()")
            elif site.result == "ReadWriteProperty<Any?, Int>":
                lines.append("result.setValue(null, ::a, 5)")
                observations.append("result.getValue(null, ::a).toString()")
            elif site.result == "AutoCloseable":
                lines.append("result.close()")
                observations.append("closed.toString()")
            elif closeable:
                observations.append("result.toString() + closed")
            elif api.name == "hashCode" and api.owner in {"Enum", "KClass", "ComparableTimeMark"}:
                observations.append(f"(result == {call}).toString()")
            elif api.name == "elapsedNow" or api.name == "measureTime":
                observations.append("(result >= Duration.ZERO).toString()")
            elif api.name == "markNow":
                observations.append("(result.elapsedNow() >= Duration.ZERO).toString()")
            elif api.name == "now" and api.owner == "Clock.System":
                observations.append("(result.toEpochMilliseconds() > 0L).toString()")
            elif site.result.endswith("ValueTimeMark"):
                observations.append("(result - originMark).toString()")
            elif unseeded and api.name == "shuffled":
                observations.insert(0, 'result.toList().map { it.toString() }.sorted().toString()')
            elif unseeded and api.name in {"random", "randomOrNull"} and site.inputs:
                # Each source is non-empty. Check membership without assuming a random seed.
                prefix = "result != null && " if site.result.endswith("?") else ""
                source = 'a0.asList()' if site.inputs[0] in ("FloatArray", "DoubleArray") else 'a0'
                observations.insert(0, '(' + prefix + 'result in ' + source + ').toString()')
            elif default_random:
                if api.name == "nextBytes":
                    observations.insert(0, 'result.size.toString()')
                    if site.inputs[0] == "ByteArray":
                        observations.append('(result === a0).toString()')
                        if len(site.inputs) == 3:
                            observations.append('result.last().toString()')
                elif api.name == "nextBits":
                    observations.insert(0, '(result ushr a0 == 0).toString()')
                else:
                    low = "a0" if len(site.inputs) == 2 else "0"
                    high = arguments[-1] if arguments else "1"
                    observations.insert(0, f'(result >= {low} && result < {high}).toString()')
            elif api.package == "kotlin" and api.kind == "ctor" and api.name == "Any":
                observations.insert(0, f'(result == result).toString() + (result !== {call})')
            elif api.name == "stackTraceToString":
                # Frame locations and names belong to the executing runtime.
                observations.insert(0, '(result.contains("IllegalStateException") && result.contains("sample") && result.contains("\\n")).toString()')
            elif api.owner == "HashMap" and api.name == "values":
                observations.insert(0, 'result.sorted().toString()')
            elif api.owner == "HashSet" and api.name == "iterator":
                observations.insert(0, 'result.asSequence().take(12).toList().sorted().toString()')
            elif api.owner == "Uuid.Companion" and (api.name.startswith("generateV") or api.name == "random"):
                # Random payloads and current timestamps vary by design.
                # Compare version, variant, parse round-trip and an explicit timestamp.
                lines.append("val text = result.toString()")
                lines.append('val variant = text[19] in "89ab"')
                observations.insert(0, 'text[14].toString() + variant + (Uuid.parse(text) == result)')
                if api.name == "generateV7NonMonotonicAt":
                    observations.append('text.substring(0, 13)')
            elif site.result.startswith("Result<"):
                observations.insert(0, 'result.isSuccess.toString() + ":" + result.getOrNull() + ":" + result.exceptionOrNull()?.message')
            elif site.result == "Pair<Char, Char>":
                observations.insert(0, 'result.first.code.toString() + "," + result.second.code.toString()')
            elif site.result == "Char":
                observations.insert(0, 'result.code.toString()')
            else:
                observations.insert(0, observe(site.result, "result"))
        lines.append(' + " / " + '.join(observations))
        if site.inputs and site.inputs[0].endswith("HexFormat.Builder"):
            action = lines.pop()
            section = {"HexFormat.Builder": "", "HexFormat.BytesHexFormat.Builder": "bytes",
                       "HexFormat.NumberHexFormat.Builder": "number"}[site.inputs[0]]
            lines = ["var observed: String? = null", "HexFormat {"] + ([section + " {"] if section else []) + lines
            lines += ["observed = " + action] + (["}"] if section else []) + ["}", "checkNotNull(observed)"]
        return Sample(site.index, "\n".join(lines))
    except Skip as error:
        return Sample(site.index, exclusion=str(error))

def additional_fixture(reason):
    if reason in {"platform-clock-description", "unbounded-random"}:
        return "toolchain/tests/compat/platformvalues/Main.kt"
    if reason == "two-receiver-property":
        return "toolchain/tests/fixtures/propertybridge"
    return ""
