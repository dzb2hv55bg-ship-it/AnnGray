"""One disposable emulator per revision. Refuse to touch existing installations."""
import os
from pathlib import Path
import re
import subprocess
import time
from xml.etree import ElementTree


def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=60, text=True)


def shell(*args):
    return adb("shell", *args)


app = "ru.momento.app"
if os.getenv("GITHUB_ACTIONS") != "true" or shell("getprop", "ro.kernel.qemu").strip() != "1":
    raise RuntimeError("Only isolated CI emulators are allowed")
if app in shell("pm", "list", "packages"):
    raise RuntimeError("Existing installation detected")
# Wait for the first boot broadcasts, package compilation and launcher setup.
time.sleep(40)
shell("wm", "dismiss-keyguard")
adb("install", "profile.apk")
for permission in ["CAMERA", "RECORD_AUDIO"]:
    shell("pm", "grant", app, "android.permission." + permission)
time.sleep(5)
launch = shell("am", "start", "-W", "-a", "android.intent.action.MAIN",
               "-c", "android.intent.category.LAUNCHER", "-n", app + "/.MainActivity")
Path("profile-start.txt").write_text(launch)


def bounds(label):
    for _ in range(10):
        if "dumped" not in shell("uiautomator", "dump", "/data/local/tmp/profile.xml"):
            time.sleep(1)
            continue
        tree = ElementTree.fromstring(shell("cat", "/data/local/tmp/profile.xml"))
        candidates = []
        for node in tree.iter("node"):
            if node.get("package") == app and label in [node.get("text"), node.get("content-desc")]:
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
                candidates.append(((y1+y2)//2, (x1+x2)//2))
        if candidates:
            y, x = max(candidates)
            return str(x), str(y)
        time.sleep(1)
    raise RuntimeError("Missing accessibility label " + label)


def snapshot(name):
    with open(f"profile-{name}.png", "wb") as target:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], check=True, stdout=target)


try:
    for label in ["Согласен", "Продолжить на устройстве"]:
        shell("input", "tap", *bounds(label))
    time.sleep(2)
    snapshot("rooms")
    tabs = [bounds(label) for label in ("Создать", "Мои комнаты", "Поиск", "Профиль", "Комнаты")]
    shell("dumpsys", "gfxinfo", app, "reset")
    for _ in range(3):
        for point in tabs:
            shell("input", "tap", *point)
            time.sleep(.8)
    Path("profile-tabs.txt").write_text(shell("dumpsys", "gfxinfo", app, "framestats"))
    Path("profile-memory.txt").write_text(shell("dumpsys", "meminfo", app))
    shell("input", "tap", *bounds("Записать момент"))
    time.sleep(5)
    snapshot("camera")
    Path("profile-camera.txt").write_text(shell("dumpsys", "meminfo", app))
finally:
    snapshot("end")
    # Only the synthetic QA emulator is in scope. Never collect generic application logs.
    crash = shell("logcat", "-b", "crash", "-d", "-t", "150", "-v", "brief")
    if app in crash:
        Path("profile-crash.txt").write_text(crash)
        raise RuntimeError("Crash during release profile")
