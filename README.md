# 📡 GNSS & Net Logger

[English](#english-documentation) | [Česky](#česká-dokumentace)

[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--36)-3DDC84.svg?style=flat&logo=android)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-Compose%20M3-7F52FF.svg?style=flat&logo=kotlin)](https://kotlinlang.org/)
[![Room](https://img.shields.io/badge/Database-Room%20v8%20SQLite-FFA000.svg?style=flat)](https://developer.android.com/training/data-storage/room)
[![OpenStreetMap](https://img.shields.io/badge/Map-OSMDroid-7EBC6F.svg?style=flat&logo=openstreetmap)](https://github.com/osmdroid/osmdroid)
[![Release](https://img.shields.io/badge/Release-v1.9-10B981.svg?style=flat)](RELEASE_v1.9.md)
[![VUT FEKT](https://img.shields.io/badge/VUT-FEKT%20Brno-E4002B.svg?style=flat)](https://www.fekt.vut.cz/)

Standalone native Android application for field RF drive-testing, multi-constellation GNSS satellite diagnostics, Dual-SIM (4G LTE / 5G NSA / 5G SA) network telemetry logging, high-precision Czech 3-operator BTS localization (**ČÚZK RÚIAN + BeaconDB + multi-format NTM/CLF/CellMapper/KML/OpenCelliD**), and real-time GNSS/RF anti-spoofing & jamming detection. Runs **100% locally** with zero external API keys, cloud accounts, or tracking SDKs (optional opt-in online BTS lookups).

* **Author:** Ing. Jan Kufa, Ph.D. — Department of Radio Electronics (UREL), FEKT, Brno University of Technology (VUT Brno)
* **Links:** [VUT Profile](https://www.vut.cz/lide/jan-kufa-125512) · [Latest Release (v1.9)](RELEASE_v1.9.md) · [All Releases](https://github.com/FreshSPK/GNSS-and-Net-Logger/releases)
* **Contact:** `kufa@vut.cz` / `kufa@vutbr.cz`

---

## Architecture & Screen Map

```text
┌────────────────────────────────────────────────────────────────────────────────┐
│                        GNSS & Net Logger (100% On-Device)                      │
├─────────────────────┬───────────────────────────┬──────────────────────────────┤
│   Hardware & Radio  │     Analysis & Engine     │     Persistence & Output     │
│  • LocationManager  │  • Dual-SIM Cell Engine   │  • Room SQLite (v8, MIG 7→8) │
│  • GnssStatus / Raw │  • GNSS & SkyPlot Engine  │  • Foreground Service + Mark │
│  • TelephonyManager │  • BtsRepository (v1.9)   │  • CSV / 3D KML / GPX / JSON │
│  • IMU & Barometer  │  • ČÚZK RÚIAN + BeaconDB │  • OSMDroid Map + BTS Layer  │
│  • SNTP UDP:123     │  • SecurityAnalyzer (18) │  • 6-Page Vector PDF Manual  │
└─────────────────────┴───────────────────────────┴──────────────────────────────┘
```

| # | English Tab | Česká záložka | Core Purpose / Hlavní účel |
| :-: | :--- | :--- | :--- |
| 1 | **Overview** | **Přehled** | Foreground recording, waypoints (`+ Mark`), selective `Fields` (incl. `logSpoofing`), GNSS kinematics, Dual-SIM & sensor HUD |
| 2 | **Cellular RF** | **RF parametry** | Dual-SIM DSDS isolation, 5G NSA/SA & CA decoder, Czech BTS DB (`23001/02/03`), ΔTA, FSPL, neighbor cells & DB PCI/TAC check |
| 3 | **GNSS** | **GNSS** | Multi-constellation L1+L5/E5a/B2a SkyPlot radar, C/N₀ bars, satellite table, `GnssMeasurementsEvent` AGC & NMEA stream |
| 4 | **Map** | **Mapa** | OpenStreetMap + BTS Tower layer, BTS-only browser, RF serving links, live breadcrumbs & clickable historical replay |
| 5 | **Charts** | **Grafy** | Interactive touch-scrubbing waveforms (RSRP, SINR, Speed, Sats, PDOP, AGC, Ping, IMU, Battery) |
| 6 | **Spoofing** *(v1.7)* | **Podvody** *(v1.7)* | Threat Risk Index (`0–100%`), 3-clock NTP/NITZ/GNSS audit, TA-vs-RSRP & FSPL ceiling, Gyro/Mag/Step & NMEA/ADR forensics, Dual-SIM check, Simulator |
| 7 | **History** | **Historie** | Search/rename sessions, Dual-SIM + Security analytics, numbered point inspector (`#1`…) with jump-to-Map & CSV/KML/GPX/GeoJSON exports |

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

### 4. Map (OpenStreetMap, BTS Layer & Live/Replay Tracks)
* **BTS Layer, BTS-Only Mode & Serving RF Links:** Toggleable OpenStreetMap overlay plus dedicated **BTS Only** mode showing operator-colored towers (`TM`, `O2`, `VF`), serving SIM 1 / SIM 2 masts, clickable tower details (co-located cells/bands/PCIs/TACs + DB shortcut), and dashed UE-to-BTS RF link lines.
* **Live & Replay Tracks:** Continuously collects background breadcrumbs from startup (`since start`) and renders identical color-coded tracks in Live and History Replay modes.
* **Color Layers (`S1` / `S2` toggle):**
  * **RSRP:** Green (`> -80 dBm`) to Red (`< -105 dBm`)
  * **Speed:** Blue (`< 10 km/h`) to Red (`> 90 km/h`)
  * **Satellites:** Red (`< 5`), Orange (`5–20`), Yellow (`21–30`), Green (`31–50`), Violet (`> 50`)
  * **PDOP:** Green (`< 0.7`), Yellow (`0.7–1.5`), Orange (`1.5–2.5`), Violet (`2.5–3.5`), Red (`> 3.5`)
  * **Accuracy (L1+L5):** Green (`≤ 2.0 m`), Yellow (`2.0–5.0 m`), Orange (`5.0–12.0 m`), Violet (`12.0–25.0 m`), Red (`> 25.0 m`) + live CEP68 uncertainty circle

### 5. Charts
Interactive touch-scrubbing Canvas waveforms (live & historical): **Dual-SIM RSRP & SINR**, **Speed**, **Satellites** (**Used** vs. **Visible**), **PDOP**, **AGC Interference**, **Ping RTT**, **Accelerometer**, **Gyroscope**, **Compass**, and **Battery Temperature**.

### 6. Spoofing & Jamming Shield *(v1.7)*
* **Threat Risk Index (`0–100%`) & Sub-Scores:** Fused risk score across **GNSS**, **Cell RF**, and **Clock**, with bottom-bar warning badge, **Deep Scan**, tap-to-inspect **Check Detail Popups** (unclipped values, meaning & calculation formula), timestamped **Incident Log**, and **acoustic warning tone** on critical events during active recording.
* **Multi-Source UTC Time Audit (`GNSS · NITZ · NTP`):** Built-in RFC 4330 SNTP UDP:123 client (`time.google.com`, `tik.cesnet.cz`, `pool.ntp.org`, `time.cloudflare.com`) with RTT + callback-age alignment compared against hardware `GnssClock` UTC (`±2,000 ms` nominal) and cellular NITZ (`±2,500 / 3,500 ms`), plus active-3D-fix hardware discontinuity gating (`>= 2` jumps, session-reset on restart).
* **RF Propagation Physics, Dual-SIM & Cellular DNS Audit:** Validates Timing Advance against known BTS Haversine distance (`ΔTA`), checks RSRP against path-loss and FSPL ceilings (`ΔFSPL > +12 dB`), flags wideband jamming (`RSSI − RSRP > 38 dB` + SINR/RSRQ), 2G downgrades, reserved test IDs (`PLMN 00101`/`TAC 0/1`/`eNB 0/1`), narrow `1.4/3 MHz` LTE channels, poor `CQI` at strong RSRP, stationary IMU TA drops, Dual-SIM cross-correlation (`2G+TA=0` divergence, BTS `> 40 km`), and private cellular DNS / Captive Portal / `DATA_SUSPENDED` anomalies.
* **Deep GNSS Anti-Spoofing & Multi-Sensor Fusion:** Evaluates `Location.isMock`, AGC compression, uniform C/N₀ & elevation inversion, orbital Doppler spread (`σ_v < 45 m/s`), L1-only & single-constellation GPS drops, raw `$GNGGA/$GNRMC` vs. Android Location (`> 35 m`), carrier-phase **ADR** collapse, opposite Doppler-vs-elevation trends, `≥ 60 s` sky freeze, `C/N₀` takeover steps, **Gyroscope `ΔYaw` vs. GNSS bearing**, magnetometer `|B|` (`18–95 µT`), zero-permission walking cadence (`imu_step_speed`), barometer `Δh > 40 m`, teleport jumps, and GNSS-vs-BTS distance (`> 45 km`).
* **Demo Attack Simulator:** One-tap Demo Mode verification scenarios (*GNSS Spoof*, *GNSS Jamming*, *2G IMSI Catcher*, *TA + Power*, *Time Drift*).

### 7. History & Exports (Room DB v8)
* **Session Management & Analytics:** Search, rename, delete with confirmation + 5 s Undo Snackbar, view Dual-SIM analytics (`S1` + `S2` RSRP ranges, `5G/4G` share, avg PDOP, **Max Security Risk** & **Incident Count**), open waveforms in **Charts**, or inspect 1-based samples (`#1`, `#2`, …) with per-point **Security Status & Alert summary**, **jump-to-Map**, and single-point deletion.
* **Streaming Paged Exports (`Download/GNSS_Net_Logger/` & Share Sheet):**
  * **CSV** (1,000-row paged export with formula-injection protection, complete SIM 1 + SIM 2 RF, `Sim1Bts*` / `Sim2Bts*`, `UniqueSats*`, `UsedSatellites`, `VisibleSatellites`, `Sim1CA` / `Sim2CA`, `WaypointNote`, NMEA, Doppler, sensors, plus 10 security columns: `SecurityRiskScore`, `SecurityStatus`, `GnssRiskScore`, `RfRiskScore`, `TimeRiskScore`, `GnssMinusNtpMs`, `Sim1TaVsBtsDelta_m`, `Sim1RsrpResidual_dB`, `Sim1RssiRsrpGap_dB`, `SecurityAlertsSummary`)
  * **3D KML** (color-coded path + waypoint `<Placemark>` pins)
  * **GPX 1.1** (`<trkpt>`, `<wpt>`, RF, BTS, satellite, and `<security_*>` `<extensions>`)
  * **GeoJSON** (QGIS/ArcGIS-ready features filtering `(0, 0)` points with full BTS, satellite, CA, and security properties)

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

### 4. Mapa (OpenStreetMap, Vrstva BTS & Živá trasa)
* **Vrstva BTS, režim „Jen BTS“ & RF spojnice:** Přepínatelná vrstva OpenStreetMap i samostatný režim **Jen BTS** s barevnými vysílači (`TM`, `O2`, `VF`), klikatelným detailem stožáru (všechny buňky, pásma, PCI, TAC + odkaz do DB) a čárkovanou přímou RF linkou k obslužné BTS.
* **Živá trasa i přehrávání historie:** Průběžně sbírá trasu od spuštění aplikace (`od startu`) a vykresluje ji živě i při zpětném přehrávání s možností kliknout na libovolný bod trasy.
* **Barevné vrstvy (přepínač `S1` / `S2`):**
  * **RSRP:** Zelená (`> -80 dBm`) až Červená (`< -105 dBm`)
  * **Rychlost:** Modrá (`< 10 km/h`) až Červená (`> 90 km/h`)
  * **Satelity:** Červená (`< 5`), Oranžová (`5–20`), Žlutá (`21–30`), Zelená (`31–50`), Fialová (`> 50`)
  * **PDOP:** Zelená (`< 0,7`), Žlutá (`0,7–1,5`), Oranžová (`1,5–2,5`), Fialová (`2,5–3,5`), Červená (`> 3,5`)
  * **Přesnost (L1+L5):** Zelená (`≤ 2,0 m`), Žlutá (`2,0–5,0 m`), Oranžová (`5,0–12,0 m`), Fialová (`12,0–25,0 m`), Červená (`> 25,0 m`) + živá kružnice nejistoty CEP68

### 5. Grafy
Interaktivní dotykové křivky s min/prům/max statistikou (živě i pro historické relace): **Duální RSRP & SINR**, **Rychlost**, **Satelity** (**Ve fixu** i **Viditelné**), **PDOP**, **AGC rušení**, **Ping RTT**, **Akcelerometr**, **Gyroskop**, **Kompas** a **Teplota baterie**.

### 6. Podvody (Detekce spoofingu, rušení & přesného času) *(v1.7)*
* **Threat Risk Index (`0–100 %`) & dílčí skóre:** Souhrnný ukazatel rizika pro **GNSS**, **RF sítě** a **Čas**, varovný štítek ve spodní liště, **Hloubkový sken**, rozklikávací **detailní pop-up u každé kontroly** (úplné hodnoty, význam a vzorec výpočtu), **Deník incidentů** a **akustický tón** při kritickém incidentu během záznamu.
* **Srovnání přesného času (`GNSS · NITZ · NTP`):** Vestavěný RFC 4330 SNTP UDP:123 klient s kompenzací RTT i stáří měření oproti `GnssClock` UTC (`±2 000 ms` v normě) a síťovému času NITZ (`±2 500 / 3 500 ms`), plus sledování diskontinuit výhradně při platném 3D fixu (`>= 2` skoky, nulování při restartu).
* **RF Fyzika, Dual-SIM korelace & audit DNS:** Ověřuje vzdálenost dle Timing Advance proti poloze BTS (ΔTA), kontroluje empirický útlum i teoretický strop `FSPL` (`ΔFSPL > +12 dB`), detekuje širokopásmové rušení (`RSSI − RSRP > 38 dB` + SINR/RSRQ), 2G downgrade, testovací ID (`PLMN 00101`/`TAC 0/1`/`eNB 0/1`), úzkou šířku kanálu (`1,4/3 MHz`), nízké `CQI` při silném RSRP, skokové poklesy TA při klidovém IMU, křížovou kontrolu **Dual-SIM** (`2G+TA=0`, rozestup BTS `> 40 km`) i privátní DNS / Captive Portal na mobilních datech.
* **GNSS Anti-Spoofing & fúze senzorů:** Kontroluje `Location.isMock`, kompresi AGC, jednotný `C/N₀` i inverzi elevace, kolaps Dopplerova rozptylu, vymizení L5/E5a i ostatních konstelací při silném GPS, nesoulad surových vět `$GNGGA/$GNRMC` s `Location API` (`> 35 m`), výpadek nosné fáze **ADR**, opačný Doppler vůči elevaci, zamrzlou oblohu (`≥ 60 s`), skok `C/N₀`, **fúzi gyroskopu (`ΔYaw` vs. kurz GNSS)**, magnetometr `|B|` (`18–95 µT`), detekci chůze (`imu_step_speed`), barometr (`Δh > 40 m`), skoky polohy a vzdálenost GNSS vs. BTS (`> 45 km`).
* **Demo Simulátor útoků:** V Demo režimu testuje scénáře *GNSS Spoof*, *GNSS Jamming*, *2G IMSI Catcher*, *TA + Výkon* a *Časový útok*.

### 7. Historie & Exporty (Room DB v8)
* **Správa relací & statistiky:** Vyhledávání, přejmenování, mazání s potvrzením a 5s Snackbar *Vrátit*, Dual-SIM přehled (`S1` + `S2` RSRP rozsahy, podíl `5G/4G`, průměrný PDOP, **Max. riziko** a **Počet incidentů**), otevření průběhů v **Grafech** a bodový inspektor číslovaný od **`#1`** se stavem zabezpečení, **skokem na Mapu** a mazáním bodů.
* **Stránkované streamované exporty (`Download/GNSS_Net_Logger/` & Sdílení):**
  * **CSV** (stránkovaný export po 1 000 záznamech s ochranou proti CSV injection, kompletní sloupce SIM 1 + SIM 2, `Sim1Bts*` / `Sim2Bts*`, `UniqueSats*`, `UsedSatellites`, `VisibleSatellites`, `Sim1CA` / `Sim2CA`, `WaypointNote`, NMEA, Doppler, senzory + 10 bezpečnostních sloupců: `SecurityRiskScore`, `SecurityStatus`, `GnssRiskScore`, `RfRiskScore`, `TimeRiskScore`, `GnssMinusNtpMs`, `Sim1TaVsBtsDelta_m`, `Sim1RsrpResidual_dB`, `Sim1RssiRsrpGap_dB`, `SecurityAlertsSummary`)
  * **3D KML** (barevná trasa + špendlíky značek)
  * **GPX 1.1** (`<trkpt>`, `<wpt>`, RF, BTS, satelitní a `<security_*>` `<extensions>`)
  * **GeoJSON** (vrstva pro QGIS/ArcGIS bez bodů `(0, 0)` včetně BTS, satelitů, CA a bezpečnostních metrik)

---

## Settings, PDF Manual, Permissions & Releases / Nastavení, PDF manuál, oprávnění a vydání

### Settings & Illustrated PDF Manual / Nastavení a PDF manuál
* **Language & Accessibility / Jazyk a čitelnost:** Czech, English, or System default; **Driving Mode (`Jízda`)** HUD with 6 large tiles (`≥ 28 sp`) and quick waypoint presets, **High Contrast**, **Font Scale (`100 / 125 / 150 %`)**, and **Keep Screen On**.
* **Demo Mode / Demo režim:** Synthetic drive-test around FEKT VUT Brno with `DEMO` badge & attack simulator; cleanly resets on exit.
* **Sampling & Calibration / Vzorkování & Kalibrace:** **Walking (`5s / 10m`)**, **Driving (`10s / 50m`)**, **Static (`10s`)** + continuous sliders (`1–60 s`, `5–200 m`), **IMU Stationary Filter (`IMU KLID • Hold`)**, default **`1×` TA multiplier (`78.12 m`)** (with optional `2×`), configurable per-PLMN NR gNB ID bit length (`22–32`), ping interval (`2.5 / 10 / 30 s`), QNH pressure (`1013.25 hPa`), and opt-in online BTS lookup toggle (disabled by default).
* **6-Page Vector PDF Manual / 6stránkový ilustrovaný PDF manuál:** Tap the top-right **Info (`ⓘ`)** icon to download into `Download/GNSS_Net_Logger/GNSS_Net_Logger_v1.9_Manual_*.pdf` or open/share a bilingual vector-illustrated handbook covering every GNSS, RF, BTS, TA, and anti-spoofing model.

### Permissions & Privacy / Oprávnění a soukromí
| Permission / Oprávnění | Purpose (EN) | Účel (CZ) |
| :--- | :--- | :--- |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | GNSS position, raw satellites & cellular cell measurements | GNSS poloha, surová data družic a parametry mobilních buněk |
| `READ_PHONE_STATE` | Dual-SIM operator label resolution only (no calls, SMS, contacts, or IMEI) | Pouze rozlišení operátorů u Dual-SIM (bez hovorů, SMS, kontaktů či IMEI) |
| `ACTIVITY_RECOGNITION` | Hardware step-detector fusion for IMU kinematics & stationary filter | Hardwarová detekce kroků pro kinematiku IMU a filtr klidového stavu |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_LOCATION` | Uninterrupted background logging | Nepřerušované logování na pozadí |
| `POST_NOTIFICATIONS` | Active recording notification | Zobrazení notifikace běžícího záznamu |
| `INTERNET` / `ACCESS_NETWORK_STATE` | OpenStreetMap tiles, SNTP UDP:123 clock audit, opt-in ČÚZK RÚIAN / BeaconDB BTS lookup & cellular ping | Mapové dlaždice OSM, přesný čas SNTP UDP:123, volitelné dohledání BTS (RÚIAN / BeaconDB) a mobilní ping |

> All telemetry stays strictly on-device in Room/SQLite storage (`v8`, excluded from cloud backup). Zero cloud uploads or analytics SDKs are used.  
> Veškerá data zůstávají výhradně v lokální databázi zařízení (`Room v8`, vyloučeno z cloudové zálohy) bez jakéhokoli cloudu či analytických SDK.

### Releases / Vydání
| Version | Release Notes | APK Package |
| :---: | :--- | :--- |
| **v1.9** | [RELEASE_v1.9.md](RELEASE_v1.9.md) | [`APK/GNSS_Net_Logger_v1.9.apk.zip`](APK/GNSS_Net_Logger_v1.9.apk.zip) |
| **v1.8** | [RELEASE_v1.8.md](RELEASE_v1.8.md) | [`APK/GNSS_Net_Logger_v1.8.apk.zip`](APK/GNSS_Net_Logger_v1.8.apk.zip) |
| **v1.7** | [RELEASE_v1.7.md](RELEASE_v1.7.md) | [`APK/GNSS_Net_Logger_v1.7.apk.zip`](APK/GNSS_Net_Logger_v1.7.apk.zip) |
| **v1.6** | [RELEASE_v1.6.md](RELEASE_v1.6.md) | [`APK/GNSS_Net_Logger_v1.6.apk.zip`](APK/GNSS_Net_Logger_v1.6.apk.zip) |
| **v1.5** | [RELEASE_v1.5.md](RELEASE_v1.5.md) | [`APK/GNSS_Net_Logger_v1.5.apk.zip`](APK/GNSS_Net_Logger_v1.5.apk.zip) |
| **v1.4** | [RELEASE_v1.4.md](RELEASE_v1.4.md) | [`APK/GNSS_Net_Logger_v1.4.apk.zip`](APK/GNSS_Net_Logger_v1.4.apk.zip) |
| **v1.3** | [RELEASE_v1.3.md](RELEASE_v1.3.md) | [`APK/GNSS_Net_Logger_v1.3.apk.zip`](APK/GNSS_Net_Logger_v1.3.apk.zip) |
| **v1.2** | [RELEASE_v1.2.md](RELEASE_v1.2.md) | [`APK/GNSS_Net_Logger_v1.2.apk.zip`](APK/GNSS_Net_Logger_v1.2.apk.zip) |
