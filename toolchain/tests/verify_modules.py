"""Separate Kotlin compilation, module metadata, ABI caches and mixed builds."""
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile


with tempfile.TemporaryDirectory(prefix="kgo modules ") as tmp:
    base = Path(tmp).resolve()
    env = dict(os.environ, GOWORK="off", GOFLAGS="", GOENV="off", GOPROXY="off",
               KGO_CACHE=str(base / ".cache"), KGO_TRACE="1", GOSUMDB="off")
    if not env.get("GOTOOLCHAIN", "").endswith("-mixgo"):
        raise SystemExit("Activate Kotlin/Go first")

    def put(path, text):
        p = base / path
        p.parent.mkdir(exist_ok=True, parents=True)
        p.write_text(text)
        return p

    def go(project, *args, fail=False, **settings):
        run = subprocess.run(["go", *args], cwd=base / project, text=True, capture_output=True,
                             env={**env, **settings}, timeout=330)
        if (run.returncode != 0) != fail:
            raise AssertionError((project, args, run.returncode, run.stdout, run.stderr))
        return run

    def mod(name, requires=(), replaces=()):
        return put(name + "/go.mod", f"module example.test/{name}\n\ngo 1.26.0\n\n" +
                   "".join(f"require example.test/{other} v1.0.0\n" for other in requires) +
                   "".join(f"replace example.test/{other} => ../{other}\n" for other in replaces))

    def assert_cache(r, starts, hits):
        got = r.stderr.count("kgo: starting K2"), r.stderr.count("kgo: K2 cache hit")
        if got != (starts, hits):
            raise AssertionError((got, (starts, hits), r.stderr))

    mod("lib")
    api = """package dev.counter
internal fun secret() = 37
fun number(delta: Int = 1) = secret() + delta
fun <T> identity(item: T): T = item
class Box(val n: Int) { fun read() = n + 1 }
val greeting = "hello"
"""
    lib = put("lib/api/Counter.kt", api)
    put("lib/api/Bad_test.kt", "package dev.counter\nfun nope() = wrongTestOnlyName()\n")
    mod("unrelated", ["missing"])
    put("unrelated/Unused.kt","package unrelated\nimport missing.package.api\nfun unused() = api()\n")
    put("unrelated/Bad.kt", "package unused\nimport bad.\n this won't compile\n")
    app = mod("app", replaces=["lib", "unrelated"])
    main = """import dev.counter.number as count
import dev.counter.Box
import dev.counter.greeting
import dev.counter.identity
fun main() = println(greeting + identity(Box(count(4))).read().toString())
"""
    src = put("app/Main.kt", main)
    go("app", "mod", "tidy")
    assert "require example.test/lib v0." in app.read_text() and "require example.test/unrelated" not in app.read_text()
    original = app.read_bytes()
    go("app", "mod", "tidy", "-diff")
    assert app.read_bytes() == original
    r = go("app", "run", ".")
    assert r.stdout == "hello42\n", r
    assert_cache(r, 2, 0)
    assert "unrelated" not in r.stderr
    assert_cache(go("app", "run", "."), 0, 2)
    print("PASS Kotlin import, alias, generic, property, class, unrelated module and library test isolation", flush=True)
    lib.write_text(api.replace("37", "45"))
    r = go("app", "run", ".")
    assert r.stdout == "hello50\n", r
    assert_cache(r, 1, 1)
    lib.write_text(api + "fun additionalApi() = 0\n")
    r = go("app", "run", ".")
    assert r.stdout == "hello42\n", r
    assert_cache(r, 2, 0)
    print("PASS implementation changes reuse the client ABI cache, API changes invalidate it", flush=True)
    lib.write_text(api)
    src.write_text("import dev.counter.secret\nfun main() = println(secret())\n")
    denied = go("app", "build", ".", fail=True)
    assert "secret" in denied.stderr and ("private" in denied.stderr or "internal" in denied.stderr), denied
    src.write_text(main)
    bad = put("lib/other/Broken.kt", "package other\nfun failed() = unreferencedButInvalid()\n")
    assert "unreferencedButInvalid" in go("app", "build", ".", fail=True).stderr
    bad.unlink()
    print("PASS Kotlin internal visibility and whole-module diagnostics", flush=True)

    # Kotlin package cycles and internal imports remain legal within
    # one module, even when consumed through another module's public API.
    internal = put("lib/helper/Helper.kt", """package dev.helper
import dev.counter.isPositive
internal fun check(n: Int) = isPositive(n)
""")
    lib.write_text("""package dev.counter
import dev.helper.check
internal fun isPositive(n: Int) = n > 0
inline fun <T> through(f: () -> T) = f()
fun number(delta: Int = 1) = if (check(delta)) 41 + delta else 0
""")
    src.write_text("import dev.counter.*\nfun main() = println(through { number() })\n")
    cycle = go("app", "run", ".")
    assert cycle.stdout == "42\n" and "SCC" in cycle.stderr, cycle
    go("app", "mod", "vendor")
    assert (base / "app/vendor/example.test/lib/helper/Helper.kt").is_file()
    apart = base / "detached"
    (base / "lib").rename(apart)
    try:
        native = go("app", "run", "-mod=vendor", ".", GOMODCACHE=str(base / "unused-cache"))
        assert native.stdout == "42\n", native
        assert_cache(go("app", "run", "."), 0, 2)
    finally:
        apart.rename(base / "lib")
    (base / "app/vendor").rename(base / "archived-vendor")
    print("PASS offline vendor copy of a cyclic Kotlin library without the original replacement", flush=True)
    internal.unlink()
    lib.write_text(api)
    src.write_text(main)
    print("PASS imported cyclic library with internal calls, inline and default arguments", flush=True)

    mod("goclient", ["lib"], ["lib"])
    put("goclient/main.go", '''package main
import (
    "fmt"
    api "example.test/lib/api"
)
func main() { fmt.Println(api.Number(5)) }
''')
    put("goclient/main_test.go", '''package main
import ("testing"; lib "example.test/lib/api")
func TestNative(t *testing.T) { if lib.Number(5)!=42 {t.Fatal("native ABI")} }
''')
    go("goclient", "mod", "tidy")
    assert go("goclient", "run", ".").stdout == "42\n"
    go("goclient", "test", "-count=1", "./...")
    go("goclient", "vet", "./...")
    assert "example.test/lib/api" in go("goclient", "list", "-deps", ".").stdout
    assert app.read_bytes() == original and not list((base / "lib").rglob("*.go"))
    # Selecting the library itself includes its (deliberately bad) test
    # sources, unlike building/testing the Go consumer.
    assert "wrongTestOnlyName" in go("goclient", "test", "example.test/lib/api", fail=True).stderr
    print("PASS Go-only client builds, tests, vets and lists a Kotlin-only dependency", flush=True)

    mod("mid", ["lib"], ["lib"])
    put("mid/Mid.kt", "package dev.mid\nfun result() = dev.counter.number(4) + 1\n")
    mod("app", ["mid"], ["mid", "lib"])
    src.write_text("import dev.mid.result\nfun main() = println(result())\n")
    go("app", "mod", "tidy")
    r = go("app", "run", ".")
    assert r.stdout == "42\n" and r.stderr.count("kgo: module ") == 3, r
    print("PASS transitive Kotlin dependencies and the main module's local replacements", flush=True)

    mod("app")
    mod("mid")
    work = put("go.work", "go 1.26.0\n\nuse (\n\t./app\n\t./mid\n\t./lib\n\t./unrelated\n)\n")
    snapshot = {p: p.read_bytes() for p in [app, work, base / "lib/go.mod", base / "mid/go.mod"]}
    r = go("app", "run", ".", GOWORK="auto")
    assert r.stdout == "42\n" and "unrelated" not in r.stderr, r
    go("", "build", "-o", str(base / "app-bin"), "./app", GOWORK=str(work))
    assert subprocess.check_output([base / "app-bin"], text=True) == "42\n"
    go("", "test", "./app/...", "./mid/...", GOWORK=str(work))
    assert all(p.read_bytes() == content for p, content in snapshot.items())
    print("PASS go.work, workspace-root targets and no persistent runtime edits", flush=True)

    # A real Go file proxy exercises module selection and a cold, read-only
    # module cache without any network access or changes to the user's cache.
    path, version = "offline.example/module", "v1.0.0"
    dep = f"module {path}\n\ngo 1.26.0\n"
    rel = f"proxy/{path}/@v/"
    put(rel + version + ".info", '{"Version":"v1.0.0","Time":"2026-01-01T00:00:00Z"}')
    put(rel + version + ".mod", dep)
    with zipfile.ZipFile(base / (rel + version + ".zip"), "w") as z:
        z.writestr(path + "@" + version + "/go.mod", dep)
        z.writestr(path + "@" + version + "/v/Value.kt", "package offline.api\nfun answer() = 42\n")
    put("download/go.mod", f"module example.test/download\n\ngo 1.26.0\n\nrequire {path} {version}\n")
    put("download/Use.kt", "import offline.api.answer\nfun main() = println(answer())\n")
    options = dict(GOMODCACHE=str(base / ".modules"), GOPROXY=(base / "proxy").as_uri())
    go("download", "mod", "tidy", **options)
    assert path + " " + version + " h1:" in (base / "download/go.sum").read_text()
    cache = base / ".modules" / (path + "@" + version)
    saved = {p: p.read_bytes() for p in cache.rglob("*") if p.is_file()}
    assert len(saved) == 2
    options["GOPROXY"] = "off"
    assert go("download", "run", ".", **options).stdout == "42\n"
    assert_cache(go("download", "run", ".", **options), 0, 2)
    assert saved == {p: p.read_bytes() for p in cache.rglob("*") if p.is_file()}
    # The Go command creates read-only directories by default.
    for d in [cache, *cache.rglob("*")]:
        if d.is_dir():
            d.chmod(0o755)
    print("PASS cold proxy, go.sum, read-only dependency and offline K2 cache reuse", flush=True)

    # A module SCC first infers headers together, then each owner is checked
    # separately. This must not leak an internal declaration to its neighbour.
    put("lib/api/Loop.kt", "package dev.counter\nimport dev.mid.result\nfun loop() = result()\n")
    r = go("app", "run", ".", GOWORK=str(work))
    assert r.stdout == "42\n" and "kotlin: SCC" in r.stderr, r
    assert go("app", "run", ".", GOWORK=str(work)).stdout == "42\n"
    put("mid/Mid.kt", "package dev.mid\nimport dev.counter.secret\nfun result() = secret()\n")
    denied = go("app", "build", ".", fail=True, GOWORK=str(work))
    assert "secret" in denied.stderr and ("private" in denied.stderr or "internal" in denied.stderr), denied
    assert all(path.read_bytes() == data for path, data in snapshot.items())
    print("PASS cross-module cycle, warm reuse and internal visibility", flush=True)
