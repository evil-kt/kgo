"""Run the live Go/Kotlin tests and compiler-negative cases on disposable copies."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
root=Path(__file__).resolve().parent
env=dict(os.environ,GOPROXY="off",GOWORK="off",GOFLAGS="")
if not env.get("GOTOOLCHAIN","").endswith("-mixgo"):
    raise SystemExit("Source the Kotlin/Go toolchain in this shell first.")
for k in ("KGO_PRINT_PROJECTION","KGO_DUMP_IR","KGO_TRACE"):env.pop(k,None)

def cmd(*args,expect=None):
    r=subprocess.run(["go",*args],cwd=app,env=env,timeout=150,text=True,capture_output=True)
    if expect is None:
        if r.returncode:raise RuntimeError(r.stderr+r.stdout)
    elif not r.returncode or expect not in r.stderr:
        raise RuntimeError(f"Expected {expect}, got {r.returncode}\n{r.stdout}\n{r.stderr}")
    return r
with tempfile.TemporaryDirectory(prefix="writeback-") as scratch:
    app=Path(scratch)/"geometry"
    shutil.copytree(root/"demo",app)
    snap=json.loads(cmd("kgobind").stdout)
    assert "interface GoStruct" in snap["GoStruct.kt"]
    assert "value class Point(" in snap["GoDecls0.kt"]
    print("PASS generated GoStruct and Point declarations",flush=True)
    cmd("build",".")
    print(cmd("test","-count=1","-v",".").stdout,flush=True)
    cmd("vet",".")
    print("PASS go vet",flush=True)
    negative=app/"Negative.kt"
    for label,stmt in [
        ("val","val p=Point(1,2); p.x=4"),
        ("parameter","f.anchor.x++"),
        ("temporary","Point(1,2).x=4"),
        ("read-only property","val r=ReadOnly(f); r.snap.anchor.x+=1"),
        ("wrong type",'var p=Point(0,1); p.y="oops"')]:
        negative.write_text("package geometry\nclass ReadOnly(val snap: Frame)\nfun bad(f:Frame){"+stmt+"}\n")
        result=cmd("build",".",expect="type mismatch" if label=="wrong type" else "KGO_WRITEBACK")
        print("PASS rejected",label,"|",result.stderr.splitlines()[0].split("Negative.kt")[-1],flush=True)
    assert json.loads(cmd("kgobind").stdout)==snap
    print("PASS projection still available with broken Kotlin",flush=True)
    app=Path(scratch)/"game"
    shutil.copytree(root/"cross",app)
    print(cmd("test","-count=1","-v","./...").stdout,flush=True)
    cmd("vet","./...")
    result=cmd("run",".").stdout.strip()
    if result!="4 7 7 origin":raise AssertionError(result)
    print("PASS native struct round trip", result,flush=True)
