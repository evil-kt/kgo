"""Compile the public kCore adapter on both engine classpaths and compare native snapshots."""
import argparse
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

from build import HERE, ROOT, build, build_worker, compile_kt

CASES = ("valid", "local", "interop", "invalid", "badType", "partial")
EDITS = {
    "invalid": ("data[0].count += 1", "val row = data[0]\n    row.count += 1"),
    "badType": ("data[0].count += 1", 'data[0].count = "oops"'),
    "partial": ("words()[0]", "words()[0].notHere()"),
}


def prepare(root, env):
    # Each fixture is a single-module project. Ask the existing Go planner
    # for all declarations, including same-package and generated interface stubs.
    for name, fixture in [("valid", HERE/"fixtures/container"), ("local", HERE/"fixtures/local"),
                          ("interop", ROOT/"examples/interop")]:
        project = shutil.copytree(fixture, root/name)
        if name == "local":
            # This uses the ordinary MixGo entry, before writing the analysis headers.
            mixed = subprocess.run([ROOT/"kgo", "-C", project, "run", "."],
                                   env=dict(env, KGO_TRACE="1", KGO_NOCACHE="1"),
                                   text=True, capture_output=True, timeout=180)
            if mixed.returncode or mixed.stdout.strip() != "Ada" or mixed.stderr.count("kgo: starting K2") != 1:
                raise AssertionError(f"Unexpected mixed build: {mixed.stdout}\n{mixed.stderr}")
            print("PASS", env["KGO_USE_ENGINE"], "same-package mixed build used one K2 invocation")
        bindings = json.loads(subprocess.check_output([ROOT/"kgo", "-C", project, "kgobind"], env=env))
        folder = project/"bindings"
        for path, text in bindings.items():
            dest = folder/path
            if not dest.resolve().is_relative_to(folder.resolve()) or dest.suffix != ".kt":
                raise ValueError(path)
            dest.parent.mkdir(exist_ok=True, parents=True)
            dest.write_text(text)
        if name == "local":
            (project/"Use.kt").rename(project/"Main.kt")
    for name, (old, new) in EDITS.items():
        folder = shutil.copytree(root/"valid", root/name)
        source = folder/"Main.kt"
        original = source.read_text()
        if original.count(old) != 1:
            raise ValueError("Update the fixture for " + name)
        source.write_text(original.replace(old, new))


def run(core, version, folder):
    deps = build(core, version)
    dist = core / "compiler/jvm/build/install/kcore/lib"
    (gson,) = dist.glob("gson-*.jar")
    tests = folder / ("tests-" + version + ".jar")
    compile_kt(deps + [gson], sorted((HERE / "src/test/kotlin").rglob("*.kt")), tests)
    env = dict(os.environ, KGO_USE_ENGINE=version, GOWORK="off", GOFLAGS="", GOPROXY="off", CGO_ENABLED="0")
    # kgobind includes absolute paths in its source comments. Regenerate in
    # exactly the same location so even header offsets are directly comparable.
    work = folder / "inputs"
    work.mkdir()
    prepare(work, env)
    print("Checking", version, flush=True)
    cp = os.pathsep.join(map(str, [tests, gson, *deps]))
    subprocess.run(["java", "--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow",
                    "-XX:ActiveProcessorCount=4", "-Xmx2800m", "-cp", cp, "kgo.RegressionKt", *CASES],
                   cwd=work, env=env, check=True, timeout=300)
    worker = build_worker(core, version, deps)
    project = work / "valid"
    original = (project / "Main.kt").read_text()
    manifest = project / "kcore.json"
    manifest.write_text(json.dumps({"target": "kgo", "name": "demo", "sources": ["Main.kt"],
                                    "bindings": ["kgobind.json"], "foreignSources": ["greeting/greeting.go"]}))
    bindings = {str(p.relative_to(project/"bindings")): p.read_text() for p in (project/"bindings").rglob("*.kt")}
    (project/"kgobind.json").write_text(json.dumps(bindings))
    cp = os.pathsep.join(map(str, [*worker, *deps]))
    overlay = original.replace(*EDITS["invalid"])
    before = {p: p.read_bytes() for p in project.rglob("*") if p.is_file()}
    check = subprocess.run(["java", "-XX:ActiveProcessorCount=3", "-Xmx2400m", "-cp", cp,
                            "kgo.kcore.WorkspaceKt", manifest], input=json.dumps({"Main.kt": overlay}),
                           text=True, capture_output=True, timeout=180)
    if check.returncode:
        raise RuntimeError(check.stderr[-1800:])
    model = json.loads(check.stdout)
    if not any(d.get("code") == "KGO_WRITEBACK" for d in model["diagnostics"]):
        raise AssertionError(model["diagnostics"])
    targets = [item["origin"]["location"] for item in model["external"]["bindings"]
               if item["origin"]["spelling"] == "Parse"]
    if len(targets) != 3 or any(t["path"] != "greeting/greeting.go" for t in targets):
        raise AssertionError(targets)
    if before != {p: p.read_bytes() for p in project.rglob("*") if p.is_file()}:
        raise AssertionError("IDE analysis wrote into the project")
    print("PASS native IDE unsaved writeback, original Go locations, clean source tree")
    results = {case: json.loads((work/case/"result.json").read_text()) for case in CASES}
    work.rename(folder / version)
    return results


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--kcore", required=True, type=Path)
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="kgo-kcore-") as tmp:
        left, right = [run(args.kcore.resolve(), version, Path(tmp)) for version in ("2.5.0", "2.4.21")]
    for name in CASES:
        if left[name] != right[name]:
            changed = [key for key in left[name] if left[name][key] != right[name].get(key)]
            raise AssertionError(f"K2 versions disagree for {name}: {changed}")
    print("PASS both K2 versions agree on all six snapshots and diagnostic locations")


if __name__ == "__main__":
    main()
