"""Compile the public KMR adapter on both engine classpaths and compare native snapshots."""
import argparse
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import hashlib
import zipfile

from build import HERE, ROOT, dependencies, gson_jar, build_worker, compile_kt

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


def check_assembly(version):
    lib = ROOT / "build/frontend/engines" / version / "jvm/lib"
    pin = json.loads((HERE / "sources.json").read_text())
    if hashlib.sha256((HERE / "kmr-k2-sources.zip").read_bytes()).hexdigest() != pin["sha256"]:
        raise AssertionError("The pinned KMR source archive changed")
    with zipfile.ZipFile(lib / "kmr-k2.jar") as framework, zipfile.ZipFile(lib / "gokotlin-compiler.jar") as app:
        assert json.loads(framework.read("META-INF/kmr/sources.json")) == pin
        for name in ("OfficialK2", "KlibCompiler", "NativeFrontend"):
            assert f"dev/evilkt/kmr/k2/{name}.class" in framework.namelist()
        assert "kgo/kmr/KgoPlatform.class" in app.namelist()
        assert not any(name.startswith("dev/evilkt/kmr/") for name in app.namelist())
        assert not any(name.startswith(("org/jetbrains/kotlin/", "dev/evilkt/kmr/resolve/", "dev/evilkt/kmr/ir/"))
                       for name in framework.namelist())
        assert not any(name.startswith("gokotlin/frontend/") for name in app.namelist())
    print("PASS", version, "one KMR host library, official Kotlin compiler supplied by engine")


def run(core, version, folder):
    check_assembly(version)
    deps = dependencies(version)
    gson = gson_jar(core)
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
    worker = build_worker(core, version)
    # Do not put generated headers in the module under test. kgo selects all
    # Kotlin inputs in the module, including sources outside the config list.
    project = shutil.copytree(HERE/"fixtures/container", work/"editor")
    original = (project / "Main.kt").read_text()
    manifest = project / "kmr.json"
    manifest.write_text(json.dumps({"target": "kgo", "name": "demo", "sources": ["Main.kt"],
                                    "bindings": ["kgobind.json"], "foreignSources": ["greeting/greeting.go"]}))
    # Deliberately supply a stale snapshot. Live analysis must supersede it.
    bindings = {"GoStruct.kt":"not valid Kotlin"}
    (project/"kgobind.json").write_text(json.dumps(bindings))
    cp = os.pathsep.join(map(str, [*worker, *deps]))
    overlay = original.replace(*EDITS["invalid"])
    before = {p: p.read_bytes() for p in project.rglob("*") if p.is_file()}
    def analyze(config, edits):
        check = subprocess.run(["java", "-XX:ActiveProcessorCount=3", "-Xmx2400m", "-cp", cp,
                                "kgo.kmr.WorkspaceKt", config], input=json.dumps(edits), env=env,
                               text=True, capture_output=True, timeout=420)
        if check.returncode:
            raise RuntimeError(check.stderr[-1800:])
        return json.loads(check.stdout)

    model = analyze(manifest, {"Main.kt": overlay})
    if not any(d.get("code") == "KGO_WRITEBACK" for d in model["diagnostics"]):
        raise AssertionError(model["diagnostics"])
    targets = [item["origin"]["location"] for item in model["external"]["bindings"]
               if item["origin"]["spelling"] == "Parse"]
    if len(targets) != 3 or any(t["path"] != "greeting/greeting.go" for t in targets):
        raise AssertionError(targets)
    go = "greeting/greeting.go"
    edit = (project/go).read_text().replace('Welcome(name string) string { return "hello " + name }',
                                           'Welcome(name int) string { return "changed" }')
    broken = analyze(manifest, {"Main.kt": original, go: edit})
    if not any(d.get("code") == "ARGUMENT_TYPE_MISMATCH" for d in broken["diagnostics"]):
        raise AssertionError(broken["diagnostics"])
    fixed = analyze(manifest, {"Main.kt": original.replace('welcome("Ada")', 'welcome(7)'), go: edit})
    if any(d["error"] for d in fixed["diagnostics"]):
        raise AssertionError(fixed["diagnostics"])
    print("PASS stale binding ignored, unsaved Go and Kotlin documents share one module plan")
    # An invalid program must not lose its Go-specific diagnostic when the detached
    # index sees two private classifiers having the same package and short name.
    collision = shutil.copytree(HERE/"fixtures/container", work/"collision")
    (collision/"Other.kt").write_text("private class Dup\n")
    collision_config = collision/"kmr.go.json"
    collision_config.write_text(json.dumps({"target":"kgo", "engine":"kgo", "sources":["Main.kt","Other.kt"]}))
    bad_files = analyze(collision_config, {"Main.kt":"private class Dup\n"})
    collisions = [d for d in bad_files["diagnostics"] if d["error"]]
    if len(collisions) != 1 or collisions[0].get("code") != "PRIVATE_CLASS_CLASH":
        raise AssertionError(collisions)
    assert collisions[0]["span"]["path"] in {"Main.kt","Other.kt"}
    print("PASS conflicting private names are diagnosed without crashing the KMR index")

    app = shutil.copytree(ROOT/"examples/modules", work/"modules")/"app"
    config = app/"kmr.go.json"
    config.write_text(json.dumps({"target":"kgo","name":"demo.local/app","sources":["Client.kt"]}))
    libs = analyze(config, {"Client.kt": (app/"Client.kt").read_text()})
    if any(d["error"] for d in libs["diagnostics"]):
        raise AssertionError(libs["diagnostics"])
    if not any(r["target"]["path"].endswith("/Score.kt") for r in libs["references"]):
        raise AssertionError("Missing cross-module Kotlin reference")
    print("PASS module declaration headers resolve demo.score.total without a saved snapshot")

    typed = shutil.copytree(ROOT/"toolchain/tests/fixtures/typesets", work/"type-sets")
    type_config = typed/"kmr.go.json"
    type_config.write_text(json.dumps({"target":"kgo", "engine":"kgo", "sources":["Main.kt"]}))
    valid = analyze(type_config, {})
    if any(d["error"] for d in valid["diagnostics"]):
        raise AssertionError(valid["diagnostics"])
    source = "import go.sample.test.sets.api.keep\nfun bad() = keep(true)\n"
    invalid = analyze(type_config, {"Main.kt":source})
    errors = [d for d in invalid["diagnostics"] if d["error"]]
    if (len(errors) != 1 or errors[0].get("code") != "KGO_TYPE_SET" or
            errors[0]["span"]["path"] != "Main.kt" or errors[0]["span"]["start"] != source.index("keep(true)")):
        raise AssertionError(errors)
    print("PASS IDE checks inferred Go type sets at the Kotlin call site")
    if before != {p: p.read_bytes() for p in project.rglob("*") if p.is_file()}:
        raise AssertionError("IDE analysis wrote into the project")
    print("PASS native IDE unsaved writeback, original Go locations, clean source tree")
    results = {case: json.loads((work/case/"result.json").read_text()) for case in CASES}
    work.rename(folder / version)
    return results


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--kmr", default=ROOT.parent / "kmr", type=Path)
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="kgo-kmr-") as tmp:
        left, right = [run(args.kmr.resolve(), version, Path(tmp)) for version in ("2.5.0", "2.4.21")]
    for name in CASES:
        if left[name] != right[name]:
            changed = [key for key in left[name] if left[name][key] != right[name].get(key)]
            raise AssertionError(f"K2 versions disagree for {name}: {changed}")
    print("PASS both K2 versions agree on all six snapshots and diagnostic locations")


if __name__ == "__main__":
    main()
