# 📡 GNSS & Net Logger – Release v1.9

**Tag / Version:** `v1.9` (`versionCode = 16`)  
**Release Title:** `GNSS & Net Logger v1.9 – Anti-Spoofing Physics & Calibration Audit, Room DB v8, Battery & Concurrency Hardening, Driving Mode HUD`  
**Author:** Ing. Jan Kufa, Ph.D. — Department of Radio Electronics (UREL), FEKT, Brno University of Technology (VUT Brno)  
**Repository:** [https://github.com/FreshSPK/GNSS-and-Net-Logger](https://github.com/FreshSPK/GNSS-and-Net-Logger)  
**Package:** [`APK/GNSS_Net_Logger_v1.9.apk.zip`](../../APK/GNSS_Net_Logger_v1.9.apk.zip)

---

## 🚀 What's New in Version 1.9 / Co je nového ve verzi 1.9

### 🌐 English

* **Hardened Anti-Spoofing, Jamming & RF/GNSS Physics (`S1–S21`):**
  * **S1 – Weighted 2G IMSI Catcher Score:** Evidence-based scoring (`is2g +1`, unknown CI in dense operator DB within 2 km `+2`, empty neighbors + RSRP > -85 dBm `+1`, unknown TAC within 5 km `+1`, second same-operator SIM on 4G/5G `+1`); `targetedSingleSim` triggers `WARNING` without requiring `TA == 0`.
  * **S2 & S7 – Network Integrity & Stale GNSS Time Guard (`GNSS · OS/NITZ · NTP`):** Standalone private cellular DNS yields `INFO` (`WARNING` on intra-session DNS changes or unvalidated/captive links); stale GNSS fixes (`age !in 0..3000 ms`) return `null`; `AUTO_TIME == 0` caps OS clock drift at `WARNING`; RFC 4330 SNTP validated across 3 parallel servers (`S16`).
  * **S3 & S4 – RSRP-vs-TA & FSPL Ceilings:** Enforces `40 − FSPL(dlFreqMhz ?: 700, dMin)` sustained `≥ 5 s` at stable TA; FSPL `CRITICAL` restricted to exact mast pins (`CI`, `MOCN`, `PCI+TAC`; excludes `CELLMAPPER`).
  * **S5 – Default `1×` Timing Advance Step (`78.12 m`):** Defaults `taMultiplierMode = 1` with one-time `ta_mode_migrated_v19` migration.
  * **S6, S8, S9, S10 – IMU Kinematics, NMEA Matching, Gravity-Projected Gyro & Geoid:** 120 s jump window skipping first 2 post-reacquisition fixes; IMU stillness (`accel std < 0.05 m/s²`, `gyro < 0.03 rad/s` for `≥ 10 s`); NMEA checksum + ±150 ms epoch alignment; `Sensor.TYPE_GRAVITY` yaw projection; corrected MSL altitude (`altitudeWgs84 − geoid` / API 34+ `mslAltitudeMeters`).
  * **S11–S20 – Signal Filters & Privacy:** 60 s sliding Doppler residual, `(constellationType, svid)` deduplication, bandwidth-aware jamming baseline `10·log10(12·N_RB)`, L1 AGC EMA baseline, median TA baseline, 15 s ADR duty-cycling window, and opt-in online BTS lookups (`autoGeocodeBts = false` default).
* **Concurrency, Room DB v8 & Battery Optimization (`T1–T16`):**
  * **Thread Safety & Foreground Service:** Atomic `StateFlow.update`, `Mutex`-serialized `evaluateNow()`, `sessionMutex`, safe `startForeground()` (`START_NOT_STICKY`), orphan session recovery, and clean `ACTION_SHUTDOWN` summary saves.
  * **Room DB v8 (`MIGRATION_7_8`) & Streaming Parsers:** Pre-migration SQLite backups (`filesDir/db_backup/`), `(sessionId, timestampMs)` index, batched inserts, streaming GeoJSON/KML/GPX parsers, rate-limited `BtsGeocoder`, and per-PLMN NR gNB bit lengths (`22–32`).
  * **Battery & Paged Exports:** Cellular-bound `TRANSPORT_CELLULAR` ping (10 s default), throttled cell scans, batched background sensors, `ACTIVITY_RECOGNITION` support, DB excluded from cloud backups, and 1,000-row paged CSV exports with formula-injection protection.
* **UI/UX, Map Performance & Driving Mode (`U1–U12`):**
  * **Driving Mode HUD:** 6 large metric tiles (`≥ 28 sp`), `≥ 56 dp` buttons, 4 one-tap waypoint presets, *High Contrast*, *Font Scale (`100 / 125 / 150%`)*, and *Keep Screen On*.
  * **Map, Charts & History:** Decoupled RF links, cached BTS icons, zoom `< 12` clustering, Douglas-Peucker route simplification, `SimpleFastPointOverlay`, NaN-safe charts, Undo Snackbar deletes, `NOT_EVALUATED` state, and **`GNSS_Net_Logger_v1.9_Manual_*.pdf`**.

---

### 🇨🇿 Česky

* **Zpřesnění detekce spoofingu, rušení a RF/GNSS fyziky (`S1–S21`):**
  * **S1 – Bodovací model 2G IMSI Catcheru:** Vyhodnocuje vážené skóre (`is2g +1`, neznámé CI v husté DB do 2 km `+2`, 0 sousedů + RSRP > -85 dBm `+1`, neznámé TAC do 5 km `+1`, druhá SIM téhož operátora na 4G/5G `+1`); `targetedSingleSim` hlásí `WARNING` bez podmínky `TA == 0`.
  * **S2 & S7 – Síťová integrita a přesný čas (`GNSS · OS/NITZ · NTP`):** Samotné privátní DNS hlásí `INFO` (`WARNING` při změně DNS v relaci nebo neověřené síti); zastaralý GNSS fix (`age !in 0..3000 ms`) se přeskočí; `AUTO_TIME == 0` omezuje OS odchylku na `WARNING`; SNTP (S16) ověřuje RFC 4330 ze 3 serverů.
  * **S3 & S4 – Fyzikální stropy RSRP vs. TA a FSPL:** Strop `40 − FSPL(dlFreqMhz ?: 700, dMin)` po `≥ 5 s` stabilního TA; FSPL `CRITICAL` jen pro přesné BTS piny (`CI`, `MOCN`, `PCI+TAC`).
  * **S5 – Výchozí krok Timing Advance `1×` (`78,12 m`):** Výchozí `taMultiplierMode = 1` včetně jednorázové migrace `ta_mode_migrated_v19`.
  * **S6, S8, S9, S10 – Kinematika IMU, NMEA, Gyroskop a Geoid:** 120s okno skoků, klid IMU (`accel < 0,05 m/s²`, `gyro < 0,03 rad/s` po `≥ 10 s`), NMEA checksum + párování ±150 ms, projekce gyroskopu na gravitaci (`Sensor.TYPE_GRAVITY`) a opravený výpočet MSL výšky.
  * **S11–S20 – Filtry & soukromí:** 60s medián Dopplera, deduplikace satelitů, adaptivní práh RF rušení `10·log10(12·N_RB)`, EMA baseline L1 AGC, 15s okno ADR a výchozí **opt-in** online dotazy BTS (`autoGeocodeBts = false`).
* **Stabilita, vlákna, Room DB v8 a úspora baterie (`T1–T16`):**
  * **Souběh & služba:** Atomické `StateFlow.update`, `Mutex` v enginech, bezpečné `startForeground()` (`START_NOT_STICKY`), obnova osiřelých relací a čisté ukončení při `ACTION_SHUTDOWN`.
  * **Room DB v8 (`MIGRATION_7_8`) & importéry:** Předmigrační zálohy SQLite, index `(sessionId, timestampMs)`, dávkový zápis, streamovaný GeoJSON/KML/GPX import, rate-limiter v `BtsGeocoder` a délka NR gNB ID (`22–32` bitů).
  * **Baterie & exporty:** Mobilní ping (`TRANSPORT_CELLULAR`, 10 s), throttlování skenů buněk, `ACTIVITY_RECOGNITION`, vyloučení DB z cloudové zálohy a stránkovaný CSV export bez CSV injection.
* **UI/UX, Mapa, Podvody & Režim „Jízda“ (`U1–U12`):**
  * **Režim „Jízda“ (`DrivingModeHud`):** 6 velkých dlaždic (`≥ 28 sp`), tlačítka `≥ 56 dp`, předvolby značek, *Vysoký kontrast*, *Velikost písma (100/125/150 %)* a *Nezhasínat displej*.
  * **Mapa, Grafy & Historie:** Oddělené RF linky, cache ikon BTS, clusterování (`zoom < 12`), zjednodušení trasy Douglas-Peuckerem, `SimpleFastPointOverlay`, ochrana grafů před `NaN`, 5s Undo mazání, stav `NOT_EVALUATED` a manuál **`GNSS_Net_Logger_v1.9_Manual_*.pdf`**.
