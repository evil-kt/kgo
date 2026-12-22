"""Compile JetBrains' pinned common stdlib tests on both Kotlin/JVM and Kotlin/Go."""
import argparse
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from dataclasses import asdict
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile

import coroutines
from inputs import COMPILER, JAVA, LIB, REPO, VERSION, load
from program import prepare

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from batch_cache import run_batches
from build_inputs import BuildInputs

OPT_INS = [
    "kotlin.ExperimentalUnsignedTypes", "kotlin.ExperimentalStdlibApi",
    "kotlin.io.encoding.ExperimentalEncodingApi", "kotlin.uuid.ExperimentalUuidApi",
    "kotlin.time.ExperimentalTime", "kotlin.contracts.ExperimentalContracts",
    "kotlin.ExperimentalMultiplatform", "kotlin.ExperimentalSubclassOptIn",
    "kotlin.experimental.ExperimentalTypeInference", "kotlin.concurrent.atomics.ExperimentalAtomicApi",
    "kotlin.coroutines.ExperimentalStdlibCoroutineSupportApi", "kotlin.experimental.ExperimentalNativeApi",
]


def select(inputs, filters):
    paths = set()
    for name in filters:
        exact = name.removesuffix(".kt").rstrip("/")
        matches = {p for p in inputs.groups if p == exact or p.startswith(exact + "/")}
        if not matches:
            matches = {p for p in inputs.groups if p.split("/")[-1] == exact}
            if len(matches) != 1:
                raise ValueError(f"Ambiguous or unknown selector {name!r}")
        paths.update(matches)
    return sorted(paths or inputs.groups)


def batches(paths):
    # Combine only test files with disjoint helpers. All test instances,
    # including shared abstract test bodies, keep separate result markers.
    rest = set(paths)
    for group in (("enums/EnumEntriesListTest", "enums/EnumEntriesFactoryTest"),
                  ("time/TimeMarkTest", "time/MeasureTimeTest"),
                  ("js/JsArrayTest", "js/JsCollectionsTest")):
        if set(group) <= rest:
            yield group
            rest.difference_update(group)
    for family in ("alldistinct", "allequal", "issorted", "minmax"):
        items = sorted(p for p in rest if p.startswith(f"generated/{family}/"))
        chunk = 3 if family == "minmax" else 5
        for i in range(0, len(items), chunk):
            yield tuple(items[i:i+chunk])
        rest.difference_update(items)
    for path in sorted(rest):
        yield (path,)


def markers(output, count):
    """A crash, missing marker, extra marker or duplicate must never turn green."""
    observed = {}
    for line in output.decode("utf-8", errors="replace").splitlines():
        match = re.fullmatch(r"KGO/(ok|fail)/T(\d{5})(.*)", line)
        if not match:
            continue
        index = int(match[2])
        if index >= count or index in observed or (match[1] == "ok" and match[3]):
            raise ValueError(f"Invalid or duplicate completion marker T{index}")
        observed[index] = None if match[1] == "ok" else (match[3].strip()[:600] or "assertion failed")
    return [observed.get(i, "no completion marker") for i in range(count)]


def run_side(side, root, inputs, sources, options, env, count):
    project = root / "module"
    phase = "setup"
    observed = None

    def execute(label, args):
        nonlocal phase
        phase = label
        proc = subprocess.run(args, cwd=project, env=env, capture_output=True, timeout=options.timeout)
        (root / (label + ".stderr")).write_bytes(proc.stderr)
        (root / (label + ".stdout")).write_bytes(proc.stdout)
        if proc.returncode:
            log = (proc.stderr or proc.stdout).decode(errors="replace")
            errors = [s for s in log.splitlines() if "error:" in s or "panic:" in s or
                      "Exception in thread" in s or ".kt:" in s and "warning:" not in s]
            message = "\n".join(errors[:5] or log.splitlines()[-9:])[:2000]
            raise ValueError(f"exit {proc.returncode} {message}")
        if label in ("go", "jvm") and getattr(inputs, "coroutines", False) and b"Exception in thread" in proc.stderr:
            raise ValueError("uncaught coroutine exception " + proc.stderr.decode(errors="replace")[:1200])
        return proc.stdout

    try:
        if side == "go":
            binary = root / "test-program"
            execute("build", ["go", "build", *(["-race"] if options.race else []), "-o", binary, "."])
            output = execute("go", [binary])
            observed = markers(output, count)
            if options.vet:
                execute("vet", ["go", "vet", "./..."])
        else:
            flags = [f"-opt-in={item}" for item in OPT_INS]
            common = [s for s in sources if s != "Main.kt"]
            if any("@ThreadLocal" in (project / file).read_text() for file in common):
                flags.extend(["-Xmulti-platform", "-Xcommon-sources=" + ",".join(common)])
            # Newer JDKs add incidental intersection supertypes to some
            # heterogeneous arrays. Use the original JDK 8 API for ArraysTest.
            arrays = any(Path(s).name == "ArraysTest.kt" for s in sources)
            if arrays:
                flags.append("-Xjdk-release=8")
            # These two heterogeneous vararg arrays became a hard error in
            # later language modes. Keep the 2.5 compiler and the test bodies.
            if inputs.core_version == "1.8.0" and any(Path(s).name == "CombineParametersTest.kt" for s in sources):
                flags = ["-language-version", "2.2"]
            execute("jvmc", [*JAVA, "-cp", inputs.classpath, COMPILER, "-Xcollection-literals",
                             "-Xcompanion-blocks", "-no-stdlib", "-no-reflect", "-jvm-target",
                             "1.8" if arrays else "25", "-Xfriend-paths=" + str(inputs.stdlib),
                             "-cp", inputs.runtime, "-d", "classes", *flags, *sources])
            output = execute("jvm", [*JAVA, "-cp", "classes" + os.pathsep + inputs.runtime, "MainKt"])
        return (observed if observed is not None else markers(output, count)), None
    except (OSError, ValueError, subprocess.TimeoutExpired) as error:
        summary = str(error).replace(str(inputs.root), "<suite>").replace(str(REPO), "<repo>")
        # A vet diagnostic must fail the batch without misreporting
        # successful run-time assertions as execution failures.
        results = observed if observed is not None else [f"{phase} failed"] * count
        return results, f"{phase} {summary[:2000]}"


def run_batch(paths, inputs, options, env):
    if options.keep:
        root = inputs.root / "programs" / paths[0].replace("/", "-")
        root.mkdir(parents=True)
        return execute_batch(paths, inputs, options, env, root)
    # The suite includes over a hundred Go binaries and JVM output trees.
    # Release a batch as soon as its test outcomes have been recorded.
    with tempfile.TemporaryDirectory(prefix="batch-", dir=inputs.root) as folder:
        return execute_batch(paths, inputs, options, env, Path(folder))


def execute_batch(paths, inputs, options, env, root):
    tests = [test for path in paths for test in inputs.groups[path]]
    sources = (coroutines.prepare if inputs.coroutines else prepare)(root, inputs, paths)
    with ThreadPoolExecutor(2) as pool:
        native, jvm = list(pool.map(lambda side: run_side(side, root, inputs, sources, options, env, len(tests)),
                                    ("go", "jvm")))
    rows = []
    errors = [error for error in (native[1], jvm[1]) if error]
    for test, go_result, jvm_result in zip(tests, native[0], jvm[0]):
        row = {"path": test.path, "owner": test.owner, "method": test.name, "line": int(test.line),
               "declaring": test.declaring, "go": go_result is None, "jvm": jvm_result is None}
        if go_result:
            row["go_error"] = go_result
        if jvm_result:
            row["jvm_error"] = jvm_result
        rows.append(row)
    passed = sum(row["go"] and row["jvm"] for row in rows)
    label = "PASS" if passed == len(rows) and not errors else "FAIL"
    print(label, ",".join(paths), f"{passed}/{len(rows)}", flush=True)
    for message in errors:
        print(message, file=sys.stderr, flush=True)
    if not errors:
        failures = [row for row in rows if not (row["go"] and row["jvm"])]
        for row in failures[:8]:
            print(f"  {row['owner']}.{row['method']}", row.get("go_error", ""), row.get("jvm_error", ""),
                  file=sys.stderr, flush=True)
    return {"paths": list(paths), "tests": rows, "errors": errors, "success": label == "PASS",
            "jvmLanguage": "2.2" if inputs.core_version == "1.8.0" and "flow/operators/CombineParametersTest" in paths else "2.5"}


def run(options, root):
    inputs = (coroutines.load if options.coroutines else load)(options, root)
    paths = select(inputs, options.selectors)
    groups = list((coroutines.batches if inputs.coroutines else batches)(paths))
    if Counter(path for group in groups for path in group) != Counter(paths):
        raise ValueError("Incomplete or overlapping batch plan")
    count = sum(len(inputs.groups[path]) for path in paths)
    label = f"kotlinx.coroutines {inputs.core_version}" if inputs.coroutines else f"Kotlin {VERSION}"
    print(f"{label}  {count} tests from {len(paths)} files in {len(groups)} batches", flush=True)
    if inputs.excluded:
        omitted = sum(item["cases"] for item in inputs.excluded.values())
        print(f"Excluded {omitted} of the indexed test entries. Use --list for the reasons.", flush=True)
    if options.list:
        for path in paths:
            print(f"{path} {len(inputs.groups[path])}")
        for path, item in sorted(inputs.excluded.items()):
            print("Excluded", path, item["cases"], item["reason"])
        for test in inputs.skipped:
            print("@Ignore", test.path, test.owner, test.name)
        return 0
    env = dict(os.environ, GOPROXY="off", GOWORK="off", GOFLAGS="")
    if not env.get("GOTOOLCHAIN", "").endswith("-mixgo"):
        raise ValueError("Run ./kgo upstream from a bootstrapped Kotlin/Go checkout")
    if inputs.coroutines:
        env["KGO_COROUTINES_API"] = inputs.core_version
    build = BuildInputs.read(REPO, env)
    reports = run_batches(groups, env, options,
                          lambda group, settings: run_batch(group, inputs, options, settings))
    build.verify(REPO, env)
    rows = [row for group in reports for row in group["tests"]]
    passed = sum(t["go"] and t["jvm"] for t in rows)
    if len(rows) != count:
        raise ValueError("Incomplete test report")
    success = passed == count and all(group["success"] for group in reports)
    report = {
        "version": 1, "success": success, "upstream": coroutines.RELEASES[inputs.core_version].upstream if inputs.coroutines else f"JetBrains/kotlin@v{VERSION}/libraries/stdlib",
        "excluded": inputs.excluded,
        "files": paths, "sha256": inputs.hashes, "ignored": [asdict(test) for test in inputs.skipped],
        "go_sdk": subprocess.check_output(["go", "version"], env=env, text=True).strip(),
        "engine": Path(env["KGO_ENGINE"]).parents[1].name,
        "compiler_sha256": build.engine, "runtime_sha256": build.runtime,
        "race": options.race, "vet": options.vet, "cacheBatches": options.cache_batches, "tests": count, "passed": passed,
        "go_passed": sum(row["go"] for row in rows), "jvm_passed": sum(row["jvm"] for row in rows),
        "batches": reports,
    }
    if inputs.coroutines:
        report["core_version"] = inputs.core_version
        report["coroutinesApi"] = env["KGO_COROUTINES_API"]
    if options.report:
        options.report.parent.mkdir(exist_ok=True, parents=True)
        options.report.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"Passed on both targets {passed}/{count}", flush=True)
    if not success:
        print(sum(not group["success"] for group in reports), "failed batches recorded in the diagnostics", file=sys.stderr)
    return int(not success)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--coroutines", action="store_true", help="Use the pinned kotlinx.coroutines core common tests")
    parser.add_argument("--core-version", choices=coroutines.RELEASES,
                        help=f"Version of core tests and their JVM runtime (default {coroutines.DEFAULT_VERSION})")
    parser.add_argument("--core-jar", type=Path, help="Verified core JVM jar for the selected version")
    parser.add_argument("--atomicfu-jar", type=Path, help="Verified atomicfu-jvm jar for channel fixtures")
    parser.add_argument("--core-archive", type=Path, help="Local Kotlin/kotlinx.coroutines source ZIP for the selected core version")
    parser.add_argument("--include-internal", action="store_true", help="Attempt excluded coroutine implementation tests as well")
    parser.add_argument("--stdlib", type=Path, help="JetBrains/kotlin v2.5.0 libraries/stdlib directory")
    parser.add_argument("--test-jar", type=Path, help="Local kotlin-test-2.5.0.jar")
    parser.add_argument("--lib", type=Path, default=LIB, help="Reference K2 2.5.0 library directory")
    parser.add_argument("--fetch", action="store_true", help="Fetch missing pinned inputs into build/upstream")
    parser.add_argument("--cache-batches", type=int, default=0,
                        help="Use a fresh temporary GOCACHE every N compilation batches (0 keeps the normal cache)")
    parser.add_argument("--jobs", type=int, default=1, help="Simultaneous Go/JVM batch pairs")
    parser.add_argument("--timeout", type=int, default=360, help="Per-phase timeout in seconds")
    parser.add_argument("--report", type=Path, help="Write machine-readable test results")
    parser.add_argument("--list", action="store_true", help="List indexed tests per file without running")
    parser.add_argument("--keep", action="store_true", help="Keep temporary sources and logs for diagnosis")
    parser.add_argument("--race", action="store_true")
    parser.add_argument("--vet", action="store_true")
    parser.add_argument("selectors", nargs="*", help="File names or suite prefixes such as coroutines")
    options = parser.parse_args()
    if options.coroutines and options.stdlib:
        parser.error("--stdlib is for the Kotlin suite. Use --core-archive with --coroutines.")
    if not options.coroutines and (options.core_archive or options.include_internal or options.atomicfu_jar or
                                   options.core_version or options.core_jar):
        parser.error("Core versions, inputs and internal tests require --coroutines.")
    if options.cache_batches < 0:
        parser.error("--cache-batches must be non-negative")
    if options.jobs < 1 or options.timeout < 1:
        parser.error("jobs and timeout must be positive")
    try:
        if options.keep:
            root = Path(tempfile.mkdtemp(prefix="kgo-upstream-")).resolve()
            print("Keeping", root, flush=True)
            return run(options, root)
        with tempfile.TemporaryDirectory(prefix="kgo-upstream-") as folder:
            return run(options, Path(folder).resolve())
    except (OSError, ValueError, subprocess.SubprocessError) as error:
        parser.error(str(error))


if __name__ == "__main__":
    sys.exit(main())
