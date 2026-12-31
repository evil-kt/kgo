"""Use the same source view for package discovery, K2 and native Go compilation."""
from pathlib import Path
import json, os, subprocess, tempfile

with tempfile.TemporaryDirectory(prefix="kgo inputs ") as tmp:
    base = Path(tmp)
    project = base/"app"
    project.mkdir()
    def put(name, text):
        (project/name).write_text(text)

    put("go.mod", "module workspace.test/app\n\ngo 1.26.0\n")
    put("Main.kt", 'fun main() = println(selected())\n')
    put("Default.kt", '//go:build !feature\n\nfun selected() = "normal"\n')
    put("Enabled.kt", '//go:build feature\n\nfun selected() = Name("ok")\n')
    other = "linux" if subprocess.check_output(["go","env","GOOS"],text=True).strip() != "linux" else "darwin"
    put("Other_"+other+".kt", 'import go.invalid.nonexistent.fn\nfun bad() = unresolved()\n')
    put("Local.go", 'package main\nfunc Name(value string) string {return value}\n')
    kt = base/"edited kotlin"
    kt.write_text('//go:build feature\n\nfun selected() = Name(7)\n')
    native = base/"edited go"
    native.write_text('package main\nfunc Name(value int) string {if value==7{return "overlay"};return "wrong"}\n')
    overlay = base/"snapshot.json"
    overlay.write_text(json.dumps({"Replace":{"Enabled.kt":str(kt),"Local.go":str(native)}}))
    before={p:p.read_bytes() for p in project.iterdir()}
    def run(*args):
        result = subprocess.run(["go",*args],cwd=project,timeout=330,capture_output=True,text=True,
                                env=dict(os.environ,GOWORK="off",GOPROXY="off",GOFLAGS=""))
        if result.returncode:raise AssertionError(result.stderr)
        return result.stdout.strip()
    assert run("run",".")=="normal"
    assert run("run","-tags=feature","-overlay",str(overlay),".")=="overlay"
    assert run("run","-tags","feature",".")=="ok"
    assert before=={p:p.read_bytes() for p in project.iterdir()}
    print("PASS Kotlin target tags, Go/Kotlin overlays and original sources after undo")
