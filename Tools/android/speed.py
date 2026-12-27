#!/usr/bin/env python3
"""speed.py <package> [times]: how much work the app does to open, and on the first scroll.

Waiting for the graphics chip is left out, because an emulator's is slow in ways a phone's isn't. Needs
`adb root`, so an emulator without Google Play. Compare two builds on the same emulator, never one number alone.
"""
import re
import statistics
import subprocess
import sys
import time

from phone import ADB, sh

package = sys.argv[1]
times = int(sys.argv[2]) if len(sys.argv) > 2 else 5
LINE = re.compile(r"\s*(.+?)-(\d+)\s+\(\s*([\d-]+)\).*?\s([\d.]+): (\w+): (.*)")


def trace(action, seconds, tags):
    command = f"atrace -b 65536 -t {seconds} -a {package} {tags} > /data/local/tmp/t.txt & sleep 0.7; {action}; wait; cat /data/local/tmp/t.txt"
    out = subprocess.run([ADB, "shell", command], capture_output=True, text=True, errors="ignore").stdout
    pid = sh("pidof", package).strip()
    return pid, [(float(m[4]) * 1000, m[2], m[6]) for m in map(LINE.match, out.split("\n")) if m]


def opening():
    """From the app starting until it has handed its first picture over and gone to sleep."""
    sh("am", "force-stop", package)
    time.sleep(0.6)
    pid, lines = trace(f"monkey -p {package} -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1", 3, "am view sched")
    start = asleep = None
    for at, thread, what in lines:
        if thread == pid and "|bindApplication" in what:
            start = at
        switch = start and re.search(r"prev_pid=(\d+).*next_pid=(\d+)", what)
        if switch and switch[1] == pid:
            asleep = at
        if switch and switch[2] == pid and asleep and at - asleep > 80:
            return asleep - start
    raise SystemExit("Could not see it open. Is this an emulator with adb root?")


def scrolling():
    """Milliseconds of work in each frame of the first two swipes."""
    pid, lines = trace("input swipe 540 1900 540 600 180; sleep .4; input swipe 540 1900 540 600 180", 2, "view gfx")
    open_blocks, frames = [], []
    for at, thread, what in lines:
        if thread != pid:
            continue
        if what.startswith("B|"):
            open_blocks.append([at, what.split("|", 2)[2], 0])
        elif what.strip().startswith("E") and open_blocks:
            began, name, waited = open_blocks.pop()
            waited = at - began if "postAndWait" in name else waited
            if open_blocks:
                open_blocks[-1][2] += waited
            elif "doFrame" in name:
                frames.append(at - began - waited)
    return frames or [0]


opens, longest, usual = [], [], []
for _ in range(times):
    opens.append(opening())
    time.sleep(1)
    frames = scrolling()
    longest.append(max(frames))
    usual.append(statistics.mean(frames))
print(f"open          {statistics.median(opens):6.0f} ms of work   {[round(x) for x in opens]}")
print(f"first scroll  {statistics.median(usual):6.1f} ms a frame, longest {statistics.median(longest):.1f}   {[round(x, 1) for x in longest]}")
