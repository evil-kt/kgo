"""Generate public Kotlin call sites from the commonMain PSI inventory.

The JVM and Go compilers receive the same Kotlin bytes. A call is one
representative instantiation. Overload resolution, inferred platform types
and generic bounds can still differ for other instantiations.
"""
import re
from dataclasses import dataclass, replace

from coverage import Api, declarations


TYPES = {"class", "enum", "interface", "annotation", "object"}
CALLABLE = {"fun", "val", "var", "entry", "ctor"}
RESTRICTED = {"SequenceScope", "DeepRecursiveScope"}
POSITIONAL = {"Appendable", "StringBuilder", "ArrayList", "Comparator"}
PACKAGE_IMPORTS = {
    "kotlin.math", "kotlin.experimental", "kotlin.time", "kotlin.random", "kotlin.uuid",
    "kotlin.enums", "kotlin.io.encoding", "kotlin.reflect", "kotlin.properties",
    "kotlin.coroutines", "kotlin.coroutines.intrinsics", "kotlin.concurrent.atomics",
    "kotlin.text.unicode",
}
DEFAULT_IMPORTS = {
    "kotlin", "kotlin.text", "kotlin.collections", "kotlin.sequences", "kotlin.ranges",
    "kotlin.comparisons", "kotlin.annotation", "kotlin.io",
}
HEADER = """@file:OptIn(
    kotlin.ExperimentalStdlibApi::class,
    kotlin.ExperimentalUnsignedTypes::class,
    kotlin.ExperimentalCollectionLiteralsApi::class,
    kotlin.ExperimentalContextParameters::class,
    kotlin.concurrent.atomics.ExperimentalAtomicApi::class,
    kotlin.io.encoding.ExperimentalEncodingApi::class,
    kotlin.text.unicode.ExperimentalUnicodeApi::class,
    kotlin.time.ExperimentalTime::class,
    kotlin.uuid.ExperimentalUuidApi::class
)
@file:Suppress("DEPRECATION", "UNUSED_PARAMETER", "UNUSED_EXPRESSION", "UNUSED_VARIABLE")
"""


@dataclass(frozen=True)
class CallSite:
    index: int
    api: Api
    code: str = ""
    reason: str = ""
    inputs: tuple[str, ...] = ()
    result: str = ""
    original: int | None = None
    omitted: tuple[str, ...] = ()

    @property
    def name(self):
        return f"verify{self.index:05d}"

    @property
    def go_name(self):
        if self.api.owner in RESTRICTED:
            return self.api.owner + "_" + self.name
        return self.name[0].upper() + self.name[1:]


def split(text):
    return text.split("|") if text else []


def default_positions(text, count):
    """Split the PSI defaults column without splitting quoted pipes.

    trimMargin("|") and replaceIndentByMargin have a literal vertical
    bar in their defaults. Validate the number of fields before using it.
    """
    if not text:
        return ()
    fields = []
    start = depth = 0
    quote = None
    escape = False
    for i, ch in enumerate(text):
        if quote is not None:
            if escape:
                escape = False
            elif ch == "\\":
                escape = True
            elif ch == quote:
                quote = None
        elif ch in "'\"":
            quote = ch
        elif ch in "([{":
            depth += 1
        elif ch in ")]}":
            depth -= 1
        elif ch == "|" and not depth:
            fields.append(text[start:i])
            start = i + 1
    fields.append(text[start:])
    if len(fields) != count or quote is not None or depth:
        raise ValueError(f"Ambiguous default expressions for {count} arguments: {text!r}")
    return tuple(i for i, item in enumerate(fields) if item)


def qualified(*parts):
    return ".".join(filter(None, parts))


def arguments(types):
    return "<" + ", ".join(types) + ">" if types else ""


def unannotated(text):
    # These are type annotations on the declarations. They are not
    # annotations on the arguments supplied by the caller.
    return re.sub(r"@[\w.:]+\s*", "", text)


def substitute(text, bindings):
    return re.sub(r"\b[A-Z][0-9]?\b", lambda m: bindings.get(m[0], m[0]), unannotated(text))


def parameters(row):
    result = {}
    for declaration in split(row.params):
        name, _, bound = unannotated(declaration).partition(":")
        result[name.split()[-1]] = bound.strip()
    return result


def instantiate(row, variables, base):
    """Select inhabitants of the stdlib's common bounds, including nested destinations."""
    bindings = dict(base)
    for name in variables:
        bindings[name] = "String" if name == "K" else "Int"
    for name, declared in variables.items():
        bound = substitute(declared, bindings)
        if bound.startswith("Enum<"):
            bindings[name] = "TestKind"
        elif bound.startswith("Comparable") or bound == "Any":
            continue
        elif bound in ("Appendable", "CharSequence"):
            bindings[name] = "StringBuilder" if bound == "Appendable" else "String"
        elif bound in ("Element", "CoroutineContext.Element"):
            bindings[name] = "CoroutineContext.Element"
        elif bound:
            bindings[name] = re.sub(r"\b(?:in|out)\s+", "", bound)

    # Constraints declared in a where clause (not part of typeParameter.text).
    if row.name in ("ifEmpty", "orEmpty", "ifBlank") and {"R", "C"} <= variables.keys():
        if row.package == "kotlin.text":
            carrier = "String"
        elif "Array" in row.path:
            carrier = "Array<Int>"
        else:
            carrier = "Sequence<Int>" if row.package == "kotlin.sequences" else "List<Int>"
        bindings["C"] = bindings["R"] = carrier
    if row.name == "ifEmpty" and row.receiver == "M":
        bindings["M"] = bindings["R"] = "Map<String, Int>"
    if row.kind == "interface" and row.name == "StackTraceRecoverable":
        bindings["T"] = "CopyableProblem"
    if row.package == "kotlin.coroutines" and "E" in bindings:
        bindings["E"] = "CoroutineContext.Element"
    if row.name == "contains" and row.receiver == "R" and row.package == "kotlin.ranges":
        bindings["R"] = "OpenCallRange" if "WasExperimental" in row.modifiers else "ClosedCallRange"
    return bindings


def type_text(row, bindings, value):
    """Qualify nested type names used outside the declaration's original scope."""
    value = substitute(value, bindings)
    if row.package == "kotlin.coroutines":
        value = re.sub(r"(?<!\.)\b(Element|Key)\b", r"CoroutineContext.\1", value)
    if row.owner.startswith("Map"):
        value = re.sub(r"(?<!\.)\bEntry\b", "Map.Entry", value)
    if row.owner.startswith("MutableMap"):
        value = re.sub(r"(?<!\.)\bMutableEntry\b", "MutableMap.MutableEntry", value)
    if row.owner.startswith("TimeSource"):
        value = re.sub(r"(?<!\.)\bWithComparableMarks\b", "TimeSource.WithComparableMarks", value)
        value = re.sub(r"(?<!\.)\bValueTimeMark\b", "TimeSource.Monotonic.ValueTimeMark", value)
    if row.owner.startswith("HexFormat"):
        value = re.sub(r"(?<!\.)\b(BytesHexFormat|NumberHexFormat)\b", r"HexFormat.\1", value)
    if (row.owner, value) in {("Base64", "PaddingOption"), ("MatchResult", "Destructured")}:
        return qualified(row.owner, value)
    return value


def retired(row, version):
    if "DeprecationLevel.ERROR" in row.modifiers:
        return True
    levels = re.findall(r'(?:errorSince|hiddenSince)\s*=\s*"(\d+\.\d+)"', row.modifiers)
    return any(tuple(map(int, level.split("."))) <= version for level in levels)


class Plan:
    def __init__(self, folder, version=(2, 5)):
        self.version = version
        self.rows = [d for d in declarations(folder) if d.origin == "ref"]
        self.types = {(r.package, qualified(r.owner, r.name)): r for r in self.rows if r.kind in TYPES}
        self.sites = [self.construct(i, r) for i, r in enumerate(self.rows)]

    def exclusion(self, r, owner):
        if r.kind not in CALLABLE:
            return "type-declaration"
        if r.package.startswith(("kotlin.jvm", "kotlin.js", "kotlin.native")):
            return "other-platform"
        if r.package == "kotlin.contracts":
            return "contract-dsl"
        if retired(r, self.version) or owner and retired(owner, self.version):
            return "deprecated-error-or-hidden"
        if owner and owner.kind == "annotation":
            return "annotation-use"
        if r.kind == "ctor" and owner and "abstract" in owner.modifiers.split():
            return "abstract-constructor"
        if (r.owner, r.name) in {("TestTimeSource", "read"), ("ArrayDeque", "removeRange")}:
            return "inherited-protected"
        return ""

    def default_calls(self):
        """Omit one optional argument at a time, then all optional arguments.
        The same wrapper signature keeps the receiver and supplied inputs fixed.
        """
        index = len(self.sites)
        for site in self.sites:
            if site.reason or not site.api.defaults:
                continue
            labels = split(site.api.names)
            optional = default_positions(site.api.defaults, len(labels))
            variants = [(i,) for i in optional]
            if len(optional) > 1:
                variants.append(optional)
            for omitted in variants:
                probe = self.construct(index, site.api, omitted)
                yield replace(probe, original=site.index, omitted=tuple(labels[i] for i in omitted))
                index += 1

    def construct(self, index, row, omitted=()):
        owner_name = row.owner
        if row.kind == "ctor" and owner_name.split(".")[-1] != row.name:
            owner_name = qualified(owner_name, row.name)
        owner = self.types.get((row.package, owner_name))
        reason = self.exclusion(row, owner)
        if reason:
            return CallSite(index, row, reason=reason)
        if owner_name and not owner and not owner_name.endswith(".Companion"):
            raise ValueError(f"Inventory is missing owner {row.package}.{owner_name}")

        params = parameters(owner) if owner else {}
        bindings = instantiate(owner, params, {}) if owner else {}
        owner_type = owner_name + arguments(list(bindings.values()))
        params = parameters(row)
        bindings = instantiate(row, params, bindings)

        def render(text):
            return type_text(row, bindings, text)

        name = f"verify{index:05d}"
        # These operations have special front-end syntax constraints.
        if row.name == "isInitialized" and "KProperty0" in row.receiver:
            return CallSite(index, row, f"lateinit var item{index}: String\n"
                                        f"fun {name}(): Boolean = ::item{index}.isInitialized", result="Boolean")

        incoming = []
        receiver = ""
        scope = owner_name in RESTRICTED
        if row.kind == "ctor":
            expression = owner_type
        else:
            if row.receiver:
                incoming.append("target: " + render(row.receiver))
                receiver = "target"
            elif row.kind == "entry" or owner_name.endswith(".Companion") or owner and owner.kind == "object":
                receiver = owner_name.removesuffix(".Companion")
            elif scope:
                receiver = "this"
            elif owner_name:
                incoming.append("target: " + owner_type)
                receiver = "target"
            expression = qualified(receiver, row.name)
            if row.kind == "fun":
                expression += arguments([bindings[key] for key in params])

        arg_types = split(row.args)
        arg_names = split(row.names)
        if len(arg_types) != len(arg_names):
            raise ValueError(f"Missing parameter name in {row}")
        # JVM typealiases of Java classes only accept positional arguments.
        # Exercise a vararg overload beyond its fixed-arity siblings and name parameters that follow it.
        vararg = any(a.startswith("vararg ") for a in arg_types)
        positional = owner_name in POSITIONAL or row.kind == "ctor"
        passed = []
        after_vararg = False
        for i, (label, kind) in enumerate(zip(arg_names, arg_types)):
            arg = f"arg{i}"
            incoming.append(arg + ": " + render(kind.removeprefix("vararg ")))
            if i in omitted:
                continue
            named = label and not positional and (not vararg or after_vararg)
            if kind.startswith("vararg "):
                passed.extend([arg] * 4)
                after_vararg = True
            else:
                passed.append((label + " = " if named else "") + arg)
        if row.kind in ("ctor", "fun"):
            expression += "(" + ", ".join(passed) + ")"

        result = render(row.returns)
        if row.kind == "ctor":
            result = owner_type
        elif row.kind == "entry":
            result = owner_name
        elif row.name == "suspend":
            expression = "suspend { arg0() }"

        prefix = "context(current: Int) " if row.name == "contextOf" else ""
        if "suspend" in row.modifiers.split():
            prefix += "suspend "
        function = (owner_type + "." if scope else "") + name
        body = f": {result} = {expression}" if result and result != "Unit" else " { " + expression + " }"
        code = prefix + "fun " + function + "(" + ", ".join(incoming) + ")" + body
        return CallSite(index, row, code, inputs=tuple(arg.partition(": ")[2] for arg in incoming),
                        result=result or "Unit")


def program(batch):
    imports = set(PACKAGE_IMPORTS)
    for site in batch:
        row = site.api
        if row.owner.endswith(".Companion") and row.receiver:
            imports.add(qualified(row.package, row.owner, row.name))
        if row.package not in DEFAULT_IMPORTS:
            imports.add(row.package)
    header = HEADER + "".join("import " + pkg + ("" if ".Companion." in pkg else ".*") + "\n"
                              for pkg in sorted(imports))
    code = "\n".join(s.code for s in batch)
    if "TestKind" in code:
        header += "enum class TestKind { TEST }\n"
    if "CopyableProblem" in code:
        header = header.replace("@file:OptIn(", "@file:OptIn(\n    kotlin.coroutines.ExperimentalStdlibCoroutineSupportApi::class,", 1)
        header += """class CopyableProblem : Exception(), StackTraceRecoverable<CopyableProblem> {
    override fun copyForStackTraceRecovery(): CopyableProblem? = null
}
"""
    for bound, prop in [("Closed", "endInclusive"), ("Open", "endExclusive")]:
        if bound + "CallRange" in code:
            kind = "ClosedRange" if bound == "Closed" else "OpenEndRange"
            header += f"""class {bound}CallRange : {kind}<Int>, Iterable<Int> {{
    override val start = 1
    override val {prop} = 2
    override fun iterator(): Iterator<Int> = (1..1).iterator()
}}
"""
    # Go resolves each Kotlin entry at type-check time, including wrappers
    # that would otherwise be unreachable from an empty main.
    anchors = "package main\n\n" + "".join("var _ = " + s.go_name + "\n" for s in batch)
    return header + "\nfun main() {}\n" + code + "\n", anchors
