"""Check the ten ADR 0056 decisions. The unmodified programs and stack observers run separately."""
from argparse import ArgumentParser
from concurrent.futures import ThreadPoolExecutor
from hashlib import sha256
import json
import os
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory

from expect import CASES, GOLDEN, STACKS, check, show_stack

TESTS = Path(__file__).resolve().parents[1]
REPO = TESTS.parents[1]
sys.path.insert(0, str(TESTS))
from build_inputs import BuildInputs

JS_STDLIB = {
    "2.5.0": "8eef6b8db25b52b8d0f75f668d47c51aabcab9d2f931eb63e8b9b6e25e4e1e67",
    "2.4.21": "1c2181c291848fdc00161dce3ab6f886a04a6085fa7beb27e4e436f301e8075c",
}


def digest(path):
    return sha256(path.read_bytes()).hexdigest()


def execute(name, target, trace, args, env):
    lib = Path(env["KGO_ENGINE"])
    version = lib.parents[1].name
    original = GOLDEN / name / (name + ".kt")
    with TemporaryDirectory(prefix="kgo-diagnostic-") as temp:
        root = Path(temp)
        project = root / "app"
        project.mkdir()
        path = project / original.name
        if trace:
            path.write_text(show_stack(name, original.read_text()))
        else:
            path.write_bytes(original.read_bytes())

        def clean(text):
            return text.replace(str(root), "<tmp>").replace(str(root.resolve()), "<tmp>")

        def run(*cmd, program=False):
            result = subprocess.run(cmd, env=env, capture_output=True, timeout=args.timeout, cwd=project)
            if not program and result.returncode:
                message = (result.stderr or result.stdout).decode(errors="replace")
                raise ValueError(f"{Path(cmd[0]).name} failed: {clean(message)[:2500]}")
            return result

        if target == "go":
            (root / "rt").symlink_to(REPO / "rt", target_is_directory=True)
            (project / "go.mod").write_text(
                "module example.org/diagnostic\n\ngo 1.26.0\n\n"
                "require github.com/evil-kt/kgo/rt v0.0.0\n"
                "replace github.com/evil-kt/kgo/rt => ../rt\n")
            go = Path(env["MIXGO_SDK"]) / "bin/go"
            exe = root / "app.bin"
            run(go, "build", *(["-race"] if args.race else []), "-o", exe, ".")
            if args.vet:
                run(go, "vet", "./...")
            result = run(exe, program=True)
        else:
            # The reference compilers must not see the Kotlin/Go driver.
            cp = os.pathsep.join(str(f) for f in sorted(lib.glob("*.jar")) if f.name not in {"gokotlin-compiler.jar", "kmr-k2.jar"})
            vm = ["java", "--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow",
                  "-XX:ActiveProcessorCount=3", "-Xmx1800m", "-cp", cp]
            if target == "jvm":
                stdlib = lib / f"kotlin-stdlib-{version}.jar"
                classes = root / "classes"
                run(*vm, "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler", "-no-stdlib", "-no-reflect",
                    "-jvm-target", "25", "-cp", stdlib, "-d", classes, path)
                entry = name[0].upper() + name[1:] + "Kt"
                result = run("java", "-cp", os.pathsep.join(map(str, [classes, stdlib])), entry, program=True)
            else:
                js = [*vm, "org.jetbrains.kotlin.cli.js.K2JSCompiler", "-libraries", args.js_stdlib,
                      "-module-kind", "es", "-target", "es2015", "-ir-output-name", "sample"]
                run(*js, "-ir-output-dir", root / "lib", path)
                run(*js, "-Xinclude=" + str(root / "lib/sample.klib"), "-ir-output-dir", root / "js",
                    "-Xir-produce-js", "-main", "call", "-source-map", "-Xir-dce")
                result = run("node", "--enable-source-maps", root / "js/sample.mjs", program=True)

        stdout, stderr = result.stdout.decode(), result.stderr.decode()
        record = dict(target=target, stackObserver=trace, sourceSha256=digest(path),
                      exitCode=result.returncode, stdoutSha256=sha256(result.stdout).hexdigest(),
                      stdout=clean(stdout), stderr=clean(stderr))
        try:
            check(name, target, version, result.returncode, stdout, stderr, trace=trace)
        except ValueError as error:
            record["error"] = clean(str(error))
        return record


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--list", action="store_true", help="Show recorded decisions only")
    parser.add_argument("--jvm", action="store_true", help="Also run the JVM reference")
    parser.add_argument("--js-stdlib", type=Path, help="Locked kotlin-stdlib-js KLIB. Enables JVM and JS references")
    parser.add_argument("--report", type=Path, help="Write raw observations and separate decision checks")
    parser.add_argument("--race", action="store_true")
    parser.add_argument("--vet", action="store_true")
    parser.add_argument("--jobs", type=int, default=1)
    parser.add_argument("--timeout", type=int, default=300, help="Seconds per stage")
    parser.add_argument("cases", nargs="*")
    opt = parser.parse_intermixed_args()
    selected = opt.cases or list(CASES)
    if len(set(selected)) != len(selected) or set(selected) - CASES.keys():
        parser.error("Specify distinct names from --list")
    if opt.jobs < 1 or opt.timeout < 1:
        parser.error("Expected a positive job count and timeout")
    if opt.list:
        for name in selected:
            print(name, CASES[name]["status"], CASES[name]["decision"])
        return 0

    env = dict(os.environ, GOWORK="off", GOPROXY="off", GOFLAGS="")
    if opt.race:
        env["CGO_ENABLED"] = "1"
    version = Path(env["KGO_ENGINE"]).parents[1].name
    targets = ["go"]
    if opt.jvm or opt.js_stdlib:
        targets.append("jvm")
    if opt.js_stdlib:
        opt.js_stdlib = opt.js_stdlib.expanduser().resolve()
        if not opt.js_stdlib.is_file() or digest(opt.js_stdlib) != JS_STDLIB[version]:
            parser.error(f"Expected the original kotlin-stdlib-js-{version}.klib")
        targets.append("js")

    inputs = BuildInputs.read(REPO, env)
    result = dict(engine=version, sdk=(Path(env["MIXGO_SDK"]) / "VERSION").read_text().splitlines()[0],
                  engineSha256=inputs.engine, runtimeSha256=inputs.runtime,
                  targets=targets, race=opt.race, vet=opt.vet, cases=[])
    if opt.js_stdlib:
        result["jsStdlibSha256"] = JS_STDLIB[version]
        result["node"] = subprocess.check_output(["node", "--version"], text=True).strip()

    def observe(name):
        row = dict(case=name, **CASES[name], observations=[])
        for trace in ([False, True] if name in STACKS else [False]):
            for target in targets:
                try:
                    obs = execute(name, target, trace, opt, env)
                except (OSError, subprocess.TimeoutExpired, ValueError) as err:
                    obs = dict(target=target, stackObserver=trace, error=str(err))
                row["observations"].append(obs)
        row["verified"] = all("error" not in item for item in row["observations"])
        originals = [v for v in row["observations"] if not v["stackObserver"]]
        if len(targets) > 1 and not any("error" in v for v in originals):
            row["sameStdout"] = len({v["stdoutSha256"] for v in originals}) == 1
        return row

    with ThreadPoolExecutor(max_workers=opt.jobs) as pool:
        for row in pool.map(observe, selected):
            print("PASS" if row["verified"] else "FAIL", row["case"], row["status"], flush=True)
            for event in row["observations"]:
                if "error" in event:
                    print(event["target"], event["error"], flush=True)
            result["cases"].append(row)
    inputs.verify(REPO, env)
    result["verified"] = sum(row["verified"] for row in result["cases"])
    result["total"] = len(selected)
    if opt.report:
        opt.report.parent.mkdir(exist_ok=True, parents=True)
        opt.report.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n")
    print(f"Verified {result['verified']}/{result['total']} decisions on {', '.join(targets)}")
    return int(result["verified"] != result["total"])


if __name__ == "__main__":
    raise SystemExit(main())
