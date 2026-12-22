"""Behavioral checks for ADR 0056. No disposition skips a comparison."""
import difflib
import json
from pathlib import Path
import re

HERE = Path(__file__).resolve().parent
GOLDEN = HERE.parents[2] / "tests/golden"
CASES = json.loads((HERE / "decisions.json").read_text())
STACKS = {"exception_subclass_trace", "panic_trace_order"}

# Only these individual lines include JVM names. Keep messages, nested causes,
# the order of finally blocks, and every other line under exact comparison.
JVM_TEXT = {
    "exception_super_expression": {11: "java.lang.Exception: root"},
    "exceptions_basic": {
        3: "java.lang.IllegalStateException: x",
        4: "java.lang.IllegalArgumentException",
        6: "java.lang.RuntimeException: java.lang.IllegalStateException: x",
    },
    "exceptions_more": {
        4: "java.lang.IllegalStateException: on",
        6: "java.lang.IllegalStateException: inner",
        7: "java.lang.IllegalStateException: inner",
        8: "t: java.lang.Exception: java.lang.IllegalStateException: inner",
    },
    "try_catch": {51: "java.lang.Throwable: plain"},
}


def require(ok, text):
    if not ok:
        raise ValueError(text)


def exact(rows, expected):
    if rows != expected:
        diff = difflib.unified_diff(expected, rows, "expected", "actual", lineterm="")
        raise ValueError("\n".join(diff))


def check_cast(rows, expected, target, version):
    for index, label in [(2, "as wrong class"), (4, "any as wrong"), (5, "null as"), (18, "reified as miss")]:
        kind = "NullPointerException" if index == 5 else "ClassCastException"
        if target == "go":
            text = {2: "Other cannot be cast to Text",
                    4: "kotlin.String cannot be cast to Text",
                    5: "null cannot be cast to non-null type Text",
                    18: "Other cannot be cast to Text"}[index]
        elif target == "js":
            if version == "2.4.21" and index == 5:
                kind = "ClassCastException"
            text = "undefined"
        elif index == 5:
            text = "null cannot be cast to non-null type <root>.Text"
        else:
            source = "java.lang.String" if index == 4 else "Other"
            prefix = f"{label}: {kind} class {source} cannot be cast to class Text"
            require(len(rows) >= index and rows[index - 1].startswith(prefix), prefix)
            text = rows[index - 1][len(label + ": " + kind + " "):]
        expected[index - 1] = f"{label}: {kind} {text}"
    exact(rows, expected)


def show_stack(name, source):
    """Replace only the formatter. Preserve the original file and source lines."""
    lines = source.splitlines(keepends=True)
    first, last, func = (14, 19, "check") if name == "exception_subclass_trace" else (18, 20, "show")
    require(lines[first - 2].startswith("fun " + func + "(") and lines[last].strip() == "}",
            "Stack sample changed. Review its source locations.")
    lines[first - 1:last] = ["    println(e.stackTraceToString())\n"] + ["\n"] * (last - first)
    return "".join(lines)


def check_stack(name, rows, target):
    if name == "exception_subclass_trace":
        blocks = [("DbError: db down", "fail", 8, 24), ("TimeoutError: slow", "fail", 9, 29)]
    else:
        bounds = {"go": "IndexOutOfBoundsException: Index 5 out of bounds for length 2",
                  "js": "IndexOutOfBoundsException: index: 5, size: 2",
                  "jvm": "java.lang.ArrayIndexOutOfBoundsException: Index 5 out of bounds for length 2"}
        blocks = [(bounds[target], "pick", 4, 26), ("Boom: too big", "helper", 8, 32)]
        if target == "js":
            require(rows and rows[-1] == "0", "Expected the JS Int division result")
            rows = rows[:-1]
        else:
            prefix = "java.lang." if target == "jvm" else ""
            blocks.append((prefix + "ArithmeticException: / by zero", "divide", 13, 38))
    if target == "go":
        # The path may be absolute or trimmed. Do not remove or reorder frames.
        clean = [re.sub(r"^(\s*at [^(]+\().*[/\\]", r"\1", line) for line in rows]
        expected = []
        for header, method, line, caller in blocks:
            expected += [header, f"\tat main.{method}({name}.kt:{line})",
                         f"\tat main.main({name}.kt:{caller})"]
        exact(clean, expected)
        return
    # JVM and JS include platform frames. Check the user frames, in order,
    # with the throw line and its caller in the same exception block.
    sections = "\n".join(rows).strip().split("\n\n")
    require(len(sections) == len(blocks), "Unexpected stack count")
    for section, (header, method, line, caller) in zip(sections, blocks):
        require(section.splitlines()[0] == header, "Missing " + header)
        pattern = rf"(?:\.|at )(\w+) ?\((?:.*[/\\])?{name}\.kt:(\d+)(?::\d+)?\)"
        hits = re.findall(pattern, section)
        require(hits == [(method, str(line)), ("main", str(caller))], f"Unexpected frames: {hits}")


def check(name, target, version, exit_code, stdout, stderr, *, trace=False):
    expected = (GOLDEN / name / (name + ".out")).read_text().splitlines()
    rows = stdout.splitlines()
    reference_failure = name == "when_exhaustive_smartcast" and version == "2.5.0" and target != "go"
    require(exit_code == int(reference_failure), f"Unexpected exit {exit_code}: {stderr[:450]}")
    if trace:
        check_stack(name, rows, target)
        return
    if name in JVM_TEXT:
        if target == "jvm":
            for line, value in JVM_TEXT[name].items():
                expected[line - 1] = value
    elif name == "cast_inline":
        check_cast(rows, expected, target, version)
        return
    elif name == "collection_aliases":
        require(len(rows) == len(expected) and rows[5] in ("{a=1, b=2}", "{b=2, a=1}"),
                "HashMap changed keys or values")
        expected[5] = rows[5]
    elif name == "toplevel_props":
        expected[6] = {"go": "6", "jvm": "1", "js": "0"}[target]
    elif name == "when_exhaustive_smartcast":
        if reference_failure:
            expected = expected[:-2]
            failure = "java.lang.NullPointerException" if target == "jvm" else "TypeError:"
            require(failure in stderr and "throwNoWhenBranchMatchedException" in stderr and "area" in stderr,
                    "Missing the expected failure in the 2.5.0 runtime helper")
        elif target == "js":
            expected[-2:] = ["caught undefined", "caught true undefined"]
    elif name == "exception_subclass_trace":
        # This historical program searches for the old Go string "main.Fail (".
        # Both Go and JVM now print false for that check. The independent
        # stack observation above must verify the actual function and line.
        expected[1] = expected[6] = "false"
        if target == "js":
            expected[2] = expected[7] = "false"
    elif name == "panic_trace_order":
        if target == "go":
            check_stack(name, rows, target)
        else:
            # Its old path-stripping formatter repeats JVM function names.
            # The second (unformatted) run verifies precise source positions.
            require("Boom: too big" in rows and any("IndexOutOfBoundsException: " in x for x in rows),
                    "Missing exception")
        return
    else:
        raise ValueError(f"No behavioral check for {name}")
    exact(rows, expected)
