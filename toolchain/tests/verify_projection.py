"""Native Kotlin declarations, identity, ABI conversions and negative diagnostics."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

here = Path(__file__).resolve().parent
repo = here.parents[1]
fixture = here / "fixtures/projection"
if not os.environ.get("GOTOOLCHAIN", "").endswith("-mixgo"):
    raise SystemExit("Activate Kotlin/Go first")

with tempfile.TemporaryDirectory(prefix="kgo projection ") as scratch:
    base = Path(scratch).resolve()
    app = base / "app"
    app.mkdir()
    lib = shutil.copytree(fixture / "geo", base / "lib")
    (lib / "go.mod").write_text("module shapes.test/geo\n\ngo 1.26.0\n")
    (app / "go.mod").write_text("module example.test/objects\n\ngo 1.26.0\n\n"
                                "require shapes.test/geo v1.0.0\nreplace shapes.test/geo => ../lib\n")
    source = app / "Use.kt"
    shutil.copyfile(fixture / "Use.kt", source)
    env = dict(os.environ, GOWORK="off", GOPROXY="off", GOFLAGS="", GOENV="off",
               KGO_TRACE="1", KGO_CACHE=str(base / "compiler cache"))
    for key in ("KGO_NOCACHE", "KGO_DUMP_IR", "KGO_DUMP_AST", "KGO_PRINT_PROJECTION"):
        env.pop(key, None)

    def go(*args, fail=None, **settings):
        r = subprocess.run(["go", *args], cwd=app, env={**env, **settings}, text=True, capture_output=True, timeout=330)
        if (fail is None and r.returncode) or (fail and (not r.returncode or fail not in r.stderr)):
            raise AssertionError((args, r.returncode, r.stdout, r.stderr))
        return r

    go("mod", "tidy")
    go("mod", "tidy", "-diff")
    model = json.loads(go("kgobind", "-model").stdout)["shapes.test/geo"]
    meta = model["native"]
    types = {t["name"]: t for t in meta["types"] if t["path"] == model["path"]}
    assert types["Point"]["comparable"] and not types["Secret"]["comparable"]
    assert "Inc" not in types["Point"]["valueMethods"] and "Inc" in types["Point"]["pointerMethods"]
    assert "Alias" not in types
    positions = {s["name"]: s for s in meta["sources"]}
    for name in ("Point", "Point.Inc", "Point.X", "Alias", "Wrap"):
        entry = positions[name]
        assert name.split(".")[-1] in Path(entry["file"]).read_text().splitlines()[entry["line"] - 1]
    snap = json.loads(go("kgobind").stdout)
    header = snap["go/shapes.test/geo.kt"]
    for decl in ("class Point ", "class PointPtr ", "typealias Alias = Point", "fun parse(ok: Boolean): Pair<Int, GoError?>",
                 "fun parseOrThrow_(ok:", "fun parseResult_(ok:", "fun parseOrThrow()", "fun parseResult()",
                 "kotlin.go.GoMap<", "fun address()", "// go-source "):
        assert decl in header, decl
    assert any("@qualifier.kt" in key for key in snap)
    print("PASS go/types identity, method sets, source locations and IDE projections", flush=True)

    assert go("run", ".").stdout == "OK\n"
    hot = go("run", ".")
    assert hot.stdout == "OK\n" and "projection cache hit" in hot.stderr and "K2 cache hit" in hot.stderr, hot
    quiet = go("run", ".", KGO_TRACE="0")
    assert quiet.stdout == "OK\n" and "kgo: binding " not in quiet.stderr, quiet
    go("vet", "./...")
    print("PASS structs, aliases, generics, callbacks, pointers, slices, maps, nil and raw results", flush=True)

    change = lib / "tagged.go"
    change.write_text("//go:build variant\n\npackage geo\nfunc Tagged(v int) int { return v }\n")
    assert "fun tagged(" not in json.loads(go("kgobind").stdout)["go/shapes.test/geo.kt"]
    tagged = json.loads(go("kgobind", GOFLAGS="-tags=variant").stdout)["go/shapes.test/geo.kt"]
    assert "fun tagged(v: Int): Int" in tagged
    change.write_text(change.read_text().replace("int", "string"))
    changed = json.loads(go("kgobind", GOFLAGS="-tags=variant").stdout)["go/shapes.test/geo.kt"]
    assert "fun tagged(v: String): String" in changed
    assert json.loads(go("kgobind").stdout) == snap
    print("PASS target tags and replacement signature changes invalidate type information", flush=True)

    def negative(name, body):
        p = app / (name + ".kt")
        p.write_text("import go.shapes.test.geo.*\n" + body + "\n")
        return p

    failures = [
        negative("ReadOnly", "fun readOnly() { val p = Point(); p.x = 4 }"),
        negative("Address", "fun address() { val p = Point(); p.inc() }"),
        negative("Temporary", "fun temporary() { new(1, 2).inc() }"),
    ]
    report = go("build", ".", fail="KGO_WRITEBACK")
    for p in failures:
        assert p.name + ":" in report.stderr, report
        p.unlink()
    bad = negative("Compare", "fun compare(a: Secret, b: Secret) = a == b")
    assert "Compare.kt:" in go("build", ".", fail="not comparable").stderr
    bad.write_text("fun broken() = missing(\n")
    assert json.loads(go("kgobind").stdout) == snap
    print("PASS rejected immutable mutation, implicit temporary addresses and non-comparable values", flush=True)

    app = shutil.copytree(repo / "examples/projection", base / "real")
    flags = ["-race"] if os.getenv("KGO_TEST_RACE") == "1" else []
    go("mod", "tidy", "-diff")
    assert go("run", ".").stdout == ("6ba7b810-9dad-11d1-80b4-00c04fd430c8\n"
                                     "copy.example pointer.example\nKotlin/Go|false\n")
    go("test", *flags, "-count=3", "./...")
    go("vet", "./...")
    print("PASS UUID (named array), net/url and partial io.Reader through the activated Go SDK", flush=True)
