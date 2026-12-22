"""Exercise commonMain class literals, typeOf, KClass.isInstance and opt-in annotations."""
import json
import os
from pathlib import Path
import subprocess
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from functools import partial

from call_check import REPO
from call_sites import Plan, TYPES, arguments, qualified, split
from sample_check import evaluate

# The scanner represents named companion objects by their declaration role.
COMPANIONS = {
    "kotlin.coroutines.ContinuationInterceptor.Companion": "kotlin.coroutines.ContinuationInterceptor.Key",
    "kotlin.random.Random.Companion": "kotlin.random.Random.Default",
    "kotlin.io.encoding.Base64.Companion": "kotlin.io.encoding.Base64.Default",
}

# A JVM typealias exposes the Java runtime name through KClass. Accept the
# exact pair of names only. All type and membership observations still match.
ALIASES = {
    **{"kotlin." + n: "java.lang." + n for n in (
        "Error", "Exception", "RuntimeException", "IllegalArgumentException", "IllegalStateException",
        "IndexOutOfBoundsException", "UnsupportedOperationException", "NumberFormatException",
        "NullPointerException", "ClassCastException", "AssertionError", "ArithmeticException",
        "AutoCloseable")},
    **{"kotlin." + n: "java.util." + n for n in (
        "Comparator", "ConcurrentModificationException", "NoSuchElementException")},
    **{"kotlin.collections." + n: "java.util." + n for n in (
        "ArrayList", "RandomAccess", "HashMap", "HashSet", "LinkedHashMap", "LinkedHashSet")},
    **{"kotlin.concurrent.atomics.Atomic" + kotlin: "java.util.concurrent.atomic.Atomic" + java
       for kotlin, java in (("Int", "Integer"), ("Long", "Long"), ("Boolean", "Boolean"),
                            ("Reference", "Reference"), ("Array", "ReferenceArray"),
                            ("IntArray", "IntegerArray"), ("LongArray", "LongArray"))},
    "kotlin.Nothing": "java.lang.Void",
    "kotlin.Throws": "kotlin.jvm.Throws",
    "kotlin.concurrent.Volatile": "kotlin.jvm.Volatile",
    "kotlin.coroutines.cancellation.CancellationException": "java.util.concurrent.CancellationException",
    "kotlin.text.Appendable": "java.lang.Appendable",
    "kotlin.text.CharacterCodingException": "java.nio.charset.CharacterCodingException",
    "kotlin.text.StringBuilder": "java.lang.StringBuilder",
}


def spelling(api):
    name = qualified(api.package, api.owner, api.name)
    return COMPANIONS.get(name, name)


def mode(api):
    if api.package.startswith(("kotlin.js", "kotlin.jvm", "kotlin.native")):
        return "other-platform"
    name = spelling(api)
    if name in {"kotlin.BuilderInference", "kotlin.time.AbstractDoubleTimeSource"}:
        return "deprecated-error"
    if name in {"kotlin.RequiresOptIn", "kotlin.OptIn"}:
        return "annotation-syntax"
    if api.kind == "annotation" and "@RequiresOptIn" in api.modifiers:
        return "opt-in-marker"
    return "class-token"


def render(site):
    name = spelling(site.api)
    params = split(site.api.params)
    typ = name + arguments(["*"] * len(params))
    # The compiler forbids Nothing as a reified type argument.
    pair = "null, null" if name == "kotlin.Nothing" else f"typeOf<{typ}>(), typeOf<{typ}?>()"
    return f"    examine({site.index}, {name}::class, {pair}, {len(params)})"


def source_for(items, *, markers):
    template = Path(__file__).with_name("type_examples.kt").read_text(encoding="utf-8")
    prefix = '@file:Suppress("DEPRECATION")\n'
    if markers:
        prefix += "@file:OptIn(\n    " + ",\n    ".join(m + "::class" for m in markers) + "\n)\n"
    code = [prefix, template]
    main = ["fun main() {", "    verifyOptIn()"]
    for start in range(0, len(items), 24):
        name = f"group{start // 24}"
        main.append(f"    {name}()")
        code.append(f"private fun {name}() {{")
        code.extend(render(site) for site, _ in items[start:start + 24])
        code.append("}")
    return "\n".join(code + main + ["}", ""])


def comparison(site, jvm, go):
    if jvm is None or go is None:
        return "missing"
    if jvm[0] != "value" or go[0] != "value":
        return "different"
    if jvm == go:
        return "exact"
    old, _, ref_result = jvm[1].partition("/")
    new, _, go_result = go[1].partition("/")
    if new == spelling(site.api) and ALIASES.get(new) == old and ref_result and ref_result == go_result:
        return "jvm-alias"
    return "different"


def run(options):
    out = options.out.resolve()
    sites = [s for s in Plan(out).sites if s.api.kind in TYPES]
    markers = [spelling(s.api) for s in sites if mode(s.api) == "opt-in-marker"]
    tests = [(s, None) for s in sites if mode(s.api) == "class-token"]
    if not tests:
        raise ValueError("The inventory contains no public type references")
    env = dict(os.environ, GOFLAGS="", GOWORK="off", GOPROXY="off")
    if not env.get("GOTOOLCHAIN", "").endswith("-mixgo"):
        raise SystemExit("Activate MixGo or use ./kgo inventory --execute-types.")
    size = options.batch_size
    groups = [(f"group-{start // size:03d}", tests[start:start + size])
              for start in range(0, len(tests), size)]
    locations = {s.index: label for label, group in groups for s, _ in group}
    out = out / "types"
    out.mkdir(parents=True, exist_ok=True)
    with (out / "type-index.tsv").open("w", encoding="utf-8") as index:
        print("id", "type", "kind", "source", "verification", "batch", sep="\t", file=index)
        for site in sites:
            api = site.api
            print(site.index, spelling(api), api.kind, api.path, mode(api), locations.get(site.index, ""),
                  sep="\t", file=index)

    runner = partial(evaluate, out=out, env=env, options=options,
                     emit=partial(source_for, markers=markers), compare=comparison, accepted={"exact", "jvm-alias"})
    with ThreadPoolExecutor(max_workers=options.jobs) as pool:
        reports = list(pool.map(runner, groups))
    cases = [row for batch in reports for row in batch["cases"]]
    if sorted(row["id"] for row in cases) != sorted(locations):
        raise ValueError("Incomplete type verification")
    matched = sum(row["matched"] for row in cases)
    engine = Path(env["KGO_ENGINE"]) / "gokotlin-compiler.jar"
    options.build.verify(REPO, env)
    summary = {
        "schema": 1, "mode": "types",
        "reference": json.loads((options.out / "origin.json").read_text()),
        "go": subprocess.check_output(["go", "version"], env=env, text=True).strip(),
        "engine": engine.parents[2].name, "engineSha256": options.build.engine,
        "runtimeSha256": options.build.runtime,
        "declarations": len(sites), "modes": Counter(mode(site.api) for site in sites),
        "samples": len(cases), "matched": matched, "comparisons": Counter(row["comparison"] for row in cases),
        "executed": sum(row["comparison"] != "missing" for row in cases),
        "race": options.race, "vet": options.vet, "batches": reports,
        "success": matched == len(cases) and all(not batch["errors"] for batch in reports),
    }
    (out / "types.json").write_text(json.dumps(summary, indent=2) + "\n", encoding="utf-8")
    print(f"Class tokens matched on both targets {matched}/{len(cases)}. See {out / 'types.json'}")
    if not summary["success"]:
        raise SystemExit(1)
