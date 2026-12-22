"""Structural audit of common declarations. A match is not a conformance result."""
import argparse
from collections import Counter, defaultdict, namedtuple
from pathlib import Path
import re

Api = namedtuple("Api", "origin path package owner kind name receiver params args names returns defaults modifiers implementation")


def declarations(folder):
    with (folder / "declarations.tsv").open(encoding="utf-8") as stream:
        return [Api(*line.rstrip("\n").split("\t")) for line in stream]


def normalize(t):
    t = re.sub(r"\b(?:out|in)\s+|\b[a-zA-Z_]\w*:\s*(?=[^,()]*[,)])", "", t)
    return re.sub(r"\s+|\bkotlin\.(?:[a-z]+\.)*", "", t)


def signature(d):
    # Keep the original receiver/name/parameter metric for trend comparisons.
    # A member and an extension may supply each other's call form.
    kind = "property" if d.kind in ("var", "val") else d.kind
    owner = normalize(d.owner or d.receiver)
    pkg = d.package if not owner else ""
    if d.kind == "ctor":
        owner = d.name
    return pkg, owner, kind, d.name, normalize(d.args)


def generic_signature(row):
    # A separate, more permissive key for triage only. Number type variables
    # by declaration position. Require constructor matches in the same package.
    pkg, owner, kind, name, _ = signature(row)
    mapping = {}
    for i, item in enumerate(row.params.split("|")):
        match = re.search(r"\b([A-Za-z_]\w*)\s*$", item.split(":")[0])
        if match:
            mapping[match[1]] = "#" + str(i)

    def alpha(t):
        return normalize(re.sub(r"\b[A-Za-z_]\w*\b", lambda m: mapping.get(m[0], m[0]), t))

    if row.kind == "ctor":
        pkg = row.package
    else:
        owner = alpha(row.owner or row.receiver)
    return pkg, owner, kind, name, alpha(row.args)


def protected_key(row):
    return row.package, row.owner, signature(row)


def classify(row, by_generic, aliases, named, protected, parents, by_shape):
    direct = protected.get(protected_key(row))
    if direct:
        return "protected-override", direct.path
    # Public members may be inherited. Keep these as leads rather than
    # counting them as public matches. Resolution and generics require K2.
    if row.owner:
        visited = set()
        todo = [(row.package, row.owner)]
        while todo:
            base = todo.pop()
            if base in visited:
                continue
            visited.add(base)
            for parent in parents.get(base, ()):
                candidate = row._replace(owner=parent)
                for member in by_shape.get(signature(candidate), ()):
                    if member.package == row.package and member.owner == parent:
                        return "possible-inheritance", member.path
                todo.append((row.package, parent))

    if row.package.split(".")[1:2] in (["js"], ["jvm"], ["native"]):
        return "other-platform", ""
    similar = by_generic.get(generic_signature(row))
    if similar:
        return "type-parameter-or-constructor-form", similar[0].path
    owner = (row.owner or row.name).split(".")[0]
    alias = aliases.get((row.package, owner))
    if alias:
        return "typealias-owner", alias.path
    candidates = named.get((row.package, row.name))
    if candidates:
        return "same-name-review", candidates[0].path
    return "no-name-in-package", ""


def details(folder, rows, by_shape):
    """Surface differences for declarations that do have a shape match."""
    with (folder / "details.tsv").open("w", encoding="utf-8") as out:
        print("package", "owner", "name", "receiver", "arguments", "differences",
              "reference", "candidate", "referenceNames", "targetNames",
              "referenceResult", "targetResult", "referenceDefaults", "targetDefaults",
              sep="\t", file=out)
        for row in rows:
            if row.origin != "ref":
                continue
            options = by_shape.get(signature(row))
            if not options:
                continue
            def compare(target):
                flags = []
                if row.package != target.package:
                    flags.append("package")
                if row.kind != target.kind:
                    flags.append("declaration-kind")
                if bool(row.owner) != bool(target.owner):
                    flags.append("member-extension")
                if row.names != target.names:
                    flags.append("argument-names")
                if row.kind == "fun":
                    for modifier in ("infix", "operator", "suspend"):
                        if modifier in row.modifiers.split() and modifier not in target.modifiers.split():
                            flags.append(modifier)
                if row.defaults != target.defaults:
                    flags.append("default-expressions")
                if normalize(row.params) != normalize(target.params):
                    flags.append("type-parameters")
                if normalize(row.returns) != normalize(target.returns):
                    if row.kind == "fun" and {row.returns, target.returns} == {"", "Unit"}:
                        pass
                    else:
                        flags.append("result-or-supertypes")
                return flags

            flags, match = min(((compare(t), t) for t in options), key=lambda x:len(x[0]))
            if flags:
                print(row.package, row.owner, row.name, row.receiver, row.args,
                      ",".join(flags), row.path, match.path, row.names, match.names,
                      row.returns, match.returns, row.defaults, match.defaults,
                      sep="\t", file=out)


def audit(folder):
    rows = declarations(folder)
    native = [r for r in rows if r.origin == "go" and r.package.split(".")[0] == "kotlin"]
    protected = {protected_key(r): r for r in rows if r.origin == "go-protected"}
    by_shape, parents = defaultdict(list), {}
    for row in native:
        by_shape[signature(row)].append(row)
        if row.kind in ("class", "object", "interface", "enum"):
            owner = ".".join(filter(None, [row.owner, row.name]))
            parents[row.package, owner] = [p.split("<")[0].split("(")[0].strip()
                                           for p in row.returns.split("|") if p]
    by_generic, named = defaultdict(list), defaultdict(list)
    aliases = {}
    for row in native:
        by_generic[generic_signature(row)].append(row)
        named[(row.package, row.name)].append(row)
        if row.kind == "alias":
            aliases[(row.package, row.name)] = row

    counts, hits, review = Counter(), Counter(), Counter()
    with (folder / "unmatched.tsv").open("w") as out, (folder / "review.tsv").open("w") as hints:
        print("category", "package", "owner", "kind", "name", "receiver", "arguments", "reference", "candidate", sep="\t", file=hints)
        for d in rows:
            if d.origin != "ref":
                continue
            counts[d.package] += 1
            if signature(d) in by_shape:
                hits[d.package] += 1
            else:
                print(*d, sep="\t", file=out)
                reason, candidate = classify(d, by_generic, aliases, named, protected, parents, by_shape)
                review[reason] += 1
                print(reason, d.package, d.owner, d.kind, d.name, d.receiver, d.args, d.path, candidate, sep="\t", file=hints)
    with (folder / "inventory.tsv").open("w") as out:
        print("package", "sourceDeclarations", "shapeMatches", "review", sep="\t", file=out)
        for pkg, n in sorted(counts.items()):
            print(pkg, n, hits[pkg], n - hits[pkg], sep="\t", file=out)
    details(folder, rows, by_shape)
    print(sum(hits.values()), "receiver/name/parameter matches of", sum(counts.values()),
          "reference declarations (not execution coverage)")
    for key, count in sorted(review.items()):
        print(f"{key}  {count}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    audit(parser.parse_args().folder)
