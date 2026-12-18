# 📡 GNSS & Net Logger – Release v1.12

**Tag / Version:** `v1.12` (`versionCode = 19`)  
**Release Title:** `GNSS & Net Logger v1.12 – 2G/3G Physics Fixes, Cellular Throughput & iperf3 Engine, No-BTS-DB Mode, Sky Geometry Almanac, AGC Warm-Up & Room v11`  
**Author:** Ing. Jan Kufa, Ph.D. — Department of Radio Electronics (UREL), FEKT, Brno University of Technology (VUT Brno)  
**Repository:** [https://github.com/FreshSPK/GNSS-and-Net-Logger](https://github.com/FreshSPK/GNSS-and-Net-Logger)  
**Binaries & Manuals:** Release APK archive [`APK/GNSS_Net_Logger_v1.12.apk.zip`](../../APK/GNSS_Net_Logger_v1.12.apk.zip) is included in the repository; signed APKs with SHA-256 checksums are published on [GitHub Releases](https://github.com/FreshSPK/GNSS-and-Net-Logger/releases). Static PDFs: **27-page Manual** ([`CS`](../GNSS_Net_Logger_v1.12_Manual_CS.pdf) · [`EN`](../GNSS_Net_Logger_v1.12_Manual_EN.pdf)) and **2-page Field Quick Guide** ([`CS`](../GNSS_Net_Logger_v1.12_QuickGuide_CS.pdf) · [`EN`](../GNSS_Net_Logger_v1.12_QuickGuide_EN.pdf)); they can also be exported directly inside the app via **Info ⓘ**.

---

## 🔄 Upgrade Notes (`v1.11` → `v1.12`)

* **Automatic Room `v10 → v11` Migration:** On first launch after upgrading from `v1.11`, Room runs `MIGRATION_10_11` to add 9 nullable throughput/traffic columns to `telemetry_records` (`tputDlKbps`, `tputUlKbps`, `tputTargetKbps`, `tputRttLoadedMs`, `tputStallMs`, `mobileRxKbps`, `mobileTxKbps`, `linkDlEstKbps`, `tputMode`) and create the `learned_bts_positions` table for TA multilateration. Migrations `2→10` are unchanged.
* **Backup Recommendation:** Export a portable encrypted ZIP v2 backup via *Settings → Full ZIP Backup* before upgrading (especially with SQLCipher enabled).
* **Note on B12:** Audit confirmed `bts_towers` uses a composite primary key `(operatorPlmn, cellId)` with no `id` column; both `BtsDao` propagation queries already scope by `t2.operatorPlmn = t.operatorPlmn`.

---

## 🚀 What's New in Version 1.12 / Co je nového ve verzi 1.12

### 🌐 English

#### 🔴 Critical Physics & False-Alarm Fixes (`B1–B4`)
* **2G/3G Signal Metrics (`B1`):** Stores GSM `dbm` in `rssi` and WCDMA `dbm` in `rscp` (`rsrp = null`) instead of comparing 200 kHz RSSI against LTE 15 kHz RSRP thresholds. Fixes false `CRITICAL` FSPL violations and `isIsolated` alerts on ordinary GSM cells (2G `isIsolated` threshold `RSSI > -70 dBm`, FSPL ceiling `60 − FSPL` as `INFO`). Driving HUD & widget now show `RSSI`/`RSCP` appropriately.
* **2G Timing Advance, BSIC & ARFCN Band Mapping (`B2`):** Reads `CellSignalStrengthGsm.getTimingAdvance()` (`553.5 m`/step), `CellIdentityGsm.getBsic()`, maps GSM 900 / DCS 1800 from ARFCN with exact DL MHz, and runs ΔTA (Check A) for 2G (`±1` TA step tolerance).
* **3G Sunset Detection in Czechia (`B3`):** Flags WCDMA serving cells on configurable `no3gPlmnPrefixes` (default `230`) with `+2` IMSI score ("3G is shut down in CZ"). Maps UARFCN to B1/B8.
* **AGC Interference Warm-Up & Dual-Band Baselines (`B4`):** Adds `agcWarmedUp` (`>= 60` samples median baseline, `NOT_EVALUATED` before warm-up), restricts adaptive baseline updates to `< 3 dB` drift (prevents learning slow jammers), tracks L1 and L5/E5a baselines independently (API 33+ `gnssAutomaticGainControls`), and persists baselines per `Build.MODEL` + environment profile.

#### 🚀 Cellular Data Throughput & iperf3 Engine (`T1–T7`)
* **Cellular-Bound CBR & Fast MAX Test (`T1–T4`):** New `ThroughputEngine.kt` bound strictly to the cellular `Network` (`findCellularNetwork`, never falls back to Wi-Fi). Includes deterministic token-bucket CBR DL/UL pacing (`speed.cloudflare.com/__down` / `/__up` + backup endpoint), fast 4-stream MAX test (`t0`–`t3.speed.cloudflare.com`, 10× idle RTT), automatic `SPEEDTEST` waypoints, and safeguards (estimate dialog `"1 Mbit/s ≈ 450 MB/h"`, 500 MB default cap, battery `< 15%`, temp `> 45 °C`, roaming warning, auto-stop when logging stops).
* **Passive Traffic, Exports, Map & Charts (`T5–T6`):** 1 s `TrafficStats` mobile RX/TX + modem link bandwidth estimates; Room v11 columns; CSV/GPX/GeoJSON/summary exports; `"Datový tok"` map layer (green `≥ 90%`, amber `50–90%`, red `< 50%` or stall `> 2 s`); throughput vs. target sparkline + `Flow × SINR` scatter chart; `SessionAnalytics` SLA (`% >= 90% target`, outages `> 2 s`).
* **Pure Kotlin `iperf3` 3.x Client (`T7`):** `Iperf3Client.kt` supporting TCP/UDP tests with 37-byte cookie handshake, UDP header codec, RFC 3550 jitter, and port fallback on `ACCESS_DENIED`.

#### 🗺️ No-BTS-DB Mode & TA Multilateration (`N1–N4`)
* **Explicit `BtsCoverage` Gating (`N1–N3`):** `AUTO` / `ALWAYS_NO_DB` / `ALWAYS_WITH_DB` setting; `NOT_EVALUATED` gating on DB-dependent checks when coverage is `NONE`; `X/Y` coverage readout on Risk Index; bulk disable/enable DB checks button; `"DB"` badge on DB-dependent checks; No-BTS-DB banner opening `BtsDatabaseDialog`.
* **Automatic TA Multilateration (`N4`):** `TaMultilateration.kt` + `learned_bts_positions` Room table estimates BTS positions from diverse TA samples (rejects collinear sets `< 60°` angular spread) and renders `"TA"` markers on the map.

#### 🛡️ Additional Forensics, Hardware & Polish (`B5–B13, V1–V5`)
* **Spoofer vs. Jammer Combo (`B5`):** New `gnss_agc_cn0_combo` check distinguishes AGC drop + C/N0 rise ≥ 5 s (spoofing) from AGC drop + C/N0 drop (jamming).
* **Almanac Sky Geometry Validator (`B6`):** `SkyGeometryValidator.kt` refreshes GPS YUMA + Galileo almanac daily into `filesDir/almanac/` to flag meaconing/replay (`|Δelev| > 10°` or below-horizon satellites used in fix). Guards against `LinkageError` in offline JVM test environments.
* **GNSS Full Tracking Control (`B7`):** API 31+ `GnssMeasurementRequest.Builder().setFullTracking(...)` setting (default ON during logging). Only gates ADR-specific sub-checks when disabled; Doppler/takeover/frozen-sky remain active.
* **5G NR TA (`B8`), Ping `host[:port]` Window (`B9`), WakeLock Renewal (`B10`):** API 34+ `CellSignalStrengthNr.getTimingAdvanceMicros()`; Ping parses `host[:port]`, uses a 10-attempt loss window (`WARNING` ≥ 30%), never falls back to default-network DNS, and pauses loss warnings during active throughput tests; hourly `WakeLock` renewal (`acquire(2 h)`) with `"Běží Xh Ym"` notification uptime.
* **No Fake Neighbors (`B11`), Widget FGS Launch (`B13`), Quick Controls (`V1–V5`):** Removes fabricated `synthNeighbors` during forensic re-evaluation; direct `PendingIntent.getForegroundService` in widget Start; Driving HUD & widget throughput chip (`"DL x.x Mb/s ▶/■"`); RF freshness indicator; optional audio beep on cell/band/4G→2G change; v1.12 PDF manuals; removes redundant `dbFile.delete()` before `renameTo()` in backup restore.

---

### 🇨🇿 Česky

#### 🔴 Kritické opravy fyziky a falešných alarmů (`B1–B4`)
* **2G/3G síla signálu (`B1`):** GSM `dbm` se ukládá do `rssi` a WCDMA `dbm` do `rscp` (`rsrp = null`), takže se 200kHz RSSI neporovnává s LTE 15kHz RSRP prahy. Odstraněny falešné `CRITICAL` FSPL alarmy na běžných GSM buňkách (2G `isIsolated`: `RSSI > -70 dBm`, FSPL strop `60 − FSPL` jen `INFO`). Režim Jízda i widget zobrazují správný popisek.
* **2G Timing Advance, BSIC & ARFCN pásmo (`B2`):** Čtení `getTimingAdvance()` (`553,5 m`/krok), `getBsic()`, mapování GSM 900 / DCS 1800 z ARFCN s DL MHz a kontrola ΔTA (Check A) i pro 2G (`±1` krok TA).
* **Detekce 3G v ČR (`B3`):** Obslužná buňka WCDMA na konfigurovatelných prefixech `no3gPlmnPrefixes` (výchozí `230`) dostane `+2` IMSI skóre („3G v ČR není provozována“). Mapování UARFCN na B1/B8.
* **Zahřívání AGC a oddělené L1/L5 baseline (`B4`):** Nový příznak `agcWarmedUp` (medián prvních 60 vzorků, do té doby `NOT_EVALUATED`), adaptace baseline jen při `diff < 3 dB`, oddělené L1 a L5/E5a baseline (API 33+ `gnssAutomaticGainControls`) a ukládání do prefs podle `Build.MODEL` a profilu prostředí.

#### 🚀 Datový test propustnosti & iperf3 (`T1–T7`)
* **CBR & rychlý MAX test vázaný na mobilní síť (`T1–T4`):** Nový `ThroughputEngine.kt` striktně na mobilním `Network` (bez fallbacku na Wi-Fi). Token-bucket CBR DL/UL (`speed.cloudflare.com/__down` / `/__up` + záložní URL), rychlý 4-stream MAX test (`t0`–`t3.speed.cloudflare.com`, 10× idle RTT), automatický `SPEEDTEST` waypoint a pojistky (odhad „1 Mbit/s ≈ 450 MB/h“, limit 500 MB, baterie `< 15 %`, teplota `> 45 °C`, varování roamingu, zastavení se záznamem).
* **Pasivní provoz, exporty, mapa & grafy (`T5–T6`):** 1s `TrafficStats` + odhad kapacity linky; 9 sloupců v Room v11; CSV/GPX/GeoJSON/summary exporty; vrstva mapy „Datový tok“ (zelená `≥ 90 %`, oranžová `50–90 %`, červená `< 50 %` / výpadek `> 2 s`); graf tok vs. cíl + scatter `Flow × SINR`; SLA metriky v `SessionAnalytics`.
* **Čistě kotlinový `iperf3` 3.x klient (`T7`):** `Iperf3Client.kt` (TCP/UDP, 37B cookie, UDP hlavička, RFC 3550 jitter, fallback portu při `ACCESS_DENIED`).

#### 🗺️ Režim bez BTS DB & TA multilaterace (`N1–N4`)
* **Režimy pokrytí `BtsCoverage` (`N1–N3`):** `AUTO` / `ALWAYS_NO_DB` / `ALWAYS_WITH_DB`, `NOT_EVALUATED` pro kontroly závislé na DB při `NONE`, zobrazení pokrytí `X/Y` v Risk Indexu, hromadné vypnutí/zapnutí DB kontrol, štítek „DB“ a banner otevírající dialog BTS databáze.
* **TA multilaterace (`N4`):** `TaMultilateration.kt` + tabulka `learned_bts_positions` odhaduje polohu BTS z prostorově rozmanitých vzorků TA (odmítá kolineární sady `< 60°`) a kreslí na mapě značky „TA“.

#### 🛡️ Další forenzika, hardware & vylepšení (`B5–B13, V1–V5`)
* **Spoofer vs. Jammer (`B5`):** Kontrola `gnss_agc_cn0_combo` rozlišuje pokles AGC + růst C/N0 ≥ 5 s (spoofing) od současného poklesu AGC i C/N0 (jamming).
* **Geometrie oblohy proti almanachu (`B6`):** `SkyGeometryValidator.kt` denně stahuje GPS YUMA a Galileo almanach do `filesDir/almanac/` a odhaluje meaconing/replay (`|Δelev| > 10°` nebo družice pod obzorem ve fixu).
* **Plné sledování GNSS (`B7`), 5G NR TA (`B8`), Ping `host[:port]` (`B9`), WakeLock (`B10`):** API 31+ `setFullTracking(...)` (při vypnutí se jako `NOT_EVALUATED` blokují jen ADR dílčí kontroly); API 34+ 5G NR TA v µs; Ping parsuje `host[:port]` s oknem 10 pokusů (`WARNING` ≥ 30 %), bez fallbacku DNS a pozastavením během datového testu; hodinová obnova `WakeLock` (`acquire(2 h)`) a doba běhu „Běží Xh Ym“ v notifikaci.
* **Bez vymyšlených sousedů (`B11`), widget FGS (`B13`), rychlé prvky (`V1–V5`):** Odstraněny umělé `synthNeighbors` při přepočtu relace; přímý `PendingIntent.getForegroundService` pro Start ve widgetu; rychlý čip „DL x.x Mb/s ▶/■“ v HUD Jízda a widgetu; indikátor stáří RF dat; volitelné pípnutí při změně buňky/pásma/4G→2G; manuály v1.12; odstraněno nadbytečné `dbFile.delete()` před `renameTo()` při obnově zálohy.
