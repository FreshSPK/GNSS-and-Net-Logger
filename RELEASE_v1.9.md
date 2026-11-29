# GNSS & Net Logger – Release v1.9

**Tag / Version:** `v1.9` (`versionCode = 16`)  
**Release Title:** `GNSS & Net Logger v1.9 – Anti-Spoofing Physics & Calibration Audit, Room DB v8, Battery & Concurrency Hardening, Driving Mode HUD`  
**Author:** Ing. Jan Kufa, Ph.D. — Department of Radio Electronics (UREL), FEKT, Brno University of Technology (VUT Brno)  
**Repository:** [https://github.com/FreshSPK/GNSS-and-Net-Logger](https://github.com/FreshSPK/GNSS-and-Net-Logger)  
**Asset:** [`APK/GNSS_Net_Logger_v1.9.apk.zip`](APK/GNSS_Net_Logger_v1.9.apk.zip)

---

## What's New in Version 1.9 / Co je nového ve verzi 1.9

### 🇨🇿 Česky

* **Zpřesnění detekce spoofingu, rušení a RF/GNSS fyziky (S1–S21):**
  * **S1 – Bodovací model 2G IMSI Catcheru:** Namísto plošného `CRITICAL` pro každé 2G vyhodnocuje skóre (`is2g +1`, neznámé CI v husté databázi operátora do 2 km `+2`, 0 sousedů + RSRP > -85 dBm `+1`, neznámé TAC do 5 km `+1`, druhá SIM téhož operátora na 4G/5G `+1`). `targetedSingleSim` v Dual-SIM kontrole spouští `WARNING` bez podmínky `TA == 0`.
  * **S2 & S7 – Síťová integrita a reálné časové srovnání (`GNSS · OS/NITZ · NTP`):** Samotné privátní DNS na mobilních datech hlásí `INFO` (`WARNING` při změně DNS sady za relaci nebo s captive/neověřenou sítí). Zastaralý GNSS fix (`age !in 0..3000 ms`) se přeskočí bez planého časového alarmu, ruční čas (`AUTO_TIME == 0`) snižuje odchylku OS na `WARNING`. SNTP klient (S16) validuje RFC 4330 hlavičky a počítá medián ze 3 paralelních serverů.
  * **S3 & S4 – Fyzikální stropy RSRP vs. TA a FSPL:** Strop `40 − FSPL(dlFreqMhz ?: 700, dMin)` s podmínkou `rsrp > rsrpMax + 10` po ≥ 5 s stabilního TA; FSPL `CRITICAL` se vyhodnocuje pouze pro přesné BTS piny (`CI`, `MOCN`, `PCI+TAC`; `CELLMAPPER` vyřazen z přesných zdrojů).
  * **S5 – Výchozí krok Timing Advance `1×` (78,12 m):** Výchozí hodnota `taMultiplierMode = 1` napříč modely i enginy včetně jednorázové migrace `ta_mode_migrated_v19` (volba `2×` zůstává v *Nastavení*).
  * **S6, S8, S9, S10 – Kinematika IMU, NMEA, Gyroskop a Geoid:** Sledování GNSS skoků v 120s okně (přeskočení prvních 2 fixů po znovuzískání), klid IMU podle směrodatné odchylky akcelerometru (`< 0,05 m/s²`) a gyroskopu (`< 0,03 rad/s`) po ≥ 10 s; NMEA checksum + časové párování GGA/RMC epoch do ±150 ms s dynamickým prahem `max(35 m, 3·hAcc)` po ≥ 3 epochách; projekce gyroskopu na vektor gravitace (`Sensor.TYPE_GRAVITY`) a kruhový rozdíl kurzu; oprava výpočtu MSL výšky (`altitudeWgs84 − geoid` / API 34+ `mslAltitudeMeters`, při chybějícím údaji `"—"`).
  * **S11–S20 – Pokročilé filtry & soukromí:** Posuvné 60s okno a mediánový reziduál pro Doppler vs. elevaci, deduplikace satelitů podle `(constellationType, svid)` s preferencí L1/E1/B1/G1, adaptivní práh RF rušení `10·log10(12·N_RB)` podle šířky pásma kanálu, EMA baseline pro L1 AGC (`≥ 60` vzorků), mediánová TA baseline, 15s okno duty-cyclingu pro ADR a výchozí **opt-in** přepínač online dotazů BTS (`autoGeocodeBts = false`).
* **Stabilita, vlákna, Room DB v8 a úspora baterie (T1–T16):**
  * **Bezpečný souběh a foreground služba:** Atomické `StateFlow.update`, serializace `evaluateNow()`/`resetSessionBaselines()` přes `Mutex`, `sessionMutex` v `TelemetryLoggingService`, bezpečné `startForeground()` se `START_NOT_STICKY`, uzavření osiřelých relací po pádu a správné uložení souhrnu při `ACTION_SHUTDOWN`.
  * **Room DB v8 (`MIGRATION_7_8`) & zálohování:** Export schématu (`exportSchema = true`), automatická záloha databáze do `filesDir/db_backup/` před migrací, náhrada destruktivní migrace pouze z v1, složený index `(sessionId, timestampMs)` a dávkový zápis telemetrie (každých 10 s / 20 řádků).
  * **BTS importér, geokódování a deterministické SQL dotazy:** Streamovaný `JsonReader` (GeoJSON) a `XmlPullParser` (KML/GPX), rate-limiter s backoffem v `BtsGeocoder`, transakční import BTS se zachováním stávajícího PCI před `unit=0` z OpenCelliD, deterministický výběr souřadnic při propagaci, podpora `PCI == 0` a nastavení délky NR gNB ID (22–32 bitů) per PLMN.
  * **Úspora baterie & soukromí:** Ping přes `TRANSPORT_CELLULAR` (výchozí 10 s, volitelně 2,5 / 10 / 30 s, mimo záznam a pozadí pozastaven), throttlování `requestCellInfoUpdate`, pomalejší senzory na pozadí, uvolnění wakelocku při pauze, oprávnění `ACTIVITY_RECOGNITION` a vyloučení databáze `signal_gnss_logger.db*` z cloudové zálohy.
  * **Stránkovaný export bez CSV injection:** Čtení relace po 1 000 řádcích, ochrana před vzorci `= + - @ \t \r` v CSV, filtrace `(0, 0)` v GeoJSON a bezpečné escapování JSON/XML.
* **UI/UX, Mapa, Bezpečnostní přehled & Režim „Jízda“ (U1–U12):**
  * **Režim „Jízda“ (`DrivingModeHud`):** Přepínatelný HUD se 6 velkými čitelnými dlaždicemi (`≥ 28 sp` — SIM 1/2 RSRP, síť/pásmo, satelity, přesnost, Risk Index), zvětšenými tlačítky (`≥ 56 dp`), rychlými předvolbami značek (*Tunel*, *Výpadek*, *Handover*, *Rušení*) a volbami *Vysoký kontrast*, *Velikost písma (100 / 125 / 150 %)* a *Nezhasínat displej*.
  * **Mapa & Grafy:** Oddělené překreslování RF linky k BTS bez přestavování všech pinů, cache ikon BTS, clusterování při oddálení (`zoom < 12`), zjednodušení trasy Douglas-Peuckerem, `SimpleFastPointOverlay` pro historické body, ochrana grafů před `NaN` a správné osy pro záporné hodnoty.
  * **Historie, BTS dialog & Podvody:** Oprava exportního dialogu v detailu relace, potvrzovací dialogy mazání s 5s Snackbar *Vrátit*, dlouhé operace v `applicationScope`, stav `NOT_EVALUATED` (vyloučen z Risk Indexu), filtr `NET` pro `INTEGRITY`, UTC formát času v SNTP a živé sledování detailu kontroly.
  * **Dokumentace & manuál (`v1.9`):** Aktualizovaný dialog *O aplikaci* a 6stránkový ilustrovaný PDF manuál (`GNSS_Net_Logger_v1.9_Manual_CS.pdf` / `_EN.pdf`).

---

### 🌐 English

* **Hardened Anti-Spoofing, Jamming & RF/GNSS Physics (S1–S21):**
  * **S1 – Weighted 2G IMSI Catcher Score:** Replaces blanket `CRITICAL` on 2G with evidence-based scoring (`is2g +1`, unknown CI in dense operator DB within 2 km `+2`, empty neighbors + RSRP > -85 dBm `+1`, unknown TAC within 5 km `+1`, second same-operator SIM on 4G/5G `+1`); `targetedSingleSim` triggers `WARNING` without requiring `TA == 0`.
  * **S2 & S7 – Network Integrity & Stale GNSS Time Guard (`GNSS · OS/NITZ · NTP`):** Standalone private cellular DNS yields `INFO` (`WARNING` only on intra-session DNS set changes or unvalidated/captive state); stale GNSS fixes (`age !in 0..3000 ms`) return `null` so no false clock spoofing alarm fires; `AUTO_TIME == 0` caps OS clock drift at `WARNING`; RFC 4330 SNTP validation across 3 parallel servers (S16).
  * **S3 & S4 – RSRP-vs-TA & FSPL Physics Ceilings:** Enforces `rsrpMax = 40 − FSPL(dlFreqMhz ?: 700, dMin)` requiring `rsrp > rsrpMax + 10` sustained ≥ 5 s at stable TA; FSPL `CRITICAL` restricted to exact mast pins (`CI`, `MOCN`, `PCI+TAC`), excluding `CELLMAPPER` from exact sources.
  * **S5 – Default `1×` Timing Advance Step (78.12 m):** Defaults `taMultiplierMode = 1` across models, engines, and demo simulator with a one-time `ta_mode_migrated_v19` preference migration.
  * **S6, S8, S9, S10 – IMU Kinematics, NMEA Matching, Gravity-Projected Gyro & Geoid:** 120s jump window skipping the first 2 fixes after reacquisition; IMU stillness defined by 2 s accel std-dev `< 0.05 m/s²` and gyro `< 0.03 rad/s` for ≥ 10 s; NMEA checksum validation and ±150 ms UTC epoch alignment with `max(35 m, 3·hAcc)` sustained ≥ 3 epochs; `Sensor.TYPE_GRAVITY` yaw projection with modular angular delta; fixed MSL altitude subtraction (`altitudeWgs84 − geoid` / API 34+ `mslAltitudeMeters`, `"—"` when unavailable).
  * **S11–S20 – Advanced Detection & Privacy:** 60 s sliding window with median pseudorange-rate residual for Doppler-vs-elevation, `(constellationType, svid)` satellite deduplication, bandwidth-aware jamming baseline `10·log10(12·N_RB)`, EMA baseline for L1 AGC, median TA baseline, 15 s ADR duty-cycling window, and opt-in online BTS lookups (`autoGeocodeBts = false` by default).
* **Concurrency, Room DB v8 & Battery Optimization (T1–T16):**
  * **Thread Safety & Foreground Service:** Atomic `StateFlow.update`, `Mutex`-serialized `evaluateNow()`, `sessionMutex` guarding recording/waypoints, `startForeground()` invoked safely with `START_NOT_STICKY`, orphan session recovery, and clean `ACTION_SHUTDOWN` summary persistence.
  * **Room DB v8 (`MIGRATION_7_8`) & Backups:** Schema export enabled, pre-migration SQLite backups (`filesDir/db_backup/`), composite `(sessionId, timestampMs)` index, batched telemetry inserts, streaming GeoJSON/KML/GPX parsers, rate-limited `BtsGeocoder`, transactional BTS imports preserving rich PCI against OpenCelliD `unit=0`, and configurable per-PLMN NR gNB ID bit lengths (22–32).
  * **Battery & Privacy:** Cellular-bound `TRANSPORT_CELLULAR` ping (10 s default, 2.5/10/30 s option), throttled cell scans, batched background sensors, wakelock release on pause, `ACTIVITY_RECOGNITION` permission support, and Room DB excluded from cloud backups.
  * **Paged Exports:** 1,000-row streaming pagination with CSV formula-injection neutralization and `(0, 0)` filtering.
* **UI/UX, Map Performance, Security Tab & Driving Mode (U1–U12):**
  * **Driving Mode HUD:** 6 high-visibility metric tiles (`≥ 28 sp`), `≥ 56 dp` action buttons, 4 one-tap waypoint presets, plus *High Contrast*, *Font Scale (100 / 125 / 150%)*, and *Keep Screen On* settings.
  * **Map, Charts, History & Security Tab:** Decoupled RF link updates, cached BTS drawables, zoom `< 12` clustering, Douglas-Peucker route simplification, `SimpleFastPointOverlay`, NaN-safe charts, fixed session detail export, confirmation + 5 s Undo Snackbar deletes, `NOT_EVALUATED` severity state, `NET` category filter, and updated **`GNSS_Net_Logger_v1.9_Manual_CS.pdf` / `_EN.pdf`**.
