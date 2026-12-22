"""Exercise actual go commands against disposable copies of the examples."""
from pathlib import Path
import os
import shutil
import subprocess
import tempfile

root = Path(__file__).resolve().parent
if not os.environ.get("GOTOOLCHAIN", "").endswith("-mixgo"):
    raise SystemExit("Source the project activation script in a subshell first.")
env = dict(os.environ, GOPROXY="off", GOFLAGS="", GOWORK="off")
env.pop("KGO_TRACE", None)


def run(*args, fail=False):
    task = subprocess.run(args, cwd=app, env=env, capture_output=True, text=True, timeout=180)
    if (task.returncode != 0) != fail:
        raise RuntimeError(f"{args} returned {task.returncode}\n{task.stdout}\n{task.stderr}")
    return task


def check(flag, label):
    if not flag:
        raise RuntimeError(label)
    print("PASS", label, flush=True)


def fixture(src, name):
    p = Path(temp) / name
    shutil.copytree(root / src, p, ignore=shutil.ignore_patterns("mixed", "demo"))
    return p


with tempfile.TemporaryDirectory(prefix="kgo-cycles-") as temp:
    app = fixture("example", "app")
    print("Toolchain", env["GOTOOLCHAIN"], flush=True)
    original = {f.relative_to(app): f.read_bytes() for f in app.rglob("*") if f.is_file()}
    output = "[KOTLIN] 7 go!\nLRLRL RLRL 13 23"
    first=run("go", "build","-x")
    check(run("./mixed").stdout.strip() == output, "go build, mutually recursive functions and both same-name exports")
    listed = run("go", "list", "-f", "{{.ImportPath}} {{.GoFiles}} {{.Imports}}", "./...").stdout
    print(listed.strip(), flush=True)
    # Unicode case expansion now comes from rt/strutil. Check the actual
    # dependency on each package instead of searching the full listing.
    inputs = {row.split()[0]: row for row in listed.splitlines()}
    for pkg,unit in [("demo.local/mixed","Rules"), ("demo.local/mixed/words","Message")]:
        check(f"zz_kgo_{unit}.bir" in inputs[pkg] and "github.com/evil-kt/kgo/rt/strutil" in inputs[pkg],
              f"AST unit and Unicode runtime dependency for {pkg}")
    graph = {}
    for line in listed.splitlines():
        edges = line.rsplit("[", 1)[1].rstrip("]").split()
        graph[line.split()[0]] = [n for n in edges if n.startswith("demo.local/mixed")]
    pending = set(graph)
    while pending:
        ready = {node for node in pending if not pending.intersection(graph[node])}
        check_ready = bool(ready)
        if not check_ready:
            raise RuntimeError(f"Physical cycle: {pending}")
        pending -= ready
    check(sum("/internal/kgoscc" in name for name in graph) == 2, "two SCCs become two internal packages in an acyclic Go graph")
    tests = run("go", "test", "-count=1", "-v", "./...").stdout
    for name in ["TestMixed","TestKotlinRing","TestGoThroughKotlin","TestSharedIdentity"]:
        check("PASS: " + name in tests, name)
    run("go", "vet", "./...")
    check(True, "go vet on the complete overlay")
    check(run("go", "run", ".").stdout.strip() == output, "go run")
    check({f.relative_to(app): f.read_bytes() for f in app.rglob("*") if f.is_file() and f.name!="mixed"} == original,
          "no rewritten or generated Go source left in the user module")
    same=run("go","build","-x")
    check(not any("/compile " in x and " -p " in x and ".bir" in x for x in same.stderr.splitlines()), "unchanged Kotlin program reuses Go package cache")
    source = app / "orbit/right/Hop.kt"
    source.write_text('package orbit.right\nfun hop(n: Int): String = "R"\n')
    run("go","build")
    check(run("./mixed").stdout.strip() == "[KOTLIN] 7 go!\nLR R 13 23", "removing one Kotlin edge dissolves the ring on rebuild")
    source = app / "host/entry.go"
    source.write_text(source.read_text().replace("func Bounce(n int) int", "func Bounce(n string) int"))
    bad = run("go", "build", fail=True)
    check("Calc.kt:" in bad.stderr and "type mismatch" in bad.stderr, "Go signature change detected at Kotlin call site")
    app = fixture("fixtures/entry", "entry")
    check(run("go","run",".").stdout.strip()=="12", "Go main -> Kotlin main -> Kotlin pong -> Go main")
    rt = env.get("KGO_LOCAL_RT")
    if rt:
        app = fixture("fixtures/types", "types")
        run("go","mod","edit","-replace=github.com/evil-kt/kgo/rt="+str(Path(rt).resolve()))
        check(run("go","run",".").stdout.strip()=="3", "reciprocal Kotlin class fields and constructors used from Go")
    else:
        print("SKIP set KGO_LOCAL_RT to the checkout's rt folder for the class test", flush=True)
    app = fixture("example", "init")
    with (app/"host/entry.go").open("a") as f:
        f.write("\nvar seed = calc.Initialize()\nfunc ReadSeed() int {return seed}\n")
    (app/"compute/Seed.kt").write_text("package compute\nimport host.ReadSeed\nfun initialize(): Int = ReadSeed()\n")
    err = run("go","build",fail=True).stderr
    check("initialization cycle" in err, "real cyclic initialization rejected")
    app = fixture("example", "native")
    for pkg, other in (("nativea","nativeb"),("nativeb","nativea")):
        path=app/pkg
        path.mkdir()
        (path/"native.go").write_text(f'package {pkg}\nimport _ "demo.local/mixed/{other}"\n')
    check("import cycle not allowed" in run("go","build","./...",fail=True).stderr,
          "pure Go import cycle still rejected by Go")
