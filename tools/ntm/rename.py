#!/usr/bin/env python3
"""NTM's classes from the older version's names to the newer one's, in the shared src/ (26.2 builds straight from it).

The pairs are the com.hbm lines of versions/1.21.1-de/renames.txt, "<new> -> <old>", the same ones that turn src/ back
for 1.21.1: one list for both ways. A line that starts with "= " has a new simple name that means something else in our
code too, so the full name is written at each use.

    rename.py <root>             rewrites src/ under <root> in place and names the lines a person has to read
    rename.py <root> --check     only says what would change (exit 1 if anything)

Never touches core/, port/ and versions/: those live with the older NTM. Run twice, it changes nothing the second time,
so a branch still in the old names is turned with it before a merge and both sides then agree.
"""
import pathlib
import re
import sys

LIST = "versions/1.21.1-de/renames.txt"
TEXT = {".java", ".txt", ".json", ".toml", ".asm", ".properties", ".cfg", ".vsh", ".fsh"}
WORD = r"(?![A-Za-z0-9_])"


def last(name):
    return re.split(r"[.$]", name)[-1]


def pairs(text):
    """(new, old, full only) of the com.hbm lines"""
    out = []
    for line in text.splitlines():
        line = line.strip()
        full = line.startswith("= ")
        line = line[2:] if full else line
        if line.startswith("com.hbm.") and " -> " in line:
            new, old = line.split(" -> ")
            out.append((new.strip(), old.strip(), full))
    return out


class Rename:
    def __init__(self, lines):
        self.full, self.nested, self.simple = {}, {}, {}
        for new, old, full in lines:
            self.full[old.replace(".", "/")] = new.replace(".", "/")
            self.full[old] = new
            self.full[old.replace("$", ".")] = new.replace("$", ".")
            short = new.replace("$", ".") if full else last(new)
            if "$" in old:
                outer = last(old.split("$")[0])
                inner = new.split("$")
                self.nested[outer + "." + last(old)] = new.replace("$", ".") if full else (
                    last(inner[0]) + "." + last(new) if len(inner) > 1 else last(new))
                # the bare inner name is NTM's only where it is imported
                self.simple[last(old)] = (short, old.replace("$", "."), new)
            elif last(old) != last(new):
                self.simple[last(old)] = (short, None, new)
        names = lambda d: "|".join(re.escape(k) for k in sorted(d, key=len, reverse=True))
        self.rx = re.compile(
            r"(?<![a-z0-9_./])(?P<full>" + names(self.full) + ")" + WORD
            + r"|(?<![A-Za-z0-9_.$/])(?P<nested>" + (names(self.nested) or "(?!)") + ")" + WORD
            + r"|(?<![A-Za-z0-9_.$/])(?P<simple>" + names(self.simple) + ")" + WORD)
        self.top = {last(new): new for new, old, full in lines if "$" in old and "$" not in new and not full}

    def text(self, name, text):
        java = name.endswith(".java")
        read = []

        def one(m):
            word = m.group(0)
            if m.lastgroup == "full":
                return self.full[word]
            if not java:
                return word
            if m.lastgroup == "nested":
                return self.nested[word]
            short, imported, _ = self.simple[word]
            if imported and "import " + imported + ";" not in text:
                return word
            line = text[text.rfind("\n", 0, m.start()) + 1:m.start()].lstrip()
            if "." in short and (line.startswith(("*", "/*")) or "//" in line):
                return last(short)
            if text[m.start() - 1:m.start()] == '"':
                read.append(text.count("\n", 0, m.start()) + 1)
            return short

        out = self.rx.sub(one, text)
        if java and out != text:
            # a full-only name keeps no import; one that left its outer class needs its own
            for short, _, new in self.simple.values():
                if "." in short:
                    out = out.replace("import " + new.replace("$", ".") + ";\n", "")
            for short, new in self.top.items():
                if (re.search(r"(?<![A-Za-z0-9_.$/\"])" + short + WORD, out) and "import " + new + ";" not in out
                        and "import " + new.rsplit(".", 1)[0] + ".*;" not in out):
                    at = out.index("import ")
                    out = out[:at] + "import " + new + ";\n" + out[at:]
        return out, read


def files(root):
    for p in sorted((root / "src").rglob("*")):
        if p.is_file() and not p.is_symlink() and p.suffix in TEXT:
            yield p


def main():
    root = pathlib.Path(sys.argv[1])
    check = "--check" in sys.argv[2:]
    rename = Rename(pairs((root / LIST).read_text("utf-8")))
    changed = 0
    for p in files(root):
        text = p.read_bytes().decode("utf-8")
        out, read = rename.text(p.name, text)
        for line in read:
            print(f"read: {p.relative_to(root)}:{line}: a name in quotes")
        if out != text:
            changed += 1
            if check:
                print("old names:", p.relative_to(root))
            else:
                p.write_bytes(out.encode("utf-8"))
    print(f"{changed} files {'to turn' if check else 'turned'}")
    return 1 if check and changed else 0


if __name__ == "__main__":
    sys.exit(main())
