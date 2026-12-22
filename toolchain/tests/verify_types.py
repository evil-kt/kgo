"""Exercise the type-probe generator without network, SDK or source downloads."""
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "stdlib"))
from call_sites import CallSite
from coverage import Api
from type_check import comparison, mode, render, source_for, spelling


def api(name, package="kotlin", kind="class", **properties):
    fields = dict.fromkeys(Api._fields, "")
    fields.update(origin="ref", package=package, kind=kind, name=name, **properties)
    return Api(**fields)


assert mode(api("JvmField", "kotlin.jvm", "annotation")) == "other-platform"
assert mode(api("BuilderInference", kind="annotation")) == "deprecated-error"
assert mode(api("OptIn", kind="annotation")) == "annotation-syntax"
assert mode(api("Experimental", kind="annotation", modifiers="@RequiresOptIn")) == "opt-in-marker"
assert spelling(api("Companion", "kotlin.random", "object", owner="Random")) == "kotlin.random.Random.Default"
pair = CallSite(12, api("Pair", params="out A|out B"))
bottom = CallSite(13, api("Nothing"))
assert "typeOf<kotlin.Pair<*, *>?>()" in render(pair)
assert "typeOf" not in render(bottom) and "kotlin.Nothing::class" in render(bottom)
source = source_for([(pair, None), (bottom, None)], markers=["kotlin.ExperimentalStdlibApi"])
assert source.count("    examine(") == 2
assert "@file:OptIn(" in source and "kotlin.ExperimentalStdlibApi::class" in source
assert "verifyOptIn()" in source

jvm = ("value", "java.lang.Void/0/3/[]")
native = ("value", "kotlin.Nothing/0/3/[]")
assert comparison(bottom, jvm, native) == "jvm-alias"
assert comparison(pair, jvm, native) == "different"
assert comparison(bottom, ("value", "java.lang.Void/0/3/[1]"), native) == "different"
assert comparison(bottom, None, native) == "missing"
assert comparison(bottom, ("exception", "Failure"), ("exception", "Failure")) == "different"
print("PASS class-token probe generation, marker syntax and restricted JVM alias matching")
