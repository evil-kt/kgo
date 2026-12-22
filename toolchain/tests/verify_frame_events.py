"""Validate frame pairing without enabling the Go runtime tracer."""
from trace_frames import transitions


def event(action, address, label, worker=5):
    return (f'M=1 P=2 G={worker} Log Time=123 Task=0 Category="kotlin.frame" '
            f'Message="{action} 0x{address:x} state {label}"')


pause = event("suspended", 10, 1)
resume = event("resumed", 10, 1, 7)
other = event("suspended", 12, 4)
summary = transitions([
    "unrelated event", pause, other, resume, event("resumed", 12, 4),
    # A frame address can later be reused at another label.
    event("suspended", 10, 6), event("resumed", 10, 6),
])
assert summary["unmatched"] == 0 and summary["peakOutstanding"] == 2
assert summary["workerChanges"] == 1 and summary["events"] == {"suspended": 3, "resumed": 3}
assert summary["resumedLabels"] == {"1": 1, "4": 1, "6": 1}

for invalid in ([], [pause], [pause, pause], [resume], [other, resume],
                [pause, event("resumed", 10, 2)], [pause, resume, resume],
                [pause, resume, 'Category="kotlin.frame" unknown']):
    try:
        transitions(invalid)
    except ValueError:
        continue
    raise AssertionError(f"Invalid suspension trace was accepted {invalid}")
print("PASS frame matching, goroutine changes and rejection of incomplete traces")
