"""Use unchanged binaries through both the direct SDK and the Kotlin launcher."""
import argparse
import hashlib
import itertools
import json
import os
from pathlib import Path
import shlex
import shutil
import subprocess
import tempfile

import host

repo = Path(__file__).resolve().parents[1]
build = repo / "build"
front = build / "frontend"
amigo = front / "amigo.json"
formula = repo / "amigos/formula/amigo.json"


def require(ok, reason):
    if not ok:
        raise RuntimeError(reason)


def compiled_unit(trace, compiler):
    """Require one actual invocation of the selected compiler on an AST unit."""
    expected = compiler.resolve()
    for line in trace.splitlines():
        if "compile" not in line or ".bir" not in line:
            continue
        # go build -x quotes executable paths and arguments containing
        # spaces. Parse the tokens, never execute any of the trace.
        try:
            args = shlex.split(line)
        except ValueError:
            continue
        if (args and Path(args[0]).resolve() == expected and
                any(arg.endswith(".bir") for arg in args[1:])):
            return True
    return False


def hashset(files, hosts):
    def label(path):
        for version, base in hosts.items():
            if base in path.parents:
                return "host/" + version + "/" + path.relative_to(base).as_posix()
        return path.relative_to(repo).as_posix()
    return {label(p): hashlib.sha256(p.read_bytes()).hexdigest() for p in files}


def inspect(adapters, engines, source):
    native = []
    manifests = []
    for version in adapters:
        d = adapters[version]
        meta = json.loads((d / "manifest.json").read_text())
        require(meta["name"] == "MixGo" and meta["toolchain"] == version + "-mixgo" and
                meta["mixgoVersion"] == (source / "VERSION").read_text().strip(), meta)
        manifests.append(d / "manifest.json")
        native.extend([d / "bin" / (version + "-mixgo"), d / "libexec/compile", d / "libexec/vet"])
    for p in native:
        data = p.read_bytes().lower()
        for pattern in (b'kotlin', b'kgo_engine', b'jointkt', b'kgobind', b'amigo-kotlin', b'kgoprovider', b'providers.local/peer', b'go.exports', b'github.com/evil-kt/kgo/amigos/peer', b'ast_peer_query'):
            require(pattern not in data, f"frontend name {pattern} in {p.name}")
    for p in source.rglob("*"):
        if p.suffix in (".go", ".py"):
            content = p.read_text().lower()
            for marker in ("kotlin", "kgobind", "kgo_", "jvm", "jointkt", '".kt"', "java",
                           "go.exports", "github.com/evil-kt/kgo/amigos/peer", "ast_peer_query"):
                require(marker not in content, f"frontend reference in {p}: {marker}")
    artifacts = native + manifests + [front / "bin/amigo-kotlin", front / "bin/kgo-bind", amigo, formula, formula.with_name("amigo.py")]
    for name, lib in engines.items():
        require((lib / ("kotlin-compiler-embeddable-" + name + ".jar")).exists(), name)
        require(all((lib / jar).is_file() for jar in ("gokotlin-compiler.jar", "kmr-k2.jar")), name)
        artifacts.extend(sorted(lib.glob("*.jar")))
    return hashset(artifacts, adapters)


def check_client(folder, adapter, env):
    """No remote dependency or project edit is needed for either check."""
    client = front / "bin/go"
    settings = dict(env, KGO_LOCAL_RT=str(repo / "rt"), GOPROXY="off")
    rows = []
    for name, want, jobs in [("modules", "Kotlin 42, Go 42", 2), ("projection", "OK", 1), ("goslices", "OK", 1), ("interop", "OK", 1)]:
        example = folder / name
        if name == "modules":
            shutil.copytree(repo / "examples/modules", example)
        elif name in ("goslices", "interop"):
            shutil.copytree(repo / "toolchain/tests/fixtures" / name, example / "app")
        else:
            fixture = repo / "toolchain/tests/fixtures/projection"
            shutil.copytree(fixture / "geo", example / "lib")
            (example / "lib/go.mod").write_text("module shapes.test/geo\n\ngo 1.26.0\n")
            (example / "app").mkdir()
            (example / "app/go.mod").write_text(
                "module projection.test/client\n\ngo 1.26.0\n\nrequire shapes.test/geo v1.0.0\n\n"
                "replace shapes.test/geo => ../lib\n")
            shutil.copyfile(fixture / "Use.kt", example / "app/Use.kt")
            (example / "app/interop_test.go").write_text(
                'package main\nimport "testing"\nfunc TestProjectedAPI(t *testing.T) { Values(); Addresses(); Interfaces(); Containers(); Errors() }\n')
        app = example / "app"

        def run(*args):
            r = subprocess.run([client, *args], cwd=app, env=settings, text=True, capture_output=True, timeout=300)
            require(r.returncode == 0, f"{name} {args}\n{r.stdout}\n{r.stderr}")
            return r

        def snapshot():
            return {p: p.read_bytes() for p in example.rglob("*") if p.is_file()}

        before = snapshot()
        run("mod", "tidy", "-diff")
        exe = folder / (name + "-native")
        trace = run("build", "-x", "-o", exe, ".").stderr
        require(trace.count("kgo: starting K2") == jobs and compiled_unit(trace, adapter / "libexec/compile"), trace)
        actual = subprocess.check_output([exe], env={"PATH": ""}, text=True).strip()
        require(actual == want, actual)
        tests = run("test", "-count=1", "-v", "./...")
        count = tests.stdout.count("--- PASS: ")
        require(count > 0 and tests.stderr.count("kgo: K2 cache hit") == jobs, tests.stderr + tests.stdout)
        run("vet", "./...")
        if name == "projection":
            schema = json.loads(run("kgobind", "-model").stdout)["shapes.test/geo"]
            require(schema["goVersion"] == settings["GOTOOLCHAIN"].rsplit(".", 1)[0], schema["goVersion"])
        require(snapshot() == before, f"{name} inputs changed")
        rows.append({"app": name, "tests": count, "output": actual, "vet": True, "cache_hit": True,
                     "modules": jobs, "tidy_diff": "clean"})
    return rows


def check(sdk, version, engine, lib, root, reverse, adapter):
    folder = root / version / engine
    folder.mkdir(parents=True)
    driver = str(sdk / "bin/go")
    registrations = [formula, amigo] if reverse else [amigo, formula]
    env = dict(os.environ, MIXGO_SDK=str(sdk), GOTOOLCHAIN=version + "-mixgo",
               GOWORK="off", GOFLAGS="", CGO_ENABLED="0", KGO_TRACE="1", MIXGO_TRACE="1",
               KGO_ENGINE=str(lib), KGO_CACHE=str(root / "cache"),
               MIXGO_AMIGOS=os.pathsep.join(map(str, registrations)),
               PATH=os.pathsep.join([str(adapter / "bin"), str(sdk / "bin"), os.environ["PATH"]]))
    for key in ("GOROOT", "KGO_NOCACHE", "KGO_DUMP_IR", "KGO_LOCAL_RT"):
        env.pop(key, None)

    def go(cwd, *args):
        call = subprocess.run([driver, *args], cwd=cwd, env=env, capture_output=True, text=True, timeout=180)
        require(not call.returncode, f"{version}/{engine} {args}\n{call.stdout}\n{call.stderr}")
        return call

    require(go(folder, "env", "GOTOOLCHAIN").stdout.strip() == version + "-mixgo", "wrong selection")
    require(Path(go(folder, "env", "GOROOT").stdout.strip()).samefile(sdk), "wrong SDK")
    for tool in ["compile", "vet"]:
        info = go(folder, "version", "-m", str(adapter / "libexec" / tool)).stdout
        require(info.splitlines()[0].endswith(version) and "CGO_ENABLED=0" in info, info)
    total = 0
    apps = [("duet", "42"), ("peer", "42"), ("arena", "ADA@10 -> ADA@16, owner=server"),
            ("structured", "total 21\ncleanup complete"), ("kotlintests", "42")]
    observations = []
    for app, expected in apps:
        directory = folder / app
        shutil.copytree(repo / "examples" / app, directory, ignore=shutil.ignore_patterns("demo", "*.test"))
        if version.startswith("go1.27."):
            go(directory, "mod", "edit", "-go=1.27.0")
        if app in ("arena", "structured", "kotlintests"):
            # Explicit ordinary dependency, no frontend launcher or hidden overlay.
            mod = "github.com/evil-kt/kgo/rt"
            go(directory, "mod", "edit", f"-require={mod}@v0.0.0", f"-replace={mod}={repo/'rt'}")
        binary = str(folder / (app + "-native"))
        first = go(directory, "build", "-x", "-o", binary, ".")
        trace = first.stderr
        require("kgo: starting K2" in trace, trace)
        if app in ("duet", "peer"):
            require("AmiGo formula: 1 units" in trace and "AmiGo kotlin.go: 1 units" in trace, trace)
            ids = ["formula", "kotlin.go"] if reverse else ["kotlin.go", "formula"]
            require(trace.index("AmiGo " + ids[0]) < trace.index("AmiGo " + ids[1]), trace)
            kt = "Score.kt" if app == "peer" else "Base.kt"
            require("score.formula" in trace and kt in trace, trace)
            if app == "peer":
                require("peer kotlin.go -> formula go.exports/v2" in trace, trace)
        elif app == "arena":
            require("SCC [" in trace, trace)
        elif app == "kotlintests":
            require("_test.bir" not in trace, trace)
        require(compiled_unit(trace, adapter / "libexec/compile"), trace)
        require(go(folder, "version", "-m", binary).stdout.splitlines()[0].endswith(version), "wrong output version")
        output = subprocess.check_output([binary], cwd=folder, env={"PATH": "/usr/bin:/bin"}, text=True).strip()
        require(output == expected, output)
        tests = go(directory, "test", "-count=1", "-v", "./...")
        count = tests.stdout.count("--- PASS: ")
        require(count >= {"arena": 7, "structured": 2, "kotlintests": 4}.get(app, 1), tests.stdout)
        total += count
        if app == "kotlintests":
            require("kgo: starting K2" in tests.stderr and "_test.bir" in tests.stderr, tests.stderr)
            for label in ("--- PASS: TestArithmetic_structured", "--- SKIP: TestArithmetic_intentionallySkipped",
                          "--- PASS: TestSignedArithmetic", "--- PASS: TestGoCallsKotlin"):
                require(label in tests.stdout, tests.stdout)
            repeated = go(directory, "test", "-count=1", "-run", "^TestArithmetic_bridge$", "./calc")
            require("kgo: K2 cache hit" in repeated.stderr, repeated.stderr)
            profile = folder / "joint.cover"
            go(directory, "test", "-coverprofile=" + str(profile), "./calc")
            coverage = profile.read_text()
            require("mixgo-zz_kgo_Arithmetic.bir.go:" in coverage and "_test.bir.go:" not in coverage, coverage)
        else:
            require("kgo: K2 cache hit" in tests.stderr, tests.stderr)
        go(directory, "vet", "./...")
        observations.append({"app": app, "tests": count, "output": output, "vet": True, "cache_hit": True})
    clients = check_client(folder, adapter, env)
    observations.extend(clients)
    total += sum(item["tests"] for item in clients)
    print(f"PASS {version} × K2 {engine} | {', '.join(ids)} | {len(observations)} programs | {total} tests | cache | vet | coverage",flush=True)
    return {"sdk": version, "engine": engine, "registration_order": ids, "apps": observations}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--sdk", action="append", type=Path, required=True)
    parser.add_argument("--engine", action="append")
    parser.add_argument("--evidence", type=Path)
    opt = parser.parse_args()
    sdks = {(sdk / "VERSION").read_text().splitlines()[0]: sdk.resolve() for sdk in opt.sdk}
    engines = {v: front / "engines" / v / "jvm/lib" for v in opt.engine or ["2.4.21", "2.5.0"]}
    hosts = {v: host.prepare(sdk) for v, sdk in sdks.items()}
    source = host.module_root(next(iter(sdks.values())))
    initial = inspect(hosts, engines, source)
    checks = []
    with tempfile.TemporaryDirectory(prefix="amigos-") as tmp:
        for i, (v, k) in enumerate(itertools.product(sdks, engines)):
            checks.append(check(sdks[v], v, k, engines[k], Path(tmp), bool(i % 2), hosts[v]))
    final = inspect(hosts, engines, source)
    require(initial == final, "an AmiGo, host or engine changed during the run")
    if opt.evidence:
        opt.evidence.parent.mkdir(parents=True, exist_ok=True)
        opt.evidence.write_text(json.dumps({"checks": checks, "before": initial, "after": final}, indent=2) + "\n")
    print(f"PASS {len(sdks)*len(engines)} combinations, {len(initial)} unchanged artifact hashes")


if __name__ == "__main__":
    main()
