"""Exercise bounded batch storage and cleanup on success and failure."""
from types import SimpleNamespace
from pathlib import Path
import tempfile

from batch_cache import run_batches
from build_inputs import BuildInputs


def use(index, settings):
    folder = Path(settings["GOCACHE"])
    assert folder.is_dir()
    other = Path(settings["KGO_CACHE"])
    if other != folder:
        assert other == folder.parent / "kgo" and other.is_dir()
        (other / str(index)).write_text("AST")
    (folder / str(index)).write_text("compiled")
    return index, folder


with tempfile.TemporaryDirectory() as folder:
    original = Path(folder)
    marker = original / "preserve"
    marker.write_text("existing cache")
    env = {"GOCACHE": folder, "KGO_CACHE": folder}
    options = SimpleNamespace(cache_batches=3, jobs=2)
    results = run_batches(list(range(8)), env, options, use)
    assert [n for n, _ in results] == list(range(8))
    paths = [p for _, p in results]
    assert len(set(paths)) == 3 and paths[0] == paths[2] and paths[2] != paths[3]
    assert all(not p.parent.exists() for p in paths)
    failed = []

    def error(index, settings):
        failed.append(Path(settings["GOCACHE"]))
        if index == 1:
            raise ValueError("test failure")
        return use(index, settings)

    try:
        run_batches([0, 1, 2], env, options, error)
    except ValueError as exc:
        assert str(exc) == "test failure"
    else:
        raise AssertionError("The worker failure was swallowed")
    assert failed and all(not p.parent.exists() for p in failed)
    assert list(original.iterdir()) == [marker]
    options.cache_batches = 0
    assert run_batches([0], env, options, use) == [(0, original)]
    assert marker.read_text() == "existing cache" and env["GOCACHE"] == folder

    assert env["KGO_CACHE"] == folder

with tempfile.TemporaryDirectory() as folder:
    repo = Path(folder)
    rt = repo / "rt"
    rt.mkdir()
    (rt / "go.mod").write_text("module example.org/test")
    (rt / "test.go").write_text("package rt")
    jar = repo / "gokotlin-compiler.jar"
    jar.write_bytes(b"one")
    kmr = repo / "kmr-k2.jar"
    kmr.write_bytes(b"first")
    env = {"KGO_ENGINE": folder}
    build = BuildInputs.read(repo, env)
    (rt / "probe_test.go").write_text("package rt")
    build.verify(repo, env)
    jar.write_bytes(b"two")
    assert BuildInputs.read(repo, env).engine != build.engine
    jar.write_bytes(b"one")
    kmr.write_bytes(b"second")
    assert BuildInputs.read(repo, env).engine != build.engine
    kmr.write_bytes(b"first")
    (rt / "test.go").rename(rt / "test_arm64.go")
    try:
        build.verify(repo, env)
    except ValueError as error:
        assert "changed during verification" in str(error)
    else:
        raise AssertionError("A changed input was accepted")

print("PASS bounded test caches, worker failure propagation and normal cache preservation")
print("PASS compiler and runtime fingerprints")
