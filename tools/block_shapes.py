#!/usr/bin/env python3
"""The jar's tables of block shapes (ntmgunfeel-bullet-shapes.properties), which a server without a client goes by, one
for each version, from what that version's own client made of its models.

    block_shapes.py 26.2|1.21.1 <that client's config/ntm-gunfeel-bullet-shapes.properties>

The client writes its file on joining a world when the jar's table has not all it makes: start it without that file in
config, with the game's and NTM's own textures. The lists ("structures", "generate"), the fence families (~, by
fence_shapes.py) and the big doors' cells stay as the table has them. ShapesAreFreshTest says when a table is old.
"""
import hashlib
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
TABLES = {"26.2": ROOT / "src/main/resources/ntmgunfeel-bullet-shapes.properties",
          "1.21.1": ROOT / "versions/1.21.1-de/src/main/resources/ntmgunfeel-bullet-shapes.properties"}
CAPTURE = ROOT / "src/main/java/acup/gunfeel/MeshShapes.java"


def read(path):
    head, out = [], {}
    for line in path.read_text(encoding="utf-8").splitlines():
        if line.startswith("#"):
            head.append(line)
        elif line:
            key, _, value = line.partition(" = ")
            out[key] = value
    return head, out


def capture():
    """The part of MeshShapes that reads a block's model, without its comments and spaces, hashed (ShapesAreFreshTest)."""
    lines = CAPTURE.read_text(encoding="utf-8").splitlines()
    code = "".join(l for l in lines if not l.strip().startswith("//") or l.strip().startswith("//?"))
    code = re.sub(r"\s", "", code)
    parts = [("privaterecordSpriteView(", "interfacePixelShown"), ("publicstaticbooleanopaque(", None)]
    text = "".join(code[code.index(a):code.index(b) if b else len(code)] for a, b in parts)
    return hashlib.sha256(text.encode()).hexdigest()[:16]


def main():
    table = TABLES[sys.argv[1]]
    head, old = read(table)
    _, client = read(pathlib.Path(sys.argv[2]))
    lists = {k: old[k] for k in ("structures", "generate")}
    lists["capture"] = capture()
    # the client's file has what the jar had too: the fence families and, after the state's "@", the machines
    own = {k: v for k, v in client.items() if k[0] not in "@~" and "@" not in k}
    kept = {k: v for k, v in old.items() if k[0] == "~" or k[0] != "@" and "@" in k}
    shapes, lines = {}, []
    for part, source in ((own, client), (kept, old)):
        for key in sorted(part):
            if key[0] == "~":  # as fence_shapes.py writes them
                lines.append(f"{key} = {part[key]}")
                continue
            shape = source[part[key]] if part[key][0] == "@" else part[key]
            lines.append(f"{key} = @{shapes.setdefault(shape, len(shapes))}")
    with open(table, "w", encoding="utf-8", newline="\n") as f:
        f.writelines(line + "\n" for line in head)
        f.writelines(f"{k} = {v}\n" for k, v in lists.items())
        f.writelines(f"@{n} = {shape}\n" for shape, n in shapes.items())
        f.writelines(line + "\n" for line in lines)
    print(len(own), "states,", len(kept), "kept,", len(shapes), "shapes,", table.stat().st_size, "bytes")


if __name__ == "__main__":
    main()
