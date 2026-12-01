<div align="center">

# 📡 GNSS & Net Logger

**On-device Android RF drive-testing, multi-band GNSS diagnostics, Czech BTS localization & anti-spoofing forensics.**

[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--36)-3DDC84.svg?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose%20M3-7F52FF.svg?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Room](https://img.shields.io/badge/Database-Room%20v9%20%2B%20SQLCipher-FFA000.svg?style=flat-square)](https://developer.android.com/training/data-storage/room)
[![OpenStreetMap](https://img.shields.io/badge/Map-OSMDroid%20%2B%20Offline-7EBC6F.svg?style=flat-square&logo=openstreetmap&logoColor=white)](https://github.com/osmdroid/osmdroid)
[![Release](https://img.shields.io/badge/Release-v1.10-10B981.svg?style=flat-square)](RELEASE_v1.10.md)
[![VUT FEKT](https://img.shields.io/badge/VUT-FEKT%20Brno-E4002B.svg?style=flat-square)](https://www.fekt.vut.cz/)

[🌐 English](#-english-documentation) · [🇨🇿 Česky](#-česká-dokumentace) · [📖 PDF Manual (EN)](docs/GNSS_Net_Logger_v1.10_Manual_EN.pdf) · [🇨🇿 Manuál (CS)](docs/GNSS_Net_Logger_v1.10_Manual_CS.pdf) · [🎨 Legends](#-legends--legenda) · [🔐 Permissions](#-permissions--privacy--oprávnění--soukromí) · [📦 Releases](#-releases--vydání)

**Author:** Ing. Jan Kufa, Ph.D. — Department of Radio Electronics (UREL), FEKT, Brno University of Technology (VUT Brno)  
[VUT Profile](https://www.vut.cz/lide/jan-kufa-125512) · [Latest Release (v1.10)](RELEASE_v1.10.md) · [`kufa@vut.cz`](mailto:kufa@vut.cz) / [`kufa@vutbr.cz`](mailto:kufa@vutbr.cz)

</div>

---

> **100% On-Device & Privacy-First:** Zero cloud accounts, analytics SDKs, or external API keys. All telemetry stays locally in Room SQLite (`v9`, optional SQLCipher encryption, excluded from cloud backup). Network access is used strictly for OSM map tiles, SNTP `UDP:123` time sync, cellular ping, and opt-in BTS geocoding.

---

## 🏗️ Architecture & Tab Overview

```text
┌──────────────────────────────────────────────────────────────────────────────────┐
│                       GNSS & Net Logger v1.10 (On-Device)                        │
├──────────────────────┬───────────────────────────┬───────────────────────────────┤
│   Hardware & Radio   │     Engines & Analysis    │     Persistence & Exports     │
│  • LocationManager   │  • Dual-SIM DSDS Engine   │  • Room v9 (MIG 8→9)          │
│  • GnssStatus / Raw  │  • GNSS + BT NMEA Ref     │  • AES-256 ZIP & SQLCipher    │
│  • TelephonyManager  │  • BTS DB + Learned Cells │  • CSV / KML / GPX / GeoJSON  │
│  • IMU & Barometer   │  • ČÚZK RÚIAN + BeaconDB  │  • Raw GNSS .txt / RINEX 3.03 │
│  • SNTP UDP:123      │  • SecurityAnalyzer (31)  │  • Offline OSM + Tile/Widget  │
└──────────────────────┴───────────────────────────┴───────────────────────────────┘
```

| # | English | Česky | Summary / Přehled |
| :-: | :--- | :--- | :--- |
| 1 | **Overview** | **Přehled** | Foreground logging, manual & auto-waypoints, selective `Fields`, GNSS/Dual-SIM HUD, Driving Mode, QS Tile & Widget |
| 2 | **Cellular RF** | **RF parametry** | Per-SIM DSDS isolation, 5G NSA/SA & CA decoder, Czech BTS DB (`23001/02/03`), ΔTA + Auto-TA cal, FSPL & neighbors |
| 3 | **GNSS** | **GNSS** | L1+L5/E5a/B2a SkyPlot radar, C/N₀ bars, satellite table, AGC jamming, NMEA, Raw `.txt` / RINEX 3.03 & BT NMEA ref |
| 4 | **Map** | **Mapa** | OpenStreetMap + Offline OSM regions, BTS layer, 50 m coverage heatmap, RF links & synced `0.5×–10×` replay |
| 5 | **Charts** | **Grafy** | Touch-scrubbing waveforms (live, replay-synced, SIM 1 vs. SIM 2 & Session A vs. B comparison) |
| 6 | **Spoofing** | **Podvody** | Threat Risk Index (`0–100%`), Environment Profiles (`AUTO`–`INDOOR`), learned cell map, 31 checks, incident log (`FP%`) & TTS |
| 7 | **History** | **Historie** | Search/rename/re-evaluate sessions, RAT & RSRP analytics, synced replay, ZIP backup/CSV import & exports |

---

<a id="-english-documentation"></a>
## 🌐 English Documentation

### 1. Overview (Live Telemetry HUD & Field Shortcuts)
* **Foreground Recording & Waypoints:** Start/Pause/Resume/Stop background logging with persistent notification, timed `WakeLock`, odometer, `HO SIM1/SIM2` counters, manual `+ Mark` tags (*Tunnel*, *Interference*, *BTS*), and **automatic waypoints** on outages, critical alarms, and RAT transitions.
* **Selective Logging & Driving HUD:** Toggle logged groups (`Fields`, incl. `logSpoofing`), switch to **Driving Mode** (6 large `≥ 28 sp` tiles + one-tap markers), or control recording from the **Quick Settings Tile** and **Home Screen Widget**.
* **Filtered GNSS & Dual-SIM Readout:** Suppresses stale DOP/speed when `< 4` SVs are in fix, displaying unique vs. L1+L5 signals, stacked SIM 1/2 RSRP with Carrier Aggregation (`CA:`), barometer, battery, and cellular ping.

### 2. Cellular RF (5G NSA/SA, CA & Czech BTS Registry)
* **DSDS Isolation & 5G Decoder:** Separates `DATA ACTIVE (RRC Connected)` vs. `VOICE & SMS (DSDS Standby)` and distinguishes `4G LTE`, `5G NSA` (`LTE Anchor` vs. `EN-DC NR Active`), and `5G SA` with `SS-*` / `CSI-*` metrics, exact DL/UL MHz, and `PCC/SCC/SCG` badges.
* **Czech BTS Registry (`23001` T-Mobile, `23002` O2, `23003` Vodafone):**
  * **9-Format Streaming Importer:** `.csv` (GSMweb `CP1250`/`UTF-8`), `.ntm` (NetMonster), `.clf` v3/v4, CellMapper CSV/logs, `.kml`, `.gpx`, `.geojson`, OpenCelliD `230.csv.gz`, and `.zip`.
  * **High-Precision Localization:** Queries **ČÚZK RÚIAN `GeocodeSOE`** (`~2–10 m`), **OSM Overpass** (`OSM_MAST`) for rural towers, **BeaconDB** fallback, and supports DMS paste (`Loc: 49°20'36.18"N 16°24'34.73"E`) + CETIN **MOCN** sharing while respecting `coordSourcePriority`.
  * **RF Distance & Neighbors:** Computes Haversine BTS distance, azimuth, `ΔTA`, **Auto-TA calibration (`1×`/`2×`)**, `FSPL dB`, eNodeB sibling matching, `All | 4G LTE | 5G NR` neighbor filter chips, and `PCI/TAC` mismatch warnings.

### 3. GNSS (Multi-Band SkyPlot, Raw Logging & BT Reference)
* **Constellations & Radar:** Tracks GPS, Galileo, GLONASS, BeiDou, QZSS, SBAS, and NavIC across L1/E1/B1/G1 + L5/E5a/B2a with tap-to-inspect SkyPlot (**By Constellation** / **By C/N₀**).
* **Diagnostics & Raw Exports:** Live C/N₀ bars, satellite table, `GnssMeasurementsEvent` AGC jamming score, Doppler spread, `$GNGGA/$GNRMC` stream, **Raw GNSS `.txt` / RINEX 3.03 `.obs`** logging, and **external Bluetooth SPP NMEA GNSS** cross-check.

### 4. Map (OSM, Offline Cache, 50m Heatmap & Synced Replay)
* **Layers & RF Links:** OpenStreetMap + **Offline OSM regions** (`OfflineMapManager`, *Offline Map Only* mode), **BTS Only** browser (`TM`, `O2`, `VF`) with mast popups, dashed serving RF links, and **50 m Multi-Session Coverage Grid** polygons with GeoJSON export (`≥ 3` samples).
* **Live & Synced Replay:** Background breadcrumbs from startup plus `0.5×–10×` **Synced Map + Charts Replay** (`SessionReplayPlayer`).

### 5. Charts *(Compare Mode)*
Touch-scrubbing waveforms (live, replay-synced, **SIM 1 vs. SIM 2**, and **Session A vs. B** comparison): Dual-SIM RSRP & SINR, Speed, Used/Visible Satellites, PDOP, AGC Interference, Ping RTT, Accelerometer, Gyroscope, Compass, and Battery Temperature.

### 6. Spoofing & Jamming Shield *(31 Forensic Checks)*
* **Risk Index, Profiles & Alerting:** Fused `0–100%` risk (**GNSS**, **RF**, **Clock**), **Environment Profiles (`AUTO / CITY / RURAL / HIGHWAY / TRAIN / INDOOR`)**, configurable hysteresis (`0–30 s`), `Sound / Vibrate / Silent` modes, **TTS Voice Alerts**, and per-check switches with **FP%** tracking in Settings.
* **Learned Cell Map & Persistent Incidents:** Local 6-char Geohash cell memory (`cell_observations`) detects rogue/unknown cells and `PCI/TAC` conflicts; persistent `security_incidents` support *True / False Positive / Uncertain* verdicts and **CSV / GeoJSON** export; historical sessions can be **re-evaluated** against any profile.
* **Core Detectors:** 3-clock UTC audit (`GNSS · NITZ · NTP` via RFC 4330 SNTP `UDP:123` + `GnssClock` discontinuity gating), `ΔTA` vs. BTS & FSPL ceilings, wideband jamming (`RSSI − RSRP`), 2G IMSI Catcher scoring, Dual-SIM & cellular DNS checks, `Location.isMock`, AGC compression, C/N₀ uniformity/inversion, Doppler/ADR/sky-freeze, NMEA vs. Location, external BT GNSS, IMU Gyro `ΔYaw`/step/barometer fusion, and Demo Attack Simulator.

### 7. History, Backups & Exports *(Room v9 + SQLCipher)*
* **Analytics & Replay:** Search/rename/delete (5 s Undo), waypoint filter chips, RAT shares, 10-bin RSRP/SINR histograms, handover coordinates, battery `%/h`, **Security Re-Evaluation**, **Synced Replay**, and numbered point inspector (`#1`…) with jump-to-Map.
* **Backups & Streaming Exports:** Full **ZIP Backup/Restore** (optional **AES-256** encryption) + **CSV Import**, 1,000-row paged CSV (formula-injection safe) & multi-session **Summary CSV**, 3D KML, GPX 1.1, GeoJSON (tracks, 50 m grid, incidents), Raw `.txt`, and RINEX 3.03 `.obs`.

### ⚙️ Settings & 20-Page PDF Manual
* Czech / English / System language, High Contrast, Font Scale (`100/125/150%`), Keep Screen On, Demo Mode, Sampling presets (`Walking`, `Driving`, `Static`) & sliders (`1–60 s`, `5–200 m`), IMU Stationary Filter, `1×`/`2×` TA + Auto-TA calibration, per-PLMN NR gNB bit length (`22–32`), optional **SQLCipher DB encryption & Biometric lock**, and **23-page illustrated Technical & User Manual** (with Table of Contents, A–Z Subject Index & block-by-block detector physics): [`docs/GNSS_Net_Logger_v1.10_Manual_EN.pdf`](docs/GNSS_Net_Logger_v1.10_Manual_EN.pdf) (also built-in via `Info ⓘ`).

---

<a id="-legends--legenda"></a>
## 🎨 Legends / Legenda (`v1.10`)

> Consistent with in-app legends in `MapTab.kt`, `SkyPlotView.kt`, `SecurityModels.kt`, and `BtsGeoUtils.kt`.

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

### 🛰️ SkyPlot Radar & Security Severity / SkyPlot & Závažnost

| Component / Prvek | Symbols & Tiers / Symboly a stupně |
| :--- | :--- |
| **SkyPlot Markers** | **● Solid fill** = Used in fix / Ve fixu · **○ Colored ring** = Visible / Mimo fix · **🟢 Green halo** = Dual-band **L5 / E5a / B2a** |
| **SkyPlot `By C/N₀` Mode** | 🟢 `≥ 35 dB-Hz` (Strong / Silný) · 🔵 `25–34 dB-Hz` · 🟡 `< 25 dB-Hz` (Weak / Slabý) |
| **Security Status** | 🟢 `OK` · 🔵 `INFO` · 🟡 `WARNING` · 🔴 `CRITICAL` · ⚪ `NOT_EVALUATED` (excluded from Risk Index) |
| **BTS `coordSource` Priority** | `MANUAL (100)` > `CLF/NTM/KML/GPX/GEOJSON (85)` > `RUIAN (80)` > `OSM_MAST (75)` > `CELLMAPPER (70)` > `GEOCODER (55)` > `BEACONDB (45)` > `OPENCELLID (40)` > `CELLMAPPER_LOG (25)` |

---

<a id="-česká-dokumentace"></a>
## 🇨🇿 Česká dokumentace

### 1. Přehled (Živý telemetrický HUD & Zkratky)
* **Záznam na pozadí & Waypointy:** Start, pauza, obnovení a zastavení měření se stálou notifikací, `WakeLock`, počítadlem km, handovery `HO SIM1/SIM2`, ručními značkami (`+ Značka`: *Tunel*, *Rušení*, *BTS*) a **automatickými waypointy** při výpadcích, kritických incidentech a změně sítě.
* **Volba dat & Režim „Jízda“:** Nezávislé zapínání skupin dat (`Položky`, vč. `logSpoofing`), HUD režim **Jízda** (6 velkých dlaždic `≥ 28 sp` + rychlé značky), **dlaždice Rychlého nastavení** i **widget plochy**.
* **Filtrované GNSS & Dual-SIM:** Při `< 4` satelitech ve fixu zobrazuje čisté `"—"`, ukazuje unikátní družice i pásma L1+L5, grafy SIM 1/2 s `CA:`, barometr, baterii a mobilní ping.

### 2. RF parametry (5G NSA/SA, CA & Databáze BTS ČR)
* **DSDS izolace & 5G dekodér:** Odděluje `DATA AKTIVNÍ (RRC Connected)` vs. `HLAS & SMS (DSDS Standby)` a rozlišuje `4G LTE`, `5G NSA` (`LTE Kotva` vs. `EN-DC NR Aktivní`) a `5G SA` vč. `SS-*` / `CSI-*`, DL/UL MHz a štítků `PCC/SCC/SCG`.
* **Databáze BTS ČR (`23001` T-Mobile, `23002` O2, `23003` Vodafone):**
  * **Streamovaný import 9 formátů:** `.csv` (GSMweb `CP1250`/`UTF-8`), `.ntm` (NetMonster), `.clf` v3/v4, CellMapper, `.kml`, `.gpx`, `.geojson`, OpenCelliD `230.csv.gz` a `.zip`.
  * **Přesná lokalizace:** **ČÚZK RÚIAN `GeocodeSOE`** (`~2–10 m`), **OSM Overpass** (`OSM_MAST`) pro mimoměstské stožáry, **BeaconDB**, vkládání DMS z *GSMweb Mapy* (`Loc: ...`) a sdílení **MOCN** s hlídáním `coordSourcePriority`.
  * **Vzdálenost BTS & sousedé:** Haversine vzdálenost, azimut, `ΔTA`, **autokalibrace TA (`1×`/`2×`)**, `FSPL dB`, párování `eNodeB` sektorů, filtr sousedů `Vše | 4G LTE | 5G NR` a kontrola `PCI/TAC`.

### 3. GNSS (Vícepásmový SkyPlot, Raw logování & BT reference)
* **Konstelace & Radar:** GPS, Galileo, GLONASS, BeiDou, QZSS, SBAS a NavIC v L1/E1/B1/G1 + L5/E5a/B2a s interaktivním SkyPlotem (**Podle konstelace** / **Podle C/N₀**).
* **Diagnostika & surová data:** C/N₀ grafy, tabulka satelitů, AGC monitor rušení, Doppler, tok `$GNGGA/$GNRMC`, zápis **Raw GNSS `.txt` / RINEX 3.03 `.obs`** a podpora **externího Bluetooth NMEA GNSS přijímače**.

### 4. Mapa (OSM, Offline regiony, 50m heatmapa & Synchronní Replay)
* **Vrstvy & RF linky:** OpenStreetMap + **offline OSM regiony** (`OfflineMapManager`, přepínač *Pouze offline mapa*), režim **Jen BTS** (`TM`, `O2`, `VF`) s detailem stožáru, čárkovaná RF linka a **50m mřížka pokrytí** s exportem GeoJSON (`≥ 3` vzorky).
* **Živá trasa & Replay:** Průběžná trasa od startu aplikace a `0.5×–10×` **Synchronní přehrávač Mapa + Grafy** (`SessionReplayPlayer`).

### 5. Grafy *(Režim porovnání)*
Dotykové křivky (živé, synchronní s Replayem, **SIM 1 vs. SIM 2** i **Relace A vs. B**): duální RSRP & SINR, rychlost, použité/viditelné satelity, PDOP, AGC rušení, Ping RTT, akcelerometr, gyroskop, kompas a teplota baterie.

### 6. Podvody (Forenzní štít s 31 kontrolami)
* **Risk Index, Profily & Výstrahy:** Souhrnné skóre `0–100 %` (**GNSS**, **RF**, **Čas**), **profily prostředí (`AUTO / MĚSTO / VENKOV / DÁLNICE / VLAK / BUDOVA`)**, hystereze (`0–30 s`), `Zvuk / Vibrace / Tichý`, **hlasové TTS výstrahy** a vypínače jednotlivých kontrol se statistikou **FP%** v Nastavení.
* **Naučená mapa buněk & Deník incidentů:** Lokální Geohash mapa (`cell_observations`) hlásí neznámé buňky a konflikty `PCI/TAC`; trvalý deník (`security_incidents`) umí verdikty (*Skutečný / Falešný poplach / Nevím*) a export **CSV / GeoJSON**; historické relace lze **zpětně přepočítat**.
* **Hlavní detektory:** Audit 3 časů (`GNSS · NITZ · NTP` přes SNTP `UDP:123` + `GnssClock`), `ΔTA` a strop `FSPL`, rušení (`RSSI − RSRP`), skóre 2G IMSI Catcheru, Dual-SIM & mobilní DNS, `Location.isMock`, AGC, jednota/inverze C/N₀, Doppler/ADR/zamrzlé nebe, NMEA vs. Location, externí BT GNSS, fúze IMU (gyroskop `ΔYaw`, krokoměr, barometr) a Demo Simulátor útoků.

### 7. Historie, Zálohy & Exporty *(Room v9 + SQLCipher)*
* **Analytika & Replay:** Vyhledávání, přejmenování, mazání (5s Undo), filtr waypointů, podíly RAT, histogramy RSRP/SINR, handovery, výdrž `%/h`, **zpětné přehodnocení rizika**, **Synchronní Replay** a bodový inspektor (`#1`…) se skokem na Mapu.
* **Zálohy & Exporty:** Plná **záloha/obnova ZIP** (volitelně **AES-256**) + **import CSV**, stránkovaný CSV (s ochranou proti injection), souhrnný **Summary CSV**, 3D KML, GPX 1.1, GeoJSON (trasy, 50m mřížka, incidenty), Raw `.txt` a RINEX 3.03 `.obs`.

### ⚙️ Nastavení & 23stránkový PDF manuál
* Čeština / Angličtina / Systém, Vysoký kontrast, Velikost písma (`100/125/150 %`), Nezhasínat displej, Demo režim, předvolby vzorkování (`Chůze`, `Jízda`, `Statický`) + posuvníky (`1–60 s`, `5–200 m`), IMU filtr klidu, TA `1×`/`2×` + autokalibrace, délka NR gNB (`22–32` bitů), volitelné **šifrování SQLCipher & biometrický zámek** a **23stránkový ilustrovaný technický manuál PDF** (s obsahem, věcným rejstříkem A–Z a detailním blokovým výkladem detektorů): [`docs/GNSS_Net_Logger_v1.10_Manual_CS.pdf`](docs/GNSS_Net_Logger_v1.10_Manual_CS.pdf) (dostupný i v aplikaci pod `Info ⓘ`).

---

<a id="-permissions--privacy--oprávnění--soukromí"></a>
## 🔐 Permissions & Privacy / Oprávnění & Soukromí

| Permission / Oprávnění | Purpose (EN) | Účel (CZ) |
| :--- | :--- | :--- |
| `ACCESS_FINE_LOCATION` / `COARSE` | GNSS position, raw satellites & cell measurements | GNSS poloha, surová data družic a buňky |
| `READ_PHONE_STATE` | Dual-SIM carrier labels only (no calls/SMS/IMEI) | Pouze názvy operátorů Dual-SIM (bez hovorů/SMS/IMEI) |
| `ACTIVITY_RECOGNITION` | Step cadence for IMU kinematics & stillness filter | Kadence kroků pro IMU kinematiku a filtr klidu |
| `BLUETOOTH_CONNECT` | Optional external BT SPP NMEA GNSS receivers | Volitelné připojení externího BT NMEA GNSS |
| `USE_BIOMETRIC` | Optional biometric app lock on startup | Volitelné biometrické uzamčení při spuštění |
| `FOREGROUND_SERVICE*` | Uninterrupted background logging | Nepřerušované měření na pozadí |
| `POST_NOTIFICATIONS` | Active recording notification | Notifikace běžícího záznamu |
| `INTERNET` / `ACCESS_NETWORK_STATE` | OSM tiles/offline cache, SNTP `UDP:123`, opt-in BTS lookup, cellular ping | Dlaždice OSM, SNTP `UDP:123`, volitelné BTS dohledání, ping |

---

<a id="-releases--vydání"></a>
## 📦 Releases / Vydání

| Version | Release Notes | APK Archive |
| :-: | :--- | :--- |
| **v1.10** | [RELEASE_v1.10.md](RELEASE_v1.10.md) | [`APK/GNSS_Net_Logger_v1.10.apk.zip`](APK/GNSS_Net_Logger_v1.10.apk.zip) |
| **v1.9** | [RELEASE_v1.9.md](RELEASE_v1.9.md) | [`APK/GNSS_Net_Logger_v1.9.apk.zip`](APK/GNSS_Net_Logger_v1.9.apk.zip) |
| **v1.8** | [RELEASE_v1.8.md](RELEASE_v1.8.md) | [`APK/GNSS_Net_Logger_v1.8.apk.zip`](APK/GNSS_Net_Logger_v1.8.apk.zip) |
| **v1.7** | [RELEASE_v1.7.md](RELEASE_v1.7.md) | [`APK/GNSS_Net_Logger_v1.7.apk.zip`](APK/GNSS_Net_Logger_v1.7.apk.zip) |
| **v1.6** | [RELEASE_v1.6.md](RELEASE_v1.6.md) | [`APK/GNSS_Net_Logger_v1.6.apk.zip`](APK/GNSS_Net_Logger_v1.6.apk.zip) |
| **v1.5** | [RELEASE_v1.5.md](RELEASE_v1.5.md) | [`APK/GNSS_Net_Logger_v1.5.apk.zip`](APK/GNSS_Net_Logger_v1.5.apk.zip) |
| **v1.4** | [RELEASE_v1.4.md](RELEASE_v1.4.md) | [`APK/GNSS_Net_Logger_v1.4.apk.zip`](APK/GNSS_Net_Logger_v1.4.apk.zip) |
| **v1.3** | [RELEASE_v1.3.md](RELEASE_v1.3.md) | [`APK/GNSS_Net_Logger_v1.3.apk.zip`](APK/GNSS_Net_Logger_v1.3.apk.zip) |
| **v1.2** | [RELEASE_v1.2.md](RELEASE_v1.2.md) | [`APK/GNSS_Net_Logger_v1.2.apk.zip`](APK/GNSS_Net_Logger_v1.2.apk.zip) |
