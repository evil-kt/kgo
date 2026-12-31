"""Build a small KMR host library with the same official K2 as its consumer."""
from pathlib import Path
import argparse
import hashlib
import json
import shutil
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1] / "compiler/kmr"
ARCHIVE = ROOT / "kmr-k2-sources.zip"
LOCK = ROOT / "sources.json"
JAR = "kmr-k2.jar"


def identity(path):
    with zipfile.ZipFile(path) as z:
        version = z.read("kmr-version.txt").decode().strip()
        if not version or not z.read("LICENSE"):
            raise ValueError("Incomplete KMR source archive")
    return {"version": version, "sha256": hashlib.sha256(path.read_bytes()).hexdigest()}


def assemble(cp, stage):
    lock = json.loads(LOCK.read_text())
    if hashlib.sha256(ARCHIVE.read_bytes()).hexdigest() != lock["sha256"] or identity(ARCHIVE) != lock:
        raise ValueError("KMR source archive differs from compiler/kmr/sources.json")
    sources = []
    with zipfile.ZipFile(ARCHIVE) as z:
        for name in sorted(z.namelist()):
            if not name.endswith(".kt"):
                continue
            parts = name.split("/")
            if any(part in ("", ".", "..") or "\\" in part for part in parts):
                raise ValueError("Invalid KMR source name " + name)
            dest = stage.joinpath("sources", *parts)
            dest.parent.mkdir(exist_ok=True, parents=True)
            with dest.open("xb") as out:
                out.write(z.read(name))
            sources.append(dest)
        license_file = stage / "classes/META-INF/kmr/LICENSE"
        license_file.parent.mkdir(parents=True)
        license_file.write_bytes(z.read("LICENSE"))
        (license_file.parent / "sources.json").write_bytes(LOCK.read_bytes())
    print(f"KMR {lock['version']}: compiling {len(sources)} host sources", flush=True)
    subprocess.run(["java", "-XX:ActiveProcessorCount=4", "-Xmx1800m",
                    "--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow",
                    "-cp", cp, "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
                    "-no-reflect", "-no-stdlib", "-module-name", "kmr_k2", "-jvm-target", "21",
                    "-cp", cp, "-d", stage / "classes", *sources], check=True)
    output = stage / JAR
    subprocess.run(["jar", "cf", output, "-C", stage / "classes", "."], check=True)
    return output


def update(archive):
    expected = Path(str(archive) + ".sha256").read_text().split()[0]
    info = identity(archive)
    if info["sha256"] != expected:
        raise ValueError("KMR distribution checksum mismatch")
    with tempfile.TemporaryDirectory(dir=ROOT) as tmp:
        copy = Path(tmp) / ARCHIVE.name
        shutil.copyfile(archive, copy)
        if identity(copy) != info:
            raise ValueError("KMR distribution changed while importing")
        copy.replace(ARCHIVE)
    LOCK.write_text(json.dumps(info, indent=2) + "\n")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Refresh the KMR source pin from a trusted kmrK2SourcesZip build")
    parser.add_argument("archive", type=Path)
    update(parser.parse_args().archive)
