"""Assemble a relocatable Kotlin AmiGo independently of Go SDK host releases."""
import argparse
import gzip
import hashlib
import io
import json
import os
from pathlib import Path
import re
import subprocess
import tarfile
import tempfile
import zipfile
from kgo_libs import LOCKS, dependencies, verified
from host import module_root

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
FRONT = ROOT / "build/frontend"
DIST = HERE / "distribution"


def platform(binary):
    sdk = os.environ.get("MIXGO_SDK")
    go = Path(sdk) / "bin/go" if sdk else "go"
    details = subprocess.check_output([go, "version", "-m", binary], text=True,
                                      env=dict(os.environ, GOTOOLCHAIN="local", GOWORK="off"))
    flags = dict(re.findall(r"build\s+(GOOS|GOARCH|CGO_ENABLED)=(\S+)", details))
    if flags.get("CGO_ENABLED") != "0":
        raise SystemExit("Rebuild the Kotlin AmiGo with ./kgo bootstrap --amigo-only")
    return flags["GOOS"], flags["GOARCH"]


def assemble(engines, out, offline):
    amigo = json.loads((FRONT / "amigo.json").read_text())
    if amigo != json.loads((HERE / "amigo.json").read_text()):
        raise SystemExit("Stale AmiGo manifest. Run ./kgo bootstrap --amigo-only")
    binary = FRONT / "bin/amigo-kotlin"
    system, arch = platform(binary)
    binder = FRONT / "bin/kgo-bind"
    if platform(binder) != (system,arch):
        raise SystemExit("The Kotlin AmiGo and its binding tool target different platforms")
    name = f"kotlin-amigo-{amigo['version']}-{system}-{arch}"
    if offline:
        name += "-offline"
    out.mkdir(parents=True, exist_ok=True)
    archive = out / (name + ".tar.gz")
    mixgo = module_root(Path(os.environ["MIXGO_SDK"]))
    files = {
        "bin/amigo-kotlin": binary,
        "bin/kgo-bind": binder,
        "bin/kgo": DIST / "kgo",
        "activate": DIST / "activate",
        "amigo.json": FRONT / "amigo.json",
        "ENGINE": (engines[0] + "\n").encode(),
        "README.md": DIST / "README.md",
        "MODULES.md": HERE / "MODULES.md",
        "PROJECTION.md": HERE / "PROJECTION.md",
        "kmr/sources.json": ROOT / "compiler/kmr/sources.json",
        "tools/kgo_libs.py": HERE / "kgo_libs.py",
        "LICENSE": ROOT / "LICENSE",
        "NOTICE": ROOT / "NOTICE",
        "THIRD_PARTY.md": ROOT / "THIRD_PARTY.md",
        "mixgo/NOTICE": mixgo / "NOTICE",
        "mixgo/THIRD_PARTY.md": mixgo / "THIRD_PARTY.md",
        "mixgo/LICENSE": mixgo / "LICENSE",
    }
    for file in sorted((mixgo / "third_party/go").glob("*")):
        if file.is_file():
            files["mixgo/" + file.relative_to(mixgo).as_posix()] = file
    for folder in ("rt", "examples/pipeline", "examples/structured", "examples/requests", "examples/kotlintests",
                   "examples/modules", "examples/projection", "examples/slices", "examples/interop",
                   "examples/web", "toolchain/tests/fixtures/contracts", "toolchain/tests/fixtures/netresults",
                   "toolchain/tests/fixtures/typesets", "toolchain/tests/fixtures/scalars"):
        for file in sorted((ROOT / folder).rglob("*")):
            if file.is_symlink() or not file.is_file() or file.name.endswith("_test.go") and folder == "rt":
                continue
            if file.suffix in (".go", ".kt", ".mod", ".sum", ".work") or file.name in ("NOTICE", "LICENSE", "UNICODE-LICENSE"):
                files[file.relative_to(ROOT).as_posix()] = file

    files["toolchain/tests/verify_typesets.py"] = HERE / "tests/verify_typesets.py"
    for version in LOCKS:
        files["tools/" + LOCKS[version]] = HERE / LOCKS[version]
    kmr = json.loads((ROOT / "compiler/kmr/sources.json").read_text())
    for version in engines:
        folder = FRONT / "engines" / version / "jvm/lib"
        prefix = f"engines/{version}/jvm/lib/"
        for runtime in ("gokotlin-compiler.jar", "kmr-k2.jar"):
            if not (folder / runtime).is_file():
                raise SystemExit(f"Missing {runtime} in {folder}. Rebuild the engine first.")
            files[prefix + runtime] = folder / runtime
        with zipfile.ZipFile(folder / "kmr-k2.jar") as host:
            if json.loads(host.read("META-INF/kmr/sources.json")) != kmr:
                raise SystemExit(f"Stale KMR library for {version}. Rebuild the engine first.")
        for filename, dependency in dependencies(version).items():
            if offline:
                if not verified(folder / filename, dependency["sha256"]):
                    raise SystemExit(f"Unverified JVM library {filename}. Bootstrap the engine first.")
                files[prefix + filename] = folder / filename

    manifest = {
        "id": amigo["id"], "version": amigo["version"], "protocol": amigo["protocol"],
        "os": system, "arch": arch, "engines": engines, "bundledLibraries": offline,
        "runtime": "github.com/evil-kt/kgo/rt",
        "kmr": kmr,
    }
    files["manifest.json"] = (json.dumps(manifest, indent=2) + "\n").encode()
    hashes = {}
    with tempfile.TemporaryDirectory(dir=out) as staging:
        target = Path(staging) / archive.name
        with target.open("wb") as sink, gzip.GzipFile(filename="", fileobj=sink, mode="wb", mtime=0, compresslevel=5) as stream:
            with tarfile.open(fileobj=stream, mode="w|") as tar:
                def add(path, data):
                    entry = tarfile.TarInfo(name + "/" + path)
                    entry.mode = 0o755 if path.startswith("bin/") else 0o644
                    entry.size = len(data)
                    tar.addfile(entry, io.BytesIO(data))

                for path, source in sorted(files.items()):
                    data = source if isinstance(source, bytes) else source.read_bytes()
                    if path == "README.md":
                        data = data.replace(b"](../../", b"](").replace(b"](../", b"](")
                    if path == "PROJECTION.md":
                        data = data.replace(b"](../examples/", b"](examples/").replace(b"](tests/", b"](toolchain/tests/")
                    if path == "THIRD_PARTY.md":
                        for lock in LOCKS.values():
                            data = data.replace(("toolchain/" + lock).encode(), ("tools/" + lock).encode())
                        # The runtime package contains notices but not the
                        # source generators or the host's source manual.
                        text = re.sub(r"\[([^\]]+)\]\((?:stdlib/generate/[^)]+)\)",
                                      r"\1", data.decode("utf-8"))
                        data = text.encode("utf-8")
                    if path in ("THIRD_PARTY.md", "PROJECTION.md"):
                        # The developer audit links to source-only backend files.
                        data = re.sub(rb"\[([^\]]+)\]\((?:\.\./)?docs/dialect-audit\.md\)", rb"\1", data)
                    hashes[path] = hashlib.sha256(data).hexdigest()
                    add(path, data)
                link = tarfile.TarInfo(name + "/bin/go")
                link.type = tarfile.SYMTYPE
                link.linkname = "amigo-kotlin"
                link.mode = 0o755
                tar.addfile(link)
                checksums = "".join(f"{digest}  {path}\n" for path, digest in hashes.items())
                add("SHA256SUMS", checksums.encode())
        target.replace(archive)
    return archive


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--engine", choices=LOCKS, action="append",
                        help="Add a bootstrapped K2 engine. The first is the default.")
    parser.add_argument("--offline", action="store_true", help="Include all verified JVM dependencies")
    parser.add_argument("--out", type=Path, default=ROOT / "build/releases")
    args = parser.parse_args()
    print(assemble(list(dict.fromkeys(args.engine or ["2.5.0"])), args.out, args.offline))


if __name__ == "__main__":
    main()
