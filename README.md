<div align="center">

# 📡 GNSS & Net Logger

**On-device Android RF drive-testing, multi-band GNSS diagnostics, Czech BTS localization & 31-check anti-spoofing forensics.**

[![Android](https://img.shields.io/badge/Android-8.0%2B%20(minSdk%2026%20%7C%20targetSdk%2035)-3DDC84.svg?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose%20M3-7F52FF.svg?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Room](https://img.shields.io/badge/Database-Room%20v11%20%2B%20SQLCipher-FFA000.svg?style=flat-square)](https://developer.android.com/training/data-storage/room)
[![Map](https://img.shields.io/badge/Map-OSMDroid%20%2B%20MBTiles-7EBC6F.svg?style=flat-square&logo=openstreetmap&logoColor=white)](https://github.com/osmdroid/osmdroid)
[![Release](https://img.shields.io/badge/Release-v1.12-10B981.svg?style=flat-square)](docs/releases/RELEASE_v1.12.md)
[![License](https://img.shields.io/badge/License-GPL--3.0-blue.svg?style=flat-square)](LICENSE)
[![VUT FEKT](https://img.shields.io/badge/VUT-FEKT%20Brno-E4002B.svg?style=flat-square)](https://www.fekt.vut.cz/)

[🌐 English](#-english-documentation) · [🇨🇿 Česky](#-česká-dokumentace) · [📖 Manuals & Quick Guide](#-manuals--verification--manuály--ověření) · [🎨 Legends](#-legends--legenda) · [🔐 Permissions & Network](#-permissions--network-disclosure--oprávnění--síť) · [📦 Releases](#-releases--vydání)

**Author:** Ing. Jan Kufa, Ph.D. — Department of Radio Electronics (UREL), FEKT, Brno University of Technology (VUT Brno)  
[VUT Profile](https://www.vut.cz/lide/jan-kufa-125512) · [Changelog (v1.12)](CHANGELOG.md) · [Security Policy](SECURITY.md) · [`kufa@vut.cz`](mailto:kufa@vut.cz) / [`kufa@vutbr.cz`](mailto:kufa@vutbr.cz)

</div>

---

> **100% On-Device & Privacy-First:** Zero cloud accounts, zero telemetry uploads, zero analytics SDKs, and zero API keys packaged in the APK. All recorded data remains locally in Room SQLite (`v10`, optional **SQLCipher** encryption with explicit Keystore error recovery, excluded from Android cloud backups).

---

## 🏗️ Architecture & Tab Overview

```text
┌──────────────────────────────────────────────────────────────────────────────────┐
│                       GNSS & Net Logger v1.11 (On-Device)                        │
├──────────────────────┬───────────────────────────┬───────────────────────────────┤
│   Hardware & Radio   │     Engines & Analysis    │     Persistence & Exports     │
│  • LocationManager   │  • Dual-SIM DSDS Engine   │  • Room v10 (MIG 2→10)        │
│  • GnssStatus / Raw  │  • GNSS + BT NMEA Ref     │  • AES-256-GCM ZIP v2 +Cipher │
│  • TelephonyManager  │  • BTS DB + 5d Geohash    │  • CSV / KML / GPX / GeoJSON  │
│  • IMU & Barometer   │  • ČÚZK RÚIAN (Opt-in)    │  • Raw GNSS .txt / RINEX 3.03 │
│  • SNTP UDP:123      │  • SecurityAnalyzer (31)  │  • .mbtiles + Tile / Widget   │
└──────────────────────┴───────────────────────────┴───────────────────────────────┘
```

| # | English | Česky | Summary / Přehled |
| :-: | :--- | :--- | :--- |
| 1 | **Overview** | **Přehled** | Foreground logging, manual & auto-waypoints, selective `Fields`, Driving Mode (`6` tiles), QS Tile & Widget |
| 2 | **Cellular RF** | **RF parametry** | Per-SIM DSDS isolation, 5G NSA/SA & CA decoder, Czech BTS DB (`23001/02/03`), ΔTA + Auto-TA cal, FSPL & neighbors |
| 3 | **GNSS** | **GNSS** | L1+L5/E5a/B2a SkyPlot radar, C/N₀ bars, satellite table, AGC jamming, NMEA, Raw `.txt` / RINEX 3.03 & BT NMEA ref |
| 4 | **Map** | **Mapa** | OpenStreetMap (viewed-tile cache) + local `.mbtiles`/`.sqlite` offline maps, BTS layer, 50 m grid & synced replay |
| 5 | **Charts** | **Grafy** | Touch-scrubbing waveforms (live, replay-synced, SIM 1 vs. SIM 2 & Session A vs. B comparison) |
| 6 | **Spoofing** | **Podvody** | Threat Risk Index (`0–100%`, `0.4/0.4/0.2` weights), Profiles (`AUTO`–`INDOOR`), 5d Geohash cells, 31 checks & TTS |
| 7 | **History** | **Historie** | Search/rename/re-evaluate sessions, RAT & RSRP analytics, synced replay, portable ZIP v2 backup, CSV import & exports |

---

<a id="-manuals--verification--manuály--ověření"></a>
## 📖 Manuals, Field Quick Guide & Installation

* **Manuals & Built-In PDF Generators (`Info ⓘ`):** Static PDFs in `docs/` — **27-page Manual** ([`CS`](docs/GNSS_Net_Logger_v1.12_Manual_CS.pdf) · [`EN`](docs/GNSS_Net_Logger_v1.12_Manual_EN.pdf)) and **2-page Field Quick Guide** ([`CS`](docs/GNSS_Net_Logger_v1.12_QuickGuide_CS.pdf) · [`EN`](docs/GNSS_Net_Logger_v1.12_QuickGuide_EN.pdf)) — also exportable on-device to `Download/GNSS_Net_Logger/`.
* **APK Installation & Signature Verification:** Signed release builds and SHA-256 checksums are published on [GitHub Releases](https://github.com/FreshSPK/GNSS-and-Net-Logger/releases). Before sideloading an APK, verify integrity and signing certificate:
  ```bash
  sha256sum GNSS_Net_Logger_v1.12.apk
  apksigner verify --print-certs GNSS_Net_Logger_v1.12.apk
  ```
* **Upgrade (`v1.11 → v1.12`):** Export a ZIP backup first (*Settings → Full ZIP Backup*). Upgrading preserves all telemetry automatically via Room `MIGRATION_10_11` (adds throughput/traffic columns + `learned_bts_positions` table).

---

<a id="-english-documentation"></a>
## 🌐 English Documentation

### 1. Overview (Live Telemetry HUD & Field Shortcuts)
* **Foreground Recording & Waypoints:** Start/Pause/Resume/Stop background logging with persistent `location` foreground service notification, timed `WakeLock`, odometer, `HO SIM1/SIM2` counters, manual `+ Mark` tags, and **automatic waypoints** on outages, critical alarms, and RAT transitions.
* **Selective Logging & Driving HUD:** Toggle logged groups (`Fields`, incl. `logSpoofing`), switch to **Driving Mode** (6 large `≥ 28 sp` tiles + one-tap markers), or control recording from the **Quick Settings Tile** and **Home Screen Widget**.
* **Filtered GNSS & Dual-SIM Readout:** Suppresses stale DOP/speed when `< 4` SVs are in fix (`2.5 s` / `8 s` fix timeout guard), displaying unique vs. L1+L5 signals, stacked SIM 1/2 RSRP with Carrier Aggregation (`CA:`), barometer, battery, and toggleable TCP Ping.

### 2. Cellular RF (5G NSA/SA, CA & Czech BTS Registry)
* **DSDS Isolation & 5G Decoder:** Separates `DATA ACTIVE (RRC Connected)` vs. `VOICE & SMS (DSDS Standby)` and distinguishes `4G LTE`, `5G NSA` (`LTE Anchor` vs. `EN-DC NR Active`), and `5G SA` with `SS-*` / `CSI-*` metrics, exact DL/UL MHz (`n38` fixed `523999`), and `PCC/SCC/SCG` badges.
* **Czech BTS Registry (`23001` T-Mobile, `23002` O2, `23003` Vodafone):**
  * **9-Format Streaming Importer:** `.csv` (GSMweb `CP1250`/`UTF-8`), `.ntm` (NetMonster), `.clf` v3/v4, CellMapper CSV/logs, `.kml`, `.gpx`, `.geojson`, OpenCelliD `230.csv.gz` (`CC BY-SA 4.0`), and `.zip`.
  * **High-Precision Localization (Opt-In):** Queries **ČÚZK RÚIAN `GeocodeSOE`** (`~2–10 m`), **OSM Overpass** (`OSM_MAST`) for rural towers, **BeaconDB** fallback, and supports DMS paste + CETIN **MOCN** sharing while respecting `coordSourcePriority`.
  * **RF Distance & Neighbors:** Computes Haversine BTS distance, azimuth, `ΔTA`, **Auto-TA calibration (`1×`/`2×`)**, `FSPL dB`, eNodeB sibling matching, `All | 4G LTE | 5G NR` filters, and freshness-aware `PCI/TAC` mismatch warnings.

### 3. GNSS (Multi-Band SkyPlot, Raw Logging & BT Reference)
* **Constellations & Radar:** Tracks GPS, Galileo, GLONASS, BeiDou, QZSS, SBAS, and NavIC across L1/E1/B1/G1 + L5/E5a/B2a with tap-to-inspect SkyPlot (**By Constellation** / **By C/N₀**).
* **Diagnostics & Raw Exports:** Live C/N₀ bars, satellite table, `GnssMeasurementsEvent` AGC jamming score, Doppler spread, `$GNGGA/$GNRMC` stream, **Raw GNSS `.txt` / RINEX 3.03 `.obs`** (accurate GLONASS TOD pseudoranges, L1/E1/B1 tracking, valid-state filtering), and **external Bluetooth SPP NMEA GNSS** cross-check (modulo-day UTC alignment).

### 4. Map (OSM Cache, Offline `.mbtiles`, 50m Grid & Replay)
* **Offline Compliance & Layers:** OpenStreetMap passive viewed-tile caching + local **`.mbtiles` / `.sqlite` SAF archive import** (`OfflineMapManager`, *Offline Map Only* mode; bulk OSM tile downloading removed). Displays Czech BTS towers (`TM`, `O2`, `VF`), dashed RF links, and **50 m Multi-Session Coverage Grid** polygons with GeoJSON export (`≥ 3` samples).
* **Live & Synced Replay:** Background breadcrumbs from startup plus `0.5×–10×` **Synced Map + Charts Replay**.

### 5. Charts *(Compare Mode)*
Touch-scrubbing waveforms (live, replay-synced, **SIM 1 vs. SIM 2**, and **Session A vs. B** comparison): Dual-SIM RSRP & SINR, Speed, Used/Visible Satellites, PDOP, AGC Interference, optional Ping RTT, Accelerometer, Gyroscope, Compass, and Battery Temperature.

### 6. Spoofing & Jamming Shield *(31 Forensic Checks)*
* **Risk Index, Profiles & Alerting:** Weighted `0–100%` risk (`0.4·GNSS + 0.4·RF + 0.2·Time`, floor `maxSingle`), **Environment Profiles (`AUTO`–`INDOOR`)**, hysteresis (`0–30 s`), `Sound / Vibrate / Silent`, **TTS Voice Alerts**, and per-check switches with **FP%** tracking.
* **5-Day Learned Cell Map & Persistent Incidents:** Local 6-char Geohash cell memory (`cell_observations`, Room v10 `seenDays` / `lastSeenDay`) requires `≥ 5` distinct calendar days before warning on unknown cells and expires `> 180`-day stale conflicts; persistent `security_incidents` support verdicts and **CSV / GeoJSON** export; legacy `v1.10` session snapshots re-evaluate accurately (`legacySnapshotCount`).
* **Core Detectors:** 3-clock UTC audit (`GNSS · NITZ · NTP` via toggleable SNTP `tik/tak.cesnet.cz`, `time.cloudflare.com`, `cz.pool.ntp.org` + `> 500 ms` spread `INFO` notice), `ΔTA` vs. BTS & generous `40 dBm/RE` FSPL ceilings, wideband jamming (`RSSI − RSRP`), 12-month freshness-guarded 2G IMSI Catcher scoring, Dual-SIM & cellular DNS checks, `Location.isMock`, AGC compression, C/N₀ uniformity/inversion, Doppler/ADR/sky-freeze, NMEA vs. Location, external BT GNSS, IMU Gyro `ΔYaw`/step/barometer fusion (with 300 s jump-window calm decay), and Demo Attack Simulator.

### 7. History, Portable ZIP v2 Backups & Exports *(Room v10 + SQLCipher)*
* Search/rename/delete (5 s Undo), waypoint filter chips, RAT shares, 10-bin RSRP/SINR histograms, handover coordinates, battery `%/h`, **Security Re-Evaluation**, **Synced Replay**, and point inspector (`#1`…).
* **Portable ZIP v2 Backup/Restore:** PBKDF2-HMAC-SHA256 (600k) + 1 MB chunked AES-256-GCM (`SGLE v2`, `≥ 8`-char password, works across phones; v1 backwards-compatible) blocked while active logging is running, plus **CSV Import**, 1,000-row paged CSV (formula-injection safe), **Summary CSV**, 3D KML, GPX 1.1, GeoJSON, Raw `.txt`, and RINEX 3.03 `.obs`.

---

<a id="-česká-dokumentace"></a>
## 🇨🇿 Česká dokumentace

### 1. Přehled (Živý telemetrický HUD & Zkratky)
* **Záznam na pozadí & Waypointy:** Start, pauza, obnovení a zastavení měření se službou typu `location`, `WakeLock`, počítadlem km, handovery `HO SIM1/SIM2`, ručními značkami (`+ Značka`) i **automatickými waypointy** při výpadcích, kritických incidentech a změně RAT.
* **Volba dat & Režim „Jízda“:** Nezávislé přepínače skupin dat (`Položky`, vč. `logSpoofing`), HUD režim **Jízda** (6 velkých dlaždic `≥ 28 sp` + rychlé značky), **dlaždice Rychlého nastavení** i **widget plochy**.
* **Filtrované GNSS & Dual-SIM:** Ošetřuje zastaralý fix (`2,5 s / 8 s`), zobrazuje unikátní družice i L1+L5 signály, grafy SIM 1/2 s `CA:`, barometr, baterii a konfigurovatelný/vypínatelný TCP Ping.

### 2. RF parametry (5G NSA/SA, CA & Databáze BTS ČR)
* **DSDS izolace & 5G dekodér:** Odděluje `DATA AKTIVNÍ (RRC Connected)` vs. `HLAS & SMS (DSDS Standby)` a rozlišuje `4G LTE`, `5G NSA` (`LTE Kotva` vs. `EN-DC NR Aktivní`) a `5G SA` vč. `SS-*`/`CSI-*`, DL/UL MHz (`n38` opraveno do `523999`) a štítků `PCC/SCC/SCG`.
* **Databáze BTS ČR (`23001` T-Mobile, `23002` O2, `23003` Vodafone):**
  * **Streamovaný import 9 formátů:** `.csv` (GSMweb `CP1250`/`UTF-8`), `.ntm` (NetMonster), `.clf` v3/v4, CellMapper, `.kml`, `.gpx`, `.geojson`, OpenCelliD `230.csv.gz` (`CC BY-SA 4.0`) a `.zip`.
  * **Přesná lokalizace (opt-in):** **ČÚZK RÚIAN `GeocodeSOE`** (`~2–10 m`), **OSM Overpass** (`OSM_MAST`), **BeaconDB**, vkládání DMS i sdílení CETIN **MOCN**.
  * **Vzdálenost BTS & sousedé:** Haversine vzdálenost, azimut, `ΔTA`, **autokalibrace TA (`1×`/`2×`)**, `FSPL dB`, párování `eNodeB`, filtr sousedů `Vše | 4G LTE | 5G NR` a hlídání čerstvosti záznamu DB pro `PCI/TAC`.

### 3. GNSS (Vícepásmový SkyPlot, Raw logování & BT reference)
* **Konstelace & Radar:** GPS, Galileo, GLONASS, BeiDou, QZSS, SBAS a NavIC v L1/E1/B1/G1 + L5/E5a/B2a se SkyPlotem (**Podle konstelace** / **Podle C/N₀**).
* **Diagnostika & surová data:** C/N₀ grafy, tabulka satelitů, AGC monitor rušení, Doppler, `$GNGGA/$GNRMC`, zápis **Raw GNSS `.txt` / RINEX 3.03 `.obs`** (opravená pseudovzdálenost GLONASS TOD, záznam L1/E1/B1, filtrace neplatných stavů) a **externí BT NMEA GNSS** reference (modulo-day UTC).

### 4. Mapa (Cache OSM, Offline `.mbtiles`, 50m mřížka & Replay)
* **Offline soubory & vrstvy:** OpenStreetMap s automatickou cache prohlížených dlaždic + import lokálních offline souborů **`.mbtiles` / `.sqlite`** (*Pouze offline mapa*, bez hromadného stahování OSM). Vrstva **Jen BTS** (`TM`, `O2`, `VF`), čárkovaná RF linka, **50m mřížka pokrytí** s GeoJSON (`≥ 3` vzorky) a `0.5×–10×` **Synchronní Replay Mapa + Grafy**.

### 5. Grafy *(Režim porovnání)*
Dotykové křivky (živé, synchronní s Replayem, **SIM 1 vs. SIM 2** i **Relace A vs. B**): duální RSRP & SINR, rychlost, použité/viditelné satelity, PDOP, AGC rušení, volitelný Ping RTT, akcelerometr, gyroskop, kompas a teplota baterie.

### 6. Podvody (Forenzní štít s 31 kontrolami)
* **Risk Index, Profily & Výstrahy:** Vážené skóre `0–100 %` (`0,4·GNSS + 0,4·RF + 0,2·Čas`, minimum `maxSingle`), **profily prostředí (`AUTO`–`BUDOVA`)**, hystereze (`0–30 s`), `Zvuk / Vibrace / Tichý`, **TTS výstrahy** a vypínače kontrol s **FP%** v Nastavení.
* **5denní naučená mapa buněk & Deník incidentů:** Geohash mapa (`cell_observations`, Room v10 `seenDays` / `lastSeenDay`) vyžaduje `≥ 5` unikátních dnů historie a ignoruje konflikty starší 180 dnů; trvalý deník (`security_incidents`) umí verdikty a export **CSV / GeoJSON**; zpětné přepočtení v1.10 snapshotů bez falešných alarmů (`legacySnapshotCount`).
* **Hlavní detektory:** Audit 3 časů (`GNSS · NITZ · NTP` přes vypínatelné SNTP CESNET/Cloudflare/`cz.pool.ntp.org` + upozornění při NTP rozptylu `> 500 ms`), `ΔTA` a strop `FSPL` (`40 dBm/RE`), rušení (`RSSI − RSRP`), skóre 2G IMSI Catcheru (s 12měsíčním filtrem stáří BTS DB), Dual-SIM & mobilní DNS, `Location.isMock`, AGC, jednota/inverze C/N₀, Doppler/ADR/zamrzlé nebe, NMEA vs. Location, externí BT GNSS, fúze IMU (vč. 300s klidového vynulování 120s okna skoků) a Demo Simulátor útoků.

### 7. Historie, Přenositelné zálohy ZIP v2 & Exporty *(Room v10 + SQLCipher)*
* Vyhledávání, přejmenování, mazání (5s Undo), filtr waypointů, podíly RAT, histogramy RSRP/SINR, handovery, výdrž `%/h`, **zpětné přehodnocení**, **Synchronní Replay** a bodový inspektor (`#1`…).
* **Záloha/obnova ZIP v2:** PBKDF2-HMAC-SHA256 (600k) + 1 MB chunkovaný AES-256-GCM (`SGLE v2`, heslo `≥ 8` znaků, funkční i mezi různými telefony se zapnutým SQLCipherem), blokováno během záznamu; **import CSV**, stránkovaný CSV (ochrana proti injection), **Summary CSV**, 3D KML, GPX 1.1, GeoJSON, Raw `.txt` a RINEX 3.03 `.obs`.

---

<a id="-legends--legenda"></a>
## 🎨 Legends / Legenda (`v1.11`)

> Synchronized 1:1 with `MapTab.kt`, `SkyPlotView.kt`, `SecurityModels.kt`, and `BtsGeoUtils.kt`.

### 🗺️ Map Color Layers / Barevné vrstvy mapy

| Layer / Vrstva | Color Scale / Barevná škála |
| :--- | :--- |
| **RSRP (`S1 / S2`) & 50m Grid** | 🟢 `≥ -80 dBm` (Excellent / Výborný) · 🟢 `-80 to -90 dBm` (Lime) · 🟡 `-90 to -105 dBm` (Amber) · 🔴 `< -105 dBm` (Poor / Slabý) |
| **Δ `SIM 1 − SIM 2`** | 🟢 `> +5 dB` (SIM 1 stronger) · 🔵 `-5 to +5 dB` (Balanced / Vyrovnané) · 🟣 `< -5 dB` (SIM 2 stronger) |
| **BTS Towers / Vysílače** | 🟣 `TM` T-Mobile (`23001`) · 🔵 `O2` O2/CETIN (`23002`) · 🔴 `VF` Vodafone (`23003`) · `- - -` Serving RF Link |
| **Speed / Rychlost** | 🔵 `< 10 km/h` (Walk) · 🟦 `10–50 km/h` (Urban) · 🟢 `50–90 km/h` (Road) · 🔴 `> 90 km/h` (Highway) |
| **Satellites (Used) / Satelity** | 🔴 `< 5` · 🟠 `5–20` · 🟡 `21–30` · 🟢 `31–50` · 🟣 `> 50` (Best / Nejlepší) |
| **PDOP** | 🟢 `< 0.7` (Best) · 🟡 `0.7–1.5` · 🟠 `1.5–2.5` · 🟣 `2.5–3.5` · 🔴 `> 3.5` (Worst / Nejhorší) |
| **Accuracy (`L1+L5`) / Přesnost** | 🟢 `≤ 2.0 m` · 🟡 `2.0–5.0 m` · 🟠 `5.0–12.0 m` · 🟣 `12.0–25.0 m` · 🔴 `> 25.0 m` (+ live `CEP68` circle) |
| **Throughput / Datový tok** | 🟢 `≥ 90%` target · 🟡 `50–90%` target · 🔴 `< 50%` or stall `> 2 s` (`ST` = `SPEEDTEST` waypoint, `TA` = learned BTS) |

### 🛰️ SkyPlot Radar & Security Severity / SkyPlot & Závažnost

| Component / Prvek | Symbols & Tiers / Symboly a stupně |
| :--- | :--- |
| **SkyPlot Markers** | **● Solid fill** = Used in fix / Ve fixu · **○ Colored ring** = Visible / Mimo fix · **🟢 Green halo** = Dual-band **L5 / E5a / B2a** |
| **SkyPlot `By C/N₀` Mode** | 🟢 `≥ 35 dB-Hz` (Strong / Silný) · 🔵 `25–34 dB-Hz` · 🟡 `< 25 dB-Hz` (Weak / Slabý) |
| **Security Status** | 🟢 `OK` · 🔵 `INFO` · 🟡 `WARNING` · 🔴 `CRITICAL` · ⚪ `NOT_EVALUATED` (excluded from Risk Index) |
| **BTS `coordSource` Priority** | `MANUAL (100)` > `CLF/NTM/KML/GPX/GEOJSON (85)` > `RUIAN (80)` > `OSM_MAST (75)` > `CELLMAPPER (70)` > `GEOCODER (55)` > `BEACONDB (45)` > `OPENCELLID (40)` > `CELLMAPPER_LOG (25)` |

---

<a id="-permissions--network-disclosure--oprávnění--síť"></a>
## 🔐 Permissions & Network Disclosure / Oprávnění & Síť

Every permission below matches `app/src/main/AndroidManifest.xml` 1:1 (`ACCESS_BACKGROUND_LOCATION` is **not** requested; background logging uses an explicit `location` Foreground Service):

| Permission / Oprávnění | Purpose (EN) | Účel (CZ) |
| :--- | :--- | :--- |
| `ACCESS_FINE_LOCATION` / `COARSE` | GNSS fixes, raw satellite measurements & cell tower RF info | GNSS poloha, surová data družic a informace o buňkách |
| `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_LOCATION` | Continuous recording while user-started logging is active | Nepřerušované měření při ručně spuštěném záznamu |
| `READ_PHONE_STATE` & `READ_BASIC_PHONE_STATE` | Dual-SIM carrier labels & cell info (zero calls/SMS/contacts) | Pouze názvy operátorů Dual-SIM a buňky (bez hovorů/SMS) |
| `ACTIVITY_RECOGNITION` | Step cadence for IMU kinematics & stationary drift filter | Kadence kroků pro IMU kinematiku a filtr klidu |
| `BLUETOOTH` (API ≤ 30) & `BLUETOOTH_CONNECT` | Optional external Bluetooth SPP NMEA GNSS receivers | Volitelné připojení externího BT NMEA GNSS |
| `USE_BIOMETRIC` | Optional biometric app lock (with background auto-lock) | Volitelné biometrické uzamčení (s automatickým zámkem) |
| `POST_NOTIFICATIONS` | Foreground logging status notification & critical alerts | Stálá notifikace běžícího záznamu a kritické výstrahy |
| `WAKE_LOCK` | Timed partial wake lock during active logging | Časově omezený WakeLock při aktivním měření |
| `INTERNET` & `ACCESS_NETWORK_STATE` | OSM viewed tiles, SNTP, cellular TCP ping, opt-in BTS geocoding | Dlaždice OSM, SNTP, mobilní Ping a volitelné dohledání BTS |

### 🌐 Network Endpoints & Workspace Files
* **OpenStreetMap (`tile.openstreetmap.org`):** Passive tile viewing + local cache (ODbL); local offline maps supported via `.mbtiles`/`.sqlite` without scraping.
* **SNTP (`UDP:123`, toggleable in Settings):** `tik.cesnet.cz`, `tak.cesnet.cz`, `time.cloudflare.com`, `cz.pool.ntp.org`.
* **Connectivity Ping (toggleable & `host[:port]` configurable):** TCP connect check (default `8.8.8.8:53` over cellular interface, 10-attempt window, paused during active throughput tests).
* **Throughput Test (user-started, cellular-only):** `speed.cloudflare.com/__down` / `/__up` (CBR DL/UL), `t0`–`t3.speed.cloudflare.com` (4-stream MAX test), plus optional user-configured `iperf3` 3.x server.
* **GNSS Almanac (daily, toggleable):** GPS YUMA (`celestrak.org` / NAVCEN) & Galileo almanac stored in `filesDir/almanac/`.
* **BTS Geocoding (opt-in only, `autoGeocodeBts = false` default):** `ags.cuzk.gov.cz` (ČÚZK RÚIAN), Overpass API, `api.beacondb.net`.
* **AI Studio Workspace Metadata:** `metadata.json` and `.env.example` exist exclusively for Google AI Studio workspace hosting; **GNSS & Net Logger** performs zero AI/LLM calls and uses zero API keys.

---

## ⚠️ Requirements, Limitations & Legal Notice

* **Hardware & Android OEM Variability:** Raw GNSS pseudoranges (`GnssMeasurementsEvent`), AGC interference, and Carrier Phase (`ADR`) depend on handset GNSS chipset support and Android GNSS duty-cycling (*"Force full GNSS measurements"* in Developer Options improves ADR/Doppler continuity). Timing Advance (`TA`) requires `RRC Connected` traffic. Czech BTS pre-targeting covers `MCC 230` (`23001/02/03`); outside Czechia, import regional `.clf`/`.ntm`/OpenCelliD files or offline `.mbtiles`.
* **Heuristic & Legal Disclaimer:** All 31 checks in the **Spoofing** tab are empirical heuristics for RF/GNSS research and diagnostics; they are **not** cryptographic or legal proof of spoofing/jamming. Always operate in accordance with local telecom and privacy laws.
* **Issues & Security:** Report bugs or false positives via [`.github/ISSUE_TEMPLATE/`](.github/ISSUE_TEMPLATE/); report security vulnerabilities privately per [`SECURITY.md`](SECURITY.md). Full licensing & attributions: [`LICENSE`](LICENSE) (`GPL-3.0-or-later`) & [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).

---

<a id="-releases--vydání"></a>
## 📦 Releases / Vydání

* **Full Changelog:** [`CHANGELOG.md`](CHANGELOG.md)
* **GitHub Releases:** Signed APKs & checksums published at [github.com/FreshSPK/GNSS-and-Net-Logger/releases](https://github.com/FreshSPK/GNSS-and-Net-Logger/releases).

| Version | Release Notes | Notes / Legacy APK Archive |
| :-: | :--- | :--- |
| **v1.12** | [`docs/releases/RELEASE_v1.12.md`](docs/releases/RELEASE_v1.12.md) | [`APK/GNSS_Net_Logger_v1.12.apk.zip`](APK/GNSS_Net_Logger_v1.12.apk.zip) |
| **v1.11** | [`docs/releases/RELEASE_v1.11.md`](docs/releases/RELEASE_v1.11.md) | [`APK/GNSS_Net_Logger_v1.11.apk.zip`](APK/GNSS_Net_Logger_v1.11.apk.zip) |
| **v1.10** | [`docs/releases/RELEASE_v1.10.md`](docs/releases/RELEASE_v1.10.md) | [`APK/GNSS_Net_Logger_v1.10.apk.zip`](APK/GNSS_Net_Logger_v1.10.apk.zip) |
| **v1.9** | [`docs/releases/RELEASE_v1.9.md`](docs/releases/RELEASE_v1.9.md) | [`APK/GNSS_Net_Logger_v1.9.apk.zip`](APK/GNSS_Net_Logger_v1.9.apk.zip) |
| **v1.8** | [`docs/releases/RELEASE_v1.8.md`](docs/releases/RELEASE_v1.8.md) | [`APK/GNSS_Net_Logger_v1.8.apk.zip`](APK/GNSS_Net_Logger_v1.8.apk.zip) |
| **v1.7** | [`docs/releases/RELEASE_v1.7.md`](docs/releases/RELEASE_v1.7.md) | [`APK/GNSS_Net_Logger_v1.7.apk.zip`](APK/GNSS_Net_Logger_v1.7.apk.zip) |
| **v1.6** | [`docs/releases/RELEASE_v1.6.md`](docs/releases/RELEASE_v1.6.md) | [`APK/GNSS_Net_Logger_v1.6.apk.zip`](APK/GNSS_Net_Logger_v1.6.apk.zip) |
| **v1.5** | [`docs/releases/RELEASE_v1.5.md`](docs/releases/RELEASE_v1.5.md) | [`APK/GNSS_Net_Logger_v1.5.apk.zip`](APK/GNSS_Net_Logger_v1.5.apk.zip) |
| **v1.4** | [`docs/releases/RELEASE_v1.4.md`](docs/releases/RELEASE_v1.4.md) | [`APK/GNSS_Net_Logger_v1.4.apk.zip`](APK/GNSS_Net_Logger_v1.4.apk.zip) |
| **v1.3** | [`docs/releases/RELEASE_v1.3.md`](docs/releases/RELEASE_v1.3.md) | [`APK/GNSS_Net_Logger_v1.3.apk.zip`](APK/GNSS_Net_Logger_v1.3.apk.zip) |
| **v1.2** | [`docs/releases/RELEASE_v1.2.md`](docs/releases/RELEASE_v1.2.md) | [`APK/GNSS_Net_Logger_v1.2.apk.zip`](APK/GNSS_Net_Logger_v1.2.apk.zip) |
