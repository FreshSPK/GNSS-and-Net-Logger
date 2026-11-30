# 📡 GNSS & Net Logger

[English](#english-documentation) | [Česky](#česká-dokumentace)

[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--36)-3DDC84.svg?style=flat&logo=android)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-Compose%20M3-7F52FF.svg?style=flat&logo=kotlin)](https://kotlinlang.org/)
[![Room](https://img.shields.io/badge/Database-Room%20v9%20SQLite%20(%2BSQLCipher)-FFA000.svg?style=flat)](https://developer.android.com/training/data-storage/room)
[![OpenStreetMap](https://img.shields.io/badge/Map-OSMDroid-7EBC6F.svg?style=flat&logo=openstreetmap)](https://github.com/osmdroid/osmdroid)
[![Release](https://img.shields.io/badge/Release-v1.10-10B981.svg?style=flat)](RELEASE_v1.10.md)
[![VUT FEKT](https://img.shields.io/badge/VUT-FEKT%20Brno-E4002B.svg?style=flat)](https://www.fekt.vut.cz/)

Standalone native Android application for field RF drive-testing, multi-constellation GNSS satellite diagnostics, Dual-SIM (4G LTE / 5G NSA / 5G SA) network telemetry logging, high-precision Czech 3-operator BTS localization (**ČÚZK RÚIAN + BeaconDB + multi-format NTM/CLF/CellMapper/KML/OpenCelliD**), and real-time GNSS/RF anti-spoofing & jamming detection. Runs **100% locally** with zero external API keys, cloud accounts, or tracking SDKs (optional opt-in online BTS lookups and offline OSM map caching).

* **Author:** Ing. Jan Kufa, Ph.D. — Department of Radio Electronics (UREL), FEKT, Brno University of Technology (VUT Brno)
* **Links:** [VUT Profile](https://www.vut.cz/lide/jan-kufa-125512) · [Latest Release (v1.10)](RELEASE_v1.10.md) · [All Releases](https://github.com/FreshSPK/GNSS-and-Net-Logger/releases)
* **Contact:** `kufa@vut.cz` / `kufa@vutbr.cz`

---

## Architecture & Screen Map

```text
┌────────────────────────────────────────────────────────────────────────────────┐
│                        GNSS & Net Logger (100% On-Device)                      │
├─────────────────────┬───────────────────────────┬──────────────────────────────┤
│   Hardware & Radio  │     Analysis & Engine     │     Persistence & Output     │
│  • LocationManager  │  • Dual-SIM Cell Engine   │  • Room SQLite (v9, MIG 8→9) │
│  • GnssStatus / Raw │  • GNSS & BT NMEA (v1.10) │  • AES-256 ZIP & SQLCipher   │
│  • TelephonyManager │  • BtsRepository + Learned│  • CSV / KML / GPX / RINEX   │
│  • IMU & Barometer  │  • ČÚZK RÚIAN + BeaconDB │  • Offline OSM + 50m Grid    │
│  • SNTP UDP:123     │  • SecurityAnalyzer (31)  │  • Tile, Widget & PDF Manual │
└─────────────────────┴───────────────────────────┴──────────────────────────────┘
```

| # | English Tab | Česká záložka | Core Purpose / Hlavní účel |
| :-: | :--- | :--- | :--- |
| 1 | **Overview** | **Přehled** | Foreground recording, manual + auto-waypoints (`+ Mark`), `Fields`, GNSS kinematics, Dual-SIM HUD, QS Tile & Home Widget |
| 2 | **Cellular RF** | **RF parametry** | Dual-SIM DSDS isolation, 5G NSA/SA & CA decoder, Czech BTS DB (`23001/02/03`), ΔTA + Auto-TA cal, FSPL, neighbors & PCI/TAC check |
| 3 | **GNSS** | **GNSS** | Multi-constellation L1+L5/E5a/B2a SkyPlot radar, C/N₀ bars, satellite table, AGC, NMEA + Raw GNSS/RINEX 3.03 & BT NMEA ref |
| 4 | **Map** | **Mapa** | OpenStreetMap + Offline OSM region cache, BTS layer, 50m coverage grid heatmap, RF serving links & synced historical replay |
| 5 | **Charts** | **Grafy** | Interactive touch-scrubbing waveforms (SIM 1 vs. SIM 2 compare & Session A vs. B compare) + synced replay cursor |
| 6 | **Spoofing** *(v1.7–v1.10)* | **Podvody** *(v1.7–v1.10)* | Threat Risk Index (`0–100%`), Environment Profiles (`AUTO`–`INDOOR`), learned cell map, persistent verdict log (`FP%`), 31 forensic checks, TTS alerts & Simulator |
| 7 | **History** | **Historie** | Search/rename/re-evaluate sessions, RAT & histogram analytics, synced replay, CSV import & CSV/KML/GPX/GeoJSON/RINEX/ZIP exports |

---

<a id="english-documentation"></a>
## 🌐 English Documentation

### 1. Overview (Live Telemetry HUD)
* **Foreground Recording:** Start, Pause, Resume, and Stop background logging with a persistent notification, timed `WakeLock`, live chronometer, odometer, and separate **`HO SIM1` / `SIM2`** handover counters.
* **Field Waypoints (`+ Mark`) & Selective Logging (`Fields`):** Tag terrain checkpoints (*Tunnel*, *Interference*, *BTS*) on the fly and toggle individual logged groups: **GNSS/DOP**, **Cellular RF**, **Neighbors**, **Sensors**, **Battery**, **NMEA**, **Ping**, and **Spoofing & Jamming Telemetry (`logSpoofing`)**.
* **GNSS Kinematics & Filtered DOP:** 6-decimal coordinates, speed, bearing, 68% error bounds, and live HDOP / VDOP / PDOP (shows `"—"` instead of stale values when fewer than 4 satellites are in fix, with automatic indoor fix-loss timeout).
* **Satellites & Dual-SIM Summary:** Unique physical satellites vs. tracked L1+L5/E5a/B2a signals, constellation breakdown, stacked SIM 1 / SIM 2 bars with Carrier Aggregation (`CA:`) frequencies, and barometer/battery/ping readouts.

### 2. Cellular RF (Serving BTS, CZ BTS Registry & 5G NSA/SA)
* **SIM Switcher (`SIM 1` | `SIM 2` | `Both SIMs`):** Strict per-subscription DSDS isolation showing `DATA ACTIVE (RRC Connected)` vs. `VOICE & SMS (DSDS Standby)` and live ΔRSRP operator delta.
* **Czech 3-Operator BTS Database (`23001` T-Mobile CZ, `23002` O2 CZ, `23003` Vodafone CZ):**
  * **Universal 9-Format Streaming Importer (`.csv` / `.clf` / `.ntm` / `.kml` / `.gpx` / `.geojson` / `.csv.gz` / `.zip`):** Imports **GSMweb.cz** CSVs (`CP1250`/`UTF-8`), **NetMonster `.ntm` / `nm2300x`** (including comma-delimited), **CLF v3/v4** (hex/dec), **CellMapper** eNodeB tower CSVs & signal logs, Google Earth **KML**, **GPX `<wpt>`**, **GeoJSON**, **OpenCelliD `230.csv.gz`**, and multi-file **`.zip` archives** in 2,000-row batches.
  * **ČÚZK RÚIAN (`~2–10 m`), OSM Overpass (`OSM_MAST`), BeaconDB & DMS Paste *(v1.8)*:** Strips mast jargon from Czech GSMweb addresses to query official **ČÚZK RÚIAN `GeocodeSOE`**, resolves streetless hilltop/rural masts physically via **OSM Overpass** (without ever storing town-center pins), falls back to **BeaconDB**, supports one-paste GSMweb DMS coordinates (`Loc: 49°20'36.18"N 16°24'34.73"E`) with MOCN partner sharing, and enforces `coordSourcePriority` (`MANUAL > CLF/NTM/KML/GPX > RUIAN > OSM_MAST > CELLMAPPER > GEOCODER > BEACONDB > OPENCELLID > CELLMAPPER_LOG`).
  * **Real BTS Distance, Azimuth & eNodeB Sibling Fallback:** Computes Haversine distance, cardinal bearing, ΔTA, `FSPL dB`, co-located mast bands, CETIN **MOCN** sharing, and **eNodeB anchor matching** across sibling sectors without false PCI mismatch warnings.
* **5G NSA (EN-DC) vs. 5G SA Detection:** Per-SIM `TelephonyCallback` distinguishes `4G LTE`, `5G NSA` (`EN-DC LTE Anchor (Idle)` vs. `EN-DC NR Active`), and `5G SA`, including `SS-RSRP/RSRQ/SINR` and `CSI-RSRP/RSRQ/SINR`.
* **Carrier Aggregation & Cell Decoding:** Exact DL/UL MHz frequencies, `Total CA` bandwidth, per-carrier `PCC/SCC/SCG` badges, PLMN, TAC, PCI, `eNodeB/gNodeB + Sector ID`, modem CQI, and Timing Advance BTS distance (`1×` / `2×`).
* **Neighbors & DB PCI/TAC Check:** Per-SIM neighbor tables with **`All` | `4G LTE` | `5G NR`** filter chips, handover candidate highlighting (`Δ ≤ 3 dB`), and BTS DB `PCI/TAC` mismatch warnings (full anti-spoofing and jamming diagnostics live in **Spoofing**).

### 3. GNSS (Satellites & SkyPlot)
* **Constellations & Dual-Band:** Tracks GPS, Galileo, GLONASS, BeiDou, QZSS, SBAS, and NavIC across L1/E1/B1/G1 and L5/E5a/B2a, reporting both unique physical satellites and total signals (aligned with *GPS Test*), with live filter chips.
* **SkyPlot Radar:** Groups multi-band signals per physical satellite with **By Constellation** / **By C/N₀** modes, tap-to-inspect details, and 1:1 legend (**Solid fill** = In fix, **Colored ring** = Unused, **Green glow** = Dual-band **L5 / E5a / B2a**).
* **C/N₀ Bars, Table, AGC & NMEA:** Signal strength bars, full satellite table, `GnssMeasurementsEvent` AGC jamming monitor, Doppler shift, and live `$GNGGA` / `$GNRMC` stream.

### 4. Map (OpenStreetMap, Offline Regions, 50m Heatmap & Synced Replay)
* **BTS Layer, BTS-Only Mode & Serving RF Links:** Toggleable OpenStreetMap overlay plus dedicated **BTS Only** mode showing operator-colored towers (`TM`, `O2`, `VF`), serving SIM 1 / SIM 2 masts, clickable tower details (co-located cells/bands/PCIs/TACs + DB shortcut), and dashed UE-to-BTS RF link lines.
* **50 m Multi-Session Coverage Heatmap & Offline OSM *(v1.10)*:** Toggleable **50 m Coverage Grid** polygons with GeoJSON export (`≥ 3` samples filter), plus an **Offline Map Only** switch backed by a bounded regional OSM tile downloader (`OfflineMapManager`).
* **Live & Synced Replay Tracks:** Continuously collects background breadcrumbs from startup (`since start`) and supports `0.5×–10×` **Synced Map + Charts Replay** (`SessionReplayPlayer`).
* **Color Layers (`S1` / `S2` toggle):**
  * **RSRP:** Green (`> -80 dBm`) to Red (`< -105 dBm`)
  * **Speed:** Blue (`< 10 km/h`) to Red (`> 90 km/h`)
  * **Satellites:** Red (`< 5`), Orange (`5–20`), Yellow (`21–30`), Green (`31–50`), Violet (`> 50`)
  * **PDOP:** Green (`< 0.7`), Yellow (`0.7–1.5`), Orange (`1.5–2.5`), Violet (`2.5–3.5`), Red (`> 3.5`)
  * **Accuracy (L1+L5):** Green (`≤ 2.0 m`), Yellow (`2.0–5.0 m`), Orange (`5.0–12.0 m`), Violet (`12.0–25.0 m`), Red (`> 25.0 m`) + live CEP68 uncertainty circle

### 5. Charts *(Compare Mode v1.10)*
Interactive touch-scrubbing Canvas waveforms (live, historical replay-synced, **SIM 1 vs. SIM 2** comparison, and **Session A vs. Session B** comparison): **Dual-SIM RSRP & SINR**, **Speed**, **Satellites** (**Used** vs. **Visible**), **PDOP**, **AGC Interference**, **Ping RTT**, **Accelerometer**, **Gyroscope**, **Compass**, and **Battery Temperature**.

### 6. Spoofing & Jamming Shield *(v1.7–v1.10)*
* **Threat Risk Index (`0–100%`) & 31 Forensic Checks:** Fused risk score across **GNSS**, **Cell RF**, and **Clock**, with bottom-bar warning badge, **Deep Scan**, tap-to-inspect **Check Detail Popups**, per-check toggles + **FP% telemetry** in Settings, configurable **hysteresis (`0–30 s`)**, **Sound / Vibrate / Silent** modes, and **TTS Voice Alerts**.
* **Environment Profiles & Learned Cell Map *(v1.10)*:** **AUTO / CITY / RURAL / HIGHWAY / TRAIN / INDOOR** adaptive thresholds (`F4`), on-device Geohash cell map (`cell_observations`, `F1`) flagging unknown cells & PCI/TAC conflicts, persistent **Incident Log (`security_incidents`, `F3`)** with True/False-Positive verdicts + CSV/GeoJSON export, and **Session Security Re-Evaluation (`F2`)** on historical input snapshots.
* **Multi-Source UTC Time Audit (`GNSS · NITZ · NTP`):** Built-in RFC 4330 SNTP UDP:123 client (`time.google.com`, `tik.cesnet.cz`, `pool.ntp.org`, `time.cloudflare.com`) with RTT + callback-age alignment compared against hardware `GnssClock` UTC (`±2,000 ms` nominal) and cellular NITZ (`±2,500 / 3,500 ms`), plus active-3D-fix hardware discontinuity gating (`>= 2` jumps, session-reset on restart).
* **RF Propagation Physics, Dual-SIM, Auto-TA & Cellular DNS Audit:** Validates Timing Advance against known BTS Haversine distance (`ΔTA`) with **Auto-TA (`1×`/`2×`) calibration (`F13`)**, checks RSRP against path-loss and FSPL ceilings (`ΔFSPL > +10 dB`), flags wideband jamming (`RSSI − RSRP`), 2G downgrades, reserved test IDs (`PLMN 00101`/`TAC 0/1`/`eNB 0/1`), narrow `1.4/3 MHz` LTE channels, poor `CQI` at strong RSRP, stationary IMU TA drops, Dual-SIM cross-correlation (`2G+TA=0` divergence, BTS `> 40 km`), and private cellular DNS / Captive Portal / `DATA_SUSPENDED` anomalies.
* **Deep GNSS Anti-Spoofing, BT Reference & Multi-Sensor Fusion:** Evaluates `Location.isMock`, AGC compression, uniform C/N₀ & elevation inversion, orbital Doppler spread (`σ_v < 45 m/s`), L1-only & single-constellation GPS drops, raw `$GNGGA/$GNRMC` vs. Android Location (`> 35 m`), **external Bluetooth NMEA GNSS reference (`F6`)**, carrier-phase **ADR** collapse, opposite Doppler-vs-elevation trends, `≥ 60 s` sky freeze, `C/N₀` takeover steps, **Gyroscope `ΔYaw` vs. GNSS bearing**, magnetometer `|B|` (`18–95 µT`), zero-permission walking cadence (`imu_step_speed`), barometer `Δh > 40 m`, teleport jumps, and GNSS-vs-BTS distance (`> 45 km`).
* **Demo Attack Simulator:** One-tap Demo Mode verification scenarios (*GNSS Spoof*, *GNSS Jamming*, *2G IMSI Catcher*, *TA + Power*, *Time Drift*).

### 7. History, Backups & Exports *(Room DB v9 + SQLCipher)*
* **Session Management, Re-Evaluation & Analytics (`F2, F8, F12`):** Search, rename, delete with confirmation + 5 s Undo Snackbar, waypoint type filter (`MANUAL` + auto-waypoints), deep **Session Analytics** (RAT shares, 10-bin RSRP/SINR histograms, handover coordinates, outage duration, battery `%/h`), **Security Re-Evaluation**, **Synced Replay**, and numbered sample inspector (`#1`, `#2`, …) with jump-to-Map.
* **Full ZIP Backup/Restore & CSV Import (`F15, F18`):** Export complete Room DB + settings to optional **AES-256 encrypted ZIP**, restore from ZIP, and import CSV sessions directly back into **History**.
* **Streaming Paged & Raw Exports (`Download/GNSS_Net_Logger/` & Share Sheet):**
  * **CSV** (1,000-row paged export with formula-injection protection, complete SIM 1 + SIM 2 RF, BTS, satellite, CA, `WaypointNote`, `WaypointType`, NMEA, Doppler, sensors, and security telemetry) & multi-session **Summary CSV**
  * **3D KML**, **GPX 1.1**, **GeoJSON** (tracks, **50 m coverage grid**, & **security incidents**), plus **Raw GNSS `.txt`** & **RINEX 3.03 `.obs`** (`F11`).

---

<a id="česká-dokumentace"></a>
## 🇨🇿 Česká dokumentace

### 1. Přehled (Živý telemetrický HUD)
* **Záznam na pozadí:** Spuštění, pozastavení, obnovení a zastavení měření se stálou notifikací, časovaným `WakeLock`, stopkami, počítadlem vzdálenosti a oddělenými **handovery `HO SIM1` / `SIM2`**.
* **Značky (`+ Značka`) & Výběr dat (`Položky`):** Vkládání bodů zájmu (*Tunel*, *Rušení*, *BTS*) a nezávislé zapínání logovaných skupin: **GNSS/DOP**, **Mobilní RF**, **Sousedé**, **Senzory**, **Baterie**, **NMEA**, **Ping** a **Detekce spoofingu & rušení (`logSpoofing`)**.
* **GNSS poloha & filtrované DOP:** Souřadnice na 6 desetinných míst, rychlost, azimut, přesnost (68 %) a HDOP / VDOP / PDOP (při méně než 4 satelitech nebo ztrátě fixu v budově zobrazuje `"—"` a automaticky nuluje zastaralou rychlost).
* **Satelity & Dual-SIM přehled:** Unikátní družice i L1+L5/E5a/B2a signály, rozpad podle konstelací, grafy SIM 1 / SIM 2 s agregovanými pásmy (`CA:`) a údaje z barometru, baterie a pingu.

### 2. RF parametry (Obslužná BTS, Databáze BTS ČR & 5G NSA/SA)
* **Přepínač (`SIM 1` | `SIM 2` | `Obě SIM`):** Striktní DSDS oddělení karet s indikací `DATA AKTIVNÍ (RRC Connected)` vs. `HLAS & SMS (DSDS Standby)` a živým rozdílem signálu ΔRSRP.
* **Databáze BTS 3 českých operátorů (`23001` T-Mobile CZ, `23002` O2 CZ, `23003` Vodafone CZ):**
  * **Univerzální import 9 formátů (`.csv` / `.clf` / `.ntm` / `.kml` / `.gpx` / `.geojson` / `.csv.gz` / `.zip`):** Streamovaně zpracuje **GSMweb.cz** (`CP1250`/`UTF-8`), **NetMonster `.ntm` / `nm2300x`** (i čárkové exporty), **CLF v3/v4** (hex/dec), **CellMapper** eNodeB věžové CSV i logy, **KML**, **GPX `<wpt>`**, **GeoJSON**, **OpenCelliD `230.csv.gz`** a **`.zip` archivy** po dávkách 2 000 řádků.
  * **ČÚZK RÚIAN (`~2–10 m`), OSM Overpass (`OSM_MAST`), BeaconDB & DMS vkládání *(v1.8)*:** Adresy s ulicí z GSMwebu překládá **ČÚZK RÚIAN `GeocodeSOE`**, mimoměstské stožáry (TV převaděč, rozhledna) hledá fyzicky přes **OSM Overpass** (bez falešného ukládání středu obce), podporuje vložení DMS souřadnic přímo z *GSMweb Mapy* (`Loc: 49°20'36.18"N 16°24'34.73"E`) i sdílení s MOCN partnerem a hlídá prioritu (`Ruční > CLF/NTM/KML/GPX > RÚIAN > OSM_MAST > CellMapper > Geocoder > BeaconDB > OpenCelliD`). Hrubé centroidy rozšiřují toleranci ΔTA na `±4 500 m`.
  * **Skutečná vzdálenost k BTS, azimut & eNodeB kotvy:** Počítá Haversine vzdálenost, směr, ΔTA, útlum `FSPL dB`, souběžná pásma na stožáru, sdílení **MOCN** i párování sousedních sektorů podle `eNodeB` bez falešných varování PCI.
* **Detekce 5G NSA (EN-DC) vs. 5G SA:** Per-SIM `TelephonyCallback` rozlišuje `4G LTE`, `5G NSA` (`EN-DC LTE Kotva (Idle)` vs. `EN-DC NR Aktivní`) a `5G SA`, včetně metrik `SS-RSRP/RSRQ/SINR` a `CSI-RSRP/RSRQ/SINR`.
* **Carrier Aggregation & Dekódování buněk:** Přesné DL/UL frekvence v MHz, celková šířka pásma `Celkem CA`, štítky `PCC/SCC/SCG`, PLMN, TAC, PCI, `eNodeB/gNodeB + Sektor`, reálné CQI z modemu a vzdálenost BTS dle Timing Advance (`1×` / `2×`).
* **Sousední buňky & kontrola PCI/TAC:** Oddělené seznamy sousedů pro každou SIM s filtrem **`Vše` | `4G LTE` | `5G NR`**, zvýrazněním kandidátů na handover (`Δ ≤ 3 dB`) a kontrolou **nesouladu PCI/TAC proti databázi BTS** (kompletní detekce spoofingu a rušení je na záložce **Podvody**).

### 3. GNSS (Satelity & SkyPlot)
* **Konstelace & Dual-Band:** Podpora GPS, Galileo, GLONASS, BeiDou, QZSS, SBAS a NavIC v pásmech L1/E1/B1/G1 a L5/E5a/B2a se zobrazením unikátních družic i celkových signálů (*GPS Test*) a filtračními čipy.
* **SkyPlot Radar:** Sdružuje vícepásmové signály do jedné družice (**Podle konstelace** / **Podle C/N₀**), detail po klepnutí a 1:1 legenda (**Plná barva** = Ve fixu, **Barevný kroužek** = Mimo fix, **Zelená záře** = Dual-band **L5 / E5a / B2a**).
* **C/N₀ grafy, Tabulka, AGC & NMEA:** Sloupcové grafy síly signálu, kompletní tabulka, AGC monitor rušení z `GnssMeasurementsEvent`, Dopplerův posuv a živý tok `$GNGGA` / `$GNRMC`.

### 4. Mapa (OpenStreetMap, Offline regiony, 50m heatmapa & Synchronní Replay)
* **Vrstva BTS, režim „Jen BTS“ & RF spojnice:** Přepínatelná vrstva OpenStreetMap i samostatný režim **Jen BTS** s barevnými vysílači (`TM`, `O2`, `VF`), klikatelným detailem stožáru (všechny buňky, pásma, PCI, TAC + odkaz do DB) a čárkovanou přímou RF linkou k obslužné BTS.
* **50m heatmapa pokrytí & Offline mapy OSM *(v1.10)*:** Přepínatelná vrstva **50m mřížky pokrytí** s exportem **GeoJSON** (filtr `≥ 3` vzorky) a režim **Pouze offline mapa** se správcem stažení regionů (`OfflineMapManager`).
* **Živá trasa i synchronní přehrávání:** Průběžně sbírá trasu od spuštění aplikace (`od startu`) a podporuje synchronní **Přehrávač trasy (`0.5×–10×`)** napříč Mapou a Grafy.
* **Barevné vrstvy (přepínač `S1` / `S2`):**
  * **RSRP:** Zelená (`> -80 dBm`) až Červená (`< -105 dBm`)
  * **Rychlost:** Modrá (`< 10 km/h`) až Červená (`> 90 km/h`)
  * **Satelity:** Červená (`< 5`), Oranžová (`5–20`), Žlutá (`21–30`), Zelená (`31–50`), Fialová (`> 50`)
  * **PDOP:** Zelená (`< 0,7`), Žlutá (`0,7–1,5`), Oranžová (`1,5–2,5`), Fialová (`2,5–3,5`), Červená (`> 3,5`)
  * **Přesnost (L1+L5):** Zelená (`≤ 2,0 m`), Žlutá (`2,0–5,0 m`), Oranžová (`5,0–12,0 m`), Fialová (`12,0–25,0 m`), Červená (`> 25,0 m`) + živá kružnice nejistoty CEP68

### 5. Grafy *(Režim porovnání v1.10)*
Interaktivní dotykové křivky s min/prům/max statistikou (živě, synchronně s Replay přehrávačem, **SIM 1 vs. SIM 2** i **Porovnání relací A vs. B**): **Duální RSRP & SINR**, **Rychlost**, **Satelity** (**Ve fixu** i **Viditelné**), **PDOP**, **AGC rušení**, **Ping RTT**, **Akcelerometr**, **Gyroskop**, **Kompas** a **Teplota baterie**.

### 6. Podvody (Forenzní detekce spoofingu, profily & přesný čas) *(v1.7–v1.10)*
* **Threat Risk Index (`0–100 %`) & 31 forenzních kontrol:** Souhrnný ukazatel rizika pro **GNSS**, **RF sítě** a **Čas**, varovný štítek ve spodní liště, **Hloubkový sken**, rozklikávací detailní pop-up, individuální vypínače kontrol s **FP%** v Nastavení, nastavitelná **hystereze (`0–30 s`)**, volba `Zvuk / Vibrace / Tichý` a **hlasové TTS výstrahy**.
* **Profily prostředí & Naučená mapa buněk *(v1.10)*:** Režimy **AUTO / MĚSTO / VENKOV / DÁLNICE / VLAK / BUDOVA** (`F4`), lokální Geohash mapa buněk (`cell_observations`, `F1`) odhalující neznámé vysílače a konflikty PCI/TAC, trvalý **Deník incidentů (`security_incidents`, `F3`)** s verdikty (*Skutečný / Falešný poplach / Nevím*) + exportem CSV/GeoJSON a **zpětný přepočet historie (`F2`)**.
* **Srovnání přesného času (`GNSS · NITZ · NTP`):** Vestavěný RFC 4330 SNTP UDP:123 klient s kompenzací RTT i stáří měření oproti `GnssClock` UTC (`±2 000 ms` v normě) a síťovému času NITZ (`±2 500 / 3 500 ms`), plus sledování diskontinuit výhradně při platném 3D fixu (`>= 2` skoky, nulování při restartu).
* **RF Fyzika, Dual-SIM korelace, Auto-TA & audit DNS:** Ověřuje vzdálenost dle Timing Advance proti poloze BTS (ΔTA) s **autokalibrací `1×`/`2×` (`F13`)**, kontroluje empirický útlum i teoretický strop `FSPL`, detekuje širokopásmové rušení (`RSSI − RSRP`), 2G downgrade, testovací ID (`PLMN 00101`/`TAC 0/1`/`eNB 0/1`), úzkou šířku kanálu (`1,4/3 MHz`), nízké `CQI` při silném RSRP, skokové poklesy TA při klidovém IMU, křížovou kontrolu **Dual-SIM** (`2G+TA=0`, rozestup BTS `> 40 km`) i privátní DNS / Captive Portal na mobilních datech.
* **GNSS Anti-Spoofing, externí BT GNSS & fúze senzorů:** Kontroluje `Location.isMock`, kompresi AGC, jednotný `C/N₀` i inverzi elevace, kolaps Dopplerova rozptylu, vymizení L5/E5a i ostatních konstelací při silném GPS, nesoulad surových vět `$GNGGA/$GNRMC` s `Location API` (`> 35 m`), **externí Bluetooth NMEA GNSS přijímač (`F6`)**, výpadek nosné fáze **ADR**, opačný Doppler vůči elevaci, zamrzlou oblohu (`≥ 60 s`), skok `C/N₀`, **fúzi gyroskopu (`ΔYaw` vs. kurz GNSS)**, magnetometr `|B|` (`18–95 µT`), detekci chůze (`imu_step_speed`), barometr (`Δh > 40 m`), skoky polohy a vzdálenost GNSS vs. BTS (`> 45 km`).
* **Demo Simulátor útoků:** V Demo režimu testuje scénáře *GNSS Spoof*, *GNSS Jamming*, *2G IMSI Catcher*, *TA + Výkon* a *Časový útok*.

### 7. Historie, Zálohy & Exporty *(Room DB v9 + SQLCipher)*
* **Správa relací, přepočet & analytika (`F2, F8, F12`):** Vyhledávání, přejmenování, mazání s potvrzením a 5s Snackbar *Vrátit*, filtrace waypointů (`Ruční` + automatické značky), hloubková **Analytika relací** (podíly RAT, histogramy RSRP/SINR, handovery, výpadky, výdrž baterie `%/h`), **zpětné přehodnocení rizika**, **Synchronní Replay** a bodový inspektor číslovaný od **`#1`** se skokem na Mapu.
* **Plná záloha ZIP & import CSV (`F15, F18`):** Záloha/obnova celé DB + nastavení do volitelně **AES-256 šifrovaného ZIPu** a zpětný import záznamů ze **CSV** do *Historie*.
* **Stránkované a surové exporty (`Download/GNSS_Net_Logger/` & Sdílení):**
  * **CSV** (stránkovaný export po 1 000 záznamech s ochranou proti CSV injection, kompletní sloupce SIM 1 + SIM 2, BTS, satelity, CA, `WaypointNote`, `WaypointType`, NMEA, Doppler, senzory + bezpečnostní metriky) a souhrnné **Summary CSV**
  * **3D KML**, **GPX 1.1**, **GeoJSON** (trasy, **50m heatmapa pokrytí** i **incidenty**), plus **Raw GNSS `.txt`** a **RINEX 3.03 `.obs`** (`F11`).

---

## Settings, PDF Manual, Permissions & Releases / Nastavení, PDF manuál, oprávnění a vydání

### Settings & Illustrated PDF Manual / Nastavení a PDF manuál
* **Language, Accessibility & Field Shortcuts / Jazyk, čitelnost & terénní zkratky:** Czech, English, or System default; **Driving Mode (`Jízda`)** HUD with 6 large tiles (`≥ 28 sp`) and quick waypoint presets, **High Contrast**, **Font Scale (`100 / 125 / 150 %`)**, **Keep Screen On**, **Quick Settings Tile** (`QuickLogTileService`), and **Home Screen Widget** (`TelemetryWidgetProvider`).
* **Demo Mode, Environment Profiles & Alerts / Demo režim, profily & výstrahy:** Synthetic drive-test around FEKT VUT Brno; **Environment Profiles (`AUTO / CITY / RURAL / HIGHWAY / TRAIN / INDOOR`)**, **Alert Hysteresis (`0–30 s`)**, **Sound / Vibrate / Silent** mode, **TTS Voice Alerts**, individual toggles across **31 security checks** with **FP% stats**, and **External Bluetooth NMEA GNSS** selector.
* **Sampling, Calibration, Offline Maps & Vault / Vzorkování, kalibrace, offline mapy & trezor:** **Walking (`5s / 10m`)**, **Driving (`10s / 50m`)**, **Static (`10s`)** + continuous sliders (`1–60 s`, `5–200 m`), **IMU Stationary Filter**, **`1×` / `2×` TA multiplier** + **Auto-TA calibration (`F13`)**, Raw GNSS/RINEX 3.03 logging (`F11`), offline OSM tile regions (`F14`), optional **AES-256 ZIP backup/restore + CSV import (`F15`)**, optional **SQLCipher DB encryption & Biometric lock (`F18`)**, and opt-in online BTS lookup toggle.
* **Vector PDF Manual / Ilustrovaný PDF manuál:** Tap the top-right **Info (`ⓘ`)** icon to download into `Download/GNSS_Net_Logger/GNSS_Net_Logger_v1.10_Manual_*.pdf` or open/share a bilingual vector-illustrated handbook covering every GNSS, RF, BTS, TA, and anti-spoofing model.

### Permissions & Privacy / Oprávnění a soukromí
| Permission / Oprávnění | Purpose (EN) | Účel (CZ) |
| :--- | :--- | :--- |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | GNSS position, raw satellites & cellular cell measurements | GNSS poloha, surová data družic a parametry mobilních buněk |
| `READ_PHONE_STATE` | Dual-SIM operator label resolution only (no calls, SMS, contacts, or IMEI) | Pouze rozlišení operátorů u Dual-SIM (bez hovorů, SMS, kontaktů či IMEI) |
| `ACTIVITY_RECOGNITION` | Hardware step-detector fusion for IMU kinematics & stationary filter | Hardwarová detekce kroků pro kinematiku IMU a filtr klidového stavu |
| `BLUETOOTH_CONNECT` | Optional connection to external Bluetooth SPP NMEA GNSS receivers | Volitelné připojení externího Bluetooth SPP NMEA GNSS přijímače |
| `USE_BIOMETRIC` | Optional biometric app lock on startup | Volitelné biometrické uzamčení aplikace při spuštění |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_LOCATION` | Uninterrupted background logging | Nepřerušované logování na pozadí |
| `POST_NOTIFICATIONS` | Active recording notification | Zobrazení notifikace běžícího záznamu |
| `INTERNET` / `ACCESS_NETWORK_STATE` | OpenStreetMap tiles (plus offline downloader), SNTP UDP:123 clock audit, opt-in ČÚZK RÚIAN / BeaconDB BTS lookup & cellular ping | Mapové dlaždice OSM (vč. offline stahování), přesný čas SNTP UDP:123, volitelné dohledání BTS a mobilní ping |

> All telemetry stays strictly on-device in Room/SQLite storage (`v9`, optional SQLCipher encryption, excluded from cloud backup). Zero cloud uploads or analytics SDKs are used.  
> Veškerá data zůstávají výhradně v lokální databázi zařízení (`Room v9`, volitelné šifrování SQLCipher, vyloučeno z cloudové zálohy) bez jakéhokoli cloudu či analytických SDK.

### Releases / Vydání
| Version | Release Notes | APK Package |
| :---: | :--- | :--- |
| **v1.10** | [RELEASE_v1.10.md](RELEASE_v1.10.md) | [`APK/GNSS_Net_Logger_v1.10.apk`](APK/GNSS_Net_Logger_v1.10.apk) · [`APK/GNSS_Net_Logger_v1.10.apk.zip`](APK/GNSS_Net_Logger_v1.10.apk.zip) |
| **v1.9** | [RELEASE_v1.9.md](RELEASE_v1.9.md) | [`APK/GNSS_Net_Logger_v1.9.apk.zip`](APK/GNSS_Net_Logger_v1.9.apk.zip) |
| **v1.8** | [RELEASE_v1.8.md](RELEASE_v1.8.md) | [`APK/GNSS_Net_Logger_v1.8.apk.zip`](APK/GNSS_Net_Logger_v1.8.apk.zip) |
| **v1.7** | [RELEASE_v1.7.md](RELEASE_v1.7.md) | [`APK/GNSS_Net_Logger_v1.7.apk.zip`](APK/GNSS_Net_Logger_v1.7.apk.zip) |
| **v1.6** | [RELEASE_v1.6.md](RELEASE_v1.6.md) | [`APK/GNSS_Net_Logger_v1.6.apk.zip`](APK/GNSS_Net_Logger_v1.6.apk.zip) |
| **v1.5** | [RELEASE_v1.5.md](RELEASE_v1.5.md) | [`APK/GNSS_Net_Logger_v1.5.apk.zip`](APK/GNSS_Net_Logger_v1.5.apk.zip) |
| **v1.4** | [RELEASE_v1.4.md](RELEASE_v1.4.md) | [`APK/GNSS_Net_Logger_v1.4.apk.zip`](APK/GNSS_Net_Logger_v1.4.apk.zip) |
| **v1.3** | [RELEASE_v1.3.md](RELEASE_v1.3.md) | [`APK/GNSS_Net_Logger_v1.3.apk.zip`](APK/GNSS_Net_Logger_v1.3.apk.zip) |
| **v1.2** | [RELEASE_v1.2.md](RELEASE_v1.2.md) | [`APK/GNSS_Net_Logger_v1.2.apk.zip`](APK/GNSS_Net_Logger_v1.2.apk.zip) |
