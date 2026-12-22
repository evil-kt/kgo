"""Executable design notes for Kotlin/Go metadata v1. No compiler or Go runtime dependency."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import unicodedata

ROOT = Path(__file__).resolve().parents[1]
LIMIT = 8 * 1024 * 1024
CLASS_KINDS = {"class", "interface", "object", "annotation", "enum"}
CALL_KINDS = {"function", "property", "constructor"}


class Invalid(ValueError):
    pass


def require(ok, why):
    if not ok:
        raise Invalid(why)


def _pairs(items):
    out = {}
    for k, v in items:
        require(k not in out, "duplicate JSON key: " + k)
        out[k] = v
    return out


def _bad_number(n):
    raise Invalid("expected an integer, got " + n)


def _bounded(x, depth=0):
    require(depth <= 64, "JSON nesting exceeds 64")
    if type(x) is dict:
        for k, v in x.items():
            _bounded(k, depth + 1)
            _bounded(v, depth + 1)
    elif type(x) is list:
        for item in x:
            _bounded(item, depth + 1)
    elif type(x) is int:
        require(abs(x) <= 9007199254740991, "large integer must use text")
    elif type(x) is str:
        x.encode("utf-8", "strict")
    else:
        require(x is None or type(x) is bool, "invalid scalar")


def decode(data):
    require(len(data) <= LIMIT, "fragment exceeds 8 MiB")
    try:
        x = json.loads(data.decode("utf-8", "strict"), object_pairs_hook=_pairs,
                       parse_float=_bad_number, parse_constant=_bad_number)
        _bounded(x)
    except (UnicodeError, json.JSONDecodeError, RecursionError) as e:
        raise Invalid("invalid JSON: " + str(e)) from e
    return x


def load(path):
    with Path(path).open("rb") as f:
        return decode(f.read(LIMIT + 1))


def canonical(value):
    text = json.dumps(value, ensure_ascii=False, sort_keys=True, allow_nan=False, separators=(",", ":"))
    return text.replace("\u2028", "\\u2028").replace("\u2029", "\\u2029").encode("utf-8")


def digest(value):
    return hashlib.sha256(canonical(value)).hexdigest()


def key(domain, *shape):
    return domain + "1:" + digest([domain, 1, *shape])


class Schema:
    """Offline checker restricted to the keywords used by the shipped schemas.

    This is intentionally not a general-purpose JSON Schema implementation.
    tools/ajv.cjs cross-checks every example using a Draft 2020-12 implementation.
    """
    def __init__(self, name):
        self.root = load(ROOT / "schema" / (name + ".schema.json"))
        self.check_keywords(self.root)

    def check_keywords(self, s):
        known = {"$schema", "$defs", "$ref", "title", "type", "oneOf", "enum", "const",
                 "required", "additionalProperties", "properties", "items", "minItems",
                 "maxItems", "uniqueItems", "minLength", "maxLength", "pattern", "minimum", "maximum"}
        require(not s.keys() - known, "unsupported schema keyword")
        if "items" in s:
            self.check_keywords(s["items"])
        for p in list(s.get("properties", {}).values()) + list(s.get("$defs", {}).values()) + s.get("oneOf", []):
            self.check_keywords(p)

    def validate(self, x, s=None, path="$"):
        if s is None:
            _bounded(x)
            require(len(canonical(x)) <= LIMIT, "payload too large")
            s = self.root
        if "$ref" in s:
            return self.validate(x, self.root["$defs"][s["$ref"].split("/")[-1]], path)
        if "const" in s:
            return require(type(x) is type(s["const"]) and x == s["const"], path + ": const")
        if "enum" in s:
            return require(x in s["enum"], path + ": enum")
        if "oneOf" in s:
            count = 0
            errors = []
            for p in s["oneOf"]:
                try:
                    self.validate(x, p, path)
                    count += 1
                except Invalid as e:
                    errors.append(str(e))
            return require(count == 1, path + ": oneOf failed " + " | ".join(errors)[:450])
        t = s["type"]
        kinds = {"string": str, "integer": int, "boolean": bool, "array": list, "object": dict}
        require(type(x) is kinds[t], path + ": expected " + t)
        if t == "object":
            need = set(s.get("required", [])) - x.keys()
            extra = x.keys() - s["properties"].keys()
            require(not need, path + ": missing " + str(need))
            require(s["additionalProperties"] or not extra, path + ": unexpected " + str(extra))
            for k in x.keys() & s["properties"].keys():
                self.validate(x[k], s["properties"][k], path + "." + k)
        elif t == "array":
            require(s.get("minItems", 0) <= len(x) <= s["maxItems"], path + ": item count")
            if s.get("uniqueItems"):
                require(len({canonical(item) for item in x}) == len(x), path + ": duplicate")
            for i, v in enumerate(x):
                self.validate(v, s["items"], f"{path}[{i}]")
        elif t == "string":
            require(s.get("minLength", 0) <= len(x) <= s["maxLength"], path + ": length")
            if "pattern" in s:
                require(re.fullmatch(s["pattern"], x) is not None, path + ": pattern")
        elif t == "integer":
            require(s["minimum"] <= x <= s["maximum"], path + ": integer range")


FRAGMENT, LINK, POLICY = Schema("fragment"), Schema("link"), Schema("policy")


def owner(d):
    return tuple(d.get("owner", []))


def classifier(c):
    return [c["module"], c["package"], c["path"]]


def valid_path(s):
    require(s and not any(p in (".", "..", "") for p in s.split("/")), "invalid import path")


def table(seq, n):
    require(0 <= n < len(seq), "dangling reference " + str(n))
    return seq[n]


def projection(arg):
    if isinstance(arg, int):
        return "invariant", arg
    if arg == "*":
        return "star", None
    return next(iter(arg.items()))


def unique(seq, label):
    out = list(seq)
    require(len(out) == len(set(out)), "duplicate " + label)


class Fragment:
    """Stages: schema -> graph -> lexical type binding -> stable keys -> optional link."""
    def __init__(self, m):
        FRAGMENT.validate(m)
        require(not m["requires"], "unknown required feature")
        for name in m.get("extensions", {}):
            require("." in name and name[0] != "." and name[-1] != ".", "missing extension namespace")
        self.m = m
        self.module = m["module"]
        self.pkg = m["package"]
        self.ds = m["declarations"]
        self.ts = m["types"]
        self.gs = m.get("goTypes", [])
        valid_path(self.module)
        valid_path(m["goPackage"])
        require(m["unit"] not in {".kt", "..kt", "...kt"}, "invalid unit identifier")
        require(m["goPackage"] == self.module or m["goPackage"].startswith(self.module + "/"),
                "goPackage outside module")
        self.location = (self.module, m["goPackage"], m["unit"])
        self.classes = {}
        self.classifier_names = set()
        self.go_keys = {}
        self.types = {}
        self.heights = {}
        self.facts = {}
        self.aliases = {}
        self.seen = set()
        self.native_seen = set()
        self.budget = 1_000_000
        for d in self.ds:
            if d["kind"] in CLASS_KINDS | {"alias"}:
                name = owner(d) + (d["name"],)
                require(name not in self.classifier_names, "duplicate classifier")
                self.classifier_names.add(name)
                if d["kind"] != "alias":
                    self.classes[name] = d
        for i in range(len(self.gs)):
            self.go(i)
        self.go_facts()
        self.annotations(m, (), "file")
        for d in self.ds:
            self.check_decl(d)
        require(len(self.seen) == len(self.ts), "orphan Kotlin type")
        require(len(self.native_seen) == len(self.gs), "orphan Go type")
        for t in self.ts:
            if t["kind"] == "class":
                cls = t["classifier"]
                path = tuple(cls["path"])
                if cls["module"] == self.module and cls["package"] == self.pkg and path in self.classifier_names:
                    require(path in self.classes, "unexpanded Kotlin alias")
                    declaration = self.classes[path]
                    if "inner" not in declaration.get("flags", []):
                        require(len(t.get("args", [])) == len(declaration.get("generics", [])), "classifier arity")
        self.ids = [self.symbol(d) for d in self.ds]
        unique(self.ids, "logical declaration")
        self.positions = {sid: i for i, sid in enumerate(self.ids)}
        self.fragment = digest(m)

    def step(self):
        self.budget -= 1
        require(self.budget >= 0, "graph work limit")

    def method_set(self, items, follow):
        methods = {}
        for method in items:
            name = method["name"]
            pkg = method.get("package", "")
            exported = unicodedata.category(name[0]) == "Lu"
            require(name != "_" and exported == (not pkg), "method package identity")
            if pkg:
                valid_path(pkg)
            tag = (pkg, name)
            require(tag not in methods, "duplicate method")
            i = method["signature"]
            require(table(self.gs, i)["kind"] == "function", "expected Go method signature")
            methods[tag] = follow(i)
        return [[p, n, sig] for (p, n), sig in sorted(methods.items())]

    def go(self, i, chain=()):
        self.step()
        require(i not in chain and len(chain) < 64, "recursive or too deep Go type")
        if i in self.go_keys:
            require(len(chain) + self.heights["g", i] <= 64, "Go type depth")
            return self.go_keys[i]
        g = table(self.gs, i)
        children = []

        def visit(n):
            children.append(n)
            return self.go(n, (*chain, i))

        kind = g["kind"]
        if kind == "basic":
            shape = [g["name"]]
        elif kind == "defined":
            valid_path(g["package"])
            require(g["package"] != "@builtin" or (g["name"] == "error" and not g.get("args")), "invalid builtin")
            shape = [g["package"], g["name"], [visit(n) for n in g.get("args", [])]]
        elif kind in ("slice", "pointer"):
            shape = [visit(g["element"])]
        elif kind == "array":
            require(int(g["length"]) < (1 << 63), "invalid array length")
            shape = [g["length"], visit(g["element"])]
        elif kind == "map":
            shape = [visit(g["key"]), visit(g["value"])]
        elif kind == "channel":
            shape = [g["direction"], visit(g["element"])]
        elif kind == "function":
            ps = g["params"]
            if g["variadic"]:
                require(ps and table(self.gs, ps[-1])["kind"] == "slice", "variadic requires trailing slice")
            shape = [[visit(n) for n in ps], [visit(n) for n in g["results"]], g["variadic"]]
        else:
            shape = [self.method_set(g["methods"], visit)]
        self.heights["g", i] = 1 + max((self.heights["g", n] for n in children), default=0)
        self.go_keys[i] = key("g", kind, *shape)
        return self.go_keys[i]

    def touch_go(self, i):
        self.step()
        k = self.go(i)
        if i not in self.native_seen:
            self.native_seen.add(i)
            n = self.gs[i]
            children = [n[f] for f in ("element", "key", "value") if f in n]
            for f in ("params", "results", "args"):
                children.extend(n.get(f, []))
            children.extend(a["signature"] for a in n.get("methods", []))
            for j in children:
                self.touch_go(j)
        return k

    def go_facts(self):
        for a in self.m.get("goAliases", []):
            valid_path(a["package"])
            ident = (a["package"], a["name"], tuple(self.touch_go(n) for n in a.get("args", [])))
            require(ident not in self.aliases, "duplicate Go alias")
            self.aliases[ident] = self.touch_go(a["target"])
        for fact in self.m.get("goFacts", []):
            subject = table(self.gs, fact["subject"])
            k = self.touch_go(fact["subject"])
            require(k not in self.facts, "duplicate method set")
            named = subject["kind"] == "defined"
            require(named or (subject["kind"] == "pointer" and self.gs[subject["element"]]["kind"] == "defined"),
                    "method set owner")
            underlying = None
            if "underlying" in fact:
                require(named and self.gs_at(fact["underlying"])["kind"] != "defined", "expected underlying type")
                underlying = self.touch_go(fact["underlying"])
            methods = self.method_set(fact["methods"], self.touch_go)
            if "underlying" in fact and self.gs[fact["underlying"]]["kind"] == "interface":
                require(self.method_set(self.gs[fact["underlying"]]["methods"], self.go) == methods,
                        "underlying interface mismatch")
            self.facts[k] = (methods, underlying)

    def gs_at(self, i):
        return table(self.gs, i)

    def implements(self, source, target):
        def methods(i):
            t = self.gs_at(i)
            if t["kind"] == "interface":
                return self.method_set(t["methods"], self.go)
            return self.facts.get(self.go(i), (None, None))[0]

        dest = self.gs_at(target)
        if dest["kind"] == "defined":
            underlying = self.facts.get(self.go(target), (None, None))[1]
            require(any(self.go(i) == underlying and t["kind"] == "interface"
                        for i, t in enumerate(self.gs)), "Go target is not a resolved interface")
        else:
            require(dest["kind"] == "interface", "Go target is not an interface")
        need = methods(target)
        have = methods(source)
        if need == []:
            return True
        if have is None:
            return None
        return {tuple(v) for v in need} <= {tuple(v) for v in have}

    def annotations(self, obj, scopes, site):
        def handle(a):
            self.step()
            valid_path(a["classifier"]["module"])
            unique((x["name"] for x in a["arguments"]), "annotation argument")
            for x in a["arguments"]:
                value(x["value"])

        def value(v):
            if v["kind"] == "class":
                self.type_key(v["type"], scopes)
            elif v["kind"] == "enum":
                valid_path(v["classifier"]["module"])
            elif v["kind"] == "annotation":
                handle(v["value"])
            elif v["kind"] == "array":
                for z in v["items"]:
                    value(z)

        allowed = [site, "getter", "setter", "field"] if site == "declaration" and obj.get("kind") == "property" else [site]
        for a in obj.get("annotations", []):
            require(a["site"] in allowed, "annotation use site")
            handle(a)

    def scopes(self, d):
        path = owner(d)
        scopes = [d]
        while path:
            require(path in self.classes, "unresolved owner")
            scopes.append(self.classes[path])
            path = path[:-1]
        return tuple(scopes)

    def type_key(self, i, scopes, stable=False, chain=()):
        self.step()
        require(i not in chain and len(chain) < 64, "recursive or too deep Kotlin type")
        k = i, tuple(id(d) for d in scopes), stable
        if k in self.types:
            require(len(chain) + self.heights[k] <= 64, "Kotlin type depth")
            return self.types[k]
        require(len(self.types) < 131072, "type resolution work limit")
        self.seen.add(i)
        t = table(self.ts, i)
        children = []

        def visit(n):
            children.append(n)
            return self.type_key(n, scopes, stable, (*chain, i))

        kind = t["kind"]
        if kind == "class":
            c = t["classifier"]
            valid_path(c["module"])
            args = []
            for arg in t.get("args", []):
                variance, j = projection(arg)
                args.append([variance, visit(j) if j is not None else None])
            shape = [classifier(c), args]
        elif kind == "parameter":
            depth, pos = t["depth"], t["index"]
            binder = table(scopes, depth)
            table(binder.get("generics", []), pos)
            shape = [self.symbol(binder) if stable else depth, pos]
        elif kind == "native":
            shape = [self.touch_go(t["go"])]
            for ref in t.get("spellings", []):
                alias = table(self.m.get("goAliases", []), ref)
                require(self.go(alias["target"]) == shape[0], "alias has different target")
        else:
            shape = [visit(t["receiver"]) if "receiver" in t else None, [visit(n) for n in t.get("context", [])],
                     [visit(n) for n in t["params"]], visit(t["result"]), t.get("suspend", False)]
        for alias in t.get("aliases", []):
            valid_path(alias["module"])
        self.heights[k] = 1 + max((self.heights[(n, k[1], stable)] for n in children), default=0)
        self.types[k] = key("t" if stable else "s", kind, t.get("nullable", False), *shape)
        self.annotations(t, scopes, "type")
        return self.types[k]

    def check_decl(self, d):
        scopes = self.scopes(d)
        kind = d["kind"]
        if "owner" in d:
            require(owner(d), "empty declaration owner")
        if kind == "entry":
            require(len(scopes) > 1 and scopes[1]["kind"] == "enum", "enum entry owner")
        if kind == "constructor":
            require(len(scopes) > 1 and scopes[1]["kind"] in {"class", "enum", "annotation"}, "constructor owner")
            require(not d.get("generics"), "generic constructor")
        params = d.get("parameters", [])
        flags = set(d.get("flags", []))
        require(not ("inner" in flags and not owner(d)), "top-level inner class")
        roles = [p["role"] for p in params]
        order = ["instance", "context", "extension", "value"]
        require(roles == sorted(roles, key=order.index), "parameter order")
        require(roles.count("extension") <= 1, "multiple extension receivers")
        needs_receiver = bool(owner(d) and kind in {"function", "property"})
        require(roles.count("instance") == int(needs_receiver), "instance receiver")
        if kind == "property":
            require("value" not in roles, "setter value in getter")
        if kind == "constructor":
            require("extension" not in roles, "extension constructor")
        if needs_receiver or kind == "constructor":
            ref = params[0]["type"] if needs_receiver else d["type"]
            t = table(self.ts, ref)
            require(t["kind"] == "class" and not t.get("nullable") and
                    classifier(t["classifier"]) == [self.module, self.pkg, list(owner(d))],
                    "mismatched owner type")
        if d.get("setter") == "public":
            require(d["visibility"] == "public", "setter more visible than property")
        if d["visibility"] == "protected":
            require(owner(d), "top-level protected")
        unique((p["name"] for p in params if "name" in p), "parameter")
        unique((p["name"] for p in d.get("generics", [])), "type parameter")
        require(sum("varargElement" in p for p in params) <= 1, "multiple varargs")
        for p in params:
            if p["role"] != "value":
                require(not p.get("optional") and "varargElement" not in p, "optional receiver")
                require(p["role"] == "context" or "name" not in p, "named receiver")
            else:
                require("name" in p, "missing value parameter name")
            self.type_key(p["type"], scopes)
            if "varargElement" in p:
                self.type_key(p["varargElement"], scopes)
            self.annotations(p, scopes, "parameter" if p["role"] == "value" else "receiver")
        for tp in d.get("generics", []):
            for i in tp["bounds"]:
                self.type_key(i, scopes)
            self.annotations(tp, scopes, "parameter")
        if "type" in d:
            self.type_key(d["type"], scopes)
        for i in d.get("supers", []):
            self.type_key(i, scopes)
        self.annotations(d, scopes, "declaration")

    def symbol(self, d):
        scopes = self.scopes(d)

        def tk(n):
            return self.type_key(n, scopes)

        signature = []
        if d["kind"] in CALL_KINDS:
            signature = [
                [sorted({tk(n) for n in t["bounds"]}) for t in d.get("generics", [])],
                [[p["role"], tk(p["type"]), tk(p["varargElement"]) if "varargElement" in p else None]
                 for p in d.get("parameters", []) if p["role"] != "instance"],
                "suspend" in d.get("flags", []),
            ]
        return key("d", self.module, self.pkg, list(owner(d)), d["kind"], d["name"], signature)

    def by_name(self, *parts):
        return [i for i, d in enumerate(self.ds) if (*owner(d), d["name"]) == tuple(parts)]

    def executable(self, i, operation):
        d = table(self.ds, i)
        scopes = self.scopes(d)
        if d["kind"] == "property":
            if operation not in ("get", "set") or (operation == "set" and d.get("setter") != "public"):
                return False
        elif operation != "call" or d["kind"] not in {"function", "constructor"}:
            return False
        for s in scopes:
            if s["visibility"] != "public" or s.get("generics") or s.get("flags"):
                return False
            if s["kind"] in CLASS_KINDS and (s["kind"] != "class" or s["modality"] != "final"):
                return False
        if d.get("modality", "final") != "final" or not owner(d) and d["name"] == "main":
            return False

        def supported(n, in_slice=False):
            t = self.ts[n]
            if t["kind"] != "class":
                return False
            c = t["classifier"]
            if c["module"] == "@kotlin":
                if c["package"] == ["kotlin", "go"] and c["path"] == ["GoSlice"]:
                    if t.get("nullable") or len(t.get("args", [])) != 1:
                        return False
                    v, sub = projection(t["args"][0])
                    return v == "invariant" and supported(sub, True)
                values = {"String", "Int"} if in_slice else {"String", "Int", "Boolean", "Unit"}
                return (not t.get("args") and c["package"] == ["kotlin"] and len(c["path"]) == 1 and
                        c["path"][0] in values)
            if in_slice or c["module"] != self.module or c["package"] != self.pkg or t.get("args"):
                return False
            cls = self.classes.get(tuple(c["path"]))
            return bool(cls and all(parent["visibility"] == "public" and parent["kind"] == "class" and
                                    parent["modality"] == "final" and not parent.get("generics") and
                                    not parent.get("flags") for parent in self.scopes(cls)))
        if not supported(d["type"]):
            return False
        for p in d.get("parameters", []):
            if p["role"] == "context" or "varargElement" in p or not supported(p["type"]):
                return False
        return True

    def bind(self, plan, entries, allow):
        LINK.validate(plan)
        require(plan["fragment"] == self.fragment, "stale fragment")
        require(len(entries) == len(plan["slots"]), "slot count mismatch")
        installed = set()
        for slot, (row, entry) in enumerate(zip(plan["slots"], entries)):
            index, op = row["declaration"], row["access"]
            sid = table(self.ids, index)
            require((sid, op) in allow, "not selected")
            require(self.executable(index, op), "not eligible")
            require(entry == (self.fragment, slot, sid, op), "wrong native entry")
            installed.add((sid, op))
        ids = set(self.ids)
        require(installed == {(sid, op) for sid, op in allow if sid in ids}, "missing selected entry")
        return True


class Catalog:
    """Atomic fixture assembly: never mutate a published registry."""
    def __init__(self, fragments):
        self.symbols = {}
        self.classifiers = {}
        self.qualified = {}
        locations = set()
        paths, packages, classifiers, exports = {}, {}, set(), {}
        for f in fragments:
            require(f.location not in locations, "duplicate fragment")
            locations.add(f.location)
            p = f.module, tuple(f.pkg)
            require(paths.setdefault(p, f.m["goPackage"]) == f.m["goPackage"], "package split over Go paths")
            require(packages.setdefault((f.module, f.m["goPackage"]), p) == p, "Go path has multiple packages")
            for sym in f.classifier_names:
                require((*p, sym) not in classifiers, "duplicate classifier path")
                classifiers.add((*p, sym))
            for kind, records in (("alias", f.aliases), ("fact", f.facts)):
                for name, value in records.items():
                    require(exports.setdefault((kind, name), value) == value, "incompatible Go information")
            for ident, d in zip(f.ids, f.ds):
                require(ident not in self.symbols, "duplicate declaration across fragments")
                self.symbols[ident] = (f, d)
                path = (*owner(d), d["name"])
                self.qualified.setdefault((tuple(f.pkg), path), []).append(ident)
                if d["kind"] in CLASS_KINDS:
                    name = (*p, path)
                    require(name not in self.classifiers, "conflicting class kind")
                    self.classifiers[name] = ident

    def lookup(self, pkg, path, module=None):
        ids = self.qualified.get((tuple(pkg), tuple(path)), [])
        return sorted(i for i in ids if module is None or self.symbols[i][0].module == module)


def select(mode, policy, fragments):
    """Resolve package choices and validate an exact, build-time allowlist."""
    require(mode in ("off", "metadata", "callable"), "unknown mode")
    if mode == "off":
        require(policy is None, "policy in off mode")
        return [], set()
    if policy is None:
        require(mode == "metadata", "explicit policy required")
        return list(fragments), set()
    POLICY.validate(policy)
    require(bool(policy["allow"]) == (mode == "callable"), "mode/allowlist mismatch")
    packages = {(p["module"], tuple(p["package"])) for p in policy["packages"]}
    chosen = [f for f in fragments if (f.module, tuple(f.pkg)) in packages]
    require({(f.module, tuple(f.pkg)) for f in chosen} == packages, "unresolved package")
    catalog = Catalog(chosen)
    allowed = set()
    for row in policy["allow"]:
        sid, op = row["symbol"], row["access"]
        require(sid in catalog.symbols, "selected symbol not found")
        f, _ = catalog.symbols[sid]
        require(row["fragment"] == f.fragment, "stale allowance")
        require(f.executable(f.positions[sid], op), "not eligible")
        allowed.add((sid, op))
    return chosen, allowed


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("fragment", nargs="+", type=Path)
    parser.add_argument("--symbols", action="store_true")
    options = parser.parse_args()
    fragments = [Fragment(load(f)) for f in options.fragment]
    catalog = Catalog(fragments)
    for f in fragments:
        print("/".join(f.location[1:]), len(f.ds), "declarations", f.fragment)
        if options.symbols:
            for sid, d in zip(f.ids, f.ds):
                print(sid, d["kind"], ".".join([*f.pkg, *owner(d), d["name"]]))
    print("OK", len(catalog.symbols), "distinct symbols")


if __name__ == "__main__":
    main()
