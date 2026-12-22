"""Exercise Go 1.27 syntax both inside and outside a Kotlin/Go package cycle."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

repo = Path(__file__).resolve().parents[2]
env = dict(os.environ, GOFLAGS="", GOWORK="off", GOPROXY="off")
env.pop("KGO_TRACE", None)
version = env.get("GOTOOLCHAIN", "").removesuffix("-mixgo")
if version == "go1.26.5":
    print("Go 1.27 syntax checks do not apply to", version)
    raise SystemExit(0)
if not version.startswith("go1.27."):
    raise SystemExit("Activate a Kotlin/Go toolchain first")


def run(*args, fail=False):
    result = subprocess.run(["go", *args], cwd=app, env=env, capture_output=True,
                            text=True, timeout=180)
    if (result.returncode != 0) != fail:
        raise RuntimeError(f"go {args}: {result.returncode}\n{result.stdout}\n{result.stderr}")
    return result


with tempfile.TemporaryDirectory(prefix="kgo-127-") as tmp:
    app = Path(tmp) / "arena"
    shutil.copytree(repo / "examples/arena", app, ignore=shutil.ignore_patterns("demo", "*.test"))
    run("mod", "edit", "-go=1.27.0")
    # This file enters the ordinary Go parser.
    (app / "local.go").write_text("""package main
type local struct{}
func (local) Echo[T any](x T) T { return x }
""")
    # The world <-> rules cycle moves this file through the .bir decoder.
    (app / "world/generic.go").write_text("""package world

type Embedded struct { Vec }
func (v Vec) Offset[T ~int | ~int32](n T) T { return T(v.X) + n }
func AddOffset(x, n int32) int32 { return Embedded{X:x}.Offset(n) }
""")
    (app / "rules/Offset.kt").write_text("""package rules
import world.AddOffset
fun offset(x: Int): Int = AddOffset(x, 3)
""")
    (app / "generic_test.go").write_text("""package main
import (
    "testing"
    "arena.local/demo/rules"
    "arena.local/demo/world"
)

func TestGo127GenericMethods(t *testing.T) {
    v := world.Join("Ada").Position
    if (local{}).Echo(rules.Offset(8)) != 11 || v.Offset[int](5) != 15 {
        t.Fatal("lost method type arguments in a mixed cycle")
    }
}
""")
    binary = str(Path(tmp) / "arena")
    run("build", "-o", binary, ".")
    if not run("version", "-m", binary).stdout.splitlines()[0].endswith(version):
        raise AssertionError("binary was produced by the wrong Go SDK")
    result = run("test", "-v", "-count=1", "-run", "TestGo127GenericMethods", "./...")
    if "--- PASS: TestGo127GenericMethods" not in result.stdout:
        raise AssertionError(result.stdout)
    run("vet", "./...")
    print("PASS", version, "generic methods, promoted fields, Kotlin callback, go vet", flush=True)

    # The compiler must still enforce the module's requested language level.
    run("mod", "edit", "-go=1.26.0")
    failure = run("build", "-o", binary, ".", fail=True)
    for message in ("world/generic.go", "generic method requires go1.27", "promoted field"):
        if message not in failure.stderr:
            raise AssertionError(failure.stderr)
    print("PASS", version, "Go 1.26 language version enforced inside the cycle", flush=True)
