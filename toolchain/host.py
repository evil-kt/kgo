"""Locate the exact external MixGo selected by kgo's go.mod and go.sum."""
import json
import os
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parents[1]
MODULE = "github.com/IceCream-QAQ/MixGo"


def sdk_command(sdk, *args):
    env = dict(os.environ, GOWORK="off", GOTOOLCHAIN="local", GOFLAGS="", CGO_ENABLED="0")
    for key in ("GOROOT", "GOARCH", "GOOS", "MIXGO_AMIGOS", "MIXGO_PROVIDERS", "GO_AST_PROVIDERS"):
        env.pop(key, None)
    env["PATH"] = str(sdk / "bin") + os.pathsep + env["PATH"]
    return subprocess.check_output([sdk / "bin/go", *args], cwd=ROOT, env=env, text=True).strip()


def module_root(sdk):
    info = json.loads(sdk_command(sdk, "list", "-m", "-json", MODULE))
    if not info.get("Dir"):
        info = json.loads(sdk_command(sdk, "mod", "download", "-json", MODULE))
    return Path(info["Dir"])


def prepare(sdk):
    directory = Path(sdk_command(sdk, "tool", "mixgo", "host"))
    meta = json.loads((directory / "manifest.json").read_text())
    version = (sdk / "VERSION").read_text().splitlines()[0]
    expected = (module_root(sdk) / "VERSION").read_text().strip()
    if (not directory.is_absolute() or meta.get("name") != "MixGo" or
            meta["mixgoVersion"] != expected or meta["sdk"] != version or
            meta["toolchain"] != version + "-mixgo" or meta["build"] != "local-source" or
            meta["format"] != 1 or meta["protocol"] != 1):
        raise RuntimeError(f"Unexpected MixGo host for {version}: {directory}")
    return directory
