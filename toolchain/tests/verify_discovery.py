"""Check the public snapshot and use contributions from ten registered AmiGos."""
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile


def require(ok, reason):
    if not ok:
        raise AssertionError(reason)


def emit(index):
    # Eight independent registrations use this tiny constant generator.
    # No declaration endpoint is needed for values consumed by handwritten Go.
    request = json.load(sys.stdin)
    tmp = Path(request["scratch"])
    context = json.loads((tmp / "context.json").read_bytes())
    entries = {p["id"]: p["metadata"] for p in context["amigos"]}
    require(len(entries) == 10, entries)
    require(entries["kotlin.go"]["extensions"] == ["kt"], entries)
    require(entries["kotlin.go"]["capabilities"] == ["ami:stable:1.0"], entries)
    require(entries["formula"]["extensions"] == ["formula"], entries)
    require("go.exports:stable:2.0" in entries["formula"]["capabilities"], entries)
    require(entries["const1"]["extensions"] == ["kt", "other"], entries)
    require(entries["const8"]["extensions"] == [] and entries["const8"]["capabilities"] == [], entries)
    ident = {"op": "name", "at": 1, "text": f"Part{index}"}
    literal = {"op": "int", "at": 1, "text": str(index)}
    decl = {"op": "bind", "at": 1, "text": "const", "args": [
        {"op": "names", "at": 1, "args": [ident]}, None,
        {"op": "values", "at": 1, "args": [literal]},
    ]}
    unit = {"format": 1, "source": f"const{index}.def", "bytes": 1, "lines": [0],
            "package": "main", "decls": [decl]}
    raw = json.dumps(unit).encode()
    (tmp / "unit.json").write_bytes(raw)
    reply = {key: request[key] for key in ("id", "target", "format", "protocol")}
    reply["units"] = [{"payload": "unit.json", "path": f"part{index}.bir",
                       "sha256": hashlib.sha256(raw).hexdigest()}]
    json.dump(reply, sys.stdout)


def main():
    repo = Path(__file__).resolve().parents[2]
    go = Path(os.environ["MIXGO_SDK"]) / "bin/go"
    env = dict(os.environ, GOWORK="off", GOPROXY="off", GOFLAGS="", KGO_TRACE="1", MIXGO_TRACE="1")
    with tempfile.TemporaryDirectory(prefix="amigo-discovery-") as td:
        root = Path(td)
        app = root / "app"
        shutil.copytree(repo / "examples/peer", app, ignore=shutil.ignore_patterns("peer", "demo"))
        paths = [repo / "build/frontend/amigo.json", repo / "amigos/formula/amigo.json"]
        terms = ["Answer()"]
        for i in range(1, 9):
            manifest = root / f"const{i}.json"
            manifest.write_text(json.dumps({
                "id": f"const{i}", "protocol": 1, "executable": sys.executable,
                "args": [str(Path(__file__).resolve()), str(i)],
                "metadata": {"extensions": ["kt", "other"] if i < 8 else [],
                             "capabilities": ["ami:stable:1.0", "example.unknown:dev:1.0"] if i < 8 else []},
            }))
            paths.append(manifest)
            terms.append(f"Part{i}")
        # Answer() traverses Kotlin -> Formula -> Kotlin. Reading every
        # constant also proves that all eight other units were injected.
        (app / "main.go").write_text('package main\nimport "fmt"\nfunc main(){fmt.Println(' +
                                    ' + '.join(terms) + ')}\n')
        for order in (paths, list(reversed(paths))):
            env["MIXGO_AMIGOS"] = os.pathsep.join(map(str, order))
            run = subprocess.run([go, "run", "."], cwd=app, env=env, text=True,
                                 capture_output=True, timeout=180)
            require(run.returncode == 0 and run.stdout.strip() == "78", (run.stdout, run.stderr))
            require(run.stderr.count("peer kotlin.go -> formula go.exports/v2") == 1, run.stderr)
            require(run.stderr.count("peer kotlin.go ->") == 1, run.stderr)
        print("PASS 10 AmiGos, 10 AST inputs, shared and empty extensions, 1 peer query per build, both orders -> 78")


if __name__ == "__main__":
    if len(sys.argv) == 2:
        emit(int(sys.argv[1]))
    else:
        main()
