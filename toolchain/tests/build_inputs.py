"""Identify the engine and runtime used by a cross-target test run."""
from dataclasses import dataclass
from hashlib import sha256
from pathlib import Path


def runtime_digest(root):
    """Hash relative paths and contents, independently of checkout location."""
    digest = sha256()
    for path in sorted(root.rglob("*")):
        if path.name.endswith("_test.go"):
            continue
        if path.suffix != ".go" and path.name not in {"go.mod", "go.sum"}:
            continue
        if path.is_file():
            digest.update(path.relative_to(root).as_posix().encode("utf-8") + b"\0")
            digest.update(sha256(path.read_bytes()).digest())
    return digest.hexdigest()


@dataclass(frozen=True)
class BuildInputs:
    engine: str
    runtime: str

    @classmethod
    def read(cls, repo, env):
        lib = Path(env["KGO_ENGINE"])
        digest = sha256()
        for name in ("gokotlin-compiler.jar", "kmr-k2.jar"):
            digest.update(name.encode() + b"\0" + sha256((lib / name).read_bytes()).digest())
        return cls(digest.hexdigest(), runtime_digest(repo / "rt"))

    def verify(self, repo, env):
        if self != self.read(repo, env):
            raise ValueError("Kotlin/Go compiler or runtime changed during verification. Rerun on one build.")
