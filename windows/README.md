# Kazik Toyota Diag — wersja na Windows (.exe)

Desktopowa wersja aplikacji diagnostycznej Toyota. Ten sam rdzeń co aplikacja na Androida:
obsługa ELM327 / OBD-II, wybór pojazdu (model / generacja / silnik), skan modułów, odczyt i
kasowanie kodów błędów, parametry na żywo z zapisem do CSV, adaptacje z katalogu fabrycznego
oraz tryb symulacji do testów bez auta i adaptera.

## Pobranie gotowego .exe
Plik `KazikToyotaDiag-vX.Y.Z.exe` jest w zakładce **Releases** repozytorium
(wydania oznaczone `win-v...`) oraz w artefaktach **Actions → Build Windows EXE**.

## Uruchomienie ze źródeł
```bash
cd windows
pip install -r requirements.txt
python app.py
```

## Połączenie
- **Port COM (ELM327)** — adapter Bluetooth (sparowany jako port szeregowy) albo USB
  („Mini VCI”-podobny), wybierany z listy portów COM.
- **Symulacja** — pełny tryb demo bez sprzętu.

## Katalog fabryczny (adaptacje)
Plik `catalog.sqlite` (344 MB) nie jest wbudowany w .exe, żeby plik był mały. Jeśli chcesz
mieć adaptacje/kalibracje z katalogu, umieść `catalog.sqlite` w tym samym folderze co .exe —
zakładka **Adaptacje** sama go wykryje.

## Uwaga
Aplikacja nie zawiera obejścia Security Access ECU. Funkcje, które w prawdziwym aucie są
chronione autoryzacją dealera, nie są tu realizowane.
