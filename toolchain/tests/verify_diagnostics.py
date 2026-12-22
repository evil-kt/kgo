"""Exercise the Kotlin/Go source name table, not a normalized JVM trace."""
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile

from diagnostics.expect import CASES, GOLDEN, STACKS, check, exact, require

here = Path(__file__).resolve().parent
repo = here.parents[1]
env = dict(os.environ, GOPROXY="off", GOWORK="off", GOFLAGS="")
race = ["-race"] if env.get("KGO_TEST_RACE") == "1" else []

# A no-action record documents a narrow distinction, not a test exclusion.
require(len(CASES) == 10, "Review the ADR 0056 decision set")
require({n for n, d in CASES.items() if d["status"] == "fixed"} == STACKS | {"cast_inline"},
        "Unexpected repair set")
for name, decision in CASES.items():
    if decision["status"] == "fixed":
        continue
    require(decision["status"] == "no-action", "Missing decision " + name)
    text = (GOLDEN / name / (name + ".out")).read_text()
    check(name, "go", "2.5.0", 0, text, "")
    if name == "collection_aliases":
        check(name, "go", "2.5.0", 0, text.replace("{a=1, b=2}", "{b=2, a=1}"), "")
        wrong = text.replace("{a=1, b=2}", "{b=2, a=7}")
    elif name == "toplevel_props":
        lines = text.splitlines()
        lines[6] = "1"
        wrong = "\n".join(lines)
    else:
        wrong = text.replace("caught true null", "uncaught=NullPointerException") if name == "when_exhaustive_smartcast" else text + "unexpected\n"
    try:
        check(name, "go", "2.5.0", 0, wrong, "")
    except ValueError:
        continue
    raise AssertionError("Accepted an unrelated difference for " + name)
print("PASS ten decisions, seven retained behaviors reject unexpected changes", flush=True)

with tempfile.TemporaryDirectory(prefix="kgo diagnostics ") as tmp:
    project = Path(tmp) / "app"
    shutil.copytree(here / "fixtures/diagnostics", project)
    (Path(tmp) / "rt").symlink_to(repo / "rt", target_is_directory=True)
    with (project / "go.mod").open("a") as mod:
        mod.write("\nrequire github.com/evil-kt/kgo/rt v0.0.0\n"
                  "replace github.com/evil-kt/kgo/rt => ../rt\n")

    def go(*args):
        return subprocess.run(["go", *args], cwd=project, env=env, capture_output=True, text=True, timeout=240)

    exe = Path(tmp) / "demo"
    expected = (project / "trace.txt").read_text().splitlines()
    for flags in [[], ["-trimpath"]]:
        build = go("build", *flags, *race, "-o", exe, ".")
        require(build.returncode == 0, build.stderr)
        output = subprocess.check_output([exe], cwd=project, env={"PATH": ""}, text=True, timeout=45)
        lines = [re.sub(r"^(\s*at [^(]+\().*[/\\]", r"\1", line) for line in output.splitlines()]
        exact(lines, expected)
    for command in (["test", "-count=1", *race, "./..."], ["vet", "./..."]):
        result = go(*command)
        require(result.returncode == 0, result.stdout + result.stderr)
    print("PASS source names, recursion, forwarding, inheritance, early casts, Go API and trimpath", flush=True)

    # The Go initializer rule applies after the Kotlin frontend. It must
    # never bypass the diagnostic for a direct read before initialization.
    (project / "Direct.kt").write_text("val directRead = laterValue + 1\nval laterValue = 5\n")
    bad = go("build", "-o", exe, ".")
    require(bad.returncode != 0 and "Direct.kt" in bad.stderr
            and "laterValue" in bad.stderr and "must be initialized" in bad.stderr, bad.stderr)
    print("PASS K2 still rejects a direct forward read", flush=True)
