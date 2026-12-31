"""Exercise finite Go type sets with no dependency on third-party modules."""
from pathlib import Path
import json
import os
import shutil
import subprocess
import tempfile

fixture = Path(__file__).resolve().parent / "fixtures/typesets"
env = dict(os.environ, GOWORK="off", GOFLAGS="", GOPROXY="off")
if not env.get("GOTOOLCHAIN", "").endswith("-mixgo"):
    raise SystemExit("Activate Kotlin/Go before running this suite.")

with tempfile.TemporaryDirectory(prefix="kgo typesets ") as tmp:
    project = shutil.copytree(fixture, Path(tmp) / "app")

    def go(*args, fail=False):
        p = subprocess.run(["go", *args], cwd=project, env=env, text=True,
                           capture_output=True, timeout=300)
        if bool(p.returncode) != fail:
            raise AssertionError((args, p.stdout, p.stderr))
        return p

    bindings = json.loads(go("kgobind").stdout)
    api = bindings["go/sample.test/sets/api.kt"]
    assert "// omitted: func Empty:" in api and "fun empty(" not in api
    assert "choose(vararg defaultValue: T): T" in api
    assert "strict(x: T): T" in api
    assert go("run", ".").stdout.strip() == "type sets ok"
    go("vet", "./...")
    print("PASS nested and private sets, aliases, exact and underlying types, inferred and explicit calls")

    # Each of these passes ordinary Kotlin type inference, but its resolved
    # representation must be rejected before launching the Go compiler.
    invalid = '''package main
import go.sample.test.sets.api.*
import go.sample.test.sets.bounds.*
import go.slices.max as maximum
import kotlin.go.*
fun inferred() = keep(true)
fun explicit() = choose<DoubleArray>()
fun wrongWidth() = width(3)
fun excludedName() = exact(Other(42))
fun intersection() = strict(Code(3))
fun excludedSlice() = keep("abc".encodeToByteArray().asGoSlice())
fun nullable() = choose<Int?>()
fun wrongSecond() = both(5,5)
fun wrongElem() = first(arrayOf(true).asGoSlice())
fun nestedType(x: Cell<Boolean>) = 1
fun raw() = load(false, false)
fun throwing() = loadOrThrow(false, false)
fun result() = loadResult(false, false)
fun sliceKey() = same("a".encodeToByteArray().asGoSlice(), "b".encodeToByteArray().asGoSlice())
fun mapKey() = same(index(), index())
fun structKey() = same(makeBag(), makeBag())
fun notOrdered() = maximum(arrayOf(true, false).asGoSlice())
'''
    (project / "Negative.kt").write_text(invalid)
    errors = go("build", ".", fail=True).stderr
    for line, text in enumerate(invalid.splitlines(), 1):
        if text.startswith("fun "):
            assert any(f"Negative.kt:{line}:" in d and "KGO_TYPE_SET:" in d
                       for d in errors.splitlines()), (line, errors)
    assert "kotlin.Int does not satisfy Go constraint int32" in errors, errors
    assert "Other does not satisfy Go constraint sample.test/sets/bounds.Code" in errors, errors
    assert "kotlin.Int? does not satisfy" in errors, errors
    assert "B = kotlin.Int" in errors and "E = kotlin.Boolean" in errors, errors
    assert errors.count("Go constraint comparable") >= 3, errors
    print("PASS invalid values, containers, generic structs and all error views rejected at Kotlin source locations")
