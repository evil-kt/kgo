"""Signature reachability, structural Go interfaces and callable conversions."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
if not os.environ.get("GOTOOLCHAIN", "").endswith("-mixgo"):
    raise SystemExit("Activate Kotlin/Go before running this suite.")


def go(*args, fail=False, **options):
    result = subprocess.run(["go", *args], cwd=project, env={**env, **options},
                            text=True, capture_output=True, timeout=360)
    if (result.returncode != 0) != fail:
        raise AssertionError((args, result.returncode, result.stdout, result.stderr[-4000:]))
    return result


with tempfile.TemporaryDirectory(prefix="kgo methods ") as tmp:
    root = Path(tmp)
    project = shutil.copytree(HERE / "fixtures/interop", root / "app")
    env = dict(os.environ, GOWORK="off", GOENV="off", GOFLAGS="", GOPROXY="off",
               KGO_CACHE=str(root / "cache"), KGO_TRACE="1")
    for key in ("KGO_DUMP_IR", "KGO_DUMP_AST", "KGO_NOCACHE", "KGO_PRINT_PROJECTION"):
        env.pop(key, None)
    original = {p: p.read_bytes() for p in project.rglob("*") if p.is_file()}
    go("mod", "tidy", "-diff")
    models = json.loads(go("kgobind", "-model").stdout)
    prefix = "demo.test/interop"
    api = models[prefix + "/api"]
    peer = models[prefix + "/peer"]
    deps = {p["path"]: p for p in api["native"]["dependencies"]}
    base = deps[prefix + "/base"]
    assert base["name"] == "original" and not base["funcs"] and not base["values"]
    assert "Unrelated" not in {t["name"] for t in base["types"]}
    assert any(t["name"] == "Transform.Twice" for t in base["native"]["sources"])
    shapes = {f["name"]: f["params"][0]["type"].get("projection") for f in api["funcs"] if f.get("params")}
    assert shapes["Both"] and shapes["Both"] == shapes["Direct"]
    assert shapes["Plus"] and shapes["Plus"] == shapes["Again"]
    assert not shapes["Hidden"] and not shapes["Opaque"]
    edge = "@interfaces." + shapes["Plus"]
    methods = {t["name"]: {m["iface"]: m["viaPointer"] for m in t.get("implements", [])} for t in peer["types"]}
    assert methods["Child"][edge] and methods["Worker"][edge]
    assert all(edge not in methods[name] for name in ("Wrong", "Narrow", "NewName"))
    headers = json.loads(go("kgobind").stdout)
    api_kt = headers["go/" + prefix + "/api.kt"]
    base_kt = headers["go/" + prefix + "/base.kt"]
    assert "class Unrelated" not in base_kt and "fun notImported" not in base_kt
    assert "public fun interface Transform" in base_kt and "fun interface Action<T>" in api_kt
    assert "GoSlice" in base_kt and "typealias NumberBox" in api_kt
    assert "// omitted: func Hidden" in api_kt and "fun hidden(" not in api_kt
    assert "package kotlin.go.interfaces" in headers["go/@interfaces.kt"]
    print("PASS reachable signatures, aliases, imported methods, pointer sets and literal identity", flush=True)

    first = go("run", ".")
    assert first.stdout == "OK\n" and "starting K2" in first.stderr, first
    hot = go("run", ".")
    assert hot.stdout == first.stdout and "K2 cache hit" in hot.stderr, hot
    flags = ["-race"] if os.getenv("KGO_TEST_RACE") == "1" else []
    go("test", *flags, "-count=1", "./...")
    go("vet", "./...")
    assert original == {p: p.read_bytes() for p in project.rglob("*") if p.is_file()}
    print("PASS implicit/explicit SAM, generic callback, varargs, mixed package and stable client ABI", flush=True)

    # A syntactically incomplete program must not remove foreign declarations.
    bad = project / "Bad.kt"
    bad.write_text("fun broken() = missing(\n")
    assert json.loads(go("kgobind").stdout) == headers
    bad.write_text("""import go.demo.test.interop.api.*
import go.demo.test.interop.peer.*
fun byValue() = plus(valueRow(), 1)
fun wrong() = plus(Wrong(), 1)
fun narrow() = plus(Narrow(), 1)
fun defined() = plus(NewName(), 1)
fun badReturn() = twice({ "wrong" }, 0)
fun sealedMethod() = opaque(null)
""")
    err = go("build", ".", fail=True).stderr
    for line in range(3, 9):
        assert f"Bad.kt:{line}:" in err, err
    bad.write_text("""import go.demo.test.interop.api.plus
class Incompatible { fun add(value: String): Int = value.length }
fun reject() = plus(Incompatible(), 1)
""")
    err = go("build", ".", fail=True).stderr
    assert "KGO_INTERFACE" in err and "Bad.kt:3:" in err and "add(" in err, err
    bad.write_text("""import go.demo.test.interop.api.describe
class WrongText { fun string(): Int = 42 }
fun reject() = describe(WrongText())
""")
    err = go("build", ".", fail=True).stderr
    assert "KGO_INTERFACE" in err and "Bad.kt:3:" in err and "string(" in err, err
    bad.write_text("""import go.demo.test.interop.api.describe
class Ambiguous {
    fun string(): String = "one"
    override fun toString(): String = "two"
}
fun reject() = describe(Ambiguous())
""")
    err = go("build", ".", fail=True).stderr
    assert "KGO_INTERFACE" in err and "Bad.kt:6:" in err and "ambiguous methods for String" in err, err
    bad.unlink()
    print("PASS invalid method sets, hidden methods and callback result mismatches are rejected", flush=True)

    # Change only the declaration behind two aliases. A stale K2 entry
    # must not let a previously callable method through the header cache.
    target = project / "base/types.go"
    target.write_text(target.read_text().replace("Add(n int)", "Changed(n int)"))
    changed = json.loads(go("kgobind").stdout)
    assert "fun changed(" in changed["go/" + prefix + "/base.kt"]
    failure = go("build", ".", fail=True)
    assert "starting K2" in failure.stderr and "Main.kt:" in failure.stderr, failure
    target.write_bytes(original[target])
    assert go("run", ".").stdout == "OK\n"
    print("PASS indirect API edit invalidates method sets and K2, restored inputs recover", flush=True)
