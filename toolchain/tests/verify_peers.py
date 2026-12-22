"""Real AmiGo processes, fixed SDK tools, independent peer versions."""
from pathlib import Path
import hashlib
import json
import os
import shutil
import subprocess
import sys
import tempfile


def require(ok, reason):
    if not ok:
        raise AssertionError(reason)


def observe(output):
    request = json.load(sys.stdin)
    # An old callback that validates the exact v1 keys should still work.
    keys = ("id protocol format target action root scratch sdk os arch compiler "
            "cgo rebuild tags toolTags releaseTags features").split()
    require(set(request) == set(keys), list(request))
    require(not os.getenv("MIXGO_AMIGOS") and not os.getenv("MIXGO_PROVIDERS") and not os.getenv("GO_AST_PROVIDERS"), "unexpected nested registry")
    source = Path(request["scratch"]) / "context.json"
    require(source.stat().st_mode & 0o222 == 0, "context should be read only")
    data = source.read_bytes()
    output.joinpath(request["id"] + ".snapshot").write_bytes(data)
    if request["id"] == "first":
        # The second callback must not depend on the manifest still being
        # readable, or on the previous callback leaving its scratch files alone.
        output.joinpath("last.json").write_text("{}")
        source.unlink()
    reply = {k: request[k] for k in ("id", "protocol", "format", "target")}
    json.dump(dict(reply, units=[]), sys.stdout)


def main():
    repo = Path(__file__).resolve().parents[2]
    sdk = Path(os.environ["MIXGO_SDK"])
    target = (sdk / "VERSION").read_text().splitlines()[0]
    host = Path(os.environ["MIXGO_HOME"])
    mixgo = json.loads((host / "manifest.json").read_text())["mixgoVersion"]
    require(mixgo and (host / "bin" / (target + "-mixgo")).is_file(), mixgo)
    tools = [host / "bin" / os.environ["GOTOOLCHAIN"], host / "libexec/compile", host / "libexec/vet"]
    def fingerprints():
        return [hashlib.sha256(p.read_bytes()).hexdigest() for p in tools]

    before = fingerprints()
    env = dict(os.environ, GOWORK="off", GOFLAGS="", GOPROXY="off", MIXGO_TRACE="1", KGO_TRACE="1")
    env.pop("MIXGO_AMIGOS", None)
    with tempfile.TemporaryDirectory(prefix="peers-") as scratch:
        root = Path(scratch)
        app = root / "app"
        shutil.copytree(repo / "examples/peer", app, ignore=shutil.ignore_patterns("demo", "peer"))
        env["KGO_CACHE"] = str(root / "cache")
        def run(regs, *args, error=None, launcher=False):
            env["MIXGO_AMIGOS"] = os.pathsep.join(map(str, regs))
            command = repo / "build/frontend/bin/go" if launcher else sdk / "bin/go"
            r = subprocess.run([command, *args], cwd=app, env=env, timeout=120, capture_output=True, text=True)
            if error is None:
                require(not r.returncode, r.stderr)
            else:
                require(r.returncode and error in r.stderr, (error, r.stderr))
            return r

        def manifest(id, version):
            p = root / (id + ".json")
            p.write_text(json.dumps({"id":id, "version":version, "protocol":1,
                     "metadata":{"unknown": {"nested":[3, False]},
                                 "extensions":["kt", "custom"], "capabilities":["ami:stable:1.0"]},
                     "executable":sys.executable, "args":[str(Path(__file__).resolve()), str(root), "private"],
                     "allowReplace":True}))
            return p

        run([manifest("first", "0.7.2"), manifest("last", "5.4.1")], "list", ".")
        a = (root / "first.snapshot").read_bytes()
        require(a == (root / "last.snapshot").read_bytes(), "snapshot changed")
        ctx = json.loads(a)
        require(ctx["schema"] == 1 and ctx["goVersion"] == target and ctx["mixgoVersion"] == ctx["mixinerVersion"] == mixgo, ctx)
        require([(p["id"], p["version"]) for p in ctx["amigos"]] == [("first","0.7.2"),("last","5.4.1")], ctx)
        require(ctx["amigos"] == ctx["providers"], "legacy context list diverged")
        for p in ctx["amigos"]:
            require(set(p) == {"id","version","metadata","directory"},p)
            require(p["metadata"]["unknown"]["nested"] == [3,False],p)
            require(p["metadata"]["extensions"] == ["kt", "custom"],p)
            require(p["metadata"]["capabilities"] == ["ami:stable:1.0"],p)
        print(f"PASS {target} MixGo {mixgo} | identical snapshots, opaque metadata, strict v1 stdin", flush=True)
        kotlin = repo / "build/frontend/amigo.json"
        formula = root / "formula"
        shutil.copytree(repo / "amigos/formula", formula)
        spec = formula / "amigo.json"
        info = json.loads(spec.read_text())
        service = info["metadata"]["services"]["go.exports"]
        meta = info["metadata"]
        local = json.loads(kotlin.read_text())["metadata"]
        require(local == {"extensions": ["kt"], "capabilities": ["ami:stable:1.0"]}, local)
        require(meta["extensions"] == ["formula"], meta)
        require(sorted(meta["capabilities"]) == ["ami:stable:1.0", "go.exports:stable:1.0",
                                               "go.exports:stable:2.0"], meta)
        require(sorted(service["versions"]) == [1, 2], service)

        def advertise(offers, versions):
            if offers is None:
                meta.pop("capabilities", None)
            else:
                meta["capabilities"] = offers
            if versions is None:
                service.pop("versions", None)
            else:
                service["versions"] = versions
            spec.write_text(json.dumps(info))

        # Old manifests, a checked mirror and pure capability discovery.
        # Validate the same projection through the compiler and go kgobind.
        for label, offers, versions, expected, regs in [
            ("legacy", None, [1], 1, [kotlin, spec]),
            ("mirror", ["ami:stable:1.0", "go.exports:stable:1.0",
                        "go.exports:stable:2.0", "go.exports:stable:99.0"], [2,1,99], 2, [spec,kotlin]),
            ("capabilities", ["go.exports:stable:1.0", "go.exports:dev:2.0",
                              "go.exports:stable:2.1"], None, 1, [kotlin, spec]),
        ]:
            advertise(offers, versions)
            r = run(regs, "run", ".")
            marker = f"peer kotlin.go -> formula go.exports/v{expected}"
            require(r.stdout.strip() == "42" and marker in r.stderr, (r.stdout,r.stderr))
            require(r.stderr.count(marker) == 1 and r.stderr.count("AmiGo formula:") == 1,r.stderr)
            require((r.stderr.index(marker) < r.stderr.index("AmiGo formula:")) == (expected == 1), r.stderr)
            declarations = json.loads(run(regs, "kgobind", launcher=True).stdout)
            require("fun `Score`():" in "".join(declarations.values()),declarations)
            print(f"PASS {label} go.exports/v{expected} | {' -> '.join([p.parent.name for p in regs])} | 42 + bindings", flush=True)
        for offers, versions, reason in [
            (None, [99], "no common service version"),
            (["go.exports:dev:2.0", "go.exports:stable:1.1"], None, "no common service version"),
            (["go.exports:stable:2.0"], [1], "conflicting service versions"),
            ([], [1], "conflicting service versions"),
            (["bad"], None, "invalid capability"),
        ]:
            advertise(offers, versions)
            for args, cli in [(("build","."), False), (("kgobind",), True)]:
                r = run([kotlin,spec], *args, error=reason, launcher=cli)
                require("peer kotlin.go ->" not in r.stderr and "starting K2" not in r.stderr, r.stderr)
        print("PASS invalid, conflicting and incompatible offers rejected before service or K2 invocation", flush=True)
        advertise(["go.exports:stable:1.0", "go.exports:stable:2.0"], [1, 2])
        # A faulty peer cannot substitute an unrelated service reply.
        (formula / "wrong.py").write_text('#!/usr/bin/env python3\nimport json,sys\nr=json.load(sys.stdin)\nr["version"]=1\njson.dump(r,sys.stdout)\n')
        (formula / "wrong.py").chmod(0o755)
        service["program"] = "wrong.py"
        spec.write_text(json.dumps(info))
        run([kotlin,spec],"build",".",error="unexpected peer reply")
        require(before == fingerprints(), "host tools changed")
        print("PASS incompatible service and incorrect reply rejected, frozen MixGo", flush=True)


if __name__ == "__main__":
    if len(sys.argv) == 3:
        observe(Path(sys.argv[1]))
    else:
        main()
