"""
Kazik Toyota Diag — Windows desktop app.

Modern dark UI (customtkinter) mirroring the Android app: a left navigation rail, a
connection header, and panels for Modules, DTCs, Live data (+ CSV log), Adaptations and a
raw console. Works fully in Simulation mode with no hardware, or over a COM-port ELM327.
"""
from __future__ import annotations

import csv
import datetime as dt
import os
import threading
import time

import customtkinter as ctk

import toyota_core as core

RED = "#EB0A1E"
RED_DK = "#B00815"
OK = "#2BD576"
BLUE = "#3B9BFF"
CARD = "#15181D"
BG = "#0A0B0D"
TXT2 = "#99A2AD"

ctk.set_appearance_mode("dark")
ctk.set_default_color_theme("dark-blue")


class App(ctk.CTk):
    def __init__(self):
        super().__init__()
        self.title("Kazik Toyota Diag")
        self.geometry("1040x700")
        self.configure(fg_color=BG)

        self.client: core.Client | None = None
        self.connected = False
        self.simulated = False
        self.device_name = "—"
        self.protocol = "—"
        self.found_modules: list[core.Ecu] = []
        self.dtc_db = core.load_dtc_db()
        self.selected_pids = list(core.CORE_FAST_PIDS)
        self.polling = False
        self.csv_rows: list[list] = []
        self.logging_csv = False

        self._build_layout()
        self.show_panel("connect")

    # ---------------------------------------------------------------- layout
    def _build_layout(self):
        self.grid_columnconfigure(1, weight=1)
        self.grid_rowconfigure(1, weight=1)

        # Header
        header = ctk.CTkFrame(self, fg_color=CARD, corner_radius=0, height=64)
        header.grid(row=0, column=0, columnspan=2, sticky="ew")
        header.grid_columnconfigure(1, weight=1)
        ctk.CTkLabel(header, text="  🔧  Kazik ", font=("Segoe UI", 20, "bold"), text_color="white").grid(row=0, column=0, padx=(10, 0), pady=14, sticky="w")
        ctk.CTkLabel(header, text="Toyota diag", font=("Segoe UI", 20, "bold"), text_color=RED).grid(row=0, column=0, padx=(96, 0), pady=14, sticky="w")
        self.status_lbl = ctk.CTkLabel(header, text="● Rozłączony", font=("Segoe UI", 13, "bold"), text_color="#FF4D5E")
        self.status_lbl.grid(row=0, column=2, padx=16)

        # Sidebar nav
        self.sidebar = ctk.CTkFrame(self, fg_color=CARD, corner_radius=0, width=210)
        self.sidebar.grid(row=1, column=0, sticky="nsw")
        self.sidebar.grid_propagate(False)
        self.nav_buttons = {}
        items = [
            ("connect", "🔌  Połączenie"),
            ("modules", "🧩  Moduły"),
            ("dtc", "⚠  Kody błędów"),
            ("live", "📈  Parametry na żywo"),
            ("adapt", "🎚  Adaptacje"),
            ("console", "⌨  Konsola"),
            ("about", "ℹ  O programie"),
        ]
        for i, (key, label) in enumerate(items):
            b = ctk.CTkButton(self.sidebar, text=label, anchor="w", height=44, corner_radius=10,
                              fg_color="transparent", hover_color=RED_DK, text_color="#E7EAEE",
                              font=("Segoe UI", 14), command=lambda k=key: self.show_panel(k))
            b.grid(row=i, column=0, padx=10, pady=4, sticky="ew")
            self.nav_buttons[key] = b

        # Content
        self.content = ctk.CTkFrame(self, fg_color=BG, corner_radius=0)
        self.content.grid(row=1, column=1, sticky="nsew", padx=16, pady=16)
        self.content.grid_columnconfigure(0, weight=1)
        self.content.grid_rowconfigure(0, weight=1)

        self.panels = {}
        for key, builder in [
            ("connect", self._panel_connect), ("modules", self._panel_modules),
            ("dtc", self._panel_dtc), ("live", self._panel_live),
            ("adapt", self._panel_adapt), ("console", self._panel_console),
            ("about", self._panel_about),
        ]:
            f = ctk.CTkFrame(self.content, fg_color="transparent")
            f.grid(row=0, column=0, sticky="nsew")
            builder(f)
            self.panels[key] = f

    def show_panel(self, key: str):
        for k, b in self.nav_buttons.items():
            b.configure(fg_color=RED if k == key else "transparent")
        self.panels[key].tkraise()
        if key == "adapt":
            self._refresh_adapt()

    def set_status(self):
        if not self.connected:
            self.status_lbl.configure(text="● Rozłączony", text_color="#FF4D5E")
        elif self.simulated:
            self.status_lbl.configure(text="● Symulacja", text_color=BLUE)
        else:
            self.status_lbl.configure(text="● Połączony", text_color=OK)

    # ---------------------------------------------------------------- panels
    def _title(self, parent, text):
        ctk.CTkLabel(parent, text=text, font=("Segoe UI", 22, "bold"), text_color="white").pack(anchor="w", pady=(0, 12))

    def _panel_connect(self, p):
        self._title(p, "Połączenie")
        row = ctk.CTkFrame(p, fg_color=CARD, corner_radius=16)
        row.pack(fill="x", pady=6)
        ctk.CTkLabel(row, text="Pojazd", font=("Segoe UI", 15, "bold")).pack(anchor="w", padx=16, pady=(14, 4))
        sel = ctk.CTkFrame(row, fg_color="transparent")
        sel.pack(fill="x", padx=16, pady=(0, 14))
        self.model_var = ctk.StringVar(value=core.models()[0])
        self.gen_var = ctk.StringVar()
        self.eng_var = ctk.StringVar()
        self.model_menu = ctk.CTkOptionMenu(sel, variable=self.model_var, values=core.models(), command=lambda _: self._on_model(), fg_color=RED, button_color=RED_DK)
        self.model_menu.grid(row=0, column=0, padx=4, pady=4)
        self.gen_menu = ctk.CTkOptionMenu(sel, variable=self.gen_var, values=[""], command=lambda _: self._on_gen(), fg_color="#2A2F37", button_color="#2A2F37")
        self.gen_menu.grid(row=0, column=1, padx=4, pady=4)
        self.eng_menu = ctk.CTkOptionMenu(sel, variable=self.eng_var, values=[""], fg_color="#2A2F37", button_color="#2A2F37")
        self.eng_menu.grid(row=0, column=2, padx=4, pady=4)
        self._on_model()

        conn = ctk.CTkFrame(p, fg_color=CARD, corner_radius=16)
        conn.pack(fill="x", pady=6)
        ctk.CTkLabel(conn, text="Interfejs", font=("Segoe UI", 15, "bold")).pack(anchor="w", padx=16, pady=(14, 4))
        cr = ctk.CTkFrame(conn, fg_color="transparent")
        cr.pack(fill="x", padx=16, pady=(0, 14))
        ctk.CTkLabel(cr, text="Port COM:").grid(row=0, column=0, padx=(0, 6))
        self.port_var = ctk.StringVar(value=self._first_port())
        self.port_menu = ctk.CTkOptionMenu(cr, variable=self.port_var, values=self._ports() or ["(brak)"])
        self.port_menu.grid(row=0, column=1, padx=4)
        ctk.CTkButton(cr, text="Połącz (ELM327)", fg_color=RED, hover_color=RED_DK, command=self._connect_serial).grid(row=0, column=2, padx=8)
        ctk.CTkButton(cr, text="Uruchom symulację", fg_color=BLUE, hover_color="#2d79c9", command=self._connect_sim).grid(row=0, column=3, padx=4)
        ctk.CTkButton(cr, text="Rozłącz", fg_color="#2A2F37", command=self._disconnect).grid(row=0, column=4, padx=4)

        self.conn_info = ctk.CTkLabel(p, text="", justify="left", text_color=TXT2)
        self.conn_info.pack(anchor="w", pady=10)

    def _panel_modules(self, p):
        self._title(p, "Moduły")
        bar = ctk.CTkFrame(p, fg_color="transparent")
        bar.pack(fill="x")
        ctk.CTkButton(bar, text="Skanuj moduły", fg_color=RED, hover_color=RED_DK, command=self._scan_modules).pack(side="left")
        self.modules_box = ctk.CTkScrollableFrame(p, fg_color="transparent")
        self.modules_box.pack(fill="both", expand=True, pady=10)

    def _panel_dtc(self, p):
        self._title(p, "Kody błędów")
        bar = ctk.CTkFrame(p, fg_color="transparent")
        bar.pack(fill="x")
        ctk.CTkButton(bar, text="Odczytaj kody", fg_color=RED, hover_color=RED_DK, command=self._read_dtc).pack(side="left", padx=(0, 8))
        ctk.CTkButton(bar, text="Kasuj kody", fg_color="#2A2F37", command=self._clear_dtc).pack(side="left")
        self.dtc_box = ctk.CTkScrollableFrame(p, fg_color="transparent")
        self.dtc_box.pack(fill="both", expand=True, pady=10)

    def _panel_live(self, p):
        self._title(p, "Parametry na żywo")
        bar = ctk.CTkFrame(p, fg_color="transparent")
        bar.pack(fill="x")
        ctk.CTkButton(bar, text="Start", fg_color=OK, text_color="black", command=self._start_poll).pack(side="left", padx=(0, 8))
        ctk.CTkButton(bar, text="Stop", fg_color="#2A2F37", command=self._stop_poll).pack(side="left", padx=(0, 8))
        ctk.CTkButton(bar, text="Wybierz parametry", fg_color="#2A2F37", command=self._pick_pids).pack(side="left", padx=(0, 8))
        self.csv_btn = ctk.CTkButton(bar, text="● Nagrywaj CSV", fg_color=RED, hover_color=RED_DK, command=self._toggle_csv)
        self.csv_btn.pack(side="left")
        self.live_box = ctk.CTkScrollableFrame(p, fg_color="transparent")
        self.live_box.pack(fill="both", expand=True, pady=10)
        self.live_labels: dict[int, ctk.CTkLabel] = {}
        self._rebuild_live_rows()

    def _panel_adapt(self, p):
        self._title(p, "Adaptacje / kalibracje")
        self.adapt_note = ctk.CTkLabel(p, text="", justify="left", text_color=TXT2, wraplength=720)
        self.adapt_note.pack(anchor="w")
        self.adapt_box = ctk.CTkScrollableFrame(p, fg_color="transparent")
        self.adapt_box.pack(fill="both", expand=True, pady=10)

    def _panel_console(self, p):
        self._title(p, "Konsola")
        self.console = ctk.CTkTextbox(p, fg_color="#0E1013", font=("Consolas", 12))
        self.console.pack(fill="both", expand=True)
        entry_bar = ctk.CTkFrame(p, fg_color="transparent")
        entry_bar.pack(fill="x", pady=(8, 0))
        self.cmd_entry = ctk.CTkEntry(entry_bar, placeholder_text="Wpisz komendę AT/OBD, np. 0100")
        self.cmd_entry.pack(side="left", fill="x", expand=True, padx=(0, 8))
        ctk.CTkButton(entry_bar, text="Wyślij", fg_color=RED, hover_color=RED_DK, command=self._send_console).pack(side="left")

    def _panel_about(self, p):
        self._title(p, "O programie")
        txt = ("Kazik Toyota Diag — wersja na Windows.\n\n"
               "Aplikacja wysyła komendy diagnostyczne bezpośrednio do sterowników pojazdu "
               "(ELM327 / OBD-II). Używaj na własną odpowiedzialność, tylko w zaparkowanym samochodzie.\n\n"
               "Tryb symulacji pozwala przetestować wszystkie funkcje bez adaptera i auta.\n\n"
               "Katalog fabryczny (catalog.sqlite): jeśli umieścisz ten plik obok programu, "
               "zakładka Adaptacje pokaże pozycje z katalogu.\n\n"
               "Nie zawiera obejścia Security Access ECU.")
        ctk.CTkLabel(p, text=txt, justify="left", text_color=TXT2, wraplength=740, font=("Segoe UI", 14)).pack(anchor="w")

    # ---------------------------------------------------------------- vehicle picker
    def _on_model(self):
        gens = core.generations_for(self.model_var.get())
        names = [g.name for g in gens]
        self.gen_menu.configure(values=names)
        self.gen_var.set(names[0] if names else "")
        self._on_gen()

    def _on_gen(self):
        gens = core.generations_for(self.model_var.get())
        gen = next((g for g in gens if g.name == self.gen_var.get()), gens[0] if gens else None)
        if not gen:
            return
        engs = [e[1] for e in gen.engines]
        self.eng_menu.configure(values=engs)
        self.eng_var.set(engs[0] if engs else "")
        self.protocol = gen.protocol

    # ---------------------------------------------------------------- connection
    def _ports(self):
        try:
            from serial.tools import list_ports
            return [p.device for p in list_ports.comports()]
        except Exception:
            return []

    def _first_port(self):
        ports = self._ports()
        return ports[0] if ports else "(brak)"

    def log(self, s: str):
        try:
            self.console.insert("end", s + "\n")
            self.console.see("end")
        except Exception:
            pass

    def _connect_serial(self):
        port = self.port_var.get()
        if port in ("", "(brak)"):
            self.conn_info.configure(text="Brak dostępnego portu COM. Podłącz adapter albo użyj symulacji.")
            return

        def work():
            try:
                tr = core.SerialTransport(port)
                self.client = core.Client(tr, self.log)
                self.client.init_elm()
                self.connected, self.simulated = True, False
                self.device_name = f"ELM327 @ {port}"
                self.after(0, self._after_connect)
            except Exception as e:
                self.after(0, lambda: self.conn_info.configure(text=f"Nie udało się połączyć: {e}"))

        threading.Thread(target=work, daemon=True).start()

    def _connect_sim(self):
        self.client = core.Client(core.SimulatedTransport(), self.log)
        self.client.init_elm()
        self.connected, self.simulated = True, True
        self.device_name = "Symulacja: OBDLink MX+ (auto)"
        self._after_connect()

    def _after_connect(self):
        self.set_status()
        self.conn_info.configure(text=f"Połączono.\nInterfejs: {self.device_name}\nProtokół: {self.protocol}\nPojazd: {self.model_var.get()} · {self.eng_var.get()}")
        self.show_panel("modules")
        self._scan_modules()

    def _disconnect(self):
        self._stop_poll()
        if self.client:
            self.client.close()
        self.client = None
        self.connected = False
        self.set_status()
        self.conn_info.configure(text="Rozłączono.")

    # ---------------------------------------------------------------- modules
    def _scan_modules(self):
        if not self.client:
            return
        for w in self.modules_box.winfo_children():
            w.destroy()
        ctk.CTkLabel(self.modules_box, text="Skanowanie…", text_color=TXT2).pack(anchor="w")

        def work():
            found = self.client.scan_modules()
            self.found_modules = found
            self.after(0, lambda: self._render_modules(found))

        threading.Thread(target=work, daemon=True).start()

    def _render_modules(self, found):
        for w in self.modules_box.winfo_children():
            w.destroy()
        if not found:
            ctk.CTkLabel(self.modules_box, text="Żaden moduł nie odpowiedział.", text_color=TXT2).pack(anchor="w")
            return
        for ecu in found:
            card = ctk.CTkFrame(self.modules_box, fg_color=CARD, corner_radius=12)
            card.pack(fill="x", pady=5)
            ctk.CTkLabel(card, text=f"{ecu.name}", font=("Segoe UI", 15, "bold")).pack(anchor="w", padx=14, pady=(10, 0))
            ctk.CTkLabel(card, text=f"Adres 0x{ecu.tx:03X}   ·   OK", text_color=OK).pack(anchor="w", padx=14, pady=(0, 10))

    # ---------------------------------------------------------------- DTC
    def _read_dtc(self):
        if not self.client:
            return
        for w in self.dtc_box.winfo_children():
            w.destroy()
        ctk.CTkLabel(self.dtc_box, text="Odczyt…", text_color=TXT2).pack(anchor="w")

        def work():
            res = self.client.read_dtcs()
            self.after(0, lambda: self._render_dtc(res))

        threading.Thread(target=work, daemon=True).start()

    def _render_dtc(self, res):
        for w in self.dtc_box.winfo_children():
            w.destroy()
        labels = {"confirmed": ("Potwierdzone", "#FF4D5E"), "pending": ("Oczekujące", "#FFB020"), "permanent": ("Stałe", "#FF8A3C")}
        any_code = False
        for key, (title, color) in labels.items():
            codes = res.get(key, [])
            if not codes:
                continue
            any_code = True
            ctk.CTkLabel(self.dtc_box, text=title, font=("Segoe UI", 14, "bold"), text_color=color).pack(anchor="w", pady=(8, 2))
            for c in codes:
                card = ctk.CTkFrame(self.dtc_box, fg_color=CARD, corner_radius=10)
                card.pack(fill="x", pady=3)
                ctk.CTkLabel(card, text=c, font=("Consolas", 14, "bold"), text_color=color).pack(anchor="w", padx=12, pady=(8, 0))
                ctk.CTkLabel(card, text=core.describe_dtc(c, self.dtc_db), text_color=TXT2, wraplength=680, justify="left").pack(anchor="w", padx=12, pady=(0, 8))
        if not any_code:
            ctk.CTkLabel(self.dtc_box, text="Brak zapisanych kodów błędów.", text_color=OK).pack(anchor="w")

    def _clear_dtc(self):
        if not self.client:
            return

        def work():
            ok = self.client.clear_dtcs()
            self.after(0, lambda: self._render_dtc({} if ok else {"confirmed": ["(nie udało się skasować)"]}))

        threading.Thread(target=work, daemon=True).start()

    # ---------------------------------------------------------------- live
    def _rebuild_live_rows(self):
        for w in self.live_box.winfo_children():
            w.destroy()
        self.live_labels = {}
        for pid in self.selected_pids:
            d = core.MODE01.get(pid)
            if not d:
                continue
            card = ctk.CTkFrame(self.live_box, fg_color=CARD, corner_radius=12)
            card.pack(fill="x", pady=4)
            ctk.CTkLabel(card, text=d.label, text_color=TXT2).pack(side="left", padx=14, pady=10)
            val = ctk.CTkLabel(card, text="— " + d.unit, font=("Consolas", 16, "bold"), text_color="white")
            val.pack(side="right", padx=14)
            self.live_labels[pid] = val

    def _start_poll(self):
        if not self.client or self.polling:
            return
        self.polling = True

        def loop():
            while self.polling and self.client:
                row = [dt.datetime.now().isoformat(timespec="seconds")]
                for pid in list(self.selected_pids):
                    r = self.client.read_pid(pid)
                    if r:
                        _, v, u = r
                        self.after(0, lambda p=pid, v=v, u=u: self.live_labels.get(p) and self.live_labels[p].configure(text=f"{v:.1f} {u}"))
                        row.append(round(v, 2))
                    else:
                        row.append("")
                if self.logging_csv:
                    self.csv_rows.append(row)
                time.sleep(0.4)

        threading.Thread(target=loop, daemon=True).start()

    def _stop_poll(self):
        self.polling = False

    def _pick_pids(self):
        win = ctk.CTkToplevel(self)
        win.title("Wybierz parametry")
        win.geometry("420x560")
        win.configure(fg_color=BG)
        box = ctk.CTkScrollableFrame(win, fg_color="transparent")
        box.pack(fill="both", expand=True, padx=12, pady=12)
        vars_ = {}
        for pid in core.FULL_PIDS:
            d = core.MODE01[pid]
            v = ctk.BooleanVar(value=pid in self.selected_pids)
            vars_[pid] = v
            ctk.CTkCheckBox(box, text=f"{d.label} ({d.unit})", variable=v).pack(anchor="w", pady=3)

        def apply():
            self.selected_pids = [pid for pid, v in vars_.items() if v.get()] or list(core.CORE_FAST_PIDS)
            self._rebuild_live_rows()
            win.destroy()

        ctk.CTkButton(win, text="Zastosuj", fg_color=RED, hover_color=RED_DK, command=apply).pack(pady=10)

    def _toggle_csv(self):
        if not self.logging_csv:
            self.csv_rows = [["czas"] + [core.MODE01[p].label for p in self.selected_pids]]
            self.logging_csv = True
            self.csv_btn.configure(text="■ Zatrzymaj CSV", fg_color=OK, text_color="black")
        else:
            self.logging_csv = False
            self.csv_btn.configure(text="● Nagrywaj CSV", fg_color=RED, text_color="white")
            self._save_csv()

    def _save_csv(self):
        if len(self.csv_rows) <= 1:
            return
        name = os.path.join(os.path.expanduser("~"), f"kazik_log_{dt.datetime.now():%Y%m%d_%H%M%S}.csv")
        try:
            with open(name, "w", newline="", encoding="utf-8") as f:
                csv.writer(f).writerows(self.csv_rows)
            self.log(f"Zapisano log CSV: {name}")
        except Exception as e:
            self.log(f"Błąd zapisu CSV: {e}")

    # ---------------------------------------------------------------- adaptations
    def _refresh_adapt(self):
        for w in self.adapt_box.winfo_children():
            w.destroy()
        if not core.catalog_present():
            self.adapt_note.configure(text="Aby zobaczyć adaptacje i kalibracje z katalogu fabrycznego, "
                                            "umieść plik catalog.sqlite w tym samym folderze co program.")
            return
        items = core.catalog_adaptations()
        self.adapt_note.configure(text=f"Pozycje z katalogu fabrycznego (catalog.sqlite): {len(items)}")
        for it in items:
            card = ctk.CTkFrame(self.adapt_box, fg_color=CARD, corner_radius=10)
            card.pack(fill="x", pady=3)
            ctk.CTkLabel(card, text=it, wraplength=680, justify="left").pack(anchor="w", padx=12, pady=8)

    # ---------------------------------------------------------------- console
    def _send_console(self):
        if not self.client:
            self.log("(nie połączono)")
            return
        c = self.cmd_entry.get().strip()
        if c:
            threading.Thread(target=lambda: self.client.cmd(c), daemon=True).start()
            self.cmd_entry.delete(0, "end")


if __name__ == "__main__":
    App().mainloop()
