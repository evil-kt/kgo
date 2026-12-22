"""Verify an archived study against the public v1 fixtures. Input is the experiment, not an ABI."""
import argparse
import hashlib
import json
from pathlib import Path
import zlib

from kmd import Fragment, ROOT, canonical, load, require


def translate(raw, filename):
    pkg = raw["package"].split(".")
    mod = "reflect.example/lib"
    types, ids, decls = [], {}, []
    variance = ["invariant", "in", "out"]

    def classifier(qn):
        *package, name = qn.split(".")
        require(package == pkg or package[0] == "kotlin", "unexpected sample classifier")
        return {"module": mod if package == pkg else "@kotlin", "package": package, "path": [name]}

    def intern(t):
        key = canonical(t)
        if key not in ids:
            ids[key] = len(types)
            types.append(t)
        return ids[key]

    def arg(a):
        if a.get("star"):
            return "*"
        n = typ(a["type"])
        v = variance[a.get("variance", 0)]
        return n if v == "invariant" else {v: n}

    def typ(t):
        if "parameter" in t:
            depth, index = scope[t["parameter"]]
            node = {"kind": "parameter", "depth": depth, "index": index}
        else:
            node = {"kind": "class", "classifier": classifier(t["name"])}
            if t.get("arguments"):
                node["args"] = [arg(a) for a in t["arguments"]]
        if t.get("nullable"):
            node["nullable"] = True
        return intern(node)

    def literal(a):
        kind = a["kind"]
        if kind == "enum":
            enum, name = a["text"].rsplit(".", 1)
            return {"kind": "enum", "classifier": classifier(enum), "entry": name}
        require(kind in ("kotlin.String", "kotlin.Int"), "unsupported sample annotation")
        return {"kind": kind.split(".")[-1], "text": a["text"]}

    def annotated(dst, src, site):
        if src.get("annotations"):
            dst["annotations"] = [
                {"classifier": classifier(a["name"]), "site": site,
                 "arguments": [{"name": e["name"], "value": literal(e),
                                **({"defaulted": True} if e.get("defaulted") else {})}
                               for e in a.get("arguments", [])]}
                for a in src["annotations"]]

    def parameter(p):
        role = {"INSTANCE": "instance", "EXTENSION_RECEIVER": "extension",
                "VALUE": "value", "CONTEXT": "context"}[p["kind"]]
        row = {"role": role, "type": typ(p["type"])}
        if role == "value":
            row["name"] = p["name"]
        if p.get("optional"):
            row["optional"] = True
        if p.get("vararg"):
            require(p["type"]["name"] == "kotlin.IntArray", "unexpected sample vararg")
            row["varargElement"] = typ({"name": "kotlin.Int"})
        annotated(row, p, "parameter" if role == "value" else "receiver")
        return row

    owners = {d["qualified"]: d for d in raw["declarations"]
              if d["kind"] in ("CLASS", "ANNOTATION_CLASS", "INTERFACE")}
    for d in raw["declarations"]:
        if d["visibility"] != "public":
            continue
        scope = {}
        kind = d["kind"].lower().replace("annotation_class", "annotation")
        row = {"kind": kind, "name": d["name"], "visibility": d["visibility"]}
        if "owner" in d:
            row["owner"] = d["owner"].split(".")[len(pkg):]
            require(owners[d["owner"]]["visibility"] == "public", "private owner")
            scope.update({p["key"]: (1, i) for i, p in enumerate(owners[d["owner"]].get("typeParameters", []))})
        if d.get("typeParameters"):
            scope.update({p["key"]: (0, i) for i, p in enumerate(d["typeParameters"])})
            row["generics"] = [{"name": g["name"], "variance": variance[g.get("variance", 0)],
                                "bounds": [typ(t) for t in g["bounds"]]}
                               for g in d["typeParameters"]]
        if d.get("modality"):
            row["modality"] = d["modality"].lower()
        if d.get("primary"):
            row["primary"] = True
        if d.get("suspend"):
            row["flags"] = ["suspend"]
        if d.get("mutable"):
            row["setter"] = d["setterVisibility"]
        if d.get("superTypes"):
            row["supers"] = [typ(t) for t in d["superTypes"]]
        if d.get("parameters"):
            row["parameters"] = [parameter(p) for p in d["parameters"]]
        if d.get("type"):
            row["type"] = typ(d["type"])
        annotated(row, d, "declaration")
        decls.append(row)
    return {"format": "kotlin-go.kmd", "major": 1, "minor": 0, "requires": [],
            "module": mod, "package": pkg, "goPackage": mod + "/models", "unit": filename,
            "types": types, "declarations": decls}


def baseline_public(m):
    rows = []
    for d in m["declarations"]:
        if d["visibility"] == "public":
            filtered = {k: v for k, v in d.items() if k not in ("bridge", "setter", "reason", "setterReason")}
            if "parameters" in d:
                filtered["parameters"] = [{k: v for k, v in p.items() if k != "default"} for p in d["parameters"]]
            rows.append(filtered)
    return {**m, "declarations": rows}


def replay(archive):
    base = archive / "evidence"
    builds = ["go1.27.5-k2.5.0", "go1.26.5-k2.4.21"]
    report = {"builds": {}, "records": []}
    for build in builds:
        runs = load(base / build / "results.json")
        report["builds"][build] = {mode: {k: v for k, v in data.items() if k != "checks"}
                                    for mode, data in runs["modes"].items()}
    for name in ("More", "People"):
        f = name + ".kt.json"
        raw = (base / builds[0] / "callable" / f).read_bytes()
        require(raw == (base / builds[1] / "callable" / f).read_bytes(), "prototype mismatch")
        full = load(base / builds[0] / "callable" / f)
        public = baseline_public(full)
        require(public == baseline_public(load(base / builds[0] / "metadata" / f)), "mode mismatch")
        v1 = translate(full, name + ".kt")
        frag = Fragment(v1)
        expected = load(ROOT / "examples" / (name.lower() + ".kmd.json"))
        require(canonical(v1) == canonical(expected), "fixture drift: " + name)
        def sizes(data):
            return {"bytes": len(data), "zlib9": len(zlib.compress(data, 9)),
                    "sha256": hashlib.sha256(data).hexdigest()}
        report["records"].append({"file": name, "prototype": sizes(raw),
                                  "publicWithoutSlots": sizes(canonical(public)), "v1": sizes(canonical(v1)),
                                  "all": len(full["declarations"]), "public": len(frag.ds), "types": len(frag.ts)})
    return report


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("study", type=Path)
    args = cli.parse_args()
    print(json.dumps(replay(args.study), ensure_ascii=False, indent=2))
