"""Pin the common test tree, three JVM actuals and the reference kotlin-test jar."""
from collections import defaultdict
from concurrent.futures import ThreadPoolExecutor
from dataclasses import dataclass, field
from hashlib import sha256
from pathlib import Path
import json
import os
import subprocess
import tempfile
from urllib.parse import quote
from urllib.request import urlopen

HERE = Path(__file__).resolve().parent
REPO = HERE.parents[2]
VERSION = "2.5.0"
TEST_JAR = f"kotlin-test-{VERSION}.jar"
TEST_SHA = "6d174b485a4077f5f913fbd4d2ec5ac4db24dfc59cf9c79f4f063736c31bb569"
CACHE = REPO / "build/upstream" / VERSION
LIB = REPO / f"build/frontend/engines/{VERSION}/jvm/lib"
JAVA = ["java", "--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow",
        "-XX:ActiveProcessorCount=3", "-Xmx2400m"]
COMPILER = "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler"


def digest(data):
    return sha256(data).hexdigest()


def pinned(file, expected, url=None, maximum=1_000_000):
    """Never run downloaded code without verifying its pinned digest first."""
    if file.is_file():
        data = file.read_bytes()
    elif url:
        with urlopen(url, timeout=60) as response:
            data = response.read(maximum + 1)
        if len(data) > maximum:
            raise ValueError(f"Unexpected size for {file.name}")
    else:
        raise ValueError(f"Missing {file}. Supply local inputs or enable --fetch.")
    if digest(data) != expected:
        raise ValueError(f"SHA-256 mismatch for {file}. Check the pinned input version and line endings.")
    if url and not file.exists():
        file.parent.mkdir(exist_ok=True, parents=True)
        with tempfile.TemporaryDirectory(dir=file.parent) as staging:
            temporary = Path(staging) / "verified"
            temporary.write_bytes(data)
            temporary.replace(file)
    return data


@dataclass(frozen=True)
class Test:
    path: str
    package: str
    owner: str
    name: str
    call: str
    status: str
    line: str
    declaring: str


@dataclass(frozen=True)
class Inputs:
    root: Path
    classpath: str
    runtime: str
    stdlib: Path
    groups: dict
    skipped: list
    hashes: dict
    coroutines: bool = False
    excluded: dict = field(default_factory=dict)
    core_version: str = ""

    def source(self, path):
        return (self.root / "prepared" / (path + ".kt")).read_text(encoding="utf-8")

    def actual(self, path):
        return (self.root / "jvm/test" / path).read_text(encoding="utf-8")


def libraries(options, root):
    # Use only the reference JVM dependencies from the existing bootstrap lock.
    lock = json.loads((REPO / "toolchain/jars25.json").read_text())
    jars = []
    for name, info in lock.items():
        file = options.lib.resolve() / name
        pinned(file, info["sha256"])
        jars.append(file)
    cp = os.pathsep.join(map(str, jars))
    stdlib = next(file for file in jars if file.name == f"kotlin-stdlib-{VERSION}.jar")
    coroutines = next(file for file in jars if file.name.startswith("kotlinx-coroutines-core-jvm-"))
    jar = options.test_jar or CACHE / TEST_JAR
    maven = f"https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-test/{VERSION}/{TEST_JAR}"
    jar_data = pinned(jar, TEST_SHA, maven if options.fetch and not options.test_jar else None)
    (root / TEST_JAR).write_bytes(jar_data)
    runtime = os.pathsep.join(map(str, (stdlib, coroutines, root / TEST_JAR)))

    return cp, runtime, stdlib, coroutines


def index_tests(options, root, cp, hashes, across_files=False, omit=()):
    scanner = root / "indexer.jar"
    subprocess.run([*JAVA, "-cp", cp, COMPILER, "-no-stdlib", "-no-reflect", "-cp", cp,
                    "-opt-in=org.jetbrains.kotlin.CoreEnvironmentDeprecation",
                    "-opt-in=org.jetbrains.kotlin.config.MessageCollectorAccess",
                    "-opt-in=org.jetbrains.kotlin.config.CompilerConfiguration.Internals",
                    "-d", scanner, HERE / "TestIndex.kt"], check=True, timeout=options.timeout)
    files = sorted(name for name in hashes if name.startswith("test/"))
    if across_files:
        files[:0] = ["--across-files", *("--omit=" + key for key in sorted(omit))]
    index = subprocess.check_output([*JAVA, "-cp", str(scanner) + os.pathsep + cp, "TestIndexKt", *files],
                                    cwd=root, timeout=options.timeout).decode()
    groups, skipped = defaultdict(list), []
    for line in index.splitlines():
        item = Test(*line.split("\t"))
        if item.status == "ignored":
            skipped.append(item)
        else:
            groups[item.path].append(item)
    hashes["index"] = digest(index.encode())
    hashes[TEST_JAR] = TEST_SHA
    return groups, skipped


def load(options, root):
    cp, runtime, stdlib, _ = libraries(options, root)
    manifest = (HERE / "sources.sha256").read_bytes()
    hashes = {name: sha for sha, name in (line.split("  ", 1) for line in manifest.decode().splitlines())}
    if len(hashes) != 168:
        raise ValueError("Incomplete Kotlin 2.5.0 test source manifest")
    source = options.stdlib or CACHE / "stdlib"
    base = f"https://raw.githubusercontent.com/JetBrains/kotlin/v{VERSION}/libraries/stdlib/"

    def stage(name):
        if not name.startswith(("test/", "jvm/test/")) or not name.endswith(".kt") or ".." in Path(name).parts:
            raise ValueError("Invalid path in source manifest")
        url = base + quote(name) if options.fetch and not options.stdlib else None
        data = pinned(source / name, hashes[name], url)
        destination = root / name
        destination.parent.mkdir(exist_ok=True, parents=True)
        destination.write_bytes(data)

    with ThreadPoolExecutor(5) as pool:
        list(pool.map(stage, hashes))

    groups, skipped = index_tests(options, root, cp, hashes)
    # Detect silent loss of tests (including inherited tests) before any execution.
    totals = len(groups), sum(map(len, groups.values())), len(skipped)
    if totals != (160, 2762, 1):
        raise ValueError(f"Unexpected file, test or ignore counts for Kotlin {VERSION}: {totals}")
    hashes["sources.sha256"] = digest(manifest)
    return Inputs(root, cp, runtime, stdlib, groups, skipped, hashes)
