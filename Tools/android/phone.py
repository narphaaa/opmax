"""Drives a phone or emulator over adb for the other scripts here. Reads what is on screen as text."""
import re
import shutil
import subprocess
import time
import os

ADB = shutil.which("adb") or os.path.join(os.environ.get("ANDROID_HOME", ""), "platform-tools", "adb")


def sh(*args):
    return subprocess.run([ADB, "shell", *args], capture_output=True, text=True, errors="ignore").stdout


def texts():
    """Everything readable on screen as (text, bounds)."""
    sh("uiautomator", "dump", "/sdcard/u.xml")
    xml = sh("cat", "/sdcard/u.xml").replace("&amp;", "&")
    nodes = re.finditer(r'text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="([^"]*)"', xml)
    return [(n[1] or n[2], n[3]) for n in nodes if n[1] or n[2]]


def press(bounds):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", bounds))
    sh("input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    time.sleep(1.2)


def tap(label, scrolls=6):
    """Finds the last thing on screen with exactly this label, scrolling down for it, and taps it."""
    for _ in range(scrolls + 1):
        hits = [b for a, b in texts() if a == label]
        if hits:
            press(hits[-1])
            return True
        sh("input", "swipe", "540", "1700", "540", "1000", "250")
        time.sleep(0.5)
    return False


def launch(package, fresh=True):
    """Opens it through whichever icon the theme has switched on."""
    if fresh:
        sh("am", "force-stop", package)
        time.sleep(0.6)
    sh("monkey", "-p", package, "-c", "android.intent.category.LAUNCHER", "1")
    time.sleep(3)


def crash(package):
    log = sh("logcat", "-d", "-b", "crash")
    return log if package in log and "FATAL" in log else ""
