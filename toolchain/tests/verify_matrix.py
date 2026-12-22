"""Verify compiler detection in quoted and unquoted go build -x output."""
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from matrix import compiled_unit

plain = Path("/temporary/mixgo/libexec/compile")
spaced = Path("/temporary/host tools/libexec/compile")
assert compiled_unit(f"{plain} -o archive.a -pack unit.bir", plain)
assert compiled_unit(f'"{spaced}" -o "archive file.a" -pack "input file.bir"', spaced)
assert compiled_unit(f'kgo: starting K2\n"{spaced}" -p main -pack main.go $WORK/unit.bir\n', spaced)
assert not compiled_unit(f"kgo: file.bir\n{plain} -o app.a main.go", plain)
assert not compiled_unit(f"{plain} -pack file.bir.go", plain)
assert not compiled_unit(f'echo "{spaced}" unit.bir', spaced)
assert not compiled_unit(f"{plain} -pack unit.bir", spaced)
assert not compiled_unit(f'"{spaced} -pack unit.bir', spaced)
print("PASS compiler and AST input on the same trace line, including space-containing paths")
