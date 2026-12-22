"""Run the public, portable part of the kotlinx.coroutines core common tests."""
from collections import Counter
from dataclasses import dataclass
from io import BytesIO
from pathlib import Path
import os
import re
from zipfile import ZipFile, BadZipFile

from inputs import HERE, REPO, Inputs, digest, index_tests, libraries, pinned

DEFAULT_VERSION = "1.8.0"
CACHE = REPO / "build/upstream"
MAVEN = "https://repo.maven.apache.org/maven2/org/jetbrains/kotlinx"


@dataclass(frozen=True)
class Release:
    revision: str
    archive_sha: str
    core_sha: str
    atomic_version: str
    atomic_sha: str
    files: int
    classes: int
    direct: int
    inherited: int

    @property
    def atomic_jar(self):
        return f"atomicfu-jvm-{self.atomic_version}.jar"

    @property
    def upstream(self):
        return f"Kotlin/kotlinx.coroutines@{self.revision}/kotlinx-coroutines-core/common/test"


RELEASES = {
    "1.8.0": Release(
        "8c516f5ab1fcc39629d2838489598135eedd7b80",
        "f29de53f1ccf951c4d6cacf1b060ec1bcf7a06e91d11f5ad30fe1a5d9101c6cf",
        "9860906a1937490bf5f3b06d2f0e10ef451e65b95b269f22daf68a3d1f5065c5",
        "0.23.1", "101ff43ff563fca167af5ade98c3b69bf569010eab745013b84d8955034d3b3c",
        145, 138, 1056, 160,
    ),
    "1.11.0": Release(
        "8564f65764d3d05893cec026c6e94250e2b23874",
        "a3da256b70fd269476b9b810a097aee3e0ee14041363260437eb0a777f9fe053",
        "d1d75aa01dffbb4d1c520e67e4c4e7f5f6174718e7cb4632412503f2f0e604fa",
        "0.32.1", "ed751540ac22c78abf14d1aeb5ab1866f4f2809e6ee635f5dcf0fecbcd226c62",
        153, 146, 1139, 160,
    ),
}

CORE = "kotlinx-coroutines-core/common/test/"
SUPPORT = "test-utils/common/src/LaunchFlow.kt"
OPT_IN = """@file:OptIn(
    kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.InternalCoroutinesApi::class,
    kotlinx.coroutines.DelicateCoroutinesApi::class, kotlinx.coroutines.ObsoleteCoroutinesApi::class,
    kotlinx.coroutines.FlowPreview::class, kotlin.time.ExperimentalTime::class
)
"""

# A different queue layout can implement the public API without exposing
# the JVM segment class. Keep its private test visible in the full index.
METHOD_REQUIREMENTS = {
    "CancellableContinuationHandlersTest#CancellableContinuationHandlersTest.testSegmentAsHandler":
        "private cancellation hook on the JVM segmented queue",
}
ATOMIC_TEST = "channels/ChannelUndeliveredElementTest"


def load(options, root):
    cp, runtime, _, compiler_core = libraries(options, root)
    version = options.core_version or DEFAULT_VERSION
    release = RELEASES[version]
    prefix = f"kotlinx.coroutines-{version}/"
    archive = options.core_archive or CACHE / f"kotlinx-coroutines-{version}.zip"
    url = f"https://codeload.github.com/Kotlin/kotlinx.coroutines/zip/refs/tags/{version}"
    blob = pinned(archive, release.archive_sha, url if options.fetch and not options.core_archive else None, 20_000_000)
    # Keep the locked compiler classpath intact. Only the generated test
    # program and its friend path get the selected core runtime.
    name = f"kotlinx-coroutines-core-jvm-{version}.jar"
    source = options.core_jar or (compiler_core if compiler_core.name == name else CACHE / name)
    url = f"{MAVEN}/kotlinx-coroutines-core-jvm/{version}/{name}"
    core = root / name
    core.write_bytes(pinned(source, release.core_sha, url if options.fetch and not options.core_jar else None, 5_000_000))
    runtime = os.pathsep.join(str(core) if item == str(compiler_core) else item for item in runtime.split(os.pathsep))
    hashes = {"archive": release.archive_sha, name: release.core_sha,
              "support": digest((HERE / "CoroutineTestBase.kt").read_bytes())}
    try:
        with ZipFile(BytesIO(blob)) as sources:
            if sources.comment != release.revision.encode("ascii"):
                raise ValueError("Unexpected kotlinx.coroutines archive revision")
            for info in sources.infolist():
                if not info.filename.startswith(prefix) or not info.filename.endswith(".kt"):
                    continue
                name = info.filename.removeprefix(prefix)
                if name.startswith(CORE):
                    relative = "test/" + name.removeprefix(CORE)
                elif name == SUPPORT:
                    relative = "LaunchFlow.kt"
                else:
                    continue
                if ".." in Path(relative).parts or info.file_size > 2_000_000 or relative in hashes:
                    raise ValueError(f"Unexpected archive member {name}")
                src = sources.read(info)
                hashes[relative] = digest(src)
                destination = root / relative
                destination.parent.mkdir(exist_ok=True, parents=True)
                destination.write_bytes(src)
    except BadZipFile as exc:
        raise ValueError("Invalid coroutine test archive") from exc
    if len(list((root / "test").rglob("*.kt"))) != release.files or "LaunchFlow.kt" not in hashes:
        raise ValueError("Incomplete coroutine test archive")
    omitted = {} if options.include_internal else METHOD_REQUIREMENTS
    groups, skipped = index_tests(options, root, cp, hashes, across_files=True, omit=omitted)
    counts = Counter(t.status for tests in groups.values() for t in tests)
    if (len(groups), len(skipped), counts) != (release.classes, 1, Counter(direct=release.direct, inherited=release.inherited)):
        raise ValueError(f"Unexpected coroutine test index {counts}")
    excluded = {}
    for key, reason in omitted.items():
        path, name = key.split("#")
        original = groups[path]
        groups[path] = [t for t in original if t.owner + "." + t.name != name]
        if len(groups[path]) + 1 != len(original):
            raise ValueError(f"Missing or ambiguous excluded test {key}")
        excluded[key] = {"reason": reason, "cases": 1}
    atomic = options.atomicfu_jar or CACHE / release.atomic_jar
    atomic_url = f"{MAVEN}/atomicfu-jvm/{release.atomic_version}/{release.atomic_jar}"
    if atomic.is_file() or options.atomicfu_jar or options.fetch:
        data = pinned(atomic, release.atomic_sha, atomic_url if options.fetch and not options.atomicfu_jar else None)
        (root / release.atomic_jar).write_bytes(data)
        runtime += os.pathsep + str(root / release.atomic_jar)
        hashes[release.atomic_jar] = release.atomic_sha
        hashes["atomic-fixture"] = digest((HERE / "AtomicFixture.kt").read_bytes())
    elif not options.include_internal:
        excluded[ATOMIC_TEST] = {"reason": "reference AtomicFU jar unavailable, use --fetch or --atomicfu-jar",
                                 "cases": len(groups.pop(ATOMIC_TEST))}
    return Inputs(root, cp, runtime, core, groups, skipped, hashes, coroutines=True, excluded=excluded, core_version=version)


# Group related classes only. Every entry point gets a fresh fixture and
# a separate marker regardless of whether its body was inherited.
BATCHES = (
    "AsFlowTest BooleanTerminationTest ChunkedTest ToMapCollectionSamplesTest",
    "ScopedBuildersCancelledStartTest UnconfinedCancellationTest CancellableResumeOldTest",
    "ChannelPropertiesTest ChannelIteratorTest",
    "AbstractCoroutineTest CancellableContinuationHandlersTest",
    "CombineParametersTest",
    "BasicOperationsTest ChannelUndeliveredElementTest",
    "CancelledParentAttachTest ParentCancellationTest SelectOldTest",
    "BroadcastChannelFactoryTest BufferedBroadcastChannelTest ConflatedBroadcastChannelTest "
    "BroadcastTest ChannelFactoryTest BufferedChannelTest ConsumeTest",
    "JobTest CompletableDeferredTest CoroutineDispatcherOperatorFunInvokeTest WithContextTest SelectDeferredTest",
    "DurationToMillisTest JobExtensionsTest ProduceTest ChannelReceiveCatchingTest ChannelUndeliveredElementFailureTest",
    "ConflateTest DebounceTest SampleTest TimeoutTest SharingStartedTest",
    "FlowInvariantsTest FlowScopeTest OnCompletionTest FirstTest FlowOnTest",
    "AsyncTest AsyncLazyTest LaunchLazyTest CoroutineScopeTest SupervisorTest",
    "AwaitTest BuilderContractsTest CoroutinesTest CoroutineExceptionHandlerTest AwaitCancellationTest",
    "JobStatesTest CompletableJobTest FailedJobTest NonCancellableTest",
    "AtomicCancellationCommonTest CancellableContinuationTest CancellableResumeTest",
    "UnconfinedTest UndispatchedResultTest ImmediateYieldTest ExperimentalDispatchModeTest "
    "DispatchedContinuationTest LimitedParallelismSharedTest",
    "WithTimeoutTest WithTimeoutDurationTest WithTimeoutOrNullTest WithTimeoutOrNullDurationTest "
    "DelayTest DelayDurationTest",
    "MutexTest SemaphoreTest SelectMutexTest",
    "ChannelBufferOverflowTest ChannelsTest ConflatedChannelTest RendezvousChannelTest "
    "UnlimitedChannelTest ProduceConsumeTest SendReceiveStressTest",
    "SelectBiasTest SelectRendezvousChannelTest SelectBufferedChannelTest SelectJobTest "
    "SelectLoopTest SelectUnlimitedChannelTest SelectTimeoutTest SelectTimeoutDurationTest",
    "IndexedTest MapTest MapNotNullTest CatchTest DropTest DropWhileTest FilterTest "
    "FilterTrivialTest TakeTest TakeWhileTest TransformTest TransformWhileTest ScanTest",
    "CollectLatestTest CountTest FoldTest LastTest ReduceTest SingleTest ToCollectionTest",
    "RetryTest OnEachTest OnEmptyTest OnStartTest DistinctUntilChangedTest CancellableTest",
    "BuildersTest IdFlowTest SafeFlowTest ChannelBuildersFlowTest FlowCallbackTest ChannelFlowTest",
    "FlatMapConcatTest FlattenConcatTest FlatMapLatestTest FlatMapMergeFastPathTest "
    "FlatMapMergeTest FlattenMergeTest MergeTest TransformLatestTest",
    "CombineTest ZipTest",
    "StateFlowTest StateInTest ShareInTest SharedFlowTest",
    "ShareInBufferTest ShareInConflationTest ShareInFusionTest SharingStartedWhileSubscribedTest "
    "SharedFlowScenarioTest",
    "BufferTest BufferConflationTest FlowContextOptimizationsTest",
    "LintTest LaunchInTest",
)


def batches(paths):
    remaining = set(paths)
    for batch in BATCHES:
        names = set(batch.split())
        selected = [p for p in sorted(remaining) if p.rsplit("/", 1)[-1] in names]
        if selected:
            yield tuple(selected)
            remaining.difference_update(selected)
    for path in sorted(remaining):
        yield (path,)


def dependencies(inputs, paths):
    required = set(paths)
    for name in paths:
        required.update(t.declaring.split("#")[0] for t in inputs.groups[name] if "#" in t.declaring)
    combined = "\n".join(inputs.source(path) for path in sorted(required))
    for symbol, helper in [
        ("FlatMapMergeBaseTest", "flow/operators/FlatMapMergeBaseTest"),
        ("FlatMapBaseTest", "flow/operators/FlatMapBaseTest"),
        ("TestChannelKind", "channels/TestChannelKind"),
        ("TestBroadcastChannelKind", "channels/TestBroadcastChannelKind"),
        ("NamedDispatchers", "flow/NamedDispatchers"),
        ("withEmptyContext", "EmptyContext"),
        ("withVirtualTime", "flow/VirtualTime"),
    ]:
        if symbol in combined:
            required.add(helper)
    if "flow/operators/FlatMapMergeBaseTest" in required:
        required.add("flow/operators/FlatMapBaseTest")
    return sorted(required.difference(paths)), combined


def prepare(root, inputs, paths):
    module = root / "module"
    module.mkdir()
    (root / "rt").symlink_to(REPO / "rt", target_is_directory=True)
    (module / "go.mod").write_text(
        "module example.org/coroutines\n\ngo 1.26.0\n\n"
        "require github.com/evil-kt/kgo/rt v0.0.0\n"
        "replace github.com/evil-kt/kgo/rt => ../rt\n"
    )
    layout, files, main = {}, [], []
    extra, combined = dependencies(inputs, paths)

    def add(filename, text, testing=False, native_only=False):
        pkg = re.search(r"(?m)^package (\S+)", text)[1]
        directory = layout.setdefault(pkg, f"src{len(layout)}")
        path = Path(directory) / filename
        if (module / path).exists():
            raise ValueError(f"Duplicate source {path}")
        if testing and "@file:OptIn(" not in text:
            text = OPT_IN + text
        (module / directory).mkdir(exist_ok=True)
        (module / path).write_text(text, encoding="utf-8")
        if not native_only:
            files.append(str(path))
        return pkg

    index = 0
    for i, path in enumerate([*paths, *extra]):
        text = inputs.source(path)
        if path in paths:
            name = f"invokeChecks{i}"
            body = [f"\n\nfun {name}() {{"]
            for test in inputs.groups[path]:
                instance = f"subject{index}"
                tagged = f"T{index:05d}"
                body += [
                    "    try {",
                    f"        val {instance} = {test.owner}()",
                    f"        {instance}.`{test.name}`()",
                ]
                if test.owner != "DurationToMillisTest":
                    body.append(f"        {instance}.checkFinished()")
                body += [
                    f'        println("KGO/ok/{tagged}")',
                    '    } catch (error: Throwable) {',
                    f'        println("KGO/fail/{tagged} " + error.toString())',
                    "    }",
                ]
                index += 1
            text += "\n".join(body) + "\n}\n"
            main.append(f"    {inputs.groups[path][0].package}.{name}()")
        add(Path(path).name + ".kt", text, testing=True)
    if "kotlinx.coroutines.testing.flow.*" in combined:
        add("LaunchFlow.kt", (inputs.root / "LaunchFlow.kt").read_text(), testing=True)
    support = (HERE / "CoroutineTestBase.kt").read_text(encoding="utf-8")
    add("CoroutineTestBase.kt", support)
    if ATOMIC_TEST in paths and RELEASES[inputs.core_version].atomic_jar in inputs.hashes:
        # go build discovers this source. The JVM sees the pinned reference jar instead.
        add("AtomicFixture.kt", (HERE / "AtomicFixture.kt").read_text(encoding="utf-8"), native_only=True)
    (module / "Main.kt").write_text("fun main() {\n" + "\n".join(main) + "\n}\n")
    return ["Main.kt", *files]
