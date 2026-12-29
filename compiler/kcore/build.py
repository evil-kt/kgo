"""Build the optional in-process kCore adapter with one kgo engine's own K2."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]


def engine(version):
    lib = ROOT / "build/frontend/engines" / version / "jvm/lib"
    if not (lib / "gokotlin-compiler.jar").is_file():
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


def build(core, version):
    lib = engine(version)
    out = ROOT / "build/kcore" / version
    out.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=out) as tmp:
        stage = Path(tmp)
        for name in ("type", "compiler"):
            matches = list((core / name / "build/libs").glob(name + "-*.jar"))
            if len(matches) != 1:
                raise RuntimeError(f"Build :type:jar :compiler:jar in {core} first")
            jar = matches[0]
            shutil.copyfile(jar, stage / ("kcore-" + name + ".jar"))
        subprocess.run([sys.executable, "-B", core / "compiler/k2/build_for_host.py",
                        "--lib", lib, "--out", stage / "kcore-k2.jar"], check=True)
        compile_kt(sorted(lib.glob("*.jar")) + sorted(stage.glob("*.jar")),
                   sorted((HERE / "src/main/kotlin").rglob("*.kt")), stage / "kgo-kcore.jar")
        for jar in stage.glob("*.jar"):
            jar.replace(out / jar.name)
    return sorted(lib.glob("*.jar")) + sorted(out.glob("*.jar"))


def build_worker(core, version, deps):
    dist = core / "compiler/jvm/build/install/kcore/lib"
    (gson,) = dist.glob("gson-*.jar")
    out = ROOT / "build/kcore" / version / "worker"
    out.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=out) as tmp:
        jar = Path(tmp) / "worker.jar"
        compile_kt([*deps, gson], sorted((HERE / "src/worker/kotlin").rglob("*.kt")), jar)
        jar.replace(out / "worker.jar")
        shutil.copyfile(gson, out / "gson.jar")
    return sorted(out.glob("*.jar"))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--kcore", type=Path, required=True, help="Trusted kCore source tree with :type:jar :compiler:jar")
    parser.add_argument("--engine", default="2.5.0", choices=("2.4.21", "2.5.0"))
    parser.add_argument("--worker", action="store_true", help="Also build the editor overlay worker")
    args = parser.parse_args()
    deps = build(args.kcore.resolve(), args.engine)
    if args.worker:
        build_worker(args.kcore.resolve(), args.engine, deps)
    print("Adapter in", ROOT / "build/kcore" / args.engine)
