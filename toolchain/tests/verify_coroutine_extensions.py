"""A new extension must change overload selection even on a warm K2 cache."""
import os
from pathlib import Path
import subprocess
import tempfile

repo = Path(__file__).resolve().parents[2]

with tempfile.TemporaryDirectory(prefix="kgo-core-api-") as folder:
    root = Path(folder)
    project = root / "module"
    project.mkdir()
    (root / "rt").symlink_to(repo / "rt", target_is_directory=True)
    (project / "go.mod").write_text(
        "module example.org/coreapi\n\ngo 1.26.0\n\n"
        "require github.com/evil-kt/kgo/rt v0.0.0\n\n"
        "replace github.com/evil-kt/kgo/rt => ../rt\n")
    (project / "Main.kt").write_text("""import kotlinx.coroutines.flow.*
import kotlinx.coroutines.channels.Channel

fun main() {
    val state: StateFlow<Int> = MutableStateFlow(3)
    val general: SharedFlow<Int> = state
    val a: Any = state.onSubscription {}
    val b: Any = general.onSubscription {}
    println(a is StateFlow<*>)
    println(b is StateFlow<*>)
    val channel = Channel<Int>()
    val before = runCatching { channel.tryReceive().getOrThrow() }.exceptionOrNull()
    channel.close()
    val after = runCatching { channel.tryReceive().getOrThrow() }.exceptionOrNull()
    println(before?.message?.contains("non-closed channel"))
    println(after?.message?.contains("without a cause"))
}
""")
    for version, result, hit in [
        ("1.11.0", "true", False),
        ("1.8.0", "false", False),
        ("1.11.0", "true", True),
        ("1.8.0", "false", True),
    ]:
        settings = dict(os.environ, GOFLAGS="", GOWORK="off", GOPROXY="off", KGO_TRACE="1",
                        KGO_COROUTINES_API=version, KGO_CACHE=str(root / "cache"))
        for variable in ("KGO_DUMP_AST", "KGO_DUMP_IR", "KGO_NOCACHE"):
            settings.pop(variable, None)
        run = subprocess.run(["go", "run", "."], cwd=project, env=settings,
                             capture_output=True, text=True, timeout=420)
        marker = "kgo: K2 cache hit" if hit else "kgo: starting K2"
        if run.returncode or run.stdout != f"{result}\nfalse\n{result}\n{result}\n" or marker not in run.stderr:
            raise AssertionError((version, hit, run.stdout, run.stderr[-1800:]))
    print("PASS coroutine extension overloads and independent cache hits for 1.8.0 and 1.11.0")
