"""
Core logic for the Kazik Toyota Diag Windows desktop app.

This is a Python port of the diagnostic core used by the Android app: the same ELM327
AT handshake, the same OBD-II (SAE J1979) Mode 01/03/04 handling, Toyota CAN ECU
addresses, the vehicle index (model/generation/engine) and a built-in simulator so the
whole app can be exercised without a real car or adapter.

It deliberately does NOT implement any OEM SecurityAccess seed/key bypass — writes that a
real ECU gates behind dealer authorisation are not performed here either.
"""
from __future__ import annotations

import json
import math
import os
import random
import sqlite3
import sys
import threading
import time
from dataclasses import dataclass, field
from typing import Callable, Optional


# --------------------------------------------------------------------------------------
# Resource resolution (works both from source and from a PyInstaller one-file bundle)
# --------------------------------------------------------------------------------------
def resource_path(name: str) -> str:
    base = getattr(sys, "_MEIPASS", os.path.dirname(os.path.abspath(__file__)))
    return os.path.join(base, name)


def external_path(name: str) -> str:
    """Path next to the .exe (for the optional large catalog.sqlite the user drops in)."""
    base = os.path.dirname(sys.executable) if getattr(sys, "frozen", False) else os.path.dirname(os.path.abspath(__file__))
    return os.path.join(base, name)


# --------------------------------------------------------------------------------------
# OBD-II Mode 01 PID table (ported from ObdPid.kt)
# --------------------------------------------------------------------------------------
@dataclass(frozen=True)
class PidDef:
    pid: int
    label: str
    unit: str
    nbytes: int
    decode: Callable[[list[int]], float]


MODE01: dict[int, PidDef] = {d.pid: d for d in [
    PidDef(0x04, "Obciążenie silnika", "%", 1, lambda b: 100.0 / 255 * b[0]),
    PidDef(0x05, "Temp. płynu chłodzącego", "°C", 1, lambda b: b[0] - 40.0),
    PidDef(0x06, "Korekta paliwa krótka B1", "%", 1, lambda b: (b[0] - 128) * 100.0 / 128),
    PidDef(0x07, "Korekta paliwa długa B1", "%", 1, lambda b: (b[0] - 128) * 100.0 / 128),
    PidDef(0x08, "Korekta paliwa krótka B2", "%", 1, lambda b: (b[0] - 128) * 100.0 / 128),
    PidDef(0x09, "Korekta paliwa długa B2", "%", 1, lambda b: (b[0] - 128) * 100.0 / 128),
    PidDef(0x0A, "Ciśnienie paliwa", "kPa", 1, lambda b: b[0] * 3.0),
    PidDef(0x0B, "Ciśnienie w kolektorze", "kPa", 1, lambda b: float(b[0])),
    PidDef(0x0C, "Obroty silnika", "obr/min", 2, lambda b: (b[0] * 256 + b[1]) / 4.0),
    PidDef(0x0D, "Prędkość pojazdu", "km/h", 1, lambda b: float(b[0])),
    PidDef(0x0E, "Wyprzedzenie zapłonu", "° PZ", 1, lambda b: (b[0] - 128) / 2.0),
    PidDef(0x0F, "Temp. powietrza dolotu", "°C", 1, lambda b: b[0] - 40.0),
    PidDef(0x10, "Przepływ powietrza MAF", "g/s", 2, lambda b: (b[0] * 256 + b[1]) / 100.0),
    PidDef(0x11, "Położenie przepustnicy", "%", 1, lambda b: 100.0 / 255 * b[0]),
    PidDef(0x1F, "Czas od startu silnika", "s", 2, lambda b: b[0] * 256.0 + b[1]),
    PidDef(0x21, "Dystans z lampką MIL", "km", 2, lambda b: b[0] * 256.0 + b[1]),
    PidDef(0x2F, "Poziom paliwa", "%", 1, lambda b: 100.0 / 255 * b[0]),
    PidDef(0x33, "Ciśnienie atmosferyczne", "kPa", 1, lambda b: float(b[0])),
    PidDef(0x42, "Napięcie sterownika", "V", 2, lambda b: (b[0] * 256 + b[1]) / 1000.0),
    PidDef(0x43, "Obciążenie absolutne", "%", 2, lambda b: (b[0] * 256 + b[1]) * 100.0 / 255),
    PidDef(0x44, "Współczynnik ekwiwalencji", "λ", 2, lambda b: (b[0] * 256 + b[1]) * 2.0 / 65535),
    PidDef(0x46, "Temp. otoczenia", "°C", 1, lambda b: b[0] - 40.0),
    PidDef(0x5C, "Temp. oleju silnika", "°C", 1, lambda b: b[0] - 40.0),
    PidDef(0x5E, "Zużycie paliwa", "L/h", 2, lambda b: (b[0] * 256 + b[1]) / 20.0),
]}

CORE_FAST_PIDS = [0x0C, 0x0D, 0x05, 0x11, 0x04, 0x42]
FULL_PIDS = sorted(MODE01.keys())


# --------------------------------------------------------------------------------------
# Toyota CAN ECUs
# --------------------------------------------------------------------------------------
@dataclass(frozen=True)
class Ecu:
    tx: int
    name: str


ECUS: list[Ecu] = [
    Ecu(0x7E0, "Silnik / ECT"),
    Ecu(0x7E1, "Automatyczna skrzynia biegów"),
    Ecu(0x7E2, "Sterowanie hybrydą"),
    Ecu(0x7C0, "Zestaw wskaźników"),
    Ecu(0x7C4, "Klimatyzacja"),
    Ecu(0x750, "Nadwozie / brama CAN"),
    Ecu(0x7B0, "ABS / VSC / TRC"),
    Ecu(0x7B1, "Elektryczne wspomaganie kierownicy"),
    Ecu(0x7B3, "Poduszki powietrzne SRS"),
]


# --------------------------------------------------------------------------------------
# Vehicle index (ported from ToyotaVehicleIndex.kt)
# --------------------------------------------------------------------------------------
@dataclass(frozen=True)
class Generation:
    model: str
    name: str
    span: str
    protocol: str
    engines: list[tuple[str, str]]  # (code, display)


GENERATIONS: list[Generation] = [
    Generation("Corolla", "E120 (9. generacja)", "2001–2007", "ISO 9141-2", [
        ("1ZZ-FE", "1ZZ-FE 1.8L VVT-i"), ("4ZZ-FE", "4ZZ-FE 1.4L VVT-i"),
        ("3ZZ-FE", "3ZZ-FE 1.6L VVT-i"), ("2ZZ-GE", "2ZZ-GE 1.8L VVTL-i"),
        ("1ND-TV", "1ND-TV 1.4L D-4D (diesel)"), ("1CD-FTV", "1CD-FTV 2.0L D-4D (diesel)")]),
    Generation("Corolla", "E210 (12. generacja)", "2018–2026", "ISO 15765 (CAN)", [
        ("M20A-FKS", "M20A-FKS 2.0L Dynamic Force"), ("2ZR-FAE", "2ZR-FAE 1.8L Valvematic"),
        ("2ZR-FXE", "2ZR-FXE 1.8L Hybrid"), ("M15A-FXE", "M15A-FXE 1.5L Hybrid"),
        ("M20A-FXS", "M20A-FXS 2.0L Hybrid")]),
    Generation("Auris", "E150 (1. generacja)", "2006–2012", "ISO 15765 (CAN)", [
        ("1ZR-FE", "1ZR-FE 1.6L Valvematic"), ("4ZZ-FE", "4ZZ-FE 1.4L VVT-i"),
        ("2ZR-FE", "2ZR-FE 1.8L VVT-i"), ("1ND-TV", "1ND-TV 1.4L D-4D (diesel)"),
        ("2AD-FTV", "2AD-FTV/2AD-FHV 2.0L D-4D (diesel)")]),
    Generation("Auris", "E180 (2. generacja)", "2012–2018", "ISO 15765 (CAN)", [
        ("1NR-FE", "1NR-FE 1.33L Dual VVT-i"), ("1ZR-FAE", "1ZR-FAE 1.6L Valvematic"),
        ("2ZR-FAE", "2ZR-FAE 1.8L Valvematic"), ("2ZR-FXE", "2ZR-FXE 1.8L Hybrid"),
        ("1ND-TV", "1ND-TV 1.4L D-4D (diesel)"), ("2WW", "1.6L D-4D-F (diesel)")]),
    Generation("Yaris", "XP10 (1. generacja)", "1999–2005", "ISO 9141-2", [
        ("1SZ-FE", "1SZ-FE 1.0L VVT-i"), ("2NZ-FE", "2NZ-FE 1.3L VVT-i"),
        ("1NZ-FE", "1NZ-FE 1.5L VVT-i"), ("1ND-TV", "1ND-TV 1.4L D-4D (diesel)")]),
    Generation("Yaris", "XP90 (2. generacja)", "2005–2011", "ISO 15765 (CAN)", [
        ("1KR-FE", "1KR-FE 1.0L"), ("1NZ-FE", "1NZ-FE 1.5L VVT-i"),
        ("2SZ-FE", "2SZ-FE 1.3L VVT-i"), ("1ND-TV", "1ND-TV 1.4L D-4D (diesel)")]),
    Generation("Yaris", "XP130 (3. generacja)", "2011–2020", "ISO 15765 (CAN)", [
        ("1KR-FE", "1KR-FE 1.0L"), ("1NR-FE", "1NR-FE 1.33L Dual VVT-i"),
        ("1NZ-FXE", "1NZ-FXE 1.5L Hybrid"), ("1ND-TV", "1ND-TV 1.4L D-4D (diesel)")]),
    Generation("Yaris", "XP210 (4. generacja)", "2020–2026", "ISO 15765 (CAN)", [
        ("M15A-FKS", "M15A-FKS 1.5L Dynamic Force"), ("M15A-FXE", "M15A-FXE 1.5L Hybrid")]),
    Generation("Aygo", "AB10/AB40", "2005–2021", "ISO 15765 (CAN)", [("1KR-FE", "1KR-FE 1.0L")]),
    Generation("Prius", "XW20 (2. generacja)", "2003–2009", "ISO 15765 (CAN)", [("1NZ-FXE", "1NZ-FXE 1.5L Hybrid")]),
    Generation("Prius", "XW30 (3. generacja)", "2009–2015", "ISO 15765 (CAN)", [("2ZR-FXE", "2ZR-FXE 1.8L Hybrid")]),
    Generation("Prius", "XW50 (4. generacja)", "2015–2022", "ISO 15765 (CAN)", [("2ZR-FXE", "2ZR-FXE 1.8L Hybrid")]),
    Generation("RAV4", "XA30/XA40/XA50", "2005–2026", "ISO 15765 (CAN)", [
        ("2AZ-FE", "2AZ-FE 2.4L"), ("2GR-FE", "2GR-FE 3.5L V6"), ("2AR-FE", "2AR-FE 2.5L"),
        ("A25A-FXS", "A25A-FXS 2.5L Hybrid"), ("2ZR-FAE", "2ZR-FAE 2.0L Valvematic"),
        ("2AD-FTV", "2AD-FTV/1AD-FTV D-4D (diesel)")]),
    Generation("Avensis", "T250", "2003–2008 (lifting 2006+)", "ISO 9141-2", [
        ("3ZZ-FE", "1.6 VVT-i (3ZZ-FE) – 110 KM"),
        ("1ZZ-FE", "1.8 VVT-i (1ZZ-FE / po liftingu 2ZR-FE) – 129 KM"),
        ("1AZ-FSE", "2.0 VVT-i (1AZ-FSE lub 3S-FSE/AZ) – 145–147 KM"),
        ("2AZ-FSE", "2.4 VVT-i (2AZ-FSE) – 163 KM"),
        ("1CD-FTV", "2.0 D-4D (1CD-FTV / po liftingu 1AD-FTV) – 116 KM (diesel)"),
        ("2AD-FTV", "2.2 D-4D (2AD-FTV / 2AD-FHV) – 150–177 KM (diesel)")]),
    Generation("Avensis", "T270", "2009–2018", "ISO 15765 (CAN)", [
        ("1ZR-FE", "1ZR-FE 1.6L"), ("1AD-FTV", "1AD-FTV/2AD-FTV 2.0/2.2L D-4D (diesel)"),
        ("2AR-FE", "2AR-FE 2.0L")]),
    Generation("C-HR", "AX10 (1. generacja)", "2016–2023", "ISO 15765 (CAN)", [
        ("8NR-FTS", "8NR-FTS 1.2L Turbo"), ("2ZR-FXE", "2ZR-FXE 1.8L Hybrid"),
        ("M20A-FXS", "M20A-FXS 2.0L Hybrid")]),
    Generation("Hilux", "AN120 / N70", "2005–2026", "ISO 15765 (CAN)", [
        ("1KD-FTV", "1KD-FTV 3.0L D-4D (diesel)"), ("2KD-FTV", "2KD-FTV 2.5L D-4D (diesel)"),
        ("1GD-FTV", "1GD-FTV 2.8L D-4D (diesel)"), ("2GD-FTV", "2GD-FTV 2.4L D-4D (diesel)")]),
]


def models() -> list[str]:
    return sorted({g.model for g in GENERATIONS})


def generations_for(model: str) -> list[Generation]:
    return [g for g in GENERATIONS if g.model == model]


# --------------------------------------------------------------------------------------
# DTC database
# --------------------------------------------------------------------------------------
def load_dtc_db() -> dict[str, dict]:
    db: dict[str, dict] = {}
    for fname in ("dtc_database.json", "generic_dtc_database.json"):
        try:
            with open(resource_path(fname), "r", encoding="utf-8") as f:
                data = json.load(f)
                for k, v in data.items():
                    db.setdefault(k, v)
        except Exception:
            pass
    return db


def describe_dtc(code: str, db: dict[str, dict]) -> str:
    entry = db.get(code)
    if not entry:
        return "Nieznany kod — sprawdź w dokumentacji serwisowej."
    return entry.get("pl") or entry.get("desc") or ""


# --------------------------------------------------------------------------------------
# Transports
# --------------------------------------------------------------------------------------
class Transport:
    def write_line(self, cmd: str) -> None: ...
    def read_reply(self, timeout: float = 2.0) -> str: ...
    def close(self) -> None: ...


class SerialTransport(Transport):
    """ELM327 over a COM port (Bluetooth SPP, USB-serial 'Mini VCI'-style, etc.)."""

    def __init__(self, port: str, baud: int = 38400):
        import serial  # pyserial, imported lazily so the simulator works without it
        self.ser = serial.Serial(port, baud, timeout=0.2)

    def write_line(self, cmd: str) -> None:
        self.ser.reset_input_buffer()
        self.ser.write((cmd + "\r").encode("ascii"))

    def read_reply(self, timeout: float = 2.0) -> str:
        buf = bytearray()
        end = time.time() + timeout
        while time.time() < end:
            chunk = self.ser.read(64)
            if chunk:
                buf.extend(chunk)
                if b">" in buf:
                    break
        return buf.decode("ascii", "ignore").replace(">", "").strip()

    def close(self) -> None:
        try:
            self.ser.close()
        except Exception:
            pass


class SimulatedTransport(Transport):
    """A believable ELM327 + Toyota ECU simulator (port of SimulatedTransport.kt)."""

    def __init__(self):
        self.t0 = time.time()
        self.confirmed = ["P0171", "P0420", "C1551", "P0135"]
        self.pending = ["P0300"]
        self.permanent = ["P0171"]
        self.dids: dict[int, list[int]] = {0xF190: [ord(c) for c in "YV1DEMO0000000000"]}
        self.speed = 0.0
        self.throttle = 0.0
        self.coolant = 22.0

    def write_line(self, cmd: str) -> None:
        self._last = cmd.replace(" ", "").upper()

    def read_reply(self, timeout: float = 2.0) -> str:
        cmd = getattr(self, "_last", "")
        if cmd.startswith("AT"):
            return "OK" if not cmd.startswith("ATZ") else "ELM327 v1.5"
        if cmd.startswith("0100") or cmd == "0100":
            return "41 00 BE 1F B8 13"
        if cmd.startswith("03"):
            return self._dtc_frame(0x43, self.confirmed)
        if cmd.startswith("07"):
            return self._dtc_frame(0x47, self.pending)
        if cmd.startswith("0A"):
            return self._dtc_frame(0x4A, self.permanent)
        if cmd.startswith("04") or cmd.startswith("14"):
            self.confirmed, self.pending, self.permanent = [], [], []
            return "44"
        if cmd.startswith("01"):
            return self._mode01(cmd[2:])
        if cmd.startswith("3E"):
            return "7E 03 7E 00"
        if cmd.startswith("22"):
            did = int(cmd[2:6], 16) if len(cmd) >= 6 else 0
            val = self.dids.setdefault(did, [0, 0, 0, 0])
            return "62 %04X " % did + " ".join("%02X" % b for b in val)
        return "NO DATA"

    def _mode01(self, rest: str) -> str:
        try:
            pid = int(rest[:2], 16)
        except ValueError:
            return "NO DATA"
        t = time.time() - self.t0
        cyc = (t % 70.0) / 70.0
        tgt = 0.0 if cyc < 0.15 else (cyc - 0.15) / 0.20 * 90 if cyc < 0.35 else \
            90 + 10 * math.sin(t) if cyc < 0.65 else 90 * (1 - (cyc - 0.65) / 0.20) if cyc < 0.85 else 0.0
        self.speed = self.speed * 0.9 + max(0.0, min(180.0, tgt)) * 0.1
        self.throttle = self.throttle * 0.8 + (min(100.0, self.speed * 0.9 + 10)) * 0.2
        self.coolant = min(92.0, self.coolant + 0.05 * (90 - self.coolant))
        rpm = 820 + self.speed * 28 + self.throttle * 6 + 15 * math.sin(t * 2)
        data = self._pid_bytes(pid, rpm, t)
        if data is None:
            return "NO DATA"
        return "41 %02X " % pid + " ".join("%02X" % b for b in data)

    def _pid_bytes(self, pid: int, rpm: float, t: float) -> Optional[list[int]]:
        clip = lambda v: max(0, min(255, int(v)))
        if pid == 0x00:
            return [0xBE, 0x1F, 0xB8, 0x13]
        if pid == 0x04:
            return [clip((15 + self.throttle * 0.7) * 255 / 100)]
        if pid == 0x05:
            return [clip(self.coolant + 40)]
        if pid == 0x0C:
            v = clip(rpm * 4) if rpm * 4 < 65535 else 65535
            v = int(max(0, min(65535, rpm * 4)))
            return [(v >> 8) & 0xFF, v & 0xFF]
        if pid == 0x0D:
            return [clip(self.speed)]
        if pid == 0x0E:
            return [clip(128 + (10 - self.speed * 0.02) * 2)]
        if pid == 0x0F:
            return [clip(self.coolant + 40 - 15)]
        if pid == 0x11:
            return [clip(self.throttle * 255 / 100)]
        if pid == 0x42:
            mv = 14160 + random.randint(-80, 80)
            return [(mv >> 8) & 0xFF, mv & 0xFF]
        if pid in (0x06, 0x07, 0x08, 0x09):
            return [clip(128 + 2 * math.sin(t / 5) * 128 / 100)]
        if pid == 0x0A:
            return [45]
        if pid == 0x0B:
            return [clip(25 + self.throttle * 0.5)]
        if pid == 0x10:
            v = int(max(0, min(65535, (2 + self.throttle * 0.25) * 100)))
            return [(v >> 8) & 0xFF, v & 0xFF]
        if pid == 0x1F:
            s = int(t)
            return [(s >> 8) & 0xFF, s & 0xFF]
        if pid == 0x2F:
            return [180]
        if pid == 0x33:
            return [101]
        if pid == 0x46:
            return [58]
        if pid == 0x5C:
            return [clip(self.coolant + 40 + 5)]
        if pid in (0x43, 0x44, 0x5E, 0x21):
            return [0x00, 0x20]
        return None

    def _dtc_frame(self, sid: int, codes: list[int | str]) -> str:
        out = ["%02X" % sid, "%02X" % len(codes)]
        for c in codes:
            out.append(self._encode_dtc(c))
        return " ".join(out)

    @staticmethod
    def _encode_dtc(code: str) -> str:
        letter = {"P": 0, "C": 1, "B": 2, "U": 3}[code[0]]
        a = (letter << 6) | (int(code[1]) << 4) | int(code[2], 16)
        b = (int(code[3], 16) << 4) | int(code[4], 16)
        return "%02X %02X" % (a, b)

    def close(self) -> None:
        pass


# --------------------------------------------------------------------------------------
# Diagnostic client
# --------------------------------------------------------------------------------------
def _hexbytes(reply: str) -> list[int]:
    out = []
    for tok in reply.replace("\r", " ").replace("\n", " ").split():
        try:
            out.append(int(tok, 16))
        except ValueError:
            pass
    return out


def decode_dtc_bytes(data: list[int]) -> list[str]:
    letters = "PCBU"
    codes = []
    for i in range(0, len(data) - 1, 2):
        a, b = data[i], data[i + 1]
        if a == 0 and b == 0:
            continue
        codes.append("%s%d%d%02X" % (letters[(a >> 6) & 3], (a >> 4) & 3, a & 0x0F, b))
    return codes


class Client:
    def __init__(self, transport: Transport, log: Callable[[str], None] = lambda s: None):
        self.t = transport
        self.log = log
        self.lock = threading.Lock()

    def cmd(self, c: str, timeout: float = 2.0) -> str:
        with self.lock:
            self.t.write_line(c)
            r = self.t.read_reply(timeout)
            self.log(f">{c}  ->  {r}")
            return r

    def init_elm(self) -> None:
        for c in ("ATZ", "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0"):
            self.cmd(c)
            time.sleep(0.1)

    def scan_modules(self) -> list[Ecu]:
        found = []
        for ecu in ECUS:
            self.cmd("ATSH%03X" % ecu.tx)
            r = self.cmd("3E00", timeout=1.0)
            if any(x in r.upper() for x in ("7E", "7F", "C0", "F0")) and "NO DATA" not in r.upper() and "ERROR" not in r.upper():
                found.append(ecu)
        # Always include the engine via standard OBD if nothing answered enhanced addressing.
        if not found:
            self.cmd("ATSH7E0")
            if "41" in self.cmd("0100", timeout=1.0):
                found.append(ECUS[0])
        return found

    def read_dtcs(self) -> dict[str, list[str]]:
        self.cmd("ATSH7E0")
        return {
            "confirmed": decode_dtc_bytes(_hexbytes(self.cmd("03"))[2:]),
            "pending": decode_dtc_bytes(_hexbytes(self.cmd("07"))[2:]),
            "permanent": decode_dtc_bytes(_hexbytes(self.cmd("0A"))[2:]),
        }

    def clear_dtcs(self) -> bool:
        return "44" in self.cmd("04").replace(" ", "")

    def read_pid(self, pid: int) -> Optional[tuple[str, float, str]]:
        d = MODE01.get(pid)
        if not d:
            return None
        data = _hexbytes(self.cmd("01%02X" % pid))
        # strip "41 PID" header
        if len(data) >= 2 and data[0] == 0x41:
            payload = data[2:]
        else:
            payload = data
        if len(payload) < d.nbytes:
            return None
        return d.label, d.decode(payload), d.unit

    def close(self) -> None:
        self.t.close()


# --------------------------------------------------------------------------------------
# Catalog (optional – only if catalog.sqlite is present next to the .exe)
# --------------------------------------------------------------------------------------
def catalog_adaptations(limit: int = 200) -> list[str]:
    path = external_path("catalog.sqlite")
    if not os.path.exists(path):
        path = resource_path("catalog.sqlite")
    if not os.path.exists(path):
        return []
    try:
        con = sqlite3.connect(path)
        cur = con.cursor()
        tables = [r[0] for r in cur.execute("SELECT name FROM sqlite_master WHERE type='table'")]
        out = []
        for t in tables:
            if "custom" in t.lower() or "adaptation" in t.lower() or "setting" in t.lower():
                try:
                    cols = [c[1] for c in cur.execute(f"PRAGMA table_info({t})")]
                    namecol = next((c for c in cols if "name" in c.lower() or "title" in c.lower() or "label" in c.lower()), cols[0])
                    for (v,) in cur.execute(f"SELECT {namecol} FROM {t} LIMIT {limit}"):
                        if v:
                            out.append(str(v))
                except Exception:
                    pass
        con.close()
        return out[:limit]
    except Exception:
        return []


def catalog_present() -> bool:
    return os.path.exists(external_path("catalog.sqlite")) or os.path.exists(resource_path("catalog.sqlite"))
