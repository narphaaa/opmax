#!/usr/bin/env python3
"""baseline_profile.py <package>: uses the app like a person would and writes baseline-prof.txt from what ran.

Needs a release build with isMinifyEnabled = false (its class names are the ones R8 starts from), a demo that has
been through setup, and `adb root`. One line per source file, so ordinary edits don't make the list out of date.
"""
import collections
import pathlib
import re
import sys
import time

from phone import launch, sh, tap

package = sys.argv[1]
OUT = pathlib.Path(__file__).resolve().parents[2] / "android/app/src/main/baseline-prof.txt"
PROFILE = f"/data/misc/profiles/cur/0/{package}/primary.prof"


def swipes():
    for a, b in ((1900, 600), (1900, 600), (700, 1900), (700, 1900)):
        sh("input", "swipe", "540", str(a), "540", str(b), "200")
        time.sleep(0.5)


sh("rm", "-f", PROFILE)
sh("cmd", "package", "compile", "--reset", package)
for _ in range(3):
    launch(package)
swipes()
for path in (["Body"], ["History"], ["Week"], ["3 months"], ["Last week"], ["Body", "What helps you"], ["Settings"]):
    if path in (["Last week"], ["Settings"]):
        tap("History" if path == ["Last week"] else "Today")
    for step in path:
        if not tap(step):
            sys.exit(f"Could not find {step}")
    swipes()
    if path[-1] in ("Last week", "What helps you", "Settings"):
        sh("input", "keyevent", "4")
        time.sleep(1)
sh("kill", "-SIGUSR1", sh("pidof", package).strip())
time.sleep(3)
apk = sh("pm", "path", package).strip().split(":")[1]
recorded = sh("profman", "--dump-classes-and-methods", f"--profile-file={PROFILE}", f"--apk={apk}", f"--dex-location={apk}")

files = collections.defaultdict(set)
for line in recorded.splitlines():
    found = re.match(r"([HSP]*)L(com/opmax/[\w/$\-]+);", line)
    if found:
        files[re.split(r"\$|_Impl", found[2])[0].replace("ComposableSingletons", "")].update(found[1])
files = {name: flags for name, flags in files.items() if not name.endswith(("/", "/R"))}
if len(files) < 100:
    sys.exit(f"Only {len(files)} files recorded, so nothing was written. Is adb root on?")
rules = [
    "# What runs when the app opens and when you move between the main screens. Android compiles these the first",
    "# night after an install or update, instead of after days of use. Written by Tools/android/baseline_profile.py.",
    "",
    "HSPLkotlinx/coroutines/**->**(**)**",
]
for name in sorted(files):
    rules += [f"H{'S' if 'S' in files[name] else ''}PL{name}**->**(**)**", f"L{name}**;"]
OUT.write_text("\n".join(rules) + "\n")
print(len(files), "files written to", OUT)
