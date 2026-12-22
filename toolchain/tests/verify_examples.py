"""Check the complete mixed project, incremental rebuilds and Go imports."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import time

repo = Path(__file__).resolve().parents[2]
env = dict(os.environ, KGO_TRACE="1", GOWORK="off", GOFLAGS="")
for key in ("KGO_NOCACHE", "KGO_DUMP_IR", "KGO_PRINT_PROJECTION"):
    env.pop(key, None)


def run(*args, expect_error=None):
    result = subprocess.run(args, cwd=app, env=env, capture_output=True, text=True, timeout=180)
    if expect_error is None:
        ok = result.returncode == 0
    else:
        ok = result.returncode != 0 and expect_error in result.stderr
    if not ok:
        raise RuntimeError(f"{args}: {result.returncode}\n{result.stdout}\n{result.stderr}")
    return result


def build(cache_hit, expected):
    start = time.monotonic()
    result = run("go", "build", "-o", binary, ".")
    elapsed = time.monotonic() - start
    marker = "kgo: K2 cache hit" if cache_hit else "kgo: starting K2"
    if marker not in result.stderr:
        raise AssertionError(result.stderr)
    output = run(binary).stdout.strip()
    if output != expected:
        raise AssertionError(output)
    print(f"PASS {marker} ({elapsed:.3f}s) {output}", flush=True)


with tempfile.TemporaryDirectory(prefix="kgo-arena-") as tmp:
    app = Path(tmp) / "arena"
    binary = str(Path(tmp) / "run-arena")
    shutil.copytree(repo / "examples/arena", app, ignore=shutil.ignore_patterns("arena", "*.test"))
    original = {p: p.read_bytes() for p in app.rglob("*") if p.is_file()}
    build(False, "ADA@10 -> ADA@16, owner=server")
    build(True, "ADA@10 -> ADA@16, owner=server")
    print(run("go", "test", "-count=1", "-v", "./...").stdout, flush=True)
    run("go", "vet", "./...")
    if {p: p.read_bytes() for p in app.rglob("*") if p.is_file()} != original:
        raise AssertionError("build changed project files")
    go = app / "world/world.go"
    go.write_text(go.read_text().replace("return n * 2", "return n * 3"))
    build(True, "ADA@10 -> ADA@19, owner=server")
    kt = app / "rules/Step.kt"
    kt.write_text(kt.read_text().replace("Delta(amount)", "Delta(amount + 1)"))
    build(False, "ADA@10 -> ADA@22, owner=server")
    go.write_text(go.read_text().replace("Delta(n int32)", "Delta(n string)").replace("return n * 3", "return 0"))
    failure = run("go", "build", ".", expect_error="type mismatch")
    if "Step.kt:" not in failure.stderr or "kgo: starting K2" not in failure.stderr:
        raise AssertionError(failure.stderr)
    print("PASS Go signature invalidates K2 and points to Step.kt", flush=True)

    app = Path(tmp) / "uuid"
    shutil.copytree(repo / "examples/uuid", app)
    print(run("go", "test", "-v", "-count=1", ".").stdout, flush=True)
