"""Warm go build cost of registering extra local Python callbacks. Run after activating MixGo."""
import hashlib
import json
import os
from pathlib import Path
import statistics
import subprocess
import sys
import tempfile
import time


def callback(mode):
    r = json.load(sys.stdin)
    response = {k: r[k] for k in ("protocol", "format", "id", "target")}
    response["units"] = []
    if mode == "emit":
        identifier = {"op":"name", "at":1, "text":r["id"]}
        number = {"op":"int", "at":1, "text":"1"}
        const = {"op":"bind", "at":1, "text":"const", "args":[
            {"op":"names", "at":1, "args":[identifier]}, None,
            {"op":"values", "at":1, "args":[number]}]}
        data = json.dumps({"format":1, "source":r["id"]+".def", "bytes":1,
                           "lines":[0], "package":"main", "decls":[const]}).encode()
        (Path(r["scratch"])/"unit.json").write_bytes(data)
        response["units"].append({"path":r["id"]+".bir", "payload":"unit.json",
                                  "sha256":hashlib.sha256(data).hexdigest()})
    json.dump(response,sys.stdout)


def main():
    sdk = Path(os.environ["MIXGO_SDK"])
    kotlin = os.environ["MIXGO_AMIGOS"].split(os.pathsep)[0]
    with tempfile.TemporaryDirectory(prefix="callback-cost-") as td:
        root = Path(td)
        (root/"go.mod").write_text("module demo.local/cost\n\ngo 1.26.0\n")
        (root/"Base.kt").write_text("package main\nfun base(): Int = 42\n")
        (root/"main.go").write_text('package main\nimport "fmt"\nfunc main(){fmt.Println(Base())}\n')
        env = dict(os.environ,GOWORK="off",GOPROXY="off",KGO_TRACE="1",MIXGO_TRACE="1",GOFLAGS="",KGO_CACHE=str(root/"cache"))
        paths = {"one":[kotlin]}
        for mode in ("idle","emit"):
            paths[mode]=[kotlin]
            for i in range(9):
                path=root/f"{mode}{i}.json"
                path.write_text(json.dumps({"protocol":1,"id":f"Extra{i}","executable":sys.executable,
                    "args":[str(Path(__file__).resolve()),mode],
                    "metadata":{"extensions":[],"capabilities":["ami:stable:1.0"]}}))
                paths[mode].append(str(path))
        def build(mode, warm=False):
            env["MIXGO_AMIGOS"]=os.pathsep.join(paths[mode])
            start=time.perf_counter()
            r=subprocess.run([sdk/"bin/go","build","-o",root/"app","."],cwd=root,env=env,
                             check=True,timeout=120,capture_output=True,text=True)
            elapsed=time.perf_counter()-start
            assert r.stderr.count("AmiGo Extra")==len(paths[mode])-1
            if warm:
                assert "K2 cache hit" in r.stderr
            return elapsed
        print(env["GOTOOLCHAIN"],"Python",sys.version.split()[0],flush=True)
        for mode in paths:
            build(mode)
            assert subprocess.check_output([root/"app"],text=True).strip()=="42"
        samples={key:[] for key in paths}
        names=list(paths)
        for i in range(9):
            for mode in names[i%3:]+names[:i%3]:
                samples[mode].append(round(1000*build(mode,True),2))
        for mode,data in samples.items():
            print(mode,"median ms",statistics.median(data),data)


if __name__ == "__main__":
    if len(sys.argv)>1: callback(sys.argv[1])
    else: main()
