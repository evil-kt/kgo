"""Compile common API examples against both the JVM library and Kotlin/Go."""
import csv
import hashlib
import json
import os
import re
import subprocess
import tempfile
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from call_sites import Plan, program


REPO = Path(__file__).resolve().parents[2]


def digest(data):
    return hashlib.sha256(data).hexdigest()


def compiler(library):
    jars = [p for p in sorted(library.glob("*.jar")) if p.name not in {"gokotlin-compiler.jar", "kmr-k2.jar"}]
    stdlib = next(library.glob("kotlin-stdlib-*.jar"))
    return [
        "java", "--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow",
        "-XX:ActiveProcessorCount=3", "-Xmx2700m", "-cp", os.pathsep.join(map(str, jars)),
        "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler", "-no-reflect", "-no-stdlib",
        "-Xcollection-literals", "-Xcompanion-blocks", "-jvm-target", "25",
        "-cp", str(stdlib), "-d", "classes", "Main.kt",
    ]


def write_index(folder, sites, positions):
    with (folder / "call-index.tsv").open("w", encoding="utf-8") as out:
        print("id", "package", "owner", "name", "kind", "receiver", "arguments", "declaration",
              "batch", "line", "exclusion", sep="\t", file=out)
        for s in sites:
            r = s.api
            batch, line = positions.get(s.index, ("", ""))
            print(s.index, r.package, r.owner, r.name, r.kind, r.receiver, r.args, r.path,
                  batch, line, s.reason, sep="\t", file=out)


def review_evidence(folder, sites, positions, reports):
    """Relate the structural differences to actual compiler checks.

    Keep records in source order. Do not infer a declaration match from a
    call that compiled: inherited methods and extensions can both resolve.
    """
    from coverage import Api

    checked = {report["batch"] for report in reports if report["success"]}
    remaining = Counter(Api(*line.split("\t")) for line in
                        (folder / "unmatched.tsv").read_text(encoding="utf-8").splitlines())
    with (folder / "review.tsv").open(encoding="utf-8") as source:
        review = list(csv.DictReader(source, delimiter="\t"))
    counts = Counter()
    with (folder / "review-evidence.tsv").open("w", encoding="utf-8") as out:
        columns = ["id", "category", "package", "owner", "kind", "name", "receiver", "arguments",
                   "reference", "candidate", "batch", "line", "status"]
        writer = csv.DictWriter(out, fieldnames=columns, delimiter="\t", lineterminator="\n")
        writer.writeheader()
        index = 0
        for site in sites:
            api = site.api
            if not remaining[api]:
                continue
            remaining[api] -= 1
            row = review[index]
            index += 1
            if (row["package"], row["name"], row["owner"], row["reference"]) != (
                    api.package, api.name, api.owner, api.path):
                raise ValueError("Source inventory and review do not agree")
            group, line = positions.get(site.index, ("", ""))
            status = site.reason or ("compiled" if group in checked else "unchecked-batch")
            counts[status] += 1
            writer.writerow(dict(row, id=site.index, batch=group, line=line, status=status))
        if index != len(review) or any(remaining.values()):
            raise ValueError("Incomplete declaration review")
    return counts


def build(batch, out, command, env, options):
    label, sites = batch
    kotlin, anchors = program(sites)
    data = {
        "batch": label, "calls": len(sites), "first": sites[0].index, "last": sites[-1].index,
        "kotlinSha256": digest(kotlin.encode()), "anchorsSha256": digest(anchors.encode()),
        "stages": {}, "success": False,
    }
    positions = {}
    ids = {s.name: s.index for s in sites}
    for line, text in enumerate(kotlin.splitlines(), 1):
        declaration = re.search(r"\b(verify\d+)\(", text)
        if declaration and declaration[1] in ids:
            positions[ids[declaration[1]]] = (label, line)
    if len(positions) != len(sites):
        raise RuntimeError(f"{label} lost generated declarations")

    # Keep small source files for reproducing a single failure. No bytecode
    # or native executables survive the batch.
    source_dir = out / "calls" / label
    source_dir.mkdir(parents=True, exist_ok=True)
    (source_dir / "Main.kt").write_text(kotlin, encoding="utf-8")
    (source_dir / "anchors.go").write_text(anchors, encoding="utf-8")
    with tempfile.TemporaryDirectory(prefix="kgo-calls-") as tmp:
        root = Path(tmp)
        (root / "rt").symlink_to(REPO / "rt", target_is_directory=True)
        d = root / "client"
        d.mkdir()
        (d / "go.mod").write_text(
            "module example.org/stdlibcalls\n\ngo 1.26.0\n\n"
            "require github.com/evil-kt/kgo/rt v0.0.0\n"
            "replace github.com/evil-kt/kgo/rt => ../rt\n"
        )
        (d / "Main.kt").write_text(kotlin, encoding="utf-8")
        (d / "anchors.go").write_text(anchors, encoding="utf-8")
        stages = [("jvm", command), ("go", ["go", "build", "-o", os.devnull, "."])]
        if options.vet:
            stages.append(("vet", ["go", "vet", "./..."]))
        for stage, args in stages:
            try:
                proc = subprocess.run(args, cwd=d, env=env, capture_output=True, timeout=options.timeout)
                failure = proc.returncode != 0
                message = (proc.stdout + proc.stderr).decode("utf-8", "replace").replace(str(root), "<batch>")
                if stage == "jvm" and not failure:
                    bytecode = (d / "classes/MainKt.class").read_bytes()
                    missing = [s.name for s in sites if s.name.encode() not in bytecode]
                    if missing:
                        failure = True
                        message = "Kotlin/JVM omitted " + ", ".join(missing)
            except (OSError, subprocess.TimeoutExpired) as exc:
                failure = True
                message = str(exc).replace(str(root), "<batch>")
            data["stages"][stage] = not failure
            if failure:
                (source_dir / (stage + ".log")).write_text(message, encoding="utf-8")
                data["errorStage"] = stage
                break
        else:
            data["success"] = True
    label_text = "PASS" if data["success"] else "FAIL"
    failure_stage = data.get("errorStage", "")
    print(f"{label_text} {label} {len(sites)} calls {failure_stage}".rstrip(), flush=True)
    return data, positions


def run(options):
    """A batch is credited only after both compilers have accepted every call."""
    out = options.out.resolve()
    env = dict(os.environ, GOFLAGS="", GOWORK="off", GOPROXY="off")
    if not env.get("GOTOOLCHAIN", "").endswith("-mixgo"):
        raise SystemExit("Activate MixGo or use ./kgo inventory --compile-calls.")
    library = options.lib.resolve()
    command = compiler(library)
    origin = json.loads((out / "origin.json").read_text())
    version = (2, 5)
    plan = Plan(out, version)
    active = [s for s in plan.sites if not s.reason]
    if not active:
        raise SystemExit("No callable declarations in the source inventory.")
    if any(not s.code or not s.code.strip() for s in active):
        raise SystemExit("Empty probe in the call plan.")
    batch_size = options.batch_size
    groups = [(f"group-{i // batch_size:03d}", active[i:i + batch_size])
              for i in range(0, len(active), batch_size)]
    reports, locations = [], {}
    with ThreadPoolExecutor(max_workers=options.jobs) as pool:
        for stats, positions in pool.map(lambda b: build(b, out, command, env, options), groups):
            reports.append(stats)
            locations.update(positions)
    if len(locations) != len(active):
        raise RuntimeError("The call index is incomplete.")
    write_index(out, plan.sites, locations)
    passed = sum(g["calls"] for g in reports if g["success"])
    engine = Path(env["KGO_ENGINE"]) / "gokotlin-compiler.jar"
    options.build.verify(REPO, env)
    summary = {
        "schema": 1, "mode": "compile-only", "reference": origin,
        "shapeReview": review_evidence(out, plan.sites, locations, reports),
        "go": subprocess.check_output(["go", "version"], env=env, text=True).strip(),
        "engine": engine.parents[2].name, "engineSha256": options.build.engine,
        "runtimeSha256": options.build.runtime,
        "declarations": len(plan.sites), "probes": len(active), "passed": passed,
        "excluded": Counter(s.reason for s in plan.sites if s.reason),
        "vet": options.vet, "batches": reports, "success": passed == len(active),
    }
    (out / "calls.json").write_text(json.dumps(summary, indent=2) + "\n", encoding="utf-8")
    print(f"Compiled on both targets {passed}/{len(active)} calls. See {out / 'calls.json'}")
    if not summary["success"]:
        raise SystemExit(1)
