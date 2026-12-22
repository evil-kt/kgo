"""Exercise the activated go driver against offline copies, including Kotlin-only imports."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

repo = Path(__file__).resolve().parents[2]
env = dict(os.environ, GOWORK="off", GOPROXY="off", GOFLAGS="", GOSUMDB="off", GOENV="off")
if not env.get("GOTOOLCHAIN", "").endswith("-mixgo"):
    raise SystemExit("Activate Kotlin/Go first")


def go(cwd, *args, fail=False):
    r = subprocess.run(["go", *args], cwd=cwd, env=env, text=True, capture_output=True, timeout=240)
    if (r.returncode != 0) != fail:
        raise AssertionError((args, r.returncode, r.stdout, r.stderr))
    return r


with tempfile.TemporaryDirectory(prefix="kt module imports ") as temp:
    base = Path(temp)
    project = base / "app"
    project.mkdir()
    for name in ["alpha", "beta"]:
        dep = base / name
        dep.mkdir()
        (dep / "go.mod").write_text(f"module offline.example/{name}\n\ngo 1.26.0\n")
        (dep / "lib.go").write_text(f"package {name}\nfunc Tagged(s string) string {{return s+\"-{name}\"}}\n")

    mod = project / "go.mod"
    mod.write_text("module sample.org/app\n\ngo 1.26.0\n\n"
                   "require offline.example/alpha v1.0.0\n"
                   "replace offline.example/alpha => ../alpha\n"
                   "replace offline.example/beta => ../beta\n")
    (project / "zz_kgo_imports.go").write_text("package main\n// Keep the user's file.\n")
    (project / "main.go").write_text('package main\nimport "fmt"\nfunc main(){fmt.Println(Msg())}\n')
    src = project / "Mix.kt"
    src.write_text("import go.offline.example.alpha.tagged as label\nfun msg() = label(\"OK\")\n")
    tests = project / "Checks_test.kt"
    tests.write_text("import go.offline.example.beta.*\nfun checkTag() = tagged(\"test\")\n")
    nested = project / "inner"
    nested.mkdir()
    (nested / "go.mod").write_text("module not.included\n")
    (nested / "Bad.kt").write_text("import go.bad.library.fn\n")

    def snapshot():
        return {f.relative_to(project): f.read_bytes() for f in project.rglob("*")
                if f.is_file() and f.name not in {"go.mod", "go.sum", "alt.mod", "alt.sum"}}

    original = snapshot()
    before = mod.read_bytes()
    diff = go(base, "-C", "app", "mod", "tidy", "-diff", fail=True)
    assert "offline.example/beta" in diff.stdout and mod.read_bytes() == before
    alt = project / "alt.mod"
    alt.write_bytes(before)
    go(project, "mod", "tidy", "-modfile=alt.mod")
    assert "offline.example/beta v0." in alt.read_text() and mod.read_bytes() == before
    go(project, "mod", "tidy")
    kept = mod.read_bytes()
    assert "offline.example/alpha v1.0.0" in mod.read_text() and "offline.example/beta v0." in mod.read_text()
    go(base, "mod", "tidy", "--C=app", "-diff")
    go(base, "mod", "tidy", "-C", "app", "-diff")
    conflict = go(project, "mod", "tidy", "-overlay=missing.json", fail=True)
    assert "-overlay" in conflict.stderr
    assert kept == mod.read_bytes() and snapshot() == original
    go(project, "mod", "vendor", "-o", str(base / "vendored"))
    for name in ["alpha", "beta"]:
        assert (base / "vendored/offline.example" / name / "lib.go").is_file()
    assert go(project, "run", ".").stdout == "OK-alpha\n"
    assert snapshot() == original
    offline = base / "offline"
    shutil.copytree(project, offline)
    go(offline, "mod", "vendor")
    stored = {p: p.read_bytes() for p in (offline / "vendor").rglob("*") if p.is_file()}
    # Changing the replace target must not affect the vendored build.
    alpha = base / "alpha/lib.go"
    saved = alpha.read_bytes()
    alpha.write_text('package alpha\nfunc Tagged(s string) string {return "not-vendored"}\n')
    assert go(offline, "run", ".").stdout == "OK-alpha\n"
    assert go(offline, "run", "-mod=vendor", ".").stdout == "OK-alpha\n"
    assert go(offline, "run", "-mod=readonly", ".").stdout == "not-vendored\n"
    alpha.write_bytes(saved)
    assert stored == {p: p.read_bytes() for p in (offline / "vendor").rglob("*") if p.is_file()}
    print("PASS implicit and explicit vendor selection, readonly opt-out and untouched stored sources", flush=True)
    print("PASS tidy, -diff, -modfile, vendor, test-only imports, replacements and nested module boundaries", flush=True)

    tests.write_text("fun checkTag() = true\n")
    go(project, "mod", "tidy")
    assert "offline.example/beta v0." not in mod.read_text() and "offline.example/alpha v1.0.0" in mod.read_text()
    old = mod.read_bytes()
    src.write_text("import go.unknown.example.lib.call\n")
    assert "go.unknown.example.lib" in go(project, "mod", "tidy", fail=True).stderr
    assert mod.read_bytes() == old
    src.write_text("fun msg() = \"clean\"\n")
    go(project, "mod", "tidy")
    assert "require" not in mod.read_text()
    print("PASS release unused imports and fail closed on an unknown dependency", flush=True)

    pure = base / "kotlin-only"
    pure.mkdir()
    (pure / "go.mod").write_bytes(before)
    (pure / "Main.kt").write_text('import go.offline.example.alpha.tagged\nfun main() = println(tagged("pure"))\n')
    go(pure, "mod", "tidy")
    assert "offline.example/alpha v1.0.0" in (pure / "go.mod").read_text()
    assert not list(pure.glob("*.go"))
    print("PASS Kotlin-only package without a generated Go file", flush=True)

    rt = "github.com/evil-kt/kgo/rt"
    with (pure / "go.mod").open("a") as fp:
        fp.write(f'\nrequire {rt} v0.0.0\nreplace {rt} => "{repo / "rt"}"\n')
    go(pure, "mod", "tidy")
    assert rt+" v0.0.0" in (pure / "go.mod").read_text()
    assert go(pure, "run", ".").stdout == "pure-alpha\n"
    print("PASS explicit Kotlin runtime dependency and executable without a .go file", flush=True)

    spelled = base / "qualified"
    spelled.mkdir()
    (spelled / "go.mod").write_bytes(before)
    (spelled / "Main.kt").write_text(
        '@file:gokotlin.GoBlankImport("offline.example/beta")\n'
        'fun main() {\n'
        '    // go.nonexistent.bad.noise()\n'
        '    check("go.nonexistent.bad.noise()".length > 0)\n'
        '    println("${go.offline.example.alpha.tagged("OK")}")\n'
        '}\n')
    go(spelled, "mod", "tidy")
    assert "offline.example/beta v0." in (spelled / "go.mod").read_text()
    assert go(spelled, "run", ".", "-modfile=this-is-a-program-argument").stdout == "OK-alpha\n"
    print("PASS qualified names inside templates, side-effect imports and program flag isolation", flush=True)
    # This control preserves the real dependency even without the original
    # Go test's uuid import, when its pinned module is in the local cache.
    uuid = base / "uuid"
    shutil.copytree(repo / "examples/uuid", uuid, ignore=shutil.ignore_patterns("main_test.go"))
    if (Path(env.get("GOMODCACHE", "")) / "github.com/google/uuid@v1.6.0").is_dir():
        (uuid / "go.sum").write_text("")
        go(uuid, "mod", "tidy")
        assert "github.com/google/uuid v1.6.0 h1:" in (uuid / "go.sum").read_text()
        assert "github.com/google/uuid v1.6.0" in (uuid / "go.mod").read_text()
        assert len(go(uuid, "run", ".").stdout.strip()) == 36
        print("PASS Kotlin-only third-party UUID import and go.sum", flush=True)
