"""Run deterministic examples of Kotlin commonMain calls on JVM and Go."""
import json
import math
import os
import struct
import subprocess
import tempfile
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from textwrap import indent

from call_check import REPO, compiler, digest
from call_sites import Plan, program
from sample_values import additional_fixture, sample

HELPER = r'''
private fun observeCall(id: Int, run: () -> String) {
    try {
        val text = run().replace("\\", "\\\\").replace("\n", "\\n")
            .replace("\r", "\\r").replace("\t", "\\t")
        println("$id\tvalue\t$text")
    } catch (error: Throwable) {
        println("$id\texception\t${error::class.simpleName}")
    }
}
'''


def source_for(items):
    source, _ = program([site for site, _ in items])
    parts = []
    main = []
    for i in range(0, len(items), 24):
        name = f"observeGroup{i // 24}"
        main.append(f"    {name}()")
        parts.append(f"private fun {name}() {{")
        for site, probe in items[i:i + 24]:
            if site.api.package == "kotlin.io" and site.api.name in {"print", "println"}:
                # Verify the actual console operation by letting it finish
                # the marker. An unexpected newline is an extra record.
                parts += [f'    print("{site.index}\\tvalue\\t")', '    ' + probe.body]
                if site.api.name == "print":
                    parts.append('    println("!")')
            else:
                parts += [f"    observeCall({site.index}) {{", indent(probe.body, "        "), "    }"]
        parts.append("}")
    shared = Path(__file__).with_name("sample_helpers.kt").read_text(encoding="utf-8")
    use = "\n".join(parts)
    constructors = []
    for block in shared.split("\n\n"):
        declaration = next((x for x in block.splitlines() if x.startswith("private ")), "")
        if not declaration:
            continue
        name = declaration.split()[2]
        if (name == "a" and "::a" in use) or (name != "a" and name in use):
            constructors.append(block)
    prefix = "\n\n".join(constructors) + "\n"
    return source.replace("fun main() {}", prefix + HELPER + "\nfun main() {\n" + "\n".join(main) + "\n}\n" +
                          "\n".join(parts) + "\n", 1)


def observations(output, cases):
    results = {}
    for line in output.decode("utf-8").split("\n"):
        if not line:
            continue
        index, kind, value = line.split("\t", 2)
        index = int(index)
        if index in results or index not in cases or kind not in {"value", "exception"}:
            raise ValueError(f"Unexpected sample marker {line[:120]!r}")
        if kind == "exception" and value in {"", "null"}:
            raise ValueError(f"Missing exception class for {index}")
        results[index] = (kind, value)
    if set(results) != cases:
        raise ValueError(f"Missing results for {sorted(cases - set(results))[:10]}")
    return results


def side(name, project, products, ids, env, options):
    def execute(stage, args):
        running = stage in ("jvm-run", "go-run")
        data = b"red\nblue\n" if running else None
        proc = subprocess.run(args, cwd=project, env=env, input=data, capture_output=True, timeout=options.timeout)
        if proc.returncode:
            text = (proc.stderr or proc.stdout).decode("utf-8", "replace").replace(str(project.parent), "<sample>")
            (products / f"{stage}.log").write_text(text, encoding="utf-8")
            raise ValueError(f"{stage} exited with {proc.returncode}")
        if running and "target.printStackTrace()" in (project / "Main.kt").read_text():
            if not all(term in proc.stderr for term in (b"IllegalStateException", b"sample", b"at ")):
                raise ValueError(f"{stage} missing diagnostic message or stack frames")
        return proc.stdout

    if name == "jvm":
        library = options.lib.resolve()
        execute("jvm-compile", compiler(library))
        jar = next(library.glob("kotlin-stdlib-*.jar"))
        raw = execute("jvm-run", ["java", "-XX:ActiveProcessorCount=2", "-Xmx560m", "-cp",
                                  "classes" + os.pathsep + str(jar), "MainKt"])
    else:
        executable = project.parent / "native"
        execute("go-build", ["go", "build", *(["-race"] if options.race else []), "-o", executable, "."])
        if options.vet:
            execute("go-vet", ["go", "vet", "./..."])
        raw = execute("go-run", [executable])
    (products / f"{name}.tsv").write_bytes(raw)
    return observations(raw, ids)


# Only accept a rounding difference for finite real-valued transcendental
# calls. Signed zero, infinities, discrete operations and exceptions still
# require exact equality. Both unrounded decimal strings stay in the report.
TRANSCENDENTAL = {
    "sin", "cos", "tan", "asin", "acos", "atan", "atan2", "sinh", "cosh", "tanh",
    "asinh", "acosh", "atanh", "exp", "expm1", "ln", "ln1p", "log", "log2", "log10",
    "pow", "sqrt", "cbrt", "hypot",
}


def comparison(site, jvm, go):
    if jvm is None or go is None:
        return "missing"
    if jvm == go:
        return "exact"
    if (site.api.package != "kotlin.math" or site.api.name not in TRANSCENDENTAL
            or site.result not in ("Double", "Float") or jvm[0] != "value" or go[0] != "value"):
        return "different"
    try:
        x, y = float(jvm[1]), float(go[1])
        if not (math.isfinite(x) and math.isfinite(y) and x != 0 and y != 0 and (x < 0) == (y < 0)):
            return "different"
        fmt = ">d" if site.result == "Double" else ">f"
        a, b = (int.from_bytes(struct.pack(fmt, v), "big") for v in (x, y))
    except (ValueError, OverflowError):
        return "different"
    return "one-ulp" if abs(a - b) == 1 else "different"


def evaluate(batch, out, env, options, *, emit=source_for, compare=comparison, accepted=("exact", "one-ulp")):
    label, items = batch
    folder = out / "samples" / label
    folder.mkdir(parents=True, exist_ok=True)
    code = emit(items)
    (folder / "Main.kt").write_text(code, encoding="utf-8")
    ids = {s.index for s, _ in items}
    targets, errors = {}, {}
    with tempfile.TemporaryDirectory(prefix="kgo-sample-") as temporary:
        root = Path(temporary)
        (root / "rt").symlink_to(REPO / "rt", target_is_directory=True)
        d = root / "client"
        d.mkdir()
        (d / "go.mod").write_text(
            "module example.org/stdlibsamples\n\ngo 1.26.0\n\n"
            "require github.com/evil-kt/kgo/rt v0.0.0\n"
            "replace github.com/evil-kt/kgo/rt => ../rt\n"
        )
        (d / "Main.kt").write_text(code, encoding="utf-8")
        for target in ("jvm", "go"):
            try:
                targets[target] = side(target, d, folder, ids, env, options)
            except (OSError, ValueError, subprocess.TimeoutExpired) as error:
                errors[target] = str(error).replace(str(root), "<sample>").replace(str(REPO), "<repo>")[:250]

    rows = []
    for site, _ in items:
        index, api = site.index, site.api
        jvm, go = (targets.get(target, {}).get(index) for target in ("jvm", "go"))
        how = compare(site, jvm, go)
        matched = not errors and how in accepted
        rows.append({"id": index, "name": ".".join(filter(None, [api.package, api.owner, api.name])),
                     "matched": matched, "comparison": how, "jvm": jvm, "go": go})
    passed = sum(r["matched"] for r in rows)
    status = "PASS" if not errors and passed == len(rows) else "FAIL"
    print(f"{status} {label} {passed}/{len(rows)}", *errors.values(), flush=True)
    return {"batch": label, "sha256": digest(code.encode()), "errors": errors, "cases": rows}


def run(options, defaults=False):
    out = options.out.resolve()
    env = dict(os.environ, GOFLAGS="", GOWORK="off", GOPROXY="off")
    if not env.get("GOTOOLCHAIN", "").endswith("-mixgo"):
        raise SystemExit("Activate MixGo or use ./kgo inventory --execute-calls.")
    plan = Plan(out)
    if defaults:
        out = out / "defaults"
        out.mkdir(parents=True, exist_ok=True)
    sites = list(plan.default_calls()) if defaults else plan.sites
    samples = [(site, sample(site)) for site in sites]
    active = [(site, probe) for site, probe in samples if not probe.exclusion]
    if not active or any(not probe.body for site, probe in active):
        raise ValueError("Empty or invalid sample set")
    size = options.batch_size
    batches = [(f"group-{i // size:03d}", active[i:i + size]) for i in range(0, len(active), size)]
    locations = {site.index: name for name, group in batches for site, _ in group}
    with (out / "sample-index.tsv").open("w", encoding="utf-8") as index:
        print("id", "package", "owner", "name", "kind", "receiver", "arguments", "source",
              "batch", "exclusion", "sourceId", "omitted", "separateFixture", sep="\t", file=index)
        for site, probe in samples:
            api = site.api
            print(site.index, api.package, api.owner, api.name, api.kind, api.receiver, api.args, api.path,
                  locations.get(site.index, ""), probe.exclusion, site.original if defaults else site.index,
                  ",".join(site.omitted), additional_fixture(probe.exclusion), sep="\t", file=index)

    with ThreadPoolExecutor(max_workers=options.jobs) as pool:
        reports = list(pool.map(lambda b: evaluate(b, out, env, options), batches))
    rows = [row for batch in reports for row in batch["cases"]]
    if sorted(row["id"] for row in rows) != sorted(locations):
        raise ValueError("Incomplete or repeated execution report")
    total = len(rows)
    passed = sum(row["matched"] for row in rows)
    engine = Path(env["KGO_ENGINE"]) / "gokotlin-compiler.jar"
    options.build.verify(REPO, env)
    summary = {
        "schema": 1, "mode": "defaults" if defaults else "execute",
        "reference": json.loads((options.out / "origin.json").read_text()),
        "go": subprocess.check_output(["go", "version"], env=env, text=True).strip(),
        "engine": engine.parents[2].name, "engineSha256": options.build.engine,
        "runtimeSha256": options.build.runtime,
        "declarations": len({s.original if defaults else s.index for s in sites}), "samples": total, "matched": passed,
        "executed": sum(row["comparison"] != "missing" for row in rows),
        "comparisons": Counter(row["comparison"] for row in rows),
        "matches": Counter(row["jvm"][0] for row in rows if row["matched"]),
        "excluded": Counter(probe.exclusion for _, probe in samples if probe.exclusion),
        "separateFixtures": {str(site.index): additional_fixture(probe.exclusion) for site, probe in samples
                             if additional_fixture(probe.exclusion)},
        "race": options.race, "vet": options.vet, "batches": reports,
        "success": passed == total and all(not batch["errors"] for batch in reports),
    }
    (out / "samples.json").write_text(json.dumps(summary, indent=2) + "\n", encoding="utf-8")
    print(f"Matched on both targets {passed}/{total} samples. See {out / 'samples.json'}")
    if not summary["success"]:
        raise SystemExit(1)
