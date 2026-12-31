"""Build identical Kotlin inputs for Kotlin/JVM and Kotlin/Go and compare their output."""
import argparse
import difflib
import hashlib
import json
import os
import re
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import time

from batch_cache import run_batches
from build_inputs import BuildInputs

here = Path(__file__).resolve().parent
repo = here.parents[1]


def digest(data):
    return hashlib.sha256(data).hexdigest()


def case_source(folder):
    if isinstance(folder, Path):
        return folder.name, (folder / "Main.kt").read_bytes()
    return folder[0], folder[1].encode()


def prepare(project, group):
    """Produce one source tree shared by the two compilers. Never edit a fixture."""
    if len(group) == 1:
        if isinstance(group[0], Path):
            shutil.copytree(group[0], project)
        else:
            project.mkdir()
            (project / "Main.kt").write_bytes(case_source(group[0])[1])
        return ["Main.kt"], []
    project.mkdir()
    sources, tags, entry = ["Main.kt"], [], ["fun main() {"]
    for index, case in enumerate(group):
        name, data = case_source(case)
        if isinstance(case, Path) and any(f.name != "Main.kt" for f in case.iterdir()):
            raise ValueError(f"Run multi-file case {name} with --batch-size 1")
        package = f"p{index}" + re.sub("[^A-Za-z0-9_]", "_", name)
        text = data.decode()
        if re.search(r"(?m)^\s*package\s", text):
            raise ValueError(f"Case {name} already declares a package")
        # Fixtures only allow one-line file annotations, before their imports.
        text, changed = re.subn(r"(?m)^fun main\s*\(\s*\)", "fun exercise()", text)
        if changed != 1:
            raise ValueError(f"Case {name} requires an ordinary zero-argument main for batching")
        lines = text.split("\n")
        start = 0
        while start < len(lines) and (not lines[start].strip() or lines[start].startswith(("@file:", "//"))):
            start += 1
        lines.insert(start, "package " + package)
        relative = package + "/Program.kt"
        (project / package).mkdir()
        (project / relative).write_text("\n".join(lines))
        sources.append(relative)
        tag = "KGO_" + str(index) + "_" + digest(data)
        tags.append(tag.encode())
        entry.extend([f'    print("{tag}")', f"    {package}.exercise()"])
    (project / "Main.kt").write_text("\n".join(entry + ["}", ""]))
    return sources, tags


def demultiplex(output, tags):
    if not tags:
        return [output]
    parts = []
    for tag in reversed(tags):
        output, found, part = output.rpartition(tag)
        if not found:
            raise ValueError("Incomplete batch transcript")
        parts.append(part)
    if output:
        raise ValueError("Unexpected output before the batch entry point")
    return list(reversed(parts))


def compare(batch, config):
    group_id, group = batch
    sdk, classpath, runtime, env, options = config
    start = time.monotonic()
    records = []
    for case in group:
        name, data = case_source(case)
        records.append({"case": name, "sourceSha256": digest(data),
                        "passed": False, "batch": group_id})
    with tempfile.TemporaryDirectory(prefix="kgo-conformance-") as tmp:
        d = Path(tmp)
        project = d / "module"
        step = "setup"

        def run(args):
            return subprocess.run(args, capture_output=True, check=True,
                                  timeout=options.timeout, cwd=project, env=env).stdout

        try:
            sources, tags = prepare(project, group)
            (d / "rt").symlink_to(repo / "rt", target_is_directory=True)
            (project / "go.mod").write_text(
                "module example.org/compat\n\ngo 1.26.0\n\n"
                "require github.com/evil-kt/kgo/rt v0.0.0\n\n"
                "replace github.com/evil-kt/kgo/rt => ../rt\n")
            step = "Kotlin/JVM compiler"
            classes = d / "classes"
            flags = []
            if any("ExperimentalExtendedContracts" in (project / filename).read_text(encoding="utf-8")
                   for filename in sources):
                # Mirror the contract features used by Kotlin/Go FIR.
                flags.extend(["-Xallow-holdsin-contract", "-Xallow-condition-implies-returns-contracts",
                              "-Xallow-returns-result-of", "-Xreturn-value-checker=check"])
            run(["java", "--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow",
                 "-XX:ActiveProcessorCount=3", "-Xmx2600m", "-cp", classpath,
                 "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler", "-no-stdlib", "-no-reflect",
                 "-Xcollection-literals", "-Xcompanion-blocks" if "kotlin-stdlib-2.5." in runtime else "-Xcompanion-blocks-and-extensions",
                 "-jvm-target", "25", "-cp", runtime, "-d", classes, *flags, *sources])
            step = "Kotlin/JVM run"
            expected = demultiplex(run(["java", "-cp", os.pathsep.join([str(classes), runtime]), "MainKt"]), tags)
            step = "go build"
            exe = d / "native"
            race = ["-race"] if options.race else []
            run([sdk / "bin/go", "build", *race, "-o", exe, "."])
            step = "native run"
            actual = demultiplex(run([exe]), tags)
            if options.vet:
                step = "go vet"
                run([sdk / "bin/go", "vet", "./..."])
            for record, want, got in zip(records, expected, actual):
                record.update(jvmSha256=digest(want), nativeSha256=digest(got))
                if want != got:
                    diff = "".join(difflib.unified_diff(want.decode(errors="replace").splitlines(True),
                                                        got.decode(errors="replace").splitlines(True),
                                                        fromfile="Kotlin/JVM", tofile="Kotlin/Go"))
                    record.update(step="output comparison", error=diff)
                else:
                    record.update(passed=True, outputs=len(got.splitlines()))
        except (OSError, ValueError, subprocess.CalledProcessError, subprocess.TimeoutExpired) as exc:
            if isinstance(exc, subprocess.CalledProcessError):
                message = (exc.stderr or exc.stdout or b"").decode(errors="replace")
            elif isinstance(exc, subprocess.TimeoutExpired):
                message = "Timed out"
            else:
                message = str(exc)
            for record in records:
                record.update(step=step, code=getattr(exc, "returncode", None),
                              error=message.replace(str(d), "<tmp>"))
    elapsed = round(time.monotonic() - start, 2)
    for record in records:
        record["seconds" if len(group) == 1 else "batchSeconds"] = elapsed
        print(("PASS" if record["passed"] else "FAIL") + " " + record["case"] + " " +
              (str(record["outputs"]) + " lines" if record["passed"] else
               record["step"] + "\n" + record["error"][:1600]), flush=True)
    return records


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("cases", nargs="*")
    parser.add_argument("--cache-batches", type=int, default=0,
                        help="Use a fresh temporary GOCACHE every N compilation batches (0 keeps the normal cache)")
    parser.add_argument("--jobs", type=int, default=2)
    parser.add_argument("--batch-size", type=int, default=1,
                        help="Compile several cases as separate Kotlin packages in one module")
    parser.add_argument("--timeout", type=int, default=180)
    parser.add_argument("--report", type=Path)
    parser.add_argument("--jvm-lib", type=Path,
                        help="Explicit reference JVM compiler directory, e.g. for APIs newer than the native frontend")
    parser.add_argument("--core-jar", type=Path,
                        help="Pinned kotlinx.coroutines runtime, also enables matching version-specific fixtures")
    parser.add_argument("--race", action="store_true")
    parser.add_argument("--vet", action="store_true")
    parser.add_argument("--generated", action="store_true",
                        help="Include generated common-library overload and boundary probes")
    opt = parser.parse_intermixed_args()
    if opt.cache_batches < 0:
        parser.error("--cache-batches must be non-negative")
    if min(opt.jobs, opt.timeout, opt.batch_size) < 1:
        parser.error("--jobs, --timeout and --batch-size must be positive")
    all_cases = {p.parent.name: p.parent for p in sorted((here / "compat").glob("*/Main.kt"))}
    core = None
    version = None
    if opt.core_jar:
        # The compiler keeps its own dependency. Only the test program
        # uses this jar, verified against the upstream test input lock.
        sys.path.insert(0, str(here / "upstream"))
        from coroutines import RELEASES
        core = opt.core_jar.resolve()
        if not core.is_file():
            parser.error(f"Missing core runtime {core}")
        checksum = digest(core.read_bytes())
        version = next((v for v, release in RELEASES.items() if release.core_sha == checksum), None)
        if version is None:
            parser.error("Unknown core runtime digest. Use the locked upstream jar.")
        for source in sorted((here / "compat-core" / version).glob("*/Main.kt")):
            name = source.parent.name
            if name in all_cases:
                parser.error(f"Duplicate conformance case {name}")
            all_cases[name] = source.parent
    if opt.generated:
        from generated_cases import sources
        all_cases.update((key,(key,source)) for key,source in sources().items())
    bad = set(opt.cases) - set(all_cases)
    if bad:
        parser.error("Unknown cases " + ", ".join(sorted(bad)))
    selected = [all_cases[k] for k in (opt.cases or all_cases)]
    lib = Path(os.environ["KGO_ENGINE"])
    sdk = Path(os.environ["MIXGO_SDK"])
    reference = opt.jvm_lib or lib

    def dependency(pattern):
        files = sorted(reference.glob(pattern))
        if len(files) != 1:
            parser.error(f"Expected one {pattern} in {reference}")
        return files[0]

    # The reference build must not resolve symbols from Kotlin/Go.
    classpath = os.pathsep.join(str(jar) for jar in sorted(reference.glob("*.jar"))
                                 if jar.name not in {"gokotlin-compiler.jar", "kmr-k2.jar"})
    jvm_stdlib = dependency("kotlin-stdlib-*.jar")
    jvm_coroutines = core or dependency("kotlinx-coroutines-core-jvm-*.jar")
    if version is None:
        version = ("1.8.0" if jvm_coroutines.name == "kotlinx-coroutines-core-jvm-1.8.0.jar"
                   else "1.11.0")
    runtime = os.pathsep.join(map(str, [jvm_stdlib, jvm_coroutines]))
    env = dict(os.environ, GOWORK="off", GOFLAGS="", GOPROXY="off",
               KGO_COROUTINES_API=version)
    if opt.race:
        env["CGO_ENABLED"] = "1"
    groups = [selected[i:i + opt.batch_size] for i in range(0, len(selected), opt.batch_size)]
    build = BuildInputs.read(repo, env)
    batches = run_batches(list(enumerate(groups)), env, opt,
                          lambda batch, settings: compare(batch, (sdk, classpath, runtime, settings, opt)))
    build.verify(repo, env)
    results = [record for batch in batches for record in batch]
    count = sum(item["passed"] for item in results)
    print(f"Passed {count}/{len(results)} cases, {sum(r.get('outputs',0) for r in results)} matching output lines")
    if opt.report:
        opt.report.parent.mkdir(parents=True, exist_ok=True)
        report = {
            "sdk": (sdk / "VERSION").read_text().splitlines()[0],
            "engine": lib.parents[1].name,
            "engineSha256": build.engine,
            "runtimeSha256": build.runtime,
            "kotlinReferenceSha256": digest(jvm_stdlib.read_bytes()),
            "mixgo": json.loads((Path(env["MIXGO_HOME"]) / "manifest.json").read_text())["mixgoVersion"],
            "amigo": json.loads((repo / "toolchain/amigo.json").read_text())["version"],
            "kotlinReference": jvm_stdlib.name,
            "coroutinesReference": jvm_coroutines.name,
            "coroutinesApi": version,
            "coroutinesSha256": digest(jvm_coroutines.read_bytes()),
            "race": opt.race,
            "vet": opt.vet,
            "batchSize": opt.batch_size,
            "cacheBatches": opt.cache_batches,
            "compilationUnits": len(groups),
            "total": len(results),
            "passed": count,
            "matchedLines": sum(item.get("outputs", 0) for item in results),
            "cases": results,
        }
        opt.report.write_text(json.dumps(report, indent=2) + "\n")
    if count != len(results):
        raise SystemExit(1)


if __name__ == "__main__":
    main()
