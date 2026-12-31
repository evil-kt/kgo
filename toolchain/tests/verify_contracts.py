"""Check native projection contracts against both the generated API and real calls."""
from pathlib import Path
import json
import os
import shutil
import subprocess
import tempfile

here = Path(__file__).resolve().parent
with tempfile.TemporaryDirectory(prefix="kgo contracts ") as tmp:
    base = Path(tmp)
    app = shutil.copytree(here/"fixtures/contracts", base/"app")

    def go(*args, error=None):
        p = subprocess.run(["go", *args], cwd=app, text=True, capture_output=True,
                           env=dict(os.environ, GOPROXY="off", GOWORK="off", GOFLAGS=""), timeout=360)
        if (error is None and p.returncode) or (error and (not p.returncode or error not in p.stderr)):
            raise AssertionError((args,p.returncode,p.stderr))
        return p

    def header():
        return json.loads(go("kgobind").stdout)["go/sample.local/interop/values.kt"]

    original = header()
    assert "fun find(): ItemPtr?" in original
    assert "fun newItem(): ItemPtr\n" in original
    assert "fun maybeOrThrow(): ItemPtr?" in original
    assert "fun next(n: Int): ItemPtr?" in original
    assert "// omitted: func Hidden:" in original
    assert "public external class ReadResult" in original
    assert go("run", ".").stdout.strip() == "OK"
    print("PASS complex numbers, partial results, error views, anonymous records, scalar unions and nested slots")
    source = app/"values/values.go"
    source.write_text(source.read_text().replace("func Find()", "// Find may return nil.\nfunc Find()")
                      .replace("func NewItem()", "// NewItem is never nil.\nfunc NewItem()"))
    assert "fun find(): ItemPtr?" in header() and "fun newItem(): ItemPtr\n" in header()
    (app/"Negative.kt").write_text("""import go.sample.local.interop.values.*
fun bad() = find().count
fun copyLock() = newProtected().deref()
""")
    # K2 2.4 uses "Only safe ... calls are allowed", K2 2.5 uses
    # "Unsafe call ...". Match the same type and source line on both.
    errors = go("build", ".", error="Negative.kt:2:").stderr
    def diagnostic(line):
        return next(text for text in errors.splitlines()
                    if f"Negative.kt:{line}:" in text and "error:" in text)
    nil = diagnostic(2)
    assert "ItemPtr?" in nil and ("Unsafe call" in nil or "Only safe" in nil), errors
    assert "deref" in diagnostic(3), errors
    # The resolved type set check runs after K2. Do not mask it with a
    # separate syntax or type error that prevents IR generation.
    (app/"Negative.kt").write_text("import go.sample.local.interop.values.*\nfun wrong() = echo(true)\n")
    errors = go("build", ".", error="KGO_TYPE_SET").stderr
    assert "Boolean" in diagnostic(2), errors
    print("PASS docs do not change nullability and excluded generic alternatives fail before Go")
    app = shutil.copytree(here/"fixtures/netresults", base/"net")
    assert go("run", ".").stdout.strip() == "OK net"
    print("PASS four net.ReadMsg variants, zero-value sockets, raw error, throwing and Result")
