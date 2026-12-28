# Kazik Toyota Diag

Nowoczesna aplikacja diagnostyczna na Androida dla pojazdów **Toyota / Lexus**, pracująca
z dowolnym adapterem **ELM327** (Bluetooth SPP lub Wi-Fi). Korzysta z tego samego
fabrycznego katalogu Techstream/GTS (`catalog.sqlite`, ~330 MB, pochodzący z
[kaikozlov/toyota-diagnostics](https://github.com/kaikozlov/toyota-diagnostics)), który
napędza desktopowy [Toyota Diagnostic Suite](https://github.com/constantine-tt), więc opisy
usterek, listy adaptacji/kalibracji i topologia sterowników są prawdziwe, fabryczne — nie
wymyślone.

## Funkcje

- **Połączenie**: Bluetooth (klasyczny SPP), Wi-Fi (TCP), **USB — "Mini VCI" / generyczne
  adaptery OBD** (kabel OTG, chipy FTDI lub CH340) oraz **tryb symulacji** — w pełni
  programowy wirtualny sterownik Toyoty do testowania każdego ekranu bez adaptera i auta.
- **Pulpit live data**: obroty, prędkość, temperatura płynu, napięcie akumulatora, korekty
  paliwa STFT/LTFT, MAF, kąt wyprzedzenia zapłonu, stan pompy paliwa / sprzęgła klimy / VSV
  EVAP (PID `01 EF`, tak jak w Techstream).
- **Kody błędów (DTC)**: odczyt potwierdzonych / oczekujących / stałych kodów z wielu
  sterowników jednocześnie (silnik, ABS/VSC, EPS, poduszki, nadwozie/brama), kasowanie,
  pełne opisy PL/EN z katalogu fabrycznego lub wbudowanej bazy offline.
- **Testy aktywne**: klasyczne komendy Mode `0x30` (K-Line, np. Corolla E12 — pompa paliwa,
  VSV EVAP, krok ISC, wzbogacenie wtrysku) oraz nowoczesny odpowiednik UDS `0x31`
  (RoutineControl) dla pojazdów CAN.
- **Adaptacje i kalibracje**: pełna lista `customize_item_definitions` z katalogu,
  filtrowana wg sterowników zainstalowanych w wybranym pojeździe, z odczytem bieżącej
  wartości, zapisem (`WriteDID 0x2E`) i automatyczną weryfikacją odczytu zwrotnego.
- **Funkcje serwisowe**: reset inspekcji oleju, nauka przepustnicy, rejestracja nowego
  akumulatora (EMPS), kalibracja czujnika kąta skrętu, tryb serwisowy hamulca
  elektrycznego, rejestracja czujników TPMS.
- **Katalog fabryczny**: pobieranie `catalog.sqlite` bezpośrednio z publicznego źródła
  (bez tokenu), weryfikacja SHA-256, wyszukiwanie pojazdu, lista sterowników.
- **Automatyczna aktualizacja**: sprawdza GitHub Releases tego repozytorium i pozwala
  pobrać oraz zainstalować nową wersję bez Google Play.
- Ciemny, czerwono-czarny motyw w stylu Toyota, Jetpack Compose + Material 3.

## Podpis aplikacji i aktualizacje

Każda wersja (lokalna i z GitHub Actions) jest podpisywana **tym samym** kluczem
(`release.keystore`, alias `kazik-toyota-diag` — hasło w `keystore.properties`, celowo
zacommitowane, żeby każdy build dawał identyczny podpis). Dzięki temu nowy APK instaluje
się jako **aktualizacja** nad starym, bez utraty danych i bez odinstalowywania.

Przy każdym pushu do `main`/`master` GitHub Actions (`.github/workflows/android-build.yml`):
1. buduje APK debug i release,
2. publikuje release APK jako **GitHub Release** (`vX.Y.Z`),
3. aplikacja (zakładka **Ustawienia → Aktualizacje**) odpytuje
   `GET /repos/jumers11-ai/kazik-toyota-diag/releases/latest` i, jeśli wersja jest nowsza,
   pozwala pobrać i zainstalować APK (wymaga zgody „Instaluj z nieznanych źródeł”).

## Budowanie

```bash
./gradlew assembleDebug      # szybki build do testów
./gradlew assembleRelease    # podpisany build produkcyjny
```

APK: `app/build/outputs/apk/{debug,release}/*.apk`.

Najłatwiej jednak **nie budować lokalnie** — każdy push do `main` automatycznie tworzy
gotowy APK w zakładce **Actions** tego repo (artefakt) oraz jako **Release** do pobrania na
telefon.

## Tryb symulacji

W ekranie połączenia wybierz zakładkę **Simulation** — od razu dostajesz działający,
wirtualny silnik Toyoty: obroty jałowe z lekkim driftem, temperatury, napięcie 14,x V,
2 przykładowe kody błędów (`P0171`, `P0420`, `C1551`), oraz zapisywalne DID-y adaptacji.
Świetne do nauki interfejsu i testów regresji bez auta.

## Mini VCI / adapter USB

Zakładka **Mini VCI (USB)** na ekranie połączenia obsługuje popularne adaptery OBD
podłączane kablem **OTG** (USB-C/micro-USB → USB-A), w tym wiele urządzeń sprzedawanych
jako "Mini VCI". Aplikacja otwiera wbudowany w taki adapter układ USB-UART (**FTDI**,
VID `0403`, lub **CH340**, VID `1A86` — to te dwa chipy występują w zdecydowanej
większości tego typu dongli) jako zwykły port szeregowy i prowadzi po nim standardową
rozmowę AT/ELM327 — dokładnie tak samo, jak przez Bluetooth czy Wi-Fi.

**Ważne zastrzeżenie uczciwości**: oryginalny Xhorse Mini VCI w połączeniu z fabrycznym
Techstream/GTS rozmawia binarnym protokołem **SAE J2534 ("PassThru")**, zamkniętym
w sterowniku `MVCI32.dll` dostępnym tylko pod Windows. Ten protokół nigdy nie został
publicznie udokumentowany i **nie jest** tu odtworzony. Powyższa obsługa USB działa więc
z adapterami, których firmware odpowiada na komendy ELM327 po porcie szeregowym (czyli
z ogromną większością klonów "VCI"/USB-OBD sprzedawanych na rynku), ale nie zadziała
ze 100% oryginalnym urządzeniem Xhorse używającym wyłącznie swojego natywnego
protokołu J2534.

## Architektura

```
elm/       ELM327 AT/OBD silnik komend (Bluetooth / Wi-Fi / symulacja)
obd/       OBD-II Mode 01/02/03/04/07/09/0A, dekodowanie PID i DTC
uds/       UDS ISO 14229 (0x22/0x2E/0x19/0x14/0x31/0x3E) nad ISO-TP (CAN)
kwp/       KWP2000 / ISO 9141-2 Mode 0x30 (testy aktywne starszych pojazdów K-Line)
catalog/   Pobieranie i odpytywanie catalog.sqlite + offline baza DTC
data/      Room: historia DTC, zapisane pojazdy, log live data
repository/ Jedyny właściciel żywego połączenia ELM327
viewmodel/ Stan UI
ui/        Jetpack Compose (Material 3, ciemny motyw Toyota)
```

## Zastrzeżenie

Aplikacja wysyła komendy diagnostyczne bezpośrednio do sterowników pojazdu (ECU). Testy
aktywne i zapisy adaptacji realnie sterują podzespołami — używaj wyłącznie w zaparkowanym
pojeździe, ze stabilnym napięciem akumulatora (≥ 12,2 V). Autorzy nie ponoszą
odpowiedzialności za szkody wynikłe z użycia.

`catalog.sqlite` jest udostępniany przez jego autora
([@kaikozlov](https://github.com/kaikozlov)) i nie jest redystrybuowany w tym repozytorium —
aplikacja pobiera go bezpośrednio ze źródła przy pierwszym użyciu.
