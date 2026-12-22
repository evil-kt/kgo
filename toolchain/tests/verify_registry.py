"""Black-box tests of the actual SDK entry point. This file doubles as a fault AmiGo."""
from pathlib import Path
import hashlib
import json
import os
import subprocess
import sys
import tempfile


def respond(mode):
    request = json.load(sys.stdin)
    reply = {key: request[key] for key in ("id", "protocol", "format", "target")}
    reply["units"] = []
    if mode == "failed":
        raise SystemExit("AmiGo stopped")
    if mode == "protocol":
        reply["protocol"] += 1
    elif mode == "version":
        reply["target"] = "go0"
    elif mode == "format":
        reply["format"] += 1
    elif mode == "unsupported":
        reply["requires"] = ["future-capability"]
    elif mode == "id":
        reply["id"] = "fake"
    elif mode != "empty":
        unit = {"format": 1, "package": "main", "source": "virtual", "bytes": 1, "lines": [0], "decls": []}
        if mode == "unknown":
            unit["decls"].append({"op": "unregistered", "at": 1})
        if mode == "legacy":
            unit["Tree"] = {"_": "File"}
        if mode == "package":
            unit["package"] = "other"
        data = json.dumps(unit).encode()
        scratch = Path(request["scratch"])
        (scratch / "file.json").write_bytes(data)
        item = {"path": "zz_bad.bir", "payload": "file.json", "sha256": hashlib.sha256(data).hexdigest()}
        if mode == "digest":
            item["sha256"] = "0000"
        if mode == "path":
            item["path"] = "../outside.bir"
        if mode == "replace":
            item["replaces"] = "main.go"
        if mode == "package":
            item["path"] = "zz_other.bir"
        reply["units"].append(item)
    json.dump(reply, sys.stdout)


def main():
    repo = Path(__file__).resolve().parents[2]
    sdk = Path(os.environ["MIXGO_SDK"])
    env = dict(os.environ, GOWORK="off", GOFLAGS="", GOPROXY="off")
    with tempfile.TemporaryDirectory(prefix="registry-") as scratch:
        root = Path(scratch)
        (root / "go.mod").write_text("module test.local/registry\n\ngo 1.26.0\n")
        (root / "main.go").write_text("package main\nfunc base() int { return 40 }\nfunc main() {}\n")

        def manifest(mode, name=None):
            path = root / ((name or mode) + ".json")
            path.write_text(json.dumps({"protocol": 1, "id": name or mode,
                "executable": sys.executable, "args": [str(Path(__file__).resolve()), mode]}))
            return path

        def run(regs, fail=None, verb="list"):
            env["MIXGO_AMIGOS"] = os.pathsep.join(map(str, regs))
            r = subprocess.run([sdk / "bin/go", verb, "."], cwd=root, env=env,
                               timeout=60, capture_output=True, text=True)
            if (fail and (not r.returncode or fail not in (r.stdout + r.stderr))) or (not fail and r.returncode):
                raise AssertionError((regs, fail, r.stdout, r.stderr))
            return r.stdout

        run([], verb="build")
        run([manifest("empty")], verb="build")
        print("PASS no registration and no-op AmiGo")
        m = manifest("empty")
        run([m, m], "duplicate AmiGo")
        for mode, error in [("failed", "AmiGo stopped"), ("protocol", "BRIDGE_PROTOCOL"),
                            ("version", "BRIDGE_PROTOCOL"), ("id", "BRIDGE_PROTOCOL"),
                            ("format", "BRIDGE_PROTOCOL"), ("unsupported", "unsupported capability"),
                            ("unknown", "unknown operation"), ("digest", "digest mismatch"),
                            ("legacy", "unknown field"), ("path", "bad target path"),
                            ("replace", "replacement not granted")]:
            run([manifest(mode)], error)
        print("PASS AmiGo failures, incompatible versions, capability, malformed payload and path rejection")
        run([manifest("ok", "first"), manifest("ok", "second")], "injection conflict")
        run([manifest("ok"), manifest("package")], "package conflict")
        run([manifest("ok"), manifest("failed")], "AmiGo stopped")
        print("PASS duplicate IDs, collisions and failed later AmiGo are rejected")
        (root / "score.formula").write_text("main.Score = base() + 2\n")
        (root / "score_test.go").write_text('package main\nimport "testing"\nfunc TestInjected(t *testing.T){if Score()!=42{t.Fatal("wrong result")}}\n')
        formula = repo / "amigos/formula/amigo.json"
        env.pop("KGO_ENGINE", None)
        env.pop("KGO_LOCAL_RT", None)
        run([formula], verb="test")
        (root / "score.formula").write_text("main.Score = base() + 3\n")
        run([formula], "wrong result", verb="test")
        if list(root.glob("*.bir")) or (root.parent / "outside.bir").exists():
            raise AssertionError("unexpected materialized file")
        print("PASS standalone Formula AmiGo and Go cache invalidation")


if __name__ == "__main__":
    if len(sys.argv) == 2:
        respond(sys.argv[1])
    else:
        main()
