"""Build the optional IDE worker against the KMR and K2 already in the kgo engine."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]


def engine(version):
    lib = ROOT / "build/frontend/engines" / version / "jvm/lib"
    if not all((lib / name).is_file() for name in ("gokotlin-compiler.jar", "kmr-k2.jar")):
        raise RuntimeError(f"Build kgo engine {version} first")
    return lib


def compile_kt(cp, sources, jar):
    path = os.pathsep.join(map(str, cp))
    subprocess.run([
        "java", "--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow",
        "-XX:ActiveProcessorCount=3", "-Xmx1600m", "-cp", path,
        "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler", "-no-stdlib", "-no-reflect",
        "-jvm-target", "25", "-cp", path, "-d", jar, *sources,
    ], check=True)


def dependencies(version):
    return sorted(engine(version).glob("*.jar"))


def gson_jar(kmr):
    dist = kmr / "compiler/jvm/build/install/kmr/lib"
    matches = list(dist.glob("gson-*.jar"))
    if len(matches) != 1:
        raise RuntimeError(f"Run :compiler:jvm:installDist in {kmr} first")
    return matches[0]


def build_worker(kmr, version):
    gson = gson_jar(kmr)
    deps = dependencies(version)
    out = ROOT / "build/kmr" / version / "worker"
    out.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=out) as tmp:
        jar = Path(tmp) / "worker.jar"
        compile_kt([*deps, gson], sorted((HERE / "src/worker/kotlin").rglob("*.kt")), jar)
        jar.replace(out / "worker.jar")
        shutil.copyfile(gson, out / "gson.jar")
    return sorted(out.glob("*.jar"))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--kmr", type=Path, default=ROOT.parent / "kmr", help="Trusted KMR checkout for the Gson library")
    parser.add_argument("--engine", default="2.5.0", choices=("2.4.21", "2.5.0"))
    args = parser.parse_args()
    print("Worker:", *build_worker(args.kmr.resolve(), args.engine))
