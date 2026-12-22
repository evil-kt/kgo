"""Check the upstream runner without fetching a checkout or compiling test files."""
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch
import subprocess
import tempfile
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent / "upstream"))
from run import batches, markers, select, run_side
from inputs import HERE, pinned

if markers(b"KGO/ok/T00000\nKGO/fail/T00001 assertion\n", 3) != [None, "assertion", "no completion marker"]:
    raise AssertionError("Lost a marker or failure")
for output in (b"KGO/ok/T00000\nKGO/ok/T00000\n", b"KGO/ok/T00001\n", b"KGO/ok/T00000 extra"):
    try:
        markers(output, 1)
    except ValueError:
        continue
    raise AssertionError(f"Accepted malformed result {output!r}")

suite = SimpleNamespace(groups={"a/Foo": [], "b/Foo": [], "a/Bar": [], "b/generated": []})
if select(suite, ["a", "a/Foo"]) != ["a/Bar", "a/Foo"] or select(suite, ["Bar.kt"]) != ["a/Bar"]:
    raise AssertionError("Overlapping filters must not run a test twice")
for selector in ["Foo", "missing"]:
    try:
        select(suite, [selector])
    except ValueError:
        continue
    raise AssertionError("Empty or ambiguous selection")

paths = ["js/JsArrayTest", "js/JsCollectionsTest", "coroutines/ResultTest"]
paths += [f"generated/allequal/{i}" for i in range(12)]
if sorted(path for group in batches(paths) for path in group) != sorted(paths):
    raise AssertionError("A batch skipped or repeated tests")

try:
    pinned(HERE / "sources.sha256", "0" * 64)
except ValueError:
    pass
else:
    raise AssertionError("Unverified test input accepted")
# Static diagnostics and assertion failures are different outcomes.
with tempfile.TemporaryDirectory(prefix="kgo-check-results-") as temporary:
    root = Path(temporary)
    results = [
        subprocess.CompletedProcess([], 0, b"", b""),
        subprocess.CompletedProcess([], 0, b"KGO/ok/T00000\n", b""),
        subprocess.CompletedProcess([], 1, b"", b"unused generated value"),
    ]
    options = SimpleNamespace(race=False, vet=True, timeout=3)
    with patch("run.subprocess.run", side_effect=results):
        observed, diagnostic = run_side("go", root, SimpleNamespace(root=root), [], options, {}, 1)
    if observed != [None] or not diagnostic or "vet" not in diagnostic:
        raise AssertionError((observed, diagnostic))

print("PASS upstream runner digests, selectors, duplicate and incomplete results")

# The scheduler tests share fixtures across source files. Ensure the
# index brings in helpers without running their inherited test bodies twice.
import coroutines
from inputs import Inputs, Test

examples = ["channels/ProduceTest", "flow/FlowInvariantsTest", "flow/operators/TimeoutTest",
            "JobTest", "AsyncTest", "unknown/PrivateTest"]
actual = [x for batch in coroutines.batches(examples) for x in batch]
if sorted(examples) != sorted(actual):
    raise AssertionError("A coroutine batch skipped or repeated a selected class")

with tempfile.TemporaryDirectory(prefix="kgo-check-coroutines-") as tmp:
    root = Path(tmp)
    test = Test("flow/Leaf", "kotlinx.coroutines.flow", "Leaf", "runCase", "runCase()",
                "inherited", "3", "flow/Base#Base")
    inputs = Inputs(root, "", "", root, {"flow/Leaf": [test]}, [], {}, coroutines=True)
    prepared = root / "prepared" / "flow"
    prepared.mkdir(parents=True)
    (prepared / "Leaf.kt").write_text("package kotlinx.coroutines.flow\nclass Leaf : Base()\n")
    (prepared / "Base.kt").write_text(
        "package kotlinx.coroutines.flow\nimport kotlinx.coroutines.internal.*\n"
        "open class Base { fun runCase() = withVirtualTime { check(true) } }\n"
    )
    (prepared / "VirtualTime.kt").write_text("package kotlinx.coroutines\n")
    sources = coroutines.prepare(root, inputs, ["flow/Leaf"])
    required = {"Main.kt", "Base.kt", "Leaf.kt", "VirtualTime.kt", "CoroutineTestBase.kt"}
    if {Path(p).name for p in sources} != required:
        raise AssertionError("Missing coroutine test dependencies")
    text = "\n".join((root / "module" / name).read_text() for name in sources)
    if text.count(".`runCase`()") != 1 or "import kotlinx.coroutines.internal.*" not in text:
        raise AssertionError("Unexpected alteration of inherited test source")
    if "class ContextScope(" in text or "check(true)" not in text:
        raise AssertionError("Runtime types and assertions must come from the requested sources")

print("PASS coroutine test groups, inherited fixtures and source preservation")
