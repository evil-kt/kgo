"""Bootstrap the project-selected compiler without writing to its module tree."""
from pathlib import Path
import hashlib
import json
import os
import shutil
import subprocess
import sys
import tempfile

sys.path.insert(0, str(Path(__file__).resolve().parent))
from build import KOTLIN, ROOT, build_amigo
from compiler import build_compiler
from host import prepare, sdk_command


def runtime(sdk, revision):
    bundled = ROOT / "rt"
    if (bundled / "go.mod").is_file():
        return bundled
    if not revision:
        raise RuntimeError("The local kgo checkout lacks rt/go.mod")
    # Go excludes nested modules from a source zip. Fetch the runtime from
    # the identical revision using Go's module cache and normal checksums.
    info = json.loads(sdk_command(sdk, "mod", "download", "-json", "github.com/evil-kt/kgo/rt@" + revision))
    if info.get("Version") != revision or not info.get("Dir"):
        raise RuntimeError("Missing matching Kotlin/Go runtime " + revision)
    return Path(info["Dir"])


def identity(sdk, version, engine):
    h = hashlib.sha256()
    h.update(json.dumps([str(sdk), version, engine]).encode())
    # Include local edits to a replace target as well as published module updates.
    files = [ROOT / s for s in ("go.mod", "go.sum", "compiler/kmr/kmr-k2-sources.zip")]
    for directory in ("compiler", "bind", "stdlib", "toolchain", "amigos/peer"):
        files.extend(p for p in (ROOT / directory).rglob("*") if p.is_file() and
                     p.suffix in {".go", ".kt", ".py", ".json", ".txt", ".mod", ".sum"})
    for p in sorted(files):
        h.update(p.relative_to(ROOT).as_posix().encode() + b"\0")
        h.update(hashlib.sha256(p.read_bytes()).digest())
    return h.hexdigest()


def main():
    sdk, revision, cache = Path(sys.argv[1]), sys.argv[2], Path(sys.argv[3])
    engine = os.environ.get("KGO_USE_ENGINE", KOTLIN[0])
    if engine not in KOTLIN:
        raise RuntimeError("Unsupported KGO_USE_ENGINE " + engine)
    java = os.environ.get("JAVA_HOME")
    if not java and sys.platform == "darwin":
        java = subprocess.check_output(["/usr/libexec/java_home", "-v", "25"], text=True).strip()
    if java:
        os.environ["PATH"] = str(Path(java) / "bin") + os.pathsep + os.environ["PATH"]
    if not shutil.which("java") or not shutil.which("jar"):
        raise RuntimeError("The project tool needs JDK 25; set JAVA_HOME")
    rt = runtime(sdk, revision)
    host = prepare(sdk)
    manifest = json.loads((host / "manifest.json").read_text())
    key = identity(sdk, manifest["sdk"], engine)
    frontend = cache / key
    if not frontend.is_dir():
        cache.mkdir(parents=True, exist_ok=True)
        print("kgo: preparing", manifest["sdk"], "and K2", engine, file=sys.stderr)
        with tempfile.TemporaryDirectory(dir=cache) as temp:
            pending = Path(temp) / "frontend"
            jars = os.environ.get("KGO_JARS")
            # Keep the Go command's stdout clean, including on first execution.
            import contextlib
            with contextlib.redirect_stdout(sys.stderr):
                build_compiler(ROOT, pending / "engines" / engine, Path(jars).resolve() if jars else None,
                               os.environ.get("GOPROXY") != "off" and not jars, engine)
                build_amigo(sdk, pending)
            if key != identity(sdk, manifest["sdk"], engine):
                raise RuntimeError("Compiler inputs changed; retry the build")
            try:
                pending.rename(frontend)
            except OSError:
                if not frontend.is_dir():
                    raise
    extra = os.environ.get("KGO_EXTRA_AMIGOS", os.environ.get("KGO_EXTRA_PROVIDERS",""))
    env = dict(os.environ, MIXGO_SDK=str(sdk), MIXGO_HOME=str(host),
               GOTOOLCHAIN=manifest["toolchain"], KGO_LOCAL_RT=str(rt),
               KGO_ENGINE=str(frontend / "engines" / engine / "jvm/lib"),
               MIXGO_AMIGOS=str(frontend / "amigo.json") + (os.pathsep + extra if extra else ""),
               PATH=os.pathsep.join([str(frontend/"bin"),str(host/"bin"),str(sdk/"bin"),os.environ["PATH"]]))
    env.pop("GOROOT", None)
    os.execve(frontend / "bin/go", ["go", *sys.argv[4:]], env)


if __name__ == "__main__":
    try:
        main()
    except (OSError, RuntimeError, subprocess.CalledProcessError) as error:
        sys.exit("kgo: " + str(error))
