"""Compile exactly the same Kotlin file for the JVM and the Go toolchain."""
from pathlib import Path
import os
import shutil
import subprocess
import tempfile

here = Path(__file__).resolve().parent
lib = Path(os.environ["KGO_ENGINE"])
cp = os.pathsep.join(str(jar) for jar in sorted(lib.glob("*.jar")))
stdlib = next(lib.glob("kotlin-stdlib-*.jar"))
with tempfile.TemporaryDirectory(prefix="kgo-parity-") as tmp:
    root = Path(tmp)
    app = root / "parity"
    shutil.copytree(here / "parity", app)
    files = {f.name: f.read_bytes() for f in app.iterdir()}
    classes = root / "classes"
    subprocess.run([
        "java", "--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow",
        "-cp", cp, "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
        "-no-stdlib", "-no-reflect", "-jvm-target", "25", "-cp", str(stdlib),
        "-d", str(classes), "Main.kt"
    ], cwd=app, check=True, timeout=180)
    jvm = subprocess.check_output(["java", "-cp", os.pathsep.join([str(classes), str(stdlib)]),
                                   "MainKt"], cwd=app, text=True, timeout=30)
    native = subprocess.check_output(["go", "run", "."], cwd=app, text=True, timeout=180)
    if jvm != native:
        raise AssertionError(f"JVM:\n{jvm}\nGo:\n{native}")
    if files != {f.name: f.read_bytes() for f in app.iterdir()}:
        raise AssertionError("The Kotlin/Go build changed the source directory")
    print("PASS Kotlin/JVM and Kotlin/Go", len(native.splitlines()), "matching outputs", flush=True)
