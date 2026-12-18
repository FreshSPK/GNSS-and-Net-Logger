# Changelog

All notable changes to **GNSS & Net Logger** are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and release-specific detailed notes are archived in [`docs/releases/`](docs/releases/).

---

## Upgrade Notes (`v1.11` → `v1.12`)

* **Automatic Room `v10 → v11` Migration:** On first launch after upgrading from `v1.11`, Room runs `MIGRATION_10_11` to add 9 nullable throughput/traffic columns to `telemetry_records` and create the `learned_bts_positions` table without losing existing data. Migrations `2→10` remain unchanged.
* **Backup First:** Before upgrading—especially if **SQLCipher** database encryption is enabled—export a full encrypted ZIP v2 backup via **Settings → Full ZIP Backup**.
* **Note on B12:** Audit confirmed `bts_towers` has a composite primary key `(operatorPlmn, cellId)` and no `id` column; both `BtsDao` propagation queries already scope by `t2.operatorPlmn = t.operatorPlmn`.

---

## [1.12] — Release v1.12 (`versionCode = 19`)

* Full details: [`docs/releases/RELEASE_v1.12.md`](docs/releases/RELEASE_v1.12.md)

### Added
* **Cellular Throughput & `iperf3` Engine (`T1–T7`):** `ThroughputEngine.kt` bound strictly to cellular (`findCellularNetwork`), CBR DL/UL token-bucket pacing (`speed.cloudflare.com/__down` & `/__up`), fast 4-stream MAX test (`SPEEDTEST` waypoint), safeguards (`1 Mbit/s ≈ 450 MB/h`, 500 MB cap, battery/temp/roaming guards), passive 1 s `TrafficStats`, Room v11 columns, CSV/GPX/GeoJSON/summary exports, `"Datový tok"` map layer, throughput & `Flow × SINR` charts, `SessionAnalytics` SLA metrics, and pure Kotlin `Iperf3Client.kt` (TCP/UDP, 37B cookie, RFC 3550 jitter).
* **No-BTS-DB Mode & TA Multilateration (`N1–N4`):** `BtsCoverage` (`NONE`/`SPARSE`/`OK`), 3-state setting (`AUTO` / `ALWAYS_NO_DB` / `ALWAYS_WITH_DB`), `X/Y` coverage indicator, bulk DB-check toggle, `"DB"` badges, No-BTS-DB banner, and `TaMultilateration.kt` + `learned_bts_positions` table + `"TA"` map markers.
* **Spoofer vs. Jammer Combo (`B5`), Sky Geometry Almanac (`B6`), Full Tracking (`B7`), 5G NR TA (`B8`):** New `gnss_agc_cn0_combo` check, daily GPS YUMA + Galileo almanac (`SkyGeometryValidator.kt`), API 31+ `setFullTracking(...)`, and API 34+ `CellSignalStrengthNr.getTimingAdvanceMicros()`.
* **Quick Controls, Freshness & Audio Alerts (`V1–V5`):** Driving HUD & widget throughput chip (`"DL x.x Mb/s ▶/■"`), RF data freshness indicator, optional beep on cell/band/4G→2G change, v1.12 PDF manual filenames, and cleaner backup restore (`dbFile.delete()` removed before `renameTo()`).

### Fixed
* **2G/3G Signal Physics (`B1`), GSM TA/BSIC/ARFCN (`B2`), 3G in CZ (`B3`), AGC Warm-Up (`B4`):** GSM uses `rssi` and WCDMA uses `rscp` (`rsrp = null`) with physical 2G thresholds (fixes false CRITICAL FSPL alarms), GSM TA (`553.5 m`/step) + BSIC + ARFCN bands + Check A for 2G, `+2` IMSI score for configurable `no3gPlmnPrefixes` (default `230`), and 60-sample median AGC warm-up with `< 3 dB` adapt guard + L1/L5 baselines persisted per `Build.MODEL`.
* **Ping `host[:port]` Window (`B9`), WakeLock Renewal (`B10`), No Fake Neighbors (`B11`), Widget FGS Launch (`B13`):** 10-attempt ping loss window (`WARNING ≥ 30%`, no default-network DNS fallback, suppressed during active throughput tests), hourly `WakeLock` renewal with uptime in notification, removed `synthNeighbors` during forensic re-evaluation, and direct `PendingIntent.getForegroundService` in widget.
* **Additional Bugs Fixed:** Check E prints `${fsplMeasuredDbm}` instead of null `sim.rsrp` on 2G/3G; `IMSI_CATCHER_2G` demo sets `rsrp = null, rssi = -51`; `DrivingModeHud` uses `rssi`/`rscp` for 2G/3G; `gnss_adr_doppler_freeze` keeps Doppler/takeover/frozen-sky checks active when Full Tracking is off and only gates ADR-specific checks; `SkyGeometryValidator.downloadText` guards against `LinkageError` from JVM `Network.openConnection` stubs.

---

## Upgrade Notes (`v1.10` → `v1.11`)

* **Automatic Room `v9 → v10` Migration:** On first launch after upgrading from `v1.10`, Room automatically runs `MIGRATION_9_10` to add `seenDays` and `lastSeenDay` columns to `cell_observations` without losing existing telemetry sessions, incidents, or BTS records.
* **Backup First:** Before major upgrades—especially if **SQLCipher** database encryption is enabled—export a full ZIP backup via **Settings → Full ZIP Backup**.
* **Cross-Device Portable Backups (v2):** Encrypted ZIP backups created in `v1.11` use PBKDF2-HMAC-SHA256 (600,000 iterations) + 1 MB chunked AES-256-GCM (**SGLE v2**) with no dependency on the source phone's Android Keystore. You can restore `v1.11` encrypted ZIPs on another device even when SQLCipher is enabled, while `v1.10` encrypted v1 backups remain readable for backwards compatibility.

---

## [1.11] — Release v1.11 (`versionCode = 18`)

### Added
* **Portable Encrypted ZIP v2 (`CryptoVaultManager`, `A1`, `A14`):** Streaming 1 MB chunked AES-256-GCM encryption (`SGLE v2`) backed by PBKDF2-HMAC-SHA256 (600,000 iterations) and mandatory `≥ 8`-character password enforcement with UI strength/validation feedback.
* **SQLCipher Error Recovery & Keystore Guard (`AppDatabase`, `MainActivity`, `A4`):** Missing Keystore keys no longer fall back silently to an unencrypted DB; users get an explicit recovery dialog with *Retry* and *Reset Encrypted DB* options while keeping Room v10 intact.
* **Local Offline `.mbtiles` / `.sqlite` Import (`OfflineMapManager`, `MapTab`, `A11`):** SAF file picker imports standard MBTiles/SQLite tile archives into `filesDir/offline_maps/` for genuine offline map rendering alongside automatic viewed-tile caching.
* **Configurable Ping & Toggleable SNTP (`LoggingSettings`, `SettingsDialog`, `A16`, `A17`):** Independently toggle Internet Ping (`pingEnabled`, customizable `pingHost`, default `8.8.8.8:53`) and SNTP (`sntpEnabled`), suppressing spurious packet-loss IMSI Catcher alarms when Ping is off.
* **Cross-Server NTP Spread Check (`SntpTimeClient`, `SecurityAnalyzer`, `A17`):** Replaced `time.google.com` with CESNET (`tik.cesnet.cz`, `tak.cesnet.cz`), Cloudflare (`time.cloudflare.com`), and `cz.pool.ntp.org`; flags NTP clock spread `> 500 ms` as `INFO` (SNTP is unauthenticated).
* **5-Day Geohash Learned Cell Maturity & Daily Pruning (`CellObservationEntity`, `AppDatabase`, `A6`):** Room v10 tracks distinct calendar days (`seenDays`, `lastSeenDay`), requiring `≥ 5` unique days before flagging unknown cells, rejecting `> 180`-day stale conflicts, and escalating conflicts to `CRITICAL` only with a corroborating cellular anomaly.
* **27-Page Illustrated Manual + Standalone 2-Page Pocket Quick Guide PDF (`UserManualPdfGenerator`, `AboutAndHelpDialog`, `M1–M18`):** Expanded manual from 23 to 27 pages with Pocket Field Card, `NOT_EVALUATED` diagnostic matrix, Step 0 BTS setup, full permissions/network disclosures, and standalone 2-page Quick Guide export.
* **Open-Source Governance & Licensing (`G1–G10`):** Added `LICENSE` (`GPL-3.0-or-later`), `THIRD_PARTY_NOTICES.md`, `SECURITY.md`, GitHub issue templates, `CHANGELOG.md`, `docs/releases/`, and an in-app **Licenses & Third-Party Notices** dialog.

### Changed
* **Biometric Vault Background Auto-Lock (`MainActivity`, `A3`):** Locks sensitive UI after configurable background timeout (default 120 s) instead of only at cold start.
* **Active Logging Restore Protection (`AppBackupManager`, `SettingsDialog`, `A2`):** Prevents restoring DB/ZIP backups while telemetry recording is running and forces clean checkpoint rebuilds after restore.
* **Refined Security Heuristics (`A8–A10`, `A13`, `A15`, `A18`):**
  * **A8:** Legacy `v1.10` forensic snapshots deserialize missing sustained flags accurately via `legacySnapshotCount`.
  * **A9:** Automatic 300 s stationary calm decay clears stale 120 s GNSS jump counters.
  * **A10:** Modulo-day (`86,400,000 ms`) UTC comparison for Bluetooth NMEA GNSS reference prevents false midnight rollovers (`> 1500 ms` -> `INFO` 1 epoch, `WARNING` 3 epochs).
  * **A13:** Corrected RINEX 3.03 GLONASS TOD pseudorange (`GPS_UTC_LEAP_S = 18` + Moscow `10,800 s`), filtered invalid measurement states, emitted L1/E1/B1 tracking, and formatted blank 14-space missing ADR fields.
  * **A15:** Outdated BTS DB records (`> 12` months or non-exact sources) downgrade `PCI/TAC` mismatch to `INFO` (`+0` IMSI Catcher score).
  * **A18:** Exposed exact `0.4 / 0.4 / 0.2` domain weighting (`gnssRisk`, `rfRisk`, `timeRisk`) cleanly.

### Fixed
* **A5:** Re-enabled full `CellObservationDao` and `CoverageGridDao` maintenance/prune queries safely with composite keys.
* **A19:** Updated `DemoSimulationEngine` `TA_POWER_SPOOF` (`timingAdvance = 36`, `~2.81 km`) and `GNSS_JAMMING` (`agcInterferenceScore = 90f`) to reliably trigger realistic critical alerts.
* **A20:** Removed bulk OSM tile downloading in `OfflineMapManager` to comply with OpenStreetMap Tile Usage Policy; replaced with passive viewed-tile caching + `.mbtiles` import.
* **A22:** Fixed `BandMapper.nrArfcnToBand` upper bound for band `n38` (`523999` instead of `524999`) so `n7` (`524000+`) is no longer shadowed.

---

## [1.10] — Release v1.10 (`versionCode = 17`)
* Full details: [`docs/releases/RELEASE_v1.10.md`](docs/releases/RELEASE_v1.10.md)
* Added Learned Cell Map (`cell_observations`), Forensic Input Snapshots & Session Re-Evaluation, Persistent Incident Log with verdicts (`FP%`), Environment Profiles (`AUTO`–`INDOOR`), Hysteresis + TTS voice alerts, External Bluetooth NMEA GNSS, 50 m Coverage Grid, Deep Session Analytics, Charts Compare Mode (`SIM1 vs SIM2`, `Session A vs B`), Synced Replay, Raw GNSS / RINEX 3.03, Auto-Waypoints, Auto-TA Calibration, QS Tile + Home Widget, Room `v9`, and optional SQLCipher + Biometric lock.

## [1.9] — Release v1.9 (`versionCode = 16`)
* Full details: [`docs/releases/RELEASE_v1.9.md`](docs/releases/RELEASE_v1.9.md)
* Hardened 2G IMSI Catcher scoring, FSPL & RSRP-vs-TA ceilings, default `1×` TA step (`78.12 m`), IMU stillness (`Sensor.TYPE_GRAVITY`), Room `v8`, cellular-bound ping, Driving Mode HUD, and 1,000-row paged CSV export.

## [1.8] — Release v1.8 (`versionCode = 15`)
* Full details: [`docs/releases/RELEASE_v1.8.md`](docs/releases/RELEASE_v1.8.md)
* Added ČÚZK RÚIAN building-level Czech tower geocoding, OSM Overpass `OSM_MAST` & BeaconDB lookup, multi-format 9-type BTS importer, Room `v7`, `coordSource`-aware ΔTA tolerance, and L1+L5 Accuracy Map layer.

## [1.7] — Release v1.7 (`versionCode = 12`)
* Full details: [`docs/releases/RELEASE_v1.7.md`](docs/releases/RELEASE_v1.7.md)
* Added Gyroscope `ΔYaw`, Magnetometer, Step Cadence fusion, NMEA vs. Location consistency, ADR/Doppler/Sky-Freeze detection, FSPL ceiling + test IDs, and Dual-SIM & Cellular DNS integrity checks.

## [1.6] — Release v1.6 (`versionCode = 11`)
* Full details: [`docs/releases/RELEASE_v1.6.md`](docs/releases/RELEASE_v1.6.md)
* Introduced the **Spoofing** tab, Threat Risk Index (`0–100%`), 3-Clock UTC Audit (GNSS/NITZ/SNTP), TA/RSRP physics, Demo Attack Simulator, Room `v6`, and initial illustrated PDF manual.

## [1.5] — Release v1.5 (`versionCode = 10`)
* Full details: [`docs/releases/RELEASE_v1.5.md`](docs/releases/RELEASE_v1.5.md)
* Added local Czech 3-operator BTS Registry (`23001/02/03`), OpenCelliD `.csv.gz` + GSMweb merge, real Haversine BTS distance/azimuth/FSPL, CETIN MOCN sharing, and OSM BTS layer (`BTS Only`).

## [1.4] — Release v1.4 (`versionCode = 9`)
* Full details: [`docs/releases/RELEASE_v1.4.md`](docs/releases/RELEASE_v1.4.md)
* Added 5G NSA (`LTE Anchor` vs. `EN-DC NR Active`) vs. 5G SA decoder, CA carrier frequencies, Demo Mode banner, dual-SIM handover counters, and Room `v4`.

## [1.3] — Release v1.3 (`versionCode = 8`)
* Full details: [`docs/releases/RELEASE_v1.3.md`](docs/releases/RELEASE_v1.3.md)
* Added lifecycle power gating, real LTE CQI, TTFF, Geoid separation, dark OSM night filter, chart touch scrubbing, and streaming CSV/KML/GPX/GeoJSON exporters.

## [1.2] — Earlier Releases (`v1.0–v1.2`)
* Full details: [`docs/releases/RELEASE_v1.2.md`](docs/releases/RELEASE_v1.2.md)
* Dual-mode SkyPlot radar (`L1 + L5/E5a`), Dual-SIM DSDS isolation, no-fix DOP filtering, MediaStore `Downloads/` exports, and predictive back support.
