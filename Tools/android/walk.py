#!/usr/bin/env python3
"""walk.py <package>: opens every screen and says if any of them crash.

Run it on an optimised build after changing a library or proguard-rules.pro. Use a demo build that has been
through setup. English, 1080 wide. walk.py <package> 1/1 "Backup & Sync" opens just the ones named.
"""
import sys

from phone import crash, launch, sh, tap, texts

SETTINGS = ["You", "Goals", "Look", "Units and language", "Your strap", "Notifications", "Alarms", "Your data",
            "Bring in your history", "Extras", "About Opmax", "Advanced"]
MORE = ["What Moves You", "Intelligence", "Explore", "Compare", "Live", "Workouts", "Health", "Vital Signs", "Lab Book",
        "Stress", "Breathe", "Intervals", "Rhythm"]
FOLDED = [["Data", x] for x in ("Your Data, Fused", "Apple Health", "Data Sources", "Backup & Sync")] + \
         [["App", x] for x in ("Devices", "Opmax Limitations", "Automations", "Test Centre", "Power saving")]

PATHS = [["Body"], ["History"], ["Today"], ["History", "Last week"], ["Body", "What helps you"]]
PATHS += [["Settings", x] for x in SETTINGS] + [["Body", "More", x] for x in MORE] + [["Body", "More", *x] for x in FOLDED]

package = sys.argv[1]
if len(sys.argv) > 3:
    PATHS = [p for p in PATHS if p[-1] in sys.argv[3:]]
# "2/3" does the second third, so a slow machine can take it in turns.
part, parts = map(int, (sys.argv[2] if len(sys.argv) > 2 else "1/1").split("/"))
sh("logcat", "-c", "-b", "crash")
crashed, missing = [], []
for path in PATHS[part - 1::parts]:
    launch(package)
    name = " > ".join(path)
    found = all(tap(step) for step in path)
    if not found and len(path) == 4:
        # The group was already open, so tapping its heading closed it. It stays closed, so this time opens it.
        launch(package)
        found = all(tap(step) for step in path)
    log = crash(package)
    print("CRASH  " if log else "ok     " if found else "missing", name, "|", " | ".join(t for t, _ in texts())[:60], flush=True)
    if log:
        crashed.append(name)
        print(log[:3000])
        sh("logcat", "-c", "-b", "crash")
    elif not found:
        missing.append(name)
print(len(PATHS[part - 1::parts]), "screens. Crashed:", crashed or "none", " Not found:", missing or "none")
sys.exit(bool(crashed or missing))
