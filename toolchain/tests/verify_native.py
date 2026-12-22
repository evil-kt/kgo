"""Exercise the Go standard library and the mixed structured-concurrency example."""
from pathlib import Path
import os
import shutil
import subprocess
import tempfile

here=Path(__file__).resolve().parent
repo=here.parents[1]
env=dict(os.environ, GOPROXY="off", GOWORK="off", GOFLAGS="")
if not env.get("GOTOOLCHAIN","").endswith("-mixgo"):
    raise SystemExit("Activate Kotlin/Go before running this suite.")

with tempfile.TemporaryDirectory(prefix="kgo-native-") as tmp:
    d=Path(tmp)
    (d/"rt").symlink_to(repo/"rt",target_is_directory=True)
    for name,folder,expected in (
        ("extensions",here/"fixtures/extensions",
         "Kotlin/Go MixGo\nKotlin/Go friend\n25ms\nalpha/beta\n3\n"
         '{"id":42,"items":["alpha","beta"],"counters":{"x":3}}\n'),
        ("scalars",here/"fixtures/scalars","scalar boundaries ok\n"),
        ("groupbridge",here/"fixtures/groupbridge","435\nfirst failure\ngroup joined\n"),
        ("genericcycle",here/"fixtures/genericcycle","41 ok 3 0 8 z\n"),
        ("annotations",here/"fixtures/annotations","10\n"),
        ("hashconstructors",here/"fixtures/hashconstructors","a, b\n7\n"),
        ("nativeapi",here/"fixtures/nativeapi","hello:Kotlin/Go 31\nMIXGO\n"),
        ("propertybridge",here/"fixtures/propertybridge","cell\n12\n37\n37\n"),
        ("enumbridge",here/"fixtures/enumbridge","0\n7 2\n11 blue 2\n"),
        ("tuplebridge",here/"fixtures/tuplebridge",
         "true\n41 ok\nv 42 true\n12 7 true\n0 0 false\ntrue 0\n2 a, b\n"
         "0 true true\n41 ok true\nfalse 0 false false true\nfalse 0 false false false\ntrue 42 true true false\n"
         "41 ok\n41 ok\n0  false\nv 42 true true\ntrue\n18 child\n18 child\nkey 3\n41 ok\n17 5\n8 ok\n"),
        ("nativearrays",here/"fixtures/nativearrays",
         "[[a] b]\n-1 0\n[7 2]\ntrue\n[[[a]] b]\n[Go Kotlin]\n[Go Kotlin]\n"),
        ("variadic",here/"fixtures/variadic",
         "7 <nil> 9\n7:<nil>:9\nstart=7 <nil> 9/end\nn=[11 20 30]\n[10, 20, 30]\n"
         "m=[2 10 20 30 2]\n[10, 20, 30]\n2\n[a, b]\n0\n"),
        ("mainloop",repo/"examples/mainloop","rendered KOTLIN/GO\n"),
        ("structured",repo/"examples/structured","total 21\ncleanup complete\n"),
        ("requests",repo/"examples/requests",'{"count":4,"total":10}\ninvalid batch\n'),
        ("pipeline",repo/"examples/pipeline","blue=12, red=8\n"),
    ):
        project=shutil.copytree(folder,d/name)
        module=project/"go.mod"
        if not module.exists():
            module.write_text("module example.org/native\n\ngo 1.26.0\n")
        module.write_text(module.read_text()+"\nrequire github.com/evil-kt/kgo/rt v0.0.0\n"
                          "replace github.com/evil-kt/kgo/rt => ../rt\n")
        def run(*args):
            return subprocess.run(args,cwd=project,env=env,text=True,stdout=subprocess.PIPE,
                                  check=True,timeout=180).stdout
        binary=d/(name+"-bin")
        flags = ["-race"] if env.get("KGO_TEST_RACE") == "1" else []
        run("go","build",*flags,"-o",binary,".")
        if (actual:=run(binary))!=expected:raise AssertionError(actual)
        run("go","vet","./...")
        if name in ("pipeline","structured","genericcycle","mainloop"):
            run("go","test",*flags,"-count=3","./...")
        print("PASS",name,actual.strip().replace("\n"," | "),flush=True)

    # The ordinary differential suite checks legal polymorphic recursion.
    # Verify that truly growing signatures fail before exhausting the JVM.
    project = d / "recursive_types"
    project.mkdir()
    (project / "go.mod").write_text(
        "module example.org/negative\n\ngo 1.26.0\n"
        "require github.com/evil-kt/kgo/rt v0.0.0\n"
        "replace github.com/evil-kt/kgo/rt => ../rt\n"
    )
    for kind, source in (
        ("local", """fun main() {
            fun <T> grow(x: T): Int = grow(listOf(x))
            println(grow(42))
        }"""),
        ("nullable", """fun <T, U> grow(x: T, u: U, nullable: List<T?>): Int =
            grow(x, listOf(u), nullable)
        fun main() { println(grow(42, "ok", listOf(null))) }"""),
    ):
        (project / "Main.kt").write_text(source)
        result = subprocess.run(["go", "build", "."], cwd=project, env=env,
                                text=True, capture_output=True, timeout=90)
        if not result.returncode or "Expanding recursive type arguments of grow" not in result.stderr:
            raise AssertionError(result.stdout + result.stderr)
        print("PASS rejected expanding " + kind + " specializations", flush=True)
