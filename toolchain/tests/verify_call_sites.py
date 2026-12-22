"""Check generation and indexing of call sites without a source download."""
import sys
import tempfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "stdlib"))
from call_sites import Plan, program
from coverage import Api


def sample(kind, name, **fields):
    values = {key: "" for key in Api._fields}
    values.update(origin="ref", path="commonMain/Example.kt", package="kotlin.collections",
                  kind=kind, name=name)
    values.update(fields)
    return Api(**values)


cases = [
    sample("class", "Box", params="out T"),
    sample("fun", "read", owner="Box", returns="T"),
    sample("fun", "collect", params="K|V", receiver="Map<out K, V>", args="(K) -> V",
           names="transform", returns="List<V>"),
    sample("fun", "split", receiver="CharSequence", args="vararg Char|Boolean",
           names="delimiters|ignoreCase", returns="List<String>"),
    sample("fun", "restricted", owner="Box", modifiers='@DeprecatedSinceKotlin(errorSince = "2.3")'),
    sample("class", "Lazy", params="T", package="kotlin"),
    sample("fun", "isInitialized", owner="Lazy", returns="Boolean", package="kotlin"),
    sample("val", "isInitialized", receiver="KProperty0<*>", returns="Boolean", package="kotlin"),
    sample("class", "SequenceScope", params="in T", package="kotlin.sequences"),
    sample("fun", "yield", owner="SequenceScope", args="T", names="value", modifiers="suspend",
           package="kotlin.sequences"),
]
with tempfile.TemporaryDirectory(prefix="kgo-calls-plan-") as d:
    folder = Path(d)
    (folder / "declarations.tsv").write_text("".join("\t".join(r) + "\n" for r in cases))
    plan = Plan(folder)
    assert len(plan.sites) == len(cases)
    assert plan.sites[0].reason == "type-declaration"
    assert plan.sites[4].reason == "deprecated-error-or-hidden"
    assert "Box<Int>" in plan.sites[1].code
    assert "Map<out String, Int>" in plan.sites[2].code
    assert "transform = arg0" in plan.sites[2].code
    assert "arg0, arg0, arg0, arg0, ignoreCase = arg1" in plan.sites[3].code
    assert "target.isInitialized()" in plan.sites[6].code
    assert "::item7.isInitialized" in plan.sites[7].code
    active = [s for s in plan.sites if s.code]
    kotlin, go = program(active)
    assert "suspend fun SequenceScope<Int>.verify00009" in kotlin
    assert "var _ = SequenceScope_verify00009" in go
    assert go.count("var _ = ") == len(active)
    assert all(s.name in kotlin for s in active)

print("PASS public call generation, bounds, overloads, restricted receivers and explicit exclusions")

from call_sites import CallSite, default_positions
from sample_values import sample as execution_sample
from sample_check import comparison, observations, source_for

assert default_positions('""|"|"', 2) == (0, 1)
assert default_positions('|0||null', 4) == (1, 3)
try:
    default_positions('too|many', 1)
except ValueError:
    pass
else:
    raise AssertionError("An ambiguous default argument list was accepted")

with tempfile.TemporaryDirectory(prefix="kgo-sample-plan-") as d:
    folder = Path(d)
    rows = [
        sample("fun", "range", receiver="IntArray", args="Int|Int", names="from|to",
               defaults="0|size", returns="IntArray"),
        sample("fun", "readln", package="kotlin.io", returns="String"),
    ]
    (folder / "declarations.tsv").write_text("".join("\t".join(r) + "\n" for r in rows))
    plan = Plan(folder)
    variants = list(plan.default_calls())
    assert [r.omitted for r in variants] == [("from",), ("to",), ("from", "to")]
    assert all(r.original == 0 for r in variants)
    assert "target.range(to = arg1)" in variants[0].code
    assert "target.range()" in variants[-1].code
    assert execution_sample(plan.sites[1]).body == "verify00001().toString()"
    example = source_for([(v, execution_sample(v)) for v in variants])
    assert "contentToString()" in example
    assert example.count("    observeCall(") == 3

assert observations(b"1\tvalue\t7\n2\texception\tIllegalArgumentException\n", {1, 2})[1] == ("value", "7")
for malformed in (b"1\tvalue\t7\n1\tvalue\t7\n", b"1\tvalue\t7\n", b"2\tunknown\t!\n",
                  b"1\texception\tnull\n2\tvalue\t7"):
    try:
        observations(malformed, {1, 2})
    except ValueError:
        continue
    raise AssertionError("Accepted invalid execution evidence")

trig = CallSite(0, sample("fun", "sin", package="kotlin.math"), result="Double")
arithmetic = CallSite(1, sample("fun", "plus", package="kotlin"), result="Double")
for function, x, y, expected in [
    (trig, "1.0", "1.0", "exact"),
    (trig, "1.0", "1.0000000000000002", "one-ulp"),
    (trig, "1.0", "1.0000000000000004", "different"),
    (trig, "0.0", "-0.0", "different"),
    (trig, "1.0", "Infinity", "different"),
    (arithmetic, "1.0", "1.0000000000000002", "different"),
]:
    assert comparison(function, ("value", x), ("value", y)) == expected
assert comparison(trig, None, None) == "missing"
assert comparison(trig, ("exception", "Error"), ("value", "Error")) == "different"
print("PASS executable samples, omissions, markers and floating-point comparisons")

# A suspended example must actually resume the target, and the matching
# console example must use its own output as the evidence.
coroutine = CallSite(17, sample("fun", "suspendCoroutine", package="kotlin.coroutines"),
                     code="suspend fun verify00017() = Unit", inputs=("(Continuation<Int>) -> Unit",), result="Int")
assert "verify00017" in execution_sample(coroutine).body
assert "startCoroutine" in execution_sample(coroutine).body
console = CallSite(18, sample("fun", "println", package="kotlin.io"),
                   code="fun verify00018() = println()", result="Unit")
assert "verify00018()" in source_for([(console, execution_sample(console))])
assert "observeCall(18)" not in source_for([(console, execution_sample(console))])
print("PASS coroutine and console sample generation")
