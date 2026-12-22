"""Match the Go execution trace of a compiled Kotlin continuation fixture."""
from collections import Counter
from hashlib import sha256
import json
from pathlib import Path
import re
import subprocess

from build_inputs import BuildInputs


def transitions(lines):
    live = {}
    events = Counter()
    states = Counter()
    peak = 0
    worker_changes = 0
    for line in lines:
        if 'Category="kotlin.frame"' not in line:
            continue
        event = re.search(r' G=(\d+) .*Message="(suspended|resumed) (0x[0-9a-f]+) state (\d+)"', line)
        if event is None:
            raise ValueError("Unexpected kotlin.frame trace format")
        worker, action, frame, label = event.groups()
        events[action] += 1
        if action == "suspended":
            if frame in live:
                raise ValueError("Frame was suspended twice without a resume")
            live[frame] = label, worker
            peak = max(peak, len(live))
        else:
            if frame not in live or live[frame][0] != label:
                raise ValueError("Resume has no matching suspension at the same state")
            _, original = live.pop(frame)
            worker_changes += original != worker
            states[label] += 1
    if live or not events["suspended"]:
        raise ValueError(f"Incomplete trace. {len(live)} outstanding frames.")
    return {"events": events, "resumedLabels": states, "peakOutstanding": peak,
            "workerChanges": worker_changes, "unmatched": len(live)}


def capture(project, env, flags, report, timeout):
    """Trace the real Kotlin main in the temporary module, through go test."""
    repo = Path(__file__).resolve().parents[2]
    build = BuildInputs.read(repo, env)
    sdk = Path(env["MIXGO_SDK"])
    trace = project.parent / "execution.trace"
    (project / "trace_test.go").write_text(
        'package main\n\nimport "testing"\n\nfunc TestKotlinMain(t *testing.T) { main() }\n')
    result = subprocess.run(
        ["go", "test", "-v", *flags, "-count=1", "-run", "^TestKotlinMain$", "-trace", trace, "."],
        cwd=project, env=env, text=True, stdout=subprocess.PIPE, check=True, timeout=timeout)
    m = re.search(r"parked=(\d+) extra=(-?\d+) depth=(\d+)", result.stdout)
    if not m or "PASS: TestKotlinMain" not in result.stdout or "map-alias-ok" not in result.stdout:
        raise AssertionError(result.stdout)
    count, extra, depth = map(int, m.groups())
    parsed = subprocess.run(
        [sdk / "bin/go", "tool", "trace", "-d=parsed", trace],
        cwd=project, env=dict(env, GOTOOLCHAIN="local"), text=True,
        stdout=subprocess.PIPE, check=True, timeout=timeout)
    summary = transitions(parsed.stdout.splitlines())
    if count != 3000 or depth != 25000 or extra >= 16 or summary["peakOutstanding"] < count:
        raise AssertionError((result.stdout, summary))
    build.verify(repo, env)
    summary.update(source="go tool trace -d=parsed", fixture="toolchain/tests/fixtures/continuations",
                   sourceSha256=sha256((project / "Main.kt").read_bytes()).hexdigest(),
                   engineSha256=build.engine, runtimeSha256=build.runtime,
                   engine=Path(env["KGO_ENGINE"]).parents[1].name, sdk=(sdk / "VERSION").read_text().splitlines()[0],
                   race="-race" in flags, parked=count, extraGoroutines=extra, depth=depth)
    report.parent.mkdir(parents=True, exist_ok=True)
    report.write_text(json.dumps(summary, indent=2) + "\n")
    print("PASS Kotlin frame trace", summary["events"]["resumed"], "matched transitions, peak",
          summary["peakOutstanding"], flush=True)
