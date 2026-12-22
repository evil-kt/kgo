"""Bound the lifetime of generated Go build objects for long test runs."""
from concurrent.futures import ThreadPoolExecutor
from contextlib import nullcontext
from pathlib import Path
import tempfile


def run_batches(groups, env, options, run):
    """Run in input order. Only dispose a cache created by this invocation.

    A zero limit preserves the caller's normal cache. When enabled, finish
    the entire group of workers before disposing the temporary directory.
    No process-wide environment variables are changed.
    """
    if options.cache_batches < 0:
        raise ValueError("Negative cache batch limit")
    reports = []
    size = options.cache_batches or max(len(groups), 1)
    for start in range(0, len(groups), size):
        scratch = tempfile.TemporaryDirectory(prefix="kgo-test-cache-") if options.cache_batches else nullcontext()
        with scratch as folder:
            settings = env
            if folder:
                # Each test uses a distinct temporary module path. Neither
                # its Go objects nor K2 trees can be reused on a later run.
                base = Path(folder)
                (base / "go").mkdir()
                (base / "kgo").mkdir()
                settings = dict(env, GOCACHE=str(base / "go"), KGO_CACHE=str(base / "kgo"))
            with ThreadPoolExecutor(max_workers=options.jobs) as pool:
                reports.extend(pool.map(lambda group: run(group, settings), groups[start:start + size]))
    return reports
