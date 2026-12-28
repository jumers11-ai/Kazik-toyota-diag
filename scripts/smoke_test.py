"""Install the APK on the running emulator, visit every screen in simulation mode, fail on a crash."""
import os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

PKG = "com.kazik.toyotadiag"
os.makedirs("shots", exist_ok=True)


def adb(*a, check=True):
    return subprocess.run(["adb", *a], check=check, capture_output=True, text=True).stdout


def nodes():
    for _ in range(6):
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False)
        try:
            return list(ET.fromstring(adb("shell", "cat", "/sdcard/ui.xml", check=False)).iter("node"))
        except ET.ParseError:
            time.sleep(1)
    return []


def alive(where):
    log = adb("logcat", "-d", "-b", "crash")
    if PKG in log or not adb("shell", "pidof", PKG, check=False).strip():
        print(log)
        sys.exit(f"CRASH: {where}")


def shot(name):
    time.sleep(1.5)
    alive(name)
    with open(f"shots/{name}.png", "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], check=True, capture_output=True).stdout)
    print("OK", name, flush=True)


def tap(text, last=False, scroll=0):
    for attempt in range(10):
        hits = [n for n in nodes() if text in (n.get("text"), n.get("content-desc"))]
        if hits:
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", hits[-1 if last else 0].get("bounds")))
            adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
            time.sleep(1)
            return
        if scroll:
            adb("shell", "input", "swipe", "540", "1700", "540", "1000", "300")
        time.sleep(1)
    shot("not_found")
    sys.exit(f"Not on screen: {text}")


adb("install", "-g", sys.argv[1])
adb("logcat", "-c")
adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity")
time.sleep(5)
shot("01_polaczenie")
tap("Symulacja", scroll=1)
tap("Uruchom symulację", scroll=1)
time.sleep(6)
shot("02_pulpit")
tap("Moduły", last=True)
shot("03_moduly")
tap("Silnik / ECT")
time.sleep(2)
shot("04_modul")
tap("Błędy", last=True)
tap("Odczytaj kody ze wszystkich modułów")
time.sleep(5)
shot("05_bledy")
tap("Na żywo", last=True)
time.sleep(4)
shot("06_na_zywo")
tap("Menu", last=True)
shot("07_menu")
for i, name in enumerate(["Adaptacje", "Kodowanie", "Testy elementów", "Funkcje serwisowe", "Ustawienia", "O programie"], 8):
    tap(name, last=True, scroll=1)
    shot(f"{i:02d}_{name.split()[0].lower()}")
    tap("Menu", last=True)
