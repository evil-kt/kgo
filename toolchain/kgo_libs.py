"""Resolve a pinned K2 dependency set. Network access requires --fetch."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import tempfile
from urllib.request import urlopen

LOCKS = {"2.4.21": "jars.json", "2.5.0": "jars25.json"}
HERE = Path(__file__).resolve().parent


def dependencies(version):
    return json.loads((HERE / LOCKS[version]).read_text())


def verified(file, digest):
    if not file.is_file():
        return False
    checksum = hashlib.sha256()
    with file.open("rb") as source:
        for data in iter(lambda: source.read(1024 * 1024), b""):
            checksum.update(data)
    return checksum.hexdigest() == digest


def resolve(lib, version, local_jars=None, download=False):
    lib.mkdir(exist_ok=True, parents=True)
    classpath = []
    for name, dep in dependencies(version).items():
        target = lib / name
        if not verified(target, dep["sha256"]):
            if local_jars and (local_jars / name).is_file():
                source = (local_jars / name).open("rb")
            elif download:
                print("Fetching", name, flush=True)
                source = urlopen("https://repo.maven.apache.org/maven2/" + dep["path"], timeout=90)
            else:
                raise SystemExit(f"Supply {name} in --jars or opt into --fetch")
            # Do not replace an existing library until the entire transfer
            # has been checked against the version-specific lock file.
            with source, tempfile.TemporaryDirectory(dir=lib) as staging:
                pending = Path(staging) / name
                with pending.open("wb") as out:
                    for data in iter(lambda: source.read(1024 * 1024), b""):
                        out.write(data)
                if not verified(pending, dep["sha256"]):
                    raise SystemExit("Digest mismatch in " + name)
                pending.replace(target)
        classpath.append(str(target))
    return os.pathsep.join(classpath)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--engine", choices=LOCKS)
    parser.add_argument("--jars", type=Path)
    parser.add_argument("--fetch", action="store_true")
    opts = parser.parse_args()
    root = HERE.parent
    version = opts.engine or (root / "ENGINE").read_text().strip()
    lib = root / "engines" / version / "jvm/lib"
    if version not in LOCKS or not all((lib / jar).is_file() for jar in ("gokotlin-compiler.jar", "kmr-k2.jar")):
        parser.error("No bundled Kotlin/Go engine for " + version)
    resolve(lib, version, opts.jars, opts.fetch)
    print(f"Verified JVM libraries for Kotlin {version}")


if __name__ == "__main__":
    main()
