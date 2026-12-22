"""Run Kotlin annotations, Kotlin test-only sources and ordinary Go tests in one SDK."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

repo = Path(__file__).resolve().parents[2]
if not os.environ.get("GOTOOLCHAIN", "").endswith("-mixgo"):
    raise SystemExit("Activate a Kotlin/Go toolchain before testing.")

with tempfile.TemporaryDirectory(prefix="kgo-joint-tests-") as temp:
    root = Path(temp)
    project = shutil.copytree(repo / "examples/kotlintests", root / "project")
    (root / "rt").symlink_to(repo / "rt", target_is_directory=True)
    module = project / "go.mod"
    module.write_text(module.read_text() + "\nrequire github.com/evil-kt/kgo/rt v0.0.0\n"
                      "replace github.com/evil-kt/kgo/rt => ../rt\n")
    env = dict(os.environ, GOPROXY="off", GOWORK="off", GOFLAGS="", KGO_TRACE="1",
               KGO_CACHE=str(root / "cache"))
    race = ["-race"] if env.get("KGO_TEST_RACE") == "1" else []

    def go(*args, success=True):
        result = subprocess.run(["go", *args], cwd=project, env=env, timeout=300, text=True,
                                capture_output=True)
        if (result.returncode == 0) != success:
            raise AssertionError(f"{args}\n" + result.stdout + result.stderr)
        return result.stdout, result.stderr

    def check(text, *parts):
        for part in parts:
            if part not in text:
                raise AssertionError(f"Missing {part!r}\n{text}")

    # A test-only edge back to a mixed cyclic package must not move its
    # test entry points into the generated production package.
    for directory, name, source in (
        ("left", "Left.kt", """package left
import right.pong
fun ping(n: Int): Int = if (n == 0) 0 else 1 + pong(n - 1)
"""),
        ("right", "Right.kt", """package right
import left.ping
fun pong(n: Int): Int = if (n == 0) 0 else 1 + ping(n - 1)
"""),
        ("left", "Left_test.kt", """package left
import kotlin.test.*
import right.pong
@Test fun facade() { assertEquals(12, ping(8) + pong(4)) }
"""),
        ("standalone", "Only_test.kt", """package standalone
import kotlin.test.*
@Test fun standalone() { assertEquals(listOf(2,4), listOf(1,2).map { it * 2 }) }
"""),
        ("calc", "Support_test.kt", """package calc
fun testOnlyValue(): Int = 7
"""),
    ):
        folder = project / directory
        folder.mkdir(exist_ok=True)
        (folder / name).write_text(source)

    # Generated helpers should be visible from Go tests in the same package.
    native = project / "calc/glue_test.go"
    native.write_text(native.read_text() + """
func TestKotlinSupport(t *testing.T) {
    if testOnlyValue() != 7 { t.Fatal("missing test helper") }
}
""")
    out, log = go("test", *race, "-count=1", "-v", "./...")
    check(out, "--- PASS: TestGoCallsKotlin", "--- PASS: TestKotlinSupport",
          "--- PASS: TestArithmetic_bridge", "--- PASS: TestArithmetic_structured",
          "--- SKIP: TestArithmetic_intentionallySkipped", "--- PASS: TestSignedArithmetic",
          "--- PASS: TestFacade", "--- PASS: TestStandalone")
    if out.count("Kotlin cleanup") != 2:
        raise AssertionError(out)
    print("PASS Go/Kotlin tests, per-test objects, hooks, ignored tests, suspension and SCCs", flush=True)

    out, log = go("list", "-json", "./calc")
    package = json.loads(out)
    check(log, "K2 cache hit")
    expected = {"glue_test.go", "zz_kgo_Arithmetic_test.bir", "zz_kgo_Support_test.bir",
                "zz_kgo_ArithmeticChecks_annotated_test.bir"}
    if set(package["TestGoFiles"]) != expected or "testing" not in package["TestImports"]:
        raise AssertionError(package)
    if "testing" in package.get("Imports", []) or set(package["GoFiles"]) & expected:
        raise AssertionError(package)
    go("vet", "./...")
    profile = root / "coverage.out"
    go("test", "-coverprofile=" + str(profile), "./calc")
    coverage = profile.read_text()
    if "mixgo-zz_kgo_Arithmetic.bir.go:" not in coverage or "_test.bir.go:" in coverage:
        raise AssertionError(coverage)
    if list(project.rglob("mixgo-*.go")):
        raise AssertionError("coverage wrote Go sources into the project")
    print("PASS test import isolation and test classification on a K2 cache hit", flush=True)

    out, _ = go("test", "-count=1", "-run", "^TestArithmetic_bridge$", "-v", "./calc")
    check(out, "--- PASS: TestArithmetic_bridge")
    if out.count("=== RUN") != 1:
        raise AssertionError(out)
    kt = project / "calc/Arithmetic_test.kt"
    text = kt.read_text().replace("assertEquals(42, twice(nextForTest(seed)))",
                                  'assertEquals(99, twice(nextForTest(seed)), "changed fixture")')
    kt.write_text(text)
    out, log = go("test", "-run", "^TestArithmetic_bridge$", "-v", "./calc", success=False)
    check(out + log, "--- FAIL: TestArithmetic_bridge", "changed fixture", "Arithmetic_test.kt:", "Kotlin cleanup")
    print("PASS Go -run filtering and Kotlin assertion failure with source position and teardown", flush=True)

    # A broken test-only file is invisible to build and run but breaks go test.
    kt.write_text("package calc\nfun broken() = unresolvedTestSymbol()\n")
    binary = root / "application"
    _, log = go("build", "-o", binary, ".")
    if "_test.bir" in log or subprocess.check_output([binary], text=True) != "42\n":
        raise AssertionError(log)
    out, _ = go("run", ".")
    check(out, "42")
    out, log = go("test", "./calc", success=False)
    check(out + log, "unresolvedTestSymbol")
    if list(project.rglob("*.bir")) or list(project.rglob("zz_kgo_*.go")):
        raise AssertionError("test output leaked into the source tree")
    print("PASS build and run exclude _test.kt and keep the module clean", flush=True)
