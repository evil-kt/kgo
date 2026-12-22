"""Exercise locally built, unpacked Kotlin AmiGo and MixGo distributions."""
import argparse
import hashlib
import json
import re
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tarfile
import tempfile


def unpack(archive, target):
    with tarfile.open(archive) as stream:
        members = stream.getmembers()
        names = {Path(x.name).parts[0] for x in members}
        if len(names) != 1:
            raise ValueError("Expected a single root")
        for entry in members:
            item = Path(entry.name)
            if item.is_absolute() or ".." in item.parts:
                raise ValueError(entry.name)
            if entry.issym():
                if entry.linkname != "amigo-kotlin" or item.parts[1:] != ("bin", "go"):
                    raise ValueError(entry.linkname)
            elif not entry.isfile() and not entry.isdir():
                raise ValueError(entry.name)
        if hasattr(tarfile, "data_filter"):
            stream.extractall(target, filter="data")
        else:
            stream.extractall(target)
    return target / names.pop()


def markdown_links(text):
    # In a Go declaration, fn[T any](...) is not a Markdown hyperlink.
    # Mask literal code only. Keep links with code-formatted labels.
    fence = None
    for line in text.splitlines():
        if fence:
            if re.fullmatch(r" {0,3}" + fence[0] + r"{" + str(len(fence)) + r",}\s*", line):
                fence = None
            continue
        start = re.match(r" {0,3}(`{3,}|~{3,})", line)
        if start:
            fence = start.group(1)
            continue
        prose = re.sub(r"(`+).*?\1", "code", line)
        yield from re.findall(r"\[[^\]]+\]\(([^)]+)\)", prose)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--package", type=Path, required=True)
    parser.add_argument("--host", type=Path, required=True)
    parser.add_argument("--sdk", type=Path, required=True)
    parser.add_argument("--engine")
    parser.add_argument("--jars", type=Path)
    opts = parser.parse_args()
    sdk = opts.sdk.resolve()
    with tempfile.TemporaryDirectory(prefix="kgo bundle ") as tmp:
        folder = Path(tmp)
        home = unpack(opts.package, folder)
        host = opts.host.resolve() if opts.host.is_dir() else unpack(opts.host, folder)
        for row in (home / "SHA256SUMS").read_text().splitlines():
            digest, path = row.split("  ", 1)
            if hashlib.sha256((home / path).read_bytes()).hexdigest() != digest:
                raise RuntimeError("Installed artifact failed verification " + path)
        for package in (home, host):
            for doc in package.rglob("*.md"):
                for link in markdown_links(doc.read_text(encoding="utf-8")):
                    relative = link.split("#", 1)[0]
                    if relative and "://" not in relative and not (doc.parent / relative).exists():
                        raise RuntimeError(f"Missing local target {link} in {doc.relative_to(package)}")
        manifest = json.loads((home / "manifest.json").read_text())
        engine = opts.engine or manifest["engines"][0]
        if engine not in manifest["engines"]:
            raise ValueError(engine)
        clean = {k: v for k, v in os.environ.items()
                 if not k.startswith(("KGO_", "GO_AST_", "MIXGO_")) and k != "GOROOT"}
        env = dict(clean, MIXGO_SDK=str(sdk), MIXGO_HOME=str(host), KGO_HOME=str(home),
                   KGO_USE_ENGINE=engine, GOFLAGS="", GOWORK="off", GOPROXY="off",
                   GOTOOLCHAIN="local", KGO_CACHE=str(folder / "local cache"))
        project = folder / "client module"
        shutil.copytree(home / "examples/pipeline", project)
        module = project / "go.mod"
        before = module.read_bytes()

        def run(*args):
            return subprocess.run(args, env=env, cwd=project, check=True, text=True,
                                  stdout=subprocess.PIPE, timeout=300).stdout

        resolver = [sys.executable, "-B", home / "tools/kgo_libs.py", "--engine", engine]
        if opts.jars:
            resolver.extend(["--jars", opts.jars.resolve()])
        run(*resolver)
        exe = folder / "pipeline"
        expected = "blue=12, red=8\n"
        run(home / "bin/kgo", "build", "-o", exe, ".")
        if run(exe) != expected or before != module.read_bytes():
            raise AssertionError("Kotlin client did not preserve the module or result")
        if list(project.glob("*.mod")) != [module]:
            raise AssertionError("Temporary modfile was left behind")

        modules = home / "examples/modules"
        expected_clients = "Kotlin 42, Go 42"
        clients = run(home / "bin/kgo", "-C", modules / "app", "run", ".").strip()
        if clients != expected_clients:
            raise AssertionError(clients)
        print("PASS independent module compilation in the installed bundle", flush=True)
        slices = home / "examples/slices"
        actual = run(home / "bin/kgo", "-C", slices, "run", ".").strip()
        if actual != "Grace, Bob\nGrace 42":
            raise AssertionError(actual)
        run(home / "bin/kgo", "-C", slices, "test", "-count=1", ".")
        print("PASS CSV GoSlice projection and shared writes in the installed bundle", flush=True)
        interop = home / "examples/interop"
        assert run(home / "bin/kgo", "-C", interop, "run", ".") == "Hello, Ada\nKOTLIN\n"
        run(home / "bin/kgo", "-C", interop, "test", "-count=1", "./...")
        print("PASS signature graph, anonymous interface and named callback", flush=True)
        # This program loads the SDK binder bundled next to the AmiGo. The
        # checkout, its compiler cache and a running HTTP server aren't needed.
        sample = home / "examples/requests"
        before_sample = (sample / "go.mod").read_bytes()
        http = run(home / "bin/kgo", "-C", sample, "run", ".")
        if http != '{"count":4,"total":10}\ninvalid batch\n' or before_sample != (sample / "go.mod").read_bytes():
            raise AssertionError(http)
        print("PASS SDK extension bindings, JSON and Flow", engine)
        mixed = home / "examples/kotlintests"
        initial = (mixed / "go.mod").read_bytes()
        log = run(home / "bin/kgo", "-C", mixed, "test", "-count=1", "-v", "./...")
        if ("--- PASS: TestGoCallsKotlin" not in log or "--- PASS: TestArithmetic_structured" not in log or
                "--- SKIP: TestArithmetic_intentionallySkipped" not in log or initial != (mixed / "go.mod").read_bytes()):
            raise AssertionError(log)
        print("PASS mixed Kotlin/Go tests", engine)
        # Bypass the convenience client. Only the unpacked host, the SDK's
        # own go command and an explicit module dependency participate.
        go = sdk / "bin/go"
        run(go, "mod", "edit", "-require=github.com/evil-kt/kgo/rt@v0.0.0",
            "-replace=github.com/evil-kt/kgo/rt=" + str(home / "rt"))
        explicit = module.read_bytes()
        env.update(PATH=os.pathsep.join([str(host / "bin"), str(sdk / "bin"), clean["PATH"]]),
                   GOTOOLCHAIN=json.loads((host / "manifest.json").read_text())["toolchain"],
                   KGO_ENGINE=str(home / "engines" / engine / "jvm/lib"),
                   MIXGO_AMIGOS=str(home / "amigo.json"))
        direct = folder / "from-sdk"
        run(go, "build", "-o", direct, ".")
        run(go, "test", "-count=1", "./...")
        run(go, "vet", "./...")
        if run(direct) != expected or explicit != module.read_bytes():
            raise AssertionError("SDK build changed the module or produced the wrong result")
        # No JVM, compiler, build environment or host is on PATH.
        answer = subprocess.run([direct], cwd=folder, env={"PATH": ""}, text=True, check=True,
                                stdout=subprocess.PIPE, timeout=30).stdout
        if answer != expected:
            raise AssertionError(answer)
        print("PASS relocatable client and direct SDK", env["GOTOOLCHAIN"], engine, answer.strip())


if __name__ == "__main__":
    main()
