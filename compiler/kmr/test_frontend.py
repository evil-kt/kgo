"""Run the migrated frontend tests in a single official K2 process."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

from build import HERE, ROOT, dependencies, engine


def junit():
    # No downloads. A standalone console jar can also be supplied explicitly.
    cache = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle")) / "caches/modules-2/files-2.1"
    artifacts = ["org.junit.jupiter/junit-jupiter-" + part + "/6.0.3" for part in ("api", "engine")]
    artifacts += ["org.junit.platform/junit-platform-" + part + "/6.0.3"
                  for part in ("commons", "console", "engine", "launcher", "reporting")]
    artifacts += ["org.opentest4j/opentest4j/1.3.0", "org.apiguardian/apiguardian-api/1.1.2"]
    for artifact in artifacts:
        _, name, version = artifact.split("/")
        matches = list((cache / artifact).glob(f"*/{name}-{version}.jar"))
        if len(matches) != 1:
            raise SystemExit(f"Missing {artifact}. Supply --junit /path/to/junit-platform-console-standalone.jar")
        yield matches[0]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--engine", choices=("2.5.0", "2.4.21"), default="2.5.0")
    parser.add_argument("--junit", type=Path, help="JUnit Platform Console standalone JAR")
    parser.add_argument("--suite", choices=("all", "frontend", "backend"), default="all",
                        help="backend includes the Go AST tests")
    args = parser.parse_args()
    cp = dependencies(args.engine) + ([args.junit.resolve()] if args.junit else list(junit()))
    classes = os.pathsep.join(map(str, cp))
    java = ["java", "--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow",
            "-XX:ActiveProcessorCount=3", "-Xmx2800m"]
    with tempfile.TemporaryDirectory(prefix="kmr-frontend-") as tmp:
        jar = Path(tmp) / "tests.jar"
        modules = {"all": ("kgo", "backend", "goast"), "frontend": ("kgo",), "backend": ("backend", "goast")}
        sources = [p for module in modules[args.suite]
                   for p in sorted((ROOT / "compiler" / module / "src/test/kotlin").rglob("*.kt"))]
        subprocess.run([*java, "-cp", classes, "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler", "-no-stdlib",
                        "-no-reflect", "-jvm-target", "25", "-opt-in=org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI",
                        "-Xfriend-paths=" + str(engine(args.engine) / "gokotlin-compiler.jar"),
                        "-cp", classes, "-d", jar, *sources], check=True)
        subprocess.run([*java, "-cp", str(jar) + os.pathsep + classes,
                        "org.junit.platform.console.ConsoleLauncher", "execute", "--disable-ansi-colors",
                        "--fail-if-no-tests", "--details=summary", "--scan-classpath=" + str(jar)],
                       cwd=HERE, check=True)


if __name__ == "__main__":
    main()
