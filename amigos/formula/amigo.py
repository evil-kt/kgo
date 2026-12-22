#!/usr/bin/env python3
"""Independent AmiGo for a tiny formula language. Only Python's stdlib is required."""
import hashlib
import json
from pathlib import Path
import re
import sys


def op(tag, *operands, text=""):
    return {"op": tag, "at": 1, "text": text, "args": operands}


def parse(path):
    raw = path.read_bytes()
    match = re.fullmatch(r"(\w+)\.(\w+) = (\w+)\(\) \+ (0|[1-9][0-9]*)\s*", raw.decode())
    if not match:
        raise ValueError(f"{path}:1: expected package.Function = Other() + 42")
    return raw, match.groups()


def emit(path, target):
    raw, (package, name, other, amount) = parse(path)
    result = op("param", op("names"), op("name", text="int"))
    sig = op("signature", op("params"), op("params"), op("params", result))
    call = op("apply", op("name", text=other), op("values"), text="plain")
    add = op("binary", call, op("int", text=amount), text="+")
    function = op("fn", None, sig, op("block", op("return", add)), text=name)
    lines = [0] + [i + 1 for i, c in enumerate(raw[:-1]) if c == 10]
    data = json.dumps({"format": 1, "package": package, "source": str(path),
                       "bytes": len(raw), "lines": lines, "decls": [function]}).encode()
    target.write_bytes(data)
    return {"path": "zz_formula_" + path.stem + ".bir", "payload": target.name,
            "sha256": hashlib.sha256(data).hexdigest()}


def exports():
    """Read signatures directly, even if the main AST callback has not run."""
    msg = json.load(sys.stdin)
    if msg["service"] != "go.exports" or msg["version"] not in (1, 2):
        raise SystemExit("unsupported query")
    items = [parse(f)[1][:2] for f in sorted(Path(msg["data"]["root"]).glob("*.formula"))]
    if msg["version"] == 1:
        data = {"functions": [{"package": pkg, "name": name, "result": "int"} for pkg, name in items]}
    else:
        packages = {}
        for pkg, name in items:
            packages.setdefault(pkg, []).append({"name": name, "inputs": [], "results": ["int"]})
        data = {"packages": packages}
    msg["data"] = data
    json.dump(msg, sys.stdout)


def main():
    req = json.load(sys.stdin)
    if req["protocol"] != 1 or req["format"] != 1:
        raise SystemExit("unsupported host protocol")
    reply = {k: req[k] for k in ("id", "protocol", "format", "target")}
    files = sorted(Path(req["root"]).glob("*.formula"))
    reply["units"] = [emit(f, Path(req["scratch"]) / f"unit{i}.json") for i, f in enumerate(files)]
    json.dump(reply, sys.stdout)


if __name__ == "__main__":
    if sys.argv[1:] == ["--exports"]:
        exports()
    else:
        main()
