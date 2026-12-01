# 📡 GNSS & Net Logger – Release v1.10

**Tag / Version:** `v1.10` (`versionCode = 17`)  
**Release Title:** `GNSS & Net Logger v1.10 – Forensic Cell Map, Environment Profiles, 50m Coverage Heatmap, Synced Replay, RINEX 3.03, Offline Maps & Encrypted Vault`  
**Author:** Ing. Jan Kufa, Ph.D. — Department of Radio Electronics (UREL), FEKT, Brno University of Technology (VUT Brno)  
**Repository:** [https://github.com/FreshSPK/GNSS-and-Net-Logger](https://github.com/FreshSPK/GNSS-and-Net-Logger)  
**Package:** [`APK/GNSS_Net_Logger_v1.10.apk.zip`](APK/GNSS_Net_Logger_v1.10.apk.zip)  
**Manuals (23 Pages):** [English PDF (`_EN.pdf`)](docs/GNSS_Net_Logger_v1.10_Manual_EN.pdf) · [Český PDF (`_CS.pdf`)](docs/GNSS_Net_Logger_v1.10_Manual_CS.pdf)

---

## 🚀 What's New in Version 1.10 / Co je nového ve verzi 1.10

### 🌐 English

#### 🔬 Forensic Detection, Profiles & Reference Calibration (`F1–F6, F13, F17`)
* **Learned Cell Map (`F1`, `cell_observations`):** Records observed `(plmn, rat, ci, pci, tac, arfcn)` tuples inside a 6-char Geohash grid (9-cell neighborhood), flagging unknown cells in mapped areas and PCI/TAC conflicts (`sim*_unknown_cell`).
* **Forensic Snapshots & Re-Evaluation (`F2`):** Saves compact input JSON (`securityInputsJson`) per sample in Room v9 and re-evaluates any recorded session under updated profiles or check toggles (`SecurityInputSerializer.reEvaluateSession`).
* **Persistent Incident Log & Verdicts (`F3`, `security_incidents`):** Stores alerts across restarts with *True Positive / False Positive / Uncertain* verdict tags, per-check `FP%` stats in *Settings*, and **CSV / GeoJSON** export.
* **Environment Profiles (`F4`):** Adaptive `AUTO` / `CITY` / `RURAL` / `HIGHWAY` / `TRAIN` / `INDOOR` thresholds tailored to urban canyons, rail/highway speeds, or indoor multipath.
* **Hysteresis, Sound Modes, TTS & Check Toggles (`F5, F17`):** `0–30 s` alarm confirmation hysteresis, `Sound / Vibrate / Silent` modes, TTS voice warnings (`SecurityAlertNotifier`), and individual switches across all **31 forensic checks**.
* **External Bluetooth NMEA GNSS (`F6`):** Pairs BT SPP receivers (`ExternalGnssEngine`), parsing `$GGA`/`$RMC` to cross-check phone GNSS (`gnss_external_ref`).
* **Auto TA Calibration (`F13`):** Analyzes TA-to-BTS ratios across exact masts (`TaCalibrationStats`) and recommends switching `1× ↔ 2×` when warranted.

#### 📊 Analytics, 50m Coverage Heatmap, Replay & Raw GNSS (`F7–F12`)
* **50 m Multi-Session Coverage Grid (`F7`, `coverage_grid`):** Aggregates median RSRP/SINR polygons with a dedicated **Map** layer (filtered by SIM / PLMN / RAT) and **GeoJSON** export (`≥ 3` samples).
* **Deep Session Analytics (`F8`):** RAT technology shares, 10-bin RSRP/SINR histograms, handover coordinates, longest no-service outages, battery drain (`%/h`), and multi-session **Summary CSV** export.
* **Charts Compare Mode (`F9`) & Synced Replay (`F10`):** Overlay **SIM 1 vs. SIM 2** or **Session A vs. Session B** in *Charts*, plus `0.5×–10×` **Synced Map + Charts Replay** (`SessionReplayPlayer`).
* **Raw GNSS & RINEX 3.03 (`F11`):** Logs raw pseudorange, Doppler, and carrier phase to **`.txt` (GnssLogger)** and **RINEX 3.03 `.obs`** with SAF export.
* **Auto-Waypoints (`F12`):** Automatically tags no-service outages, critical alarms, and RAT transitions alongside manual checkpoints.

#### 🛠️ Field Readiness, Offline Maps & Encrypted Vault (`F14–F18`)
* **Offline OSM Maps (`F14`):** Bounded regional OSM tile downloader (`OfflineMapManager`) with size limits, cache purge, and *Offline Map Only* mode.
* **Full ZIP Backup/Restore & CSV Import (`F15`):** Exports Room DB + preferences to an optional **AES-256 encrypted ZIP**, restores from ZIP, and imports CSV tracks into *History*.
* **Quick Settings Tile & Home Widget (`F16`):** System tile (`QuickLogTileService`) and launcher widget (`TelemetryWidgetProvider`) with live logging status, SIM 1 RSRP, and Risk Index.
* **SQLCipher & Biometric Lock (`F18`):** Optional Android Keystore-backed **SQLCipher** database encryption and startup `BiometricPrompt` gate, backed by **Room v9 (`MIGRATION_8_9`)** and the **23-page User & Technical Manual** ([`docs/GNSS_Net_Logger_v1.10_Manual_EN.pdf`](docs/GNSS_Net_Logger_v1.10_Manual_EN.pdf)).

---

### 🇨🇿 Česky

#### 🔬 Forenzní detekce, profily prostředí & kalibrace (`F1–F6, F13, F17`)
* **Lokální naučená mapa buněk (`F1`, `cell_observations`):** Ukládá pozorované páry `(plmn, rat, ci, pci, tac, arfcn)` do 6znakové Geohash mřížky (9buňkové okolí) a hlásí neznámé buňky či konflikty PCI/TAC (`sim*_unknown_cell`).
* **Forenzní snapshoty & přehodnocení (`F2`):** Ukládá vstupní JSON (`securityInputsJson`) ke každému bodu v Room v9 a umožňuje zpětně přepočítat riziko relace podle jiného profilu či vypnutých kontrol.
* **Trvalý deník incidentů & verdikty (`F3`, `security_incidents`):** Ukládá výstrahy napříč restarty s hodnocením (*Skutečný / Falešný poplach / Nevím*), statistikou `FP%` v *Nastavení* a exportem do **CSV / GeoJSON**.
* **Profily prostředí (`F4`):** Režimy `AUTO` / `MĚSTO` / `VENKOV` / `DÁLNICE` / `VLAK` / `BUDOVA` přizpůsobují prahy detektorů prostředí a rychlosti pohybu.
* **Hystereze, režim zvuku, TTS & vypínače kontrol (`F5, F17`):** Hystereze alarmů (`0–30 s`), režimy `Zvuk / Vibrace / Tichý`, hlasová TTS upozornění a individuální přepínače všech **31 forenzních kontrol**.
* **Externí Bluetooth NMEA GNSS (`F6`):** Připojí externí BT SPP přijímač (`ExternalGnssEngine`, `$GGA`/`$RMC`) pro nezávislé porovnání polohy (`gnss_external_ref`).
* **Autokalibrace Timing Advance (`F13`):** Vyhodnocuje poměr TA ke známým stožárům BTS (`TaCalibrationStats`) a doporučí přepnutí kroku `1× ↔ 2×`.

#### 📊 Analytika, 50m heatmapa, synchronní Replay & Raw GNSS (`F7–F12`)
* **50m heatmapa pokrytí (`F7`, `coverage_grid`):** Agreguje mediánové RSRP/SINR polygony s vrstvou na **Mapě** (filtr SIM / PLMN / RAT) a exportem **GeoJSON** (`≥ 3` vzorky).
* **Hloubková analytika relace (`F8`):** Podíly technologií RAT, 10pásmové histogramy RSRP/SINR, handovery, nejdelší výpadky, spotřeba baterie (`%/h`) a souhrnný export **Summary CSV**.
* **Porovnání grafů (`F9`) & Synchronní Replay (`F10`):** Překryv **SIM 1 vs. SIM 2** nebo **Relace A vs. B** v *Grafech* a `0.5×–10×` synchronní přehrávač **Mapa + Grafy**.
* **Raw GNSS & RINEX 3.03 (`F11`):** Zápis surových pseudo-vzdáleností, Doppleru a nosné fáze do **`.txt` (GnssLogger)** a **RINEX 3.03 `.obs`**.
* **Automatické waypointy (`F12`):** Automatické značky při výpadku signálu, kritickém alarmu či skokové změně sítě.

#### 🛠️ Terén, offline mapy, zálohy & trezor (`F14–F18`)
* **Offline mapy OSM (`F14`):** Správce stažení regionů (`OfflineMapManager`) s limitem dlaždic, promazáním cache a režimem *Pouze offline mapa*.
* **Záloha/obnova ZIP & import CSV (`F15`):** Export DB a nastavení do volitelně **AES-256 šifrovaného ZIPu**, obnova ze zálohy a import CSV stop do *Historie*.
* **Dlaždice Rychlého nastavení & Widget (`F16`):** Systémová dlaždice (`QuickLogTileService`) a widget na plochu (`TelemetryWidgetProvider`) se stavem záznamu, RSRP a Risk Indexem.
* **SQLCipher & Biometrický zámek (`F18`):** Volitelné šifrování lokální DB pomocí **SQLCipher** (Android Keystore) a biometrický zámek při startu, postaveno na **Room v9 (`MIGRATION_8_9`)** s novým **23stránkovým technickým manuálem** ([`docs/GNSS_Net_Logger_v1.10_Manual_CS.pdf`](docs/GNSS_Net_Logger_v1.10_Manual_CS.pdf)).

---

### Feature Summary Matrix / Přehled novinek v1.10 (`F1–F18`)

| ID | Feature / Funkce | Key Component / Klíčová komponenta |
| :-: | :--- | :--- |
| **F1** | On-device Learned Cell Map (Geohash) | `GeohashUtils` (`LearnedCellEvaluator`), `cell_observations` |
| **F2** | Forensic Input Snapshots & Session Re-Evaluation | `SecurityInputSerializer.reEvaluateSession` |
| **F3** | Persistent Incident Log, Verdicts (`FP%`) & CSV/GeoJSON | `SecurityIncidentDao`, `Exporter` |
| **F4** | Adaptive Environment Profiles (`AUTO`–`INDOOR`) | `SecurityAnalyzer.resolveProfile` |
| **F5** | Alert Hysteresis, Sound Modes & TTS Voice Alerts | `SecurityMonitorEngine`, `SecurityAlertNotifier` |
| **F6** | External Bluetooth SPP NMEA GNSS Reference | `ExternalGnssEngine`, `gnss_external_ref` |
| **F7** | Multi-Session 50 m Coverage Grid & GeoJSON | `SessionAnalytics`, `CoverageGridDao`, `MapTab` |
| **F8** | Deep Session Analytics & Multi-Session Summary CSV | `SessionAnalyticsPanel`, `Exporter` |
| **F9** | Charts Compare Mode (`SIM1 vs SIM2`, `Session A vs B`) | `ChartsTab`, `RealtimeSparklineChart` |
| **F10** | Synced Map + Charts Session Replay (`0.5×–10×`) | `SessionReplayPlayer`, `MainActivity` |
| **F11** | Raw GNSS (`.txt`) & RINEX 3.03 (`.obs`) Export | `RawGnssLogger`, `HistoryTab` |
| **F12** | Categorized Auto-Waypoints & Filter Chips | `WaypointType`, `TelemetryLoggingService` |
| **F13** | Auto Timing Advance Step Calibration (`1×` / `2×`) | `SessionAnalytics.computeTaCalibrationStats` |
| **F14** | Offline OSM Tile Downloader & Offline-Only Mode | `OfflineMapManager`, `SettingsDialog`, `MapTab` |
| **F15** | Full ZIP Backup/Restore (AES-256) & CSV Import | `AppBackupManager`, `CryptoVaultManager` |
| **F16** | Quick Settings Tile & Home Screen Widget | `QuickLogTileService`, `TelemetryWidgetProvider` |
| **F17** | Per-Check Enable/Disable Switches (31 Checks) | `SecurityCheckCatalog`, `SettingsDialog` |
| **F18** | Optional SQLCipher DB Encryption & Biometric Lock | `AppDatabase`, `CryptoVaultManager`, `MainActivity` |
