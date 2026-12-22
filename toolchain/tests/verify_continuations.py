"""Exercise the compiler and runtime across real Go/Kotlin boundaries."""
import os
from argparse import ArgumentParser
from pathlib import Path
import shutil
import subprocess
import tempfile

parser = ArgumentParser(description=__doc__)
parser.add_argument("--trace", type=Path, default=os.environ.get("KGO_TEST_TRACE"),
                    help="Trace the compiled Kotlin main and write a JSON report")
parser.add_argument("--timeout", type=int, default=150, help="Timeout per build or trace command in seconds")
options = parser.parse_args()
here = Path(__file__).resolve().parent
env = dict(os.environ, GOWORK="off", GOFLAGS="", GOPROXY="off")
if not env.get("GOTOOLCHAIN", "").endswith("-mixgo"):
    raise SystemExit("Activate the Kotlin/Go toolchain before running this test.")
with tempfile.TemporaryDirectory(prefix="kgo-stackless-") as scratch:
    work = Path(scratch)
    project = work / "project"
    shutil.copytree(here / "fixtures/continuations", project)
    (work / "rt").symlink_to(here.parents[1] / "rt", target_is_directory=True)
    (project / "go.mod").write_text(
        "module example.org/stackless\n\ngo 1.26.0\n\n"
        "require github.com/evil-kt/kgo/rt v0.0.0\n\n"
        "replace github.com/evil-kt/kgo/rt => ../rt\n")
    output = work / "example"
    flags = ["-race"] if env.get("KGO_TEST_RACE") == "1" else []
    subprocess.run(["go", "build", *flags, "-o", output, "."], check=True,
                   cwd=project, env=env, timeout=options.timeout)
    subprocess.run(["go", "vet", "./..."], check=True, cwd=project, env=env, timeout=options.timeout)
    result = subprocess.run([output], check=True, text=True, stdout=subprocess.PIPE,
                            cwd=project, env=env, timeout=45)
    if "map-alias-ok\nparked=3000" not in result.stdout or "depth=25000" not in result.stdout:
        raise AssertionError(result.stdout)
    print("PASS", result.stdout.strip().replace("\n", " "), flush=True)

    if options.trace is not None:
        from trace_frames import capture
        capture(project, env, flags, options.trace, options.timeout)
