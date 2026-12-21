#!/usr/bin/env python3
"""Build tools/used-symbols.txt by scanning app + Glasmio sources.

Conservative: includes string-literal symbol names found in source, SfSymbol enum
references mapped to system names, and fill/outline variants. Does NOT read the
full catalog as "used" names.
"""
from __future__ import annotations
import os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
GLASMIO = "/data/data/ai.antigem/files/home/projects/Glasmio"
OUT = os.path.join(ROOT, "tools", "used-symbols.txt")

SOURCE_DIRS = [os.path.join(ROOT, "app/src/main")] + sorted(
    os.path.join(GLASMIO, d, "src/main")
    for d in os.listdir(GLASMIO)
    if d.startswith("glasmio-") and os.path.isdir(os.path.join(GLASMIO, d, "src/main"))
)

STRING_RE = re.compile(r'"([^"\\n]+)"')
SFSYMBOL_RE = re.compile(r'\bSfSymbol\.([A-Za-z0-9_]+)\b')
ENUM_RE = re.compile(r'\b([A-Za-z0-9_]+)\("([^"]+)"')

# Names that are obviously not SF symbols even if they look like words.
BAN = {
    "com.hk.dial", "android.intent.action.main", "android.intent.action.dial",
}

def looks_like_symbol(s: str) -> bool:
    if not s or s in BAN:
        return False
    # sf symbols are lowercase/dot/number names like phone.fill, xmark, person.2
    return bool(re.fullmatch(r"[a-z0-9]+(?:[.\-][a-z0-9]+)*", s))

def scan_sources() -> tuple[set[str], set[str]]:
    names: set[str] = set()
    enum_refs: set[str] = set()
    for src in SOURCE_DIRS:
        if not os.path.isdir(src):
            print(f"WARN missing source dir: {src}", file=sys.stderr)
            continue
        for root, _, files in os.walk(src):
            for fn in files:
                if not fn.endswith((".kt", ".java", ".xml")):
                    continue
                if fn == "SfSymbolCatalog.kt":
                    continue  # full catalog, not usage
                path = os.path.join(root, fn)
                try:
                    text = open(path, encoding="utf-8", errors="ignore").read()
                except Exception:
                    continue
                for m in STRING_RE.finditer(text):
                    s = m.group(1).strip()
                    if looks_like_symbol(s):
                        names.add(s)
                for m in SFSYMBOL_RE.finditer(text):
                    enum_refs.add(m.group(1))
    return names, enum_refs

def load_enum_map() -> dict[str, str]:
    enum_file = os.path.join(GLASMIO, "glasmio-icons/src/main/java/io/github/neoruaa/glasmio/icons/SfSymbol.kt")
    text = open(enum_file, encoding="utf-8").read()
    out = {}
    for m in ENUM_RE.finditer(text):
        out[m.group(1)] = m.group(2)
    return out

def add_variants(names: set[str]) -> set[str]:
    out = set(names)
    for n in list(names):
        if n.endswith(".fill"):
            out.add(n[:-5])
        else:
            out.add(n + ".fill")
    return out

def main() -> None:
    names, enum_refs = scan_sources()
    enum_map = load_enum_map()
    for ref in enum_refs:
        if ref in enum_map:
            names.add(enum_map[ref])
        else:
            print(f"WARN unresolved SfSymbol.{ref}", file=sys.stderr)
    # Explicit names known to be used by this app's flows / Glasmio behavior.
    names.update({
        "phone", "phone.fill", "phone.down", "phone.down.fill",
        "person.2", "person.2.fill", "circle.grid.2x2", "circle.grid.2x2.fill",
        "star", "star.fill", "clock.arrow.circlepath", "keypad", "keypad.fill",
        "magnifyingglass", "xmark", "plus", "ellipsis", "chevron.left",
        "chevron.right", "chevron.up", "chevron.down", "chevron.forward", "chevron.backward",
        "checkmark", "checkmark.circle", "checkmark.circle.fill",
        "square.and.pencil", "trash", "trash.fill", "mic", "mic.fill",
        "record.circle", "record.circle.fill", "delete.left", "delete.left.fill",
        "doc.on.doc", "doc.on.clipboard", "scissors", "play.fill", "pause.fill",
        "gearshape", "gearshape.fill", "bell.badge", "bell.badge.fill",
        "person.crop.circle", "person.crop.circle.badge.plus",
        "arrow.down.circle", "arrow.down.circle.fill",
        "info.circle", "info.circle.fill", "exclamationmark.triangle",
    })
    names = add_variants(names)
    names = {n for n in names if looks_like_symbol(n)}
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8") as f:
        for n in sorted(names):
            f.write(n + "\n")
    print(f"wrote {len(names)} symbols to {OUT}")
    print(f"enum refs: {len(enum_refs)} ({', '.join(sorted(enum_refs)[:10])}{'...' if len(enum_refs)>10 else ''})")

if __name__ == "__main__":
    main()
