"""Native slice ABI, Kotlin's covariant views, type checking and module headers."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
ENV = dict(os.environ, GOWORK="off", GOPROXY="off", GOFLAGS="", GOENV="off")
if not ENV.get("GOTOOLCHAIN", "").endswith("-mixgo"):
    raise SystemExit("Activate Kotlin/Go first")
for key in ("KGO_DUMP_IR", "KGO_DUMP_AST", "KGO_PRINT_PROJECTION", "KGO_NOCACHE"):
    ENV.pop(key, None)


def go(project, *args, fail=False, **extra):
    result = subprocess.run(["go", *args], cwd=project, env={**ENV, **extra}, text=True,
                            capture_output=True, timeout=360)
    if (result.returncode != 0) != fail:
        raise AssertionError((args, result.returncode, result.stdout, result.stderr[-4000:]))
    return result


with tempfile.TemporaryDirectory(prefix="kgo slices ") as work:
    base = Path(work).resolve()
    ENV["KGO_CACHE"] = str(base / ".cache")
    app = shutil.copytree(HERE / "fixtures/goslices", base / "app")
    snap = json.loads(go(app, "kgobind").stdout)
    api = snap["go/example.test/slices/native.kt"]
    for item in ("kotlin.go.GoSlice<kotlin.go.GoSlice<String>>",
                 "kotlin.go.GoSlice<RowPtr?>", "kotlin.go.GoSlice<go.io.Reader?>",
                 "kotlin.go.GoMap<String, kotlin.go.GoSlice<String>>",
                 "kotlin.Ptr<kotlin.go.GoSlice<String>>?", "kotlin.go.GoSlice<kotlin.go.GoInt32>",
                 "kotlin.go.GoSlice<UByte>", "fun asGoSlice()"):
        assert item in api, item
    go(app, "mod", "tidy", "-diff")
    r = go(app, "run", ".", KGO_DUMP_AST="1")
    assert r.stdout == "OK\n", r
    assert "[][]string" in r.stderr and "WidenKListBy" in r.stderr, r.stderr
    flags = ["-race"] if ENV.get("KGO_TEST_RACE") == "1" else []
    go(app, "test", *flags, "-count=1", "./...")
    go(app, "vet", "./...")
    print("PASS GoSlice projections, nil headers, native layouts, aliases, iteration, casts and Go ABI", flush=True)

    negative = {
        "Variance": "fun bad(x: GoSlice<String>): GoSlice<Any> = x",
        "Write": "fun badWrite(x: List<Any>) { x[0] = 42 }",
        "Projected": "fun badProjected(x: GoSlice<out Any>) { x[0] = 42 }",
        "Mutable": "fun badMutable(x: GoSlice<Int>): MutableList<Int> = x",
        "Nullable": "fun badPtr() = go.example.test.slices.native.pointers()[0].count",
        "NotSlice": "fun badArg(x: List<String>) = go.example.test.slices.native.capitalize(x)",
    }
    for name, body in negative.items():
        (app / (name + ".kt")).write_text("import kotlin.go.GoSlice\n" + body + "\n")
    err = go(app, "build", ".", fail=True).stderr
    for name in negative:
        assert name + ".kt:2:" in err, err
    print("PASS K2 rejects mutable widening, unsafe pointer reads and implicit List-to-slice conversion", flush=True)

    library, client = base / "lib", base / "consumer"
    library.mkdir()
    client.mkdir()
    (library / "go.mod").write_text("module test.example/words\n\ngo 1.26.0\n")
    (library / "Words.kt").write_text("""package dev.words
import kotlin.go.*
fun rows() = goSliceOf(goSliceOf("a"), nilGoSlice<String>())
fun first(v: List<List<Any>>) = v[0][0]
fun isSlice(v: Any) = v is GoSlice<*> && v !is MutableList<*>
fun <T> erase(v: T): Any? = v
fun <T> classify(v: T) = v is GoSlice<*>
fun <T> read(xs: GoSlice<T>): List<Any?> = xs
fun <T> list(xs: List<T>): List<Any?> = xs
class Holder<T>(val value: T) {
    fun asAny(): Any? = value
    fun classified() = value is GoSlice<*>
}
""")
    (client / "go.mod").write_text("module test.example/use\n\ngo 1.26.0\n\n"
                                    "require test.example/words v1.0.0\n"
                                    "replace test.example/words => ../lib\n")
    (client / "Main.kt").write_text("""import dev.words.*
import kotlin.go.*
fun main() {
    val data: GoSlice<GoSlice<String>> = rows()
    val view: List<List<String>> = data
    data[0][0] = "edited"
    check(isSlice(view) && isSlice(data) && data[1].isNil)
    check(classify(data[0]) && !classify(intArrayOf(1)))
    check((erase(data[1]) as GoSlice<*>).isNil)
    val holder = Holder(data[0])
    check(holder.classified() && holder.asAny() is GoSlice<*>)
    check((read(data)[1] as GoSlice<*>).isNil)
    check(list(listOf(data[0]))[0] is GoSlice<*>)
    println(first(data))
}
""")
    r = go(client, "run", ".", KGO_TRACE="1")
    assert r.stdout == "edited\n" and r.stderr.count("kgo: starting K2") == 2, r
    print("PASS inferred GoSlice signatures across two separately compiled modules", flush=True)
