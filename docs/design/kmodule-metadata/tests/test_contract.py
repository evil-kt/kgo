"""Golden IDs, conformance, failure modes and generated entry wiring."""
from copy import deepcopy
import json
import os
from pathlib import Path
import subprocess
import sys
import unittest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))
from kmd import Catalog, Fragment, Invalid, canonical, decode, digest, key, load, select
from replay import replay

NAMES = ("people", "more", "shapes", "interop")


def example(name):
    return load(ROOT / "examples" / (name + ".kmd.json"))


def plan(name):
    return load(ROOT / "examples" / (name + ".link.json"))


def named(m, *path):
    [d] = [row for row in m["declarations"] if (*row.get("owner", []), row["name"]) == path]
    return d


def linked(f, link):
    entries = [(f.fragment, seq, f.ids[row["declaration"]], row["access"])
               for seq, row in enumerate(link["slots"])]
    return entries, {entry[2:] for entry in entries}


def go_facts():
    """Compare independently checked Go relationships to the same facts in the v1 example."""
    f = Fragment(example("interop"))
    alt = example("interop")
    alt["goTypes"][6]["results"] = [0]
    altered = Fragment(alt)
    pub = example("interop")
    pub["goTypes"][8]["methods"].reverse()
    reordered = Fragment(pub)
    checks = {
        "alias": f.aliases["example.test/pipe", "Alias", ()] == f.go(15),
        "byPointer": f.implements(14, 8), "byValue": f.implements(13, 8),
        "functionIdentity": f.go(24) == f.go(15),
        "underlying": f.facts[f.go(15)][1] == f.go(24),
        "nominal": f.go(15) == f.go(16),
        "orderAndLabels": f.go(8) == f.go(9) == reordered.go(8),
        "variadic": f.go(8) == f.go(10), "returnType": f.go(8) == altered.go(8),
        "unexported": f.go(11) == f.go(12),
    }
    # Narrow fixture-level oracle for non-type-parameter function assignability.
    # Actual call sites always query the binder instead of using this shortcut.
    def can_assign(a,b):
        def underlying(i):
            return f.facts.get(f.go(i), (None, None))[1] or f.go(i)
        named = all(f.gs[i]["kind"] == "defined" for i in (a,b))
        return f.go(a)==f.go(b) or (not named and underlying(a) == underlying(b))

    # Exported methods carry no package discriminator. Move the parent
    # module and verify the type key of the same interface remains valid.
    external = example("interop")
    external.update(module="demo.local/other", goPackage="demo.local/other")
    alien = Fragment(external)
    checks.update(functionAssignable=can_assign(24,15), nominalAssignable=can_assign(15,16),
                  exported=f.go(8)==alien.go(8))
    return checks


class Contract(unittest.TestCase):
    def test_canonical_keys(self):
        expected = load(ROOT / "evidence" / "keys.json")
        for label in NAMES:
            f = Fragment(example(label))
            self.assertEqual(f.fragment, expected[label]["fragment"])
            self.assertEqual(f.ids, expected[label]["declarations"])
            if f.gs:
                self.assertEqual([f.go(i) for i in range(len(f.gs))], expected[label]["goTypes"])
        more = Fragment(example("more"))
        declaration = named(more.m, "Ordered")
        i = declaration["generics"][0]["bounds"][0]
        scope = more.scopes(declaration)
        self.assertEqual(more.type_key(i, scope, True), expected["more"]["bound"])
        self.assertEqual(more.type_key(i, scope), expected["more"]["boundLocal"])
        [i] = more.by_name("Counter", "advance")
        self.assertEqual(key("p", more.ids[i], "value", 0), expected["more"]["parameter"])

    def test_canonical_text(self):
        self.assertEqual(canonical({"中": "<init>\u2028", "a":1}),
                         '{"a":1,"中":"<init>\\u2028"}'.encode())
        for blob in [b'{"key":1,"key":2}', b'{"x":NaN}', b'1.0', b'{"x":"\\ud800"}',
                     b'\xff', b'[' * 67 + b']' * 67, b'9007199254740992']:
            with self.assertRaises(Invalid, msg=blob[:20]):
                decode(blob)

    def test_future_and_old_readers(self):
        doc = example("people")
        doc.update(minor=7, extensions={"org.example.notes": {"tools": ["ide"]}})
        self.assertEqual(Fragment(doc).ids, Fragment(example("people")).ids)
        for patch in [dict(version=1), dict(major=2), dict(requires=["unknown"]),
                      dict(format="kotlin-go.kmd.link"), dict(unit="/tmp/file.kt"),
                      dict(goPackage="reflect.example/lib/../pkg"), dict(goPackage="unrelated/go"),
                      dict(extensions={"unqualified":0}), dict(extraField=123)]:
            with self.assertRaises(Invalid, msg=patch):
                Fragment({**doc, **patch})
        with self.assertRaises(Invalid):
            Fragment({"version":1, "package":"demo", "declarations":[]})

    def test_relocation_policy_and_parameter_names(self):
        plain = example("more")
        old = Fragment(plain)
        changed = deepcopy(plain)
        changed.update(unit="Elsewhere.kt", goPackage="reflect.example/lib/moved")
        named(changed, "Counter", "advance")["parameters"][1].update(name="stride", optional=False)
        named(changed, "Ordered")["generics"][0]["name"] = "Renamed"
        new = Fragment(changed)
        self.assertEqual(old.ids, new.ids)
        self.assertNotEqual(old.fragment, new.fragment)
        reordered = deepcopy(plain)
        reordered["declarations"].reverse()
        self.assertEqual(sorted(Fragment(reordered).ids), sorted(old.ids))

    def test_overload_and_duplicate_detection(self):
        raw = example("more")
        f = Fragment(raw)
        c = Catalog([f])
        self.assertEqual(len(c.lookup(["demo","people"], ["Counter","describe"])), 2)
        duplicate = deepcopy(named(raw, "Counter", "advance"))
        duplicate["type"] = duplicate["parameters"][1]["type"]
        raw["declarations"].append(duplicate)
        with self.assertRaisesRegex(Invalid, "duplicate logical declaration"):
            Fragment(raw)

    def test_overload_positions_and_vararg(self):
        raw = example("more")
        f = Fragment(raw)
        [i] = f.by_name("Counter","advance")
        d = raw["declarations"][i]
        d["parameters"][2], d["parameters"][3] = d["parameters"][3], d["parameters"][2]
        self.assertNotEqual(f.ids[i], Fragment(raw).ids[i])
        [j] = f.by_name("counted")
        raw["declarations"][j]["parameters"][0].pop("varargElement")
        self.assertNotEqual(f.ids[j], Fragment(raw).ids[j])
        [k] = f.by_name("delayed")
        raw["declarations"][k].pop("flags")
        self.assertNotEqual(f.ids[k], Fragment(raw).ids[k])

    def test_recursive_generic_scope(self):
        raw = example("more")
        f = Fragment(raw)
        d = named(raw,"Ordered")
        bound = f.ts[d["generics"][0]["bounds"][0]]
        child = named(raw, "Ordered","item")
        first = f.type_key(bound["args"][0], f.scopes(d), True)
        self.assertEqual(first, f.type_key(child["type"], f.scopes(child), True))
        bad = deepcopy(raw)
        bad["types"][child["type"]]["depth"] = 0
        with self.assertRaisesRegex(Invalid, "dangling reference"):
            Fragment(bad)

    def test_alias_does_not_create_type(self):
        raw = example("interop")
        f = Fragment(raw)
        self.assertEqual(f.type_key(2, ()), f.type_key(20, ()))
        self.assertEqual(f.aliases["html/template","FuncMap",()], f.go(17))
        self.assertNotEqual(f.go(17), f.go(4))
        self.assertEqual(f.aliases["google.golang.org/protobuf/proto","Message",()], f.go(21))
        self.assertFalse(f.implements(22,21))
        self.assertTrue(f.implements(23,21))
        self.assertIsNone(f.implements(18,21))
        self.assertNotEqual(f.type_key(5,()), f.type_key(13,()))
        raw["types"][20]["classifier"] = raw["types"][20]["aliases"][0]
        with self.assertRaisesRegex(Invalid, "unexpanded Kotlin alias"):
            Fragment(raw)

    def test_runtime_shapes(self):
        raw = example("shapes")
        f = Fragment(raw)
        self.assertNotEqual(f.type_key(5,()), f.type_key(6,()))
        self.assertNotEqual(f.type_key(5,()), f.type_key(7,()))
        self.assertNotEqual(f.type_key(7,()), f.type_key(9,()))
        raw["types"][5]["nullable"] = True
        self.assertNotEqual(f.type_key(6,()), Fragment(raw).type_key(6,()))
        self.assertFalse(Fragment(raw).executable(f.by_name("Shapes","matrix")[0],"call"))

    def test_dangling_cycles_and_spurious_rows(self):
        for field, idx, k, v in [("goTypes",2,"element",2), ("types",21,"args",[21]),
                                  ("goTypes",6,"results",[900]), ("types",6,"go",99),
                                  ("goTypes",6,"params",[0]), ("goTypes",8,"methods",[
                                      {"name":"f","signature":5}]),
                                  ("goTypes",11,"methods",[{"name":"Hidden","package":"p","signature":5}])]:
            with self.subTest(case=(field,idx,k)):
                raw = example("interop")
                raw[field][idx][k] = v
                with self.assertRaises(Invalid):
                    Fragment(raw)
        for field in ("types","goTypes"):
            raw = example("interop")
            raw[field].append(deepcopy(raw[field][0]))
            with self.assertRaisesRegex(Invalid,"orphan"):
                Fragment(raw)

    def test_receiver_and_visibility(self):
        for mod in ["badOwner","wrongType","reverse","named","optional","invisible","wrongCtor"]:
            raw = example("shapes")
            d = named(raw,"Shapes","describe")
            if mod == "badOwner":
                d["owner"]=["Missing"]
            elif mod == "wrongType":
                d["parameters"][0]["type"]=1
            elif mod == "reverse":
                d["parameters"].reverse()
            elif mod == "named":
                d["parameters"][0]["name"]="this"
            elif mod == "optional":
                d["parameters"][0]["optional"]=True
            elif mod == "invisible":
                d["visibility"]="internal"
            else:
                named(raw,"Shapes","<init>")["type"]=1
            with self.assertRaises(Invalid, msg=mod):
                Fragment(raw)

    def test_multiple_modules_and_duplicate_registration(self):
        f = Fragment(example("shapes"))
        second = Fragment(json.loads(json.dumps(f.m).replace(f.module,"another.example/lib")))
        c = Catalog([f,second])
        ids = c.lookup(f.pkg,["Shapes"])
        self.assertEqual(len(ids),2)
        self.assertNotEqual(ids[0],ids[1])
        self.assertEqual(c.lookup(f.pkg,["Shapes"],module=f.module),[f.ids[0]])
        with self.assertRaisesRegex(Invalid,"duplicate fragment"):
            Catalog([f,f])
        with self.assertRaisesRegex(Invalid,"duplicate classifier path"):
            Catalog([f,Fragment({**f.m,"unit":"Other.kt"})])
        self.assertEqual(len(Catalog([Fragment(example(n)) for n in NAMES]).symbols),62)

    def test_scc_and_unlinked_type(self):
        def fragment(home, other):
            return Fragment({"format":"kotlin-go.kmd","major":1,"minor":0,"requires":[],
                "module":"demo.local/ring","package":[home],"goPackage":"demo.local/ring/"+home,
                "unit":"Same.kt","types":[{"kind":"class","classifier":{"module":"demo.local/ring",
                    "package":[other],"path":["Node"]},"nullable":True}],
                "declarations":[{"kind":"class","visibility":"public","modality":"final","name":"Node"},
                    {"kind":"function","visibility":"public","modality":"final","name":"next","type":0}]})
        a,b = fragment("left","right"),fragment("right","left")
        self.assertEqual(len(Catalog([a]).lookup(["right"],["Node"])),0)
        self.assertEqual(sorted(Catalog([a,b]).symbols),sorted(Catalog([b,a]).symbols))
        self.assertNotEqual(a.ids[0],b.ids[0])

    def test_policy_and_selection(self):
        raw = [Fragment(example(name)) for name in NAMES]
        policy = load(ROOT / "examples/selected.policy.json")
        self.assertEqual(select("off",None,raw), ([],set()))
        self.assertEqual(select("metadata",None,raw), (raw,set()))
        chosen,allow=select("callable",policy,raw)
        self.assertEqual(len(chosen),3)
        self.assertEqual(len(allow),15)
        for file,f in zip(NAMES,chosen):
            link=plan(file)
            entries,_=linked(f,link)
            self.assertTrue(f.bind(link,entries,allow))
        denied=deepcopy(policy)
        denied["allow"][0]["fragment"]="0"*64
        for mode,setting in [("off",policy),("metadata",policy),("callable",None),
                             ("callable",denied),("callable",{**policy,"allow":[]}),
                             ("callable",{**policy,"packages":policy["packages"][:1]})]:
            with self.assertRaises(Invalid):
                select(mode,setting,raw)
        with self.assertRaises(Invalid):
            select("callable",policy,raw[:2])

    def test_unrelated_alias(self):
        data=example("interop")
        data["types"][15]["spellings"]=[1]
        with self.assertRaisesRegex(Invalid,"different target"):
            Fragment(data)

    def test_go_fact_conflict(self):
        f=Fragment(example("interop"))
        other=example("interop")
        other["module"]=other["goPackage"]="demo.local/other"
        other["goFacts"][1]["methods"].pop()
        with self.assertRaisesRegex(Invalid,"incompatible Go"):
            Catalog([f,Fragment(other)])

    def test_bridge_is_opt_in(self):
        for name in ("people","more","shapes"):
            f=Fragment(example(name))
            link=plan(name)
            entries,allowed=linked(f,link)
            self.assertTrue(f.bind(link,entries,allowed))
            with self.assertRaisesRegex(Invalid,"not selected"):
                f.bind(link,entries,set())
            with self.assertRaisesRegex(Invalid,"wrong native entry"):
                f.bind(link,list(reversed(entries)),allowed)
            with self.assertRaisesRegex(Invalid,"slot count"):
                f.bind(link,entries[:-1],allowed)
            with self.assertRaisesRegex(Invalid,"missing selected entry"):
                f.bind({**link,"slots":link["slots"][:-1]},entries[:-1],allowed)
            with self.assertRaisesRegex(Invalid,"stale fragment"):
                f.bind({**link,"fragment":"0"*64},entries,allowed)
            for patch in (dict(major=2), dict(bridgeAbi=2), dict(slots=link["slots"]*2)):
                with self.assertRaises(Invalid):
                    f.bind({**link,**patch},entries,allowed)

    def test_non_callable(self):
        for doc,n,op in [("more","Counter.limit","set"), ("more","counted","call"),
                         ("more","delayed","call"), ("more","Ordered.<init>","call"),
                         ("people","identity","call"), ("shapes","Shapes.projected","call"),
                         ("shapes","Shapes.label","set"), ("interop","hooks","call")]:
            f=Fragment(example(doc))
            idx=f.by_name(*n.split("."))[0]
            link={"format":"kotlin-go.kmd.link","major":1,"minor":0,"bridgeAbi":1,
                  "fragment":f.fragment,"slots":[{"declaration":idx,"access":op}]}
            entries,allowed=linked(f,link)
            with self.assertRaisesRegex(Invalid,"not eligible",msg=n):
                f.bind(link,entries,allowed)

    def test_legacy_cost_record(self):
        report=load(ROOT/"evidence/prototype.json")
        self.assertEqual(len(report["builds"]),2)
        for item in report["records"]:
            raw=example(item["file"].lower())
            self.assertEqual(digest(raw),item["v1"]["sha256"])
            self.assertEqual(len(canonical(raw)),item["v1"]["bytes"])
        self.assertEqual(sum(x["all"] for x in report["records"]),53)
        self.assertEqual(sum(x["public"] for x in report["records"]),47)

    def test_sdk_oracle(self):
        observed=go_facts()
        for name in ("go1.26.5","go1.27.5"):
            data=load(ROOT/"evidence"/(name+".json"))
            self.assertEqual(data["checks"],observed)
            self.assertEqual(data["fragments"],4)

    def test_real_sdk_oracle(self):
        if os.getenv("KMD_GO"):
            env=dict(os.environ, GOTOOLCHAIN="local", GOPROXY="off", GOENV="off", GOWORK="off",
                     GOTELEMETRY="off", CGO_ENABLED="0")
            result=json.loads(subprocess.check_output([os.environ["KMD_GO"],"run","tests/types.go"],
                                                      cwd=ROOT,env=env,timeout=180))
            self.assertEqual(result["checks"],go_facts())
            self.assertEqual(result["fragments"],4)
        else:
            self.skipTest("set KMD_GO to the path to go")

    def test_prototype_replay(self):
        if os.getenv("KMD_STUDY"):
            self.assertEqual(replay(Path(os.environ["KMD_STUDY"])),load(ROOT/"evidence/prototype.json"))
        else:
            self.skipTest("set KMD_STUDY to the original Kotlin-Go-Reflection-Study directory")


if __name__=="__main__":
    unittest.main(verbosity=2)
