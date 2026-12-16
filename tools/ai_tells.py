#!/usr/bin/env python3
"""Flags text and design choices that make an app read as machine-made.

Usage: python3 tools/ai_tells.py [--all | file ...]
With no arguments it checks the files staged for commit; --all checks the tree.
Exit status is 1 when anything is found. To accept one line deliberately,
end it with a comment containing `tells-ok: <reason>`.
"""
import colorsys
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RULES = ROOT / "app/src/main/assets/style_rules.txt"
# The rule list and this checker name the things they forbid.
SKIP = {RULES.resolve(), Path(__file__).resolve(), (ROOT / ".claude/skills/ai-tells-check/SKILL.md").resolve()}
TEXT_SUFFIXES = {".kt", ".kts", ".xml", ".md", ".txt", ".yml", ".yaml"}

EMOJI = re.compile("[\U0001F000-\U0001FAFF☀-➿⬀-⯿️←-⇿]")
KT_STRING = re.compile(r'"((?:[^"\\\n]|\\.)*)"')
XML_TEXT = re.compile(r">([^<>]+)<|android:(?:text|label|hint|contentDescription|description)=\"([^\"@][^\"]*)\"")
HEX_COLOR = re.compile(r"0x[fF]{2}([0-9a-fA-F]{6})\b|#(?:[0-9a-fA-F]{2})?([0-9a-fA-F]{6})\b")
CORNER = re.compile(r"RoundedCornerShape\(\s*(\d+)\s*\.dp")
RADIUS_SCALE = {2, 3, 6, 8, 10, 12, 14, 16, 18, 20, 24, 28, 30}
MAX_SHADOW = 6
ELEVATION = re.compile(r"(?:Elevation|elevation|shadow\()\s*=?\s*(\d+)\s*\.dp")

DESIGN_PATTERNS = [
    (re.compile(r"\b(?:linear|radial|sweep|horizontal|vertical)Gradient\(|<gradient\b"), "gradient fill"),
    (re.compile(r"\.blur\(|RenderEffect|glassmorph", re.I), "blur or glass effect"),
    (re.compile(r"AutoAwesome|Sparkle|Icons\.\w+\.Bolt|RocketLaunch"), "sparkle/rocket/bolt icon"),
    (re.compile(r"\b(?:Inter|Geist|Poppins|Instrument Serif|Space Grotesk)\b"), "default-look typeface"),
    (re.compile(r"CircleShape\)\s*\.?\s*padding\(horizontal|AssistChip|SuggestionChip"), "pill badge"),
    (re.compile(r"infiniteRepeatable|rememberInfiniteTransition"), "looping decorative animation"),
]
COPY_PATTERNS = [
    (re.compile("—"), "em dash"),
    (re.compile("[“”‘’]"), "curly quote"),
    (EMOJI, "emoji or symbol character"),
]


def load_rules():
    words, phrases, section = [], [], None
    for raw in RULES.read_text().splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        if line.startswith("["):
            section = line.strip("[]")
        elif section == "words":
            words.append(re.compile(r"\b" + re.escape(line) + r"\b", re.I))
        elif section == "phrases":
            phrases.append(re.compile(r"(?<!\w)" + line, re.I))
    return words, phrases


def is_purple(hexval):
    r, g, b = (int(hexval[i:i + 2], 16) / 255 for i in (0, 2, 4))
    h, s, v = colorsys.rgb_to_hsv(r, g, b)
    return 0.64 <= h <= 0.86 and s >= 0.30 and v >= 0.30


def visible_text(path, line):
    """The parts of a source line a person could end up reading."""
    if path.suffix in {".kt", ".kts"}:
        return [m.group(1) for m in KT_STRING.finditer(line)]
    if path.suffix == ".xml":
        return [a or b for a, b in XML_TEXT.findall(line)]
    return [line]


def looks_title_case(text):
    words = [w for w in re.findall(r"[A-Za-z][A-Za-z']*", text)]
    if len(words) < 3 or len(text) > 60:
        return False
    return all(w[0].isupper() for w in words if len(w) > 3) and sum(len(w) > 3 for w in words) >= 2


def check_file(path, words, phrases):
    found = []
    try:
        lines = path.read_text(encoding="utf-8").splitlines()
    except (UnicodeDecodeError, FileNotFoundError):
        return found
    is_code = path.suffix in {".kt", ".kts", ".xml"}
    for no, line in enumerate(lines, 1):
        if "tells-ok:" in line:
            continue

        def hit(what):
            found.append(f"{path.relative_to(ROOT)}:{no}: {what}")

        for rx, what in COPY_PATTERNS:
            if rx.search(line):
                hit(what)
        if is_code:
            for rx, what in DESIGN_PATTERNS:
                if rx.search(line):
                    hit(what)
            for m in HEX_COLOR.finditer(line):
                if is_purple(m.group(1) or m.group(2)):
                    hit(f"purple/indigo colour {m.group(0)}")
            # The owner's design fixes a radius scale and three shadow levels. Anything
            # outside them was not designed, so it is flagged.
            for m in CORNER.finditer(line):
                if int(m.group(1)) not in RADIUS_SCALE:
                    hit(f"corner radius off the design scale ({m.group(1)}dp)")
            for m in ELEVATION.finditer(line):
                if int(m.group(1)) > MAX_SHADOW:
                    hit(f"shadow heavier than the design allows ({m.group(1)}dp)")
        for text in visible_text(path, line):
            for rx in words:
                if rx.search(text):
                    hit(f'overused word "{rx.pattern[2:-2]}"'.replace("\\", ""))
            for rx in phrases:
                if rx.search(text):
                    hit(f'stock phrase /{rx.pattern[6:]}/')
            if is_code and text.rstrip().endswith("!"):
                hit("exclamation mark in interface text")
            if is_code and " " in text and looks_title_case(text):
                hit(f'title case label "{text}" (use sentence case)')
            if re.search(r"\*\*[^*]+\*\*", text) and is_code:
                hit("markdown bold in interface text")
            if re.match(r"\s*[-*] \*\*[^*]+\*\*:?", text):
                hit("list item that opens with a bold label")
    return found


def staged_files():
    out = subprocess.run(["git", "diff", "--cached", "--name-only", "--diff-filter=ACMR"],
                         cwd=ROOT, capture_output=True, text=True).stdout
    return [ROOT / p for p in out.splitlines() if p]


def all_files():
    out = subprocess.run(["git", "ls-files", "--cached", "--others", "--exclude-standard"],
                         cwd=ROOT, capture_output=True, text=True).stdout
    return [ROOT / p for p in out.splitlines() if p]


def main(argv):
    if "--all" in argv:
        files = all_files()
    elif argv:
        files = [Path(a).resolve() for a in argv]
    else:
        files = staged_files()
    words, phrases = load_rules()
    found = []
    for f in files:
        if f.resolve() in SKIP or f.suffix not in TEXT_SUFFIXES or not f.is_file():
            continue
        found += check_file(f, words, phrases)
    for line in found:
        print(line)
    if found:
        print(f"\n{len(found)} tell(s) found. Fix them, or mark a deliberate one with `tells-ok: reason`.")
        return 1
    print(f"ai-tells: {len(files)} file(s) checked, nothing found.")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
