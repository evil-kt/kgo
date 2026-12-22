#!/usr/bin/env python3
"""Regenerate native standard-library families, or compare them in a temporary tree."""
import argparse
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unicodedata

ROOT = Path(__file__).resolve().parents[1]

# Array views normalize aliases in Array.kt and the generated overloads.
# Text collections reuse the resulting traversal declarations.
GENERATORS = (
    "numeric", "comparisons", "floating_aggregates", "ranges", "range_overloads",
    "atomics", "duration", "hex", "point_iteration", "builder", "text",
    "arrays", "array_views", "hash_collections", "traversals", "maps", "text_collections",
)


def run(work, unicode_tables):
    for name in GENERATORS + (("characters",) if unicode_tables else ()):
        subprocess.run([sys.executable, "-B", work / "stdlib/generate" / (name + ".py")],
                       cwd=work, check=True)
    if unicode_tables:
        subprocess.run(["gofmt", "-w", "rt/categories_gen.go", "rt/strutil/case_gen.go"],
                       cwd=work, check=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="fail on any difference without writing sources")
    parser.add_argument("--unicode", action="store_true", help="also rebuild the Unicode 15.1 tables with Python 3.13")
    parser.add_argument("--ucd", type=Path, help="Rebuild Unicode regex tables from the pinned 15.1 UCD.zip")
    args = parser.parse_args()
    if args.unicode and unicodedata.unidata_version != "15.1.0":
        parser.error("Unicode generation needs unicodedata 15.1.0 (Python 3.13)")
    with tempfile.TemporaryDirectory(prefix="kgo-stdlib-") as directory:
        work = Path(directory)
        for name in ("stdlib/src", "stdlib/generate"):
            shutil.copytree(ROOT / name, work / name)
        (work / "rt/strutil").mkdir(parents=True)
        run(work, args.unicode)
        if args.ucd:
            subprocess.run([sys.executable, "-B", work / "stdlib/generate/unicode_regex.py", args.ucd.resolve()],
                           cwd=work, check=True)
        changed = []
        for pattern in ("stdlib/src/**/*.kt", "stdlib/kgo/**/*.kt", "rt/**/*_gen.go", "rt/**/*_gen_test.go"):
            for file in sorted(work.glob(pattern)):
                relative = file.relative_to(work)
                target = ROOT / relative
                if not target.exists() or file.read_bytes() != target.read_bytes():
                    changed.append(relative)
        for name in changed:
            print(("out of date" if args.check else "updated"), name)
            if not args.check:
                (ROOT / name).parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(work / name, ROOT / name)
        if args.check and changed:
            raise SystemExit(1)
        print("Verified", len(GENERATORS) + int(args.unicode) + int(bool(args.ucd)), "generator families")


if __name__ == "__main__":
    main()
