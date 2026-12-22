"""Compose one shared test program per batch from the pinned Kotlin checkout.

Keep test bodies intact. The platform declarations and the small shared helpers
below are the dependencies of that program, never substitutes for assertions.
"""
from pathlib import Path
import re
from inputs import REPO


def header(text):
    return text[:text.index("*/") + 2] + "\n\n"


def helpers(inputs, paths, text, add):
    """Use the upstream helper declarations without compiling unrelated tests."""
    source = inputs.source
    if "test.collections.js." in text or "package test.collections.js" in text:
        add("test.collections.js", "StubsJVM.kt", inputs.actual("js/StubsJVM.kt").replace("actual fun", "fun"))
    if "import test.text.isAsciiLetter" in text and "text/StringTest" not in paths:
        code = source("text/StringTest")
        definition = next(line for line in code.splitlines() if line.startswith("fun Char.isAsciiLetter"))
        add("test.text", "Ascii.kt", header(code) + "package test.text\n" + definition + "\n")
    if "import test.comparisons.STRING_CASE_INSENSITIVE_ORDER" in text and "comparisons/OrderingTest" not in paths:
        code = source("comparisons/OrderingTest")
        fragment = code[code.index("val STRING_CASE_INSENSITIVE_ORDER"):code.index("class OrderingTest")]
        add("test.comparisons", "Case.kt", header(code) + "package test.comparisons\n" + fragment)
    if ("import test.numbers.assertAlmostEquals" in text or "assertAlmostEquals(" in text) and "numbers/MathTest" not in paths:
        code = source("numbers/MathTest")
        end = code.index("\n}", code.index("fun assertAlmostEquals(expected: Float")) + 2
        add("test.numbers", "Approx.kt", code[:end] + "\n")
    if "import test.properties.delegation.references.Data" in text and "properties/delegation/PropertyReferenceTest" not in paths:
        code = source("properties/delegation/PropertyReferenceTest")
        declaration = next(line for line in code.splitlines() if line.startswith("open class Data("))
        pkg = "test.properties.delegation.references"
        add(pkg, "Data.kt", header(code) + "package " + pkg + "\n" + declaration + "\n")
    if any(flag in text for flag in ("BackReferenceHandling", "isFloat32RangeEnforced", "supportsOctalLiteralInRegex")):
        code = inputs.actual("testUtilsJVM.kt")
        options = "enum class HandlingOption { IGNORE_BACK_REFERENCE_EXPRESSION, THROW, MATCH_NOTHING }"
        actuals = code[code.index("public actual val isFloat32RangeEnforced"):].replace("actual ", "")
        add("test", "PlatformFlags.kt", header(code) + "package test\n" + options + "\n" + actuals)
    if "testDefaultParsing(" in text:
        add("test.time", "DurationTestUtils.kt", source("time/DurationTestUtils"))
    if "collections/IterableTests" not in paths:
        code = source("collections/IterableTests")
        items = []
        if "iterableOf(" in text or "toIterable(" in text:
            items.append(code[code.index("fun <T> iterableOf"):code.index("class IterableTest")])
        if any(name in text for name in (".assertSorted", "Sortable<", "Sortable(")):
            start = code.index("fun <T> Iterable<T>.assertSorted")
            end = len(code) if "Sortable" in text else code.index("\n}", code.index("fun <T> Iterator<T>.assertSorted")) + 2
            items.append(code[start:end])
        if items:
            add("test.collections", "IterationUtilities.kt",
                header(code) + "package test.collections\nimport kotlin.test.*\n" + "\n".join(items))
    if "CharTest.equalIgnoreCaseGroups" in text and "text/CharTest" not in paths:
        code = source("text/CharTest")
        fragment = code[code.index("class CharTest"):code.index("       val allCharsByCategory")]
        add("test.text", "CaseGroups.kt", header(code) + "package test.text\n" + fragment + "\n    }\n}\n")


def platform_actuals(inputs, text):
    if "internal expect val surrogate" in text:
        for line in inputs.actual("text/StringEncodingTestJvm.kt").splitlines():
            if line.startswith("internal actual val "):
                expect = line.replace("actual val", "expect val").split(" = ")[0]
                if text.count(expect) != 1:
                    raise ValueError(f"Missing {expect} in common test")
                text = text.replace(expect, line.replace("actual val", "val"))
    return text


def prepare(root, inputs, paths):
    """Return the JVM sources. MixGo discovers the Go-side sources in module/."""
    project = root / "module"
    project.mkdir()
    (root / "rt").symlink_to(REPO / "rt", target_is_directory=True)
    (project / "go.mod").write_text(
        "module example.org/upstream\n\ngo 1.26.0\n\n"
        "require github.com/evil-kt/kgo/rt v0.0.0\n\n"
        "replace github.com/evil-kt/kgo/rt => ../rt\n")
    packages, deps, jvm, main = {}, set(), [], []

    def add(package, filename, code, jvm_code=None):
        directory = packages.setdefault(package, "source" + str(len(packages)))
        relative = Path(directory) / filename
        output = project / relative
        output.parent.mkdir(exist_ok=True, parents=True)
        if output.exists():
            raise ValueError(f"Duplicate source {output.name}")
        output.write_text(code, encoding="utf-8")
        if jvm_code is None:
            jvm.append(str(relative))
        else:
            alternative = root / "jvm" / relative
            alternative.parent.mkdir(exist_ok=True, parents=True)
            alternative.write_text(jvm_code, encoding="utf-8")
            jvm.append(str(alternative))

    index = 0
    for offset, path in enumerate(paths):
        tests = inputs.groups[path]
        text = platform_actuals(inputs, inputs.source(path))
        if re.search(r"^import test\.(?!js\.)", text, re.M):
            deps.add("testUtils")
        if re.search(r"^import test\.collections\.(behaviors|compare|CompareContext|\*)", text, re.M):
            deps.update(["testUtils", "collections/ComparisonDSL", "collections/CollectionBehaviors"])
        entry = f"invokeChecks{offset}"
        trampoline = [f"\n\nfun {entry}() {{"]
        for item in tests:
            label = f"T{index:05d}"
            trampoline.append(
                '    try { ' + item.call + '; println("KGO/ok/' + label +
                '") } catch (e: Throwable) { println("KGO/fail/' + label + ' " + e.toString()) }')
            index += 1
        main.append(f"    {tests[0].package}.{entry}()")
        add(tests[0].package, Path(path).name + ".kt", text + "\n".join(trampoline) + "\n}\n")

    (project / "Main.kt").write_text("fun main() {\n" + "\n".join(main) + "\n}\n")
    all_text = "\n".join(inputs.source(path) for path in paths)
    helpers(inputs, paths, all_text, add)
    for dependency in sorted(deps):
        text = inputs.source(dependency)
        package = re.search(r"^package\s+([\w.]+)", text, re.M)[1]
        text = text.replace("public expect val TestPlatform.Companion.current: TestPlatform",
                            "public val TestPlatform.Companion.current: TestPlatform get() = TestPlatform.Jvm")
        add(package, Path(dependency).name + ".kt", text)
    if "collections/ComparisonDSL" in deps or "assertTypeEquals" in all_text:
        # The reference uses Java class equality. The Go platform has KClass
        # tokens, so compare these with the same null and equality semantics.
        code = inputs.actual("testUtilsJVM.kt")
        start = code.index("public actual fun assertTypeEquals")
        original = code[start:code.index("\n}", start) + 2].replace("actual fun", "fun")
        imports = "package test\nimport kotlin.test.assertEquals\n"
        add("test", "ClassEquality.kt", imports + """
fun assertTypeEquals(expected: Any?, actual: Any?) {
    if (expected == null || actual == null) assertEquals(expected, actual)
    else assertEquals(expected::class, actual::class)
}
""", header(code) + imports + original + "\n")
    return ["Main.kt", *jvm]
