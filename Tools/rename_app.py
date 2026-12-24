#!/usr/bin/env python3
"""Keeps the Android app's visible text saying Opmax. Run it after taking changes from Noop.

    python3 Tools/rename_app.py           change what is left
    python3 Tools/rename_app.py --check   only list it, and fail if there is any

Opmax is built on Noop, so its code still arrives saying "NOOP". This changes the words people read:
text in strings.xml, in every language, and text in quotes in the Kotlin. It leaves comments, code names,
file formats and anything about Noop itself (see KEEP), so merging stays easy.
"""
import re
import sys
from pathlib import Path

OLD, NEW = "NOOP", "Opmax"
MAIN = Path(__file__).resolve().parent.parent / "android/app/src/main"
WORD = re.compile(rf"(?<![A-Za-z0-9_]){OLD}(s?)(?![A-Za-z0-9_])")

# Noop's own release notes are its history, and stay in its name.
KEEP_FILES = {"AppChangelog.kt", "OpmaxReleases.kt"}
KEEP_STRINGS = ("l10n_app_changelog_",)
# Text that is about Noop, or that other programs match on.
KEEP_TEXT = (
    "NOOP-Push-Accept-Version",         # sent to people's own servers, which look for it
    "iOS NOOP app",                     # the Mac and iPhone apps really are Noop
    "Opmax or NOOP backup",             # both can be restored
    "from NOOP,",                       # the move from Noop
    "Opmax or NOOP projects",           # the terms cover both
    "= NOOP RHR;",                      # debug reports that must match the iPhone app's word for word
    "names NOOP already writes",
)


def rename(text: str, lang: str) -> str:
    """The name in one piece of text, with the small words around it still right."""
    kept = {}
    for i, keep in enumerate(KEEP_TEXT):
        if keep in text:
            kept[f"\0{i}\0"] = keep
            text = text.replace(keep, f"\0{i}\0")
    if WORD.search(text):
        if lang == "en":
            text = re.sub(rf"\b([Aa]) (?={OLD}\b)", r"\1n ", text)
        elif lang == "fr":
            text = re.sub(rf"\b([DdQq])(?:e|ue) (?={OLD}\b)", lambda m: m[1] + ("u" if m[1] in "Qq" else "") + r"\'", text)
        # German adds an s for "Noop's". A name ending in x takes a bare apostrophe.
        text = WORD.sub(lambda m: NEW + (r"\'" if m[1] and lang == "de" else m[1]), text)
    for mark, keep in kept.items():
        text = text.replace(mark, keep)
    return text


def rename_xml(source: str, lang: str) -> str:
    def one(m):
        return m[0] if m[2].startswith(KEEP_STRINGS) else m[1] + rename(m[3], lang) + m[4]
    source = re.sub(r'(<string name="([^"]+)"[^>]*>)(.*?)(</string>)', one, source, flags=re.S)
    return re.sub(r'(<plurals name="([^"]+)"[^>]*>)(.*?)(</plurals>)', one, source, flags=re.S)


KOTLIN = re.compile(r'"""(?:.*?)"""|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])\'|//[^\n]*|/\*.*?\*/', re.S)


def rename_kotlin(source: str) -> str:
    return KOTLIN.sub(lambda m: rename(m[0], "en") if m[0].startswith('"') else m[0], source)


def main() -> int:
    check, left = "--check" in sys.argv, 0
    files = [(p, None) for p in (MAIN / "java").rglob("*.kt") if p.name not in KEEP_FILES]
    for p in (MAIN / "res").glob("values*/strings.xml"):
        files.append((p, p.parent.name.partition("-")[2][:2] or "en"))
    for path, lang in sorted(files):
        old = path.read_text(encoding="utf-8")
        new = rename_xml(old, lang) if lang else rename_kotlin(old)
        if new == old:
            continue
        for n, (a, b) in enumerate(zip(old.split("\n"), new.split("\n")), 1):
            if a != b:
                left += 1
                if check:
                    print(f"{path.relative_to(MAIN)}:{n}: {a.strip()[:140]}")
        if not check:
            path.write_text(new, encoding="utf-8")
    print(f"{left} line(s) {'still say' if check else 'changed from'} {OLD}")
    return 1 if check and left else 0


if __name__ == "__main__":
    sys.exit(main())
