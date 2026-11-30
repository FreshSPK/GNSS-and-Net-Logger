# GNSS & Net Logger – Release v1.10

**Tag / Version:** `v1.10` (`versionCode = 17`)  
**Release Title:** `GNSS & Net Logger v1.10 – Forensic Cell Map & Re-Evaluation, Environment Profiles, 50m Coverage Heatmap, Synced Replay, RINEX 3.03, Offline Maps & Encrypted Vault`  
**Author:** Ing. Jan Kufa, Ph.D. — Department of Radio Electronics (UREL), FEKT, Brno University of Technology (VUT Brno)  
**Repository:** [https://github.com/FreshSPK/GNSS-and-Net-Logger](https://github.com/FreshSPK/GNSS-and-Net-Logger)  
**Assets:** [`APK/GNSS_Net_Logger_v1.10.apk`](APK/GNSS_Net_Logger_v1.10.apk) · [`APK/GNSS_Net_Logger_v1.10.apk.zip`](APK/GNSS_Net_Logger_v1.10.apk.zip)

---

## What's New in Version 1.10 / Co je nového ve verzi 1.10

### 🇨🇿 Česky

* **Forenzní detekce spoofingu, profily prostředí & kalibrace (F1–F6, F13, F17):**
  * **F1 – Lokální naučená mapa buněk (`cell_observations`):** Průběžně ukládá pozorované páry `(plmn, rat, ci, pci, tac, arfcn)` do lokální 6znakové Geohash mřížky (s 9buňkovým okolím) a detekuje neznámé vysílače v již zmapovaných oblastech i konflikty PCI/TAC u stejného Cell ID (`sim1_unknown_cell`, `sim2_unknown_cell`), s možností vymazání naučených dat v *Nastavení*.
  * **F2 – Forenzní snapshoty & zpětné přehodnocení relace:** Ukládá kompaktní JSON vstupních metrik (`securityInputsJson`) ke každému záznamu v Room v9 a umožňuje v detailu historické relace zpětně přepočítat riziko spoofingu proti jinému profilu prostředí či vypnutým kontrolám (`SecurityInputSerializer.reEvaluateSession`).
  * **F3 – Trvalý deník incidentů, anotace (FP%) & exporty:** Incidenty přetrvávají v tabulce `security_incidents` napříč restarty; uživatel je může označit jako *Skutečný*, *Falešný poplach* či *Nevím* s poznámkou, sledovat procento falešných poplachů (`FP%`) per kontrola přímo v *Nastavení* a exportovat incidenty do **CSV** (s ochranou proti formula injection) a **GeoJSON**.
  * **F4 – Profily prostředí (`AUTO` / `MĚSTO` / `VENKOV` / `DÁLNICE` / `VLAK` / `BUDOVA`):** Automatická či ruční adaptace prahů detektorů (např. tolerance tunelů, vysoké rychlosti ve vlaku/na dálnici či indoor multipatch).
  * **F5 & F17 – Hystereze alarmů, režim zvuku & hlasové výstrahy TTS:** Nastavitelná hystereze potvrzení incidentu (`0–30 s`), volba `Zvuk` / `Vibrace` / `Tichý`, hlasové TTS oznámení kritických událostí (`SecurityAlertNotifier`) a individuální vypínače všech 31 kontrol v *Nastavení*.
  * **F6 – Externí Bluetooth NMEA GNSS reference:** Připojení externího BT SPP/NMEA přijímače (`ExternalGnssEngine`) s parsováním vět `$GGA`/`$RMC` a porovnáním polohy s interním GNSS (`gnss_external_ref`).
  * **F13 – Autokalibrace Timing Advance (`1×` vs. `2×`):** Vyhodnocuje poměr vzdálenosti TA k přesným BTS stožárům (`TaCalibrationStats`) a při jasném souladu (`≥ 20` vzorků ze `≥ 3` buněk) doporučí jedním klepnutím přepnutí kroku na `2×`.
* **Analytika, 50m heatmapa pokrytí, synchronní Replay & Raw GNSS (F7–F12):**
  * **F7 – Multi-session 50m heatmapa pokrytí (`coverage_grid`):** Agreguje mediánové RSRP/SINR do 50m polygonů s vrstvou na **Mapě** a exportem do **GeoJSON** (filtr `≥ 3` vzorky).
  * **F8 – Rozšířená analytika relací (`SessionAnalytics`):** Podíly technologií RAT (`5G SA`, `5G NSA`, `4G`, `3G`, `2G`, `No Service`), 10pásmové histogramy RSRP/SINR, seznam handoverů s koordináty, nejdelší výpadky signálu, rychlost vybíjení baterie (`%/h`) a souhrnný export všech relací do **CSV**.
  * **F9 – Porovnání v Grafech:** Nový režim **SIM 1 vs. SIM 2** a porovnání libovolných **2 historických relací (A vs. B)** přes sebe v interaktivních dotykových grafech.
  * **F10 – Synchronní přehrávač trasy (`SessionReplayPlayer`):** Přehrávání historické relace (`0.5×` – `10×`, časový posuvník, krok vpřed/vzad) synchronizované napříč **Mapou** a **Grafy**.
  * **F11 – Export Raw GNSS (`.txt` formát GnssLogger) & RINEX 3.03 (`.obs`):** Přímý zápis surových pseudo-vzdáleností, Doppleru a nosné fáze s exportem přes systémový dialog.
  * **F12 – Automatické waypointy (`waypointType`):** Automatické vkládání značek při výpadku signálu, kritickém bezpečnostním incidentu nebo skokové změně technologie s odlišením od ručních značek.
* **Terénní ergonomie, offline mapy, zálohy & šifrované úložiště (F14–F18):**
  * **F14 – Offline stahování map OSM & čistě offline režim:** Správce regionů (`OfflineMapManager`) s odhadem počtu dlaždic, limitem velikosti, smazáním cache a přepínačem *Pouze offline mapa* na Mapě i v Nastavení.
  * **F15 – Plná záloha/obnova ZIP & import CSV:** Export kompletní databáze + předvoleb do **.zip** (volitelně šifrovaného **AES-256** heslem), obnova ze ZIP archivu a zpětný import záznamů ze **CSV** do *Historie*.
  * **F16 – Dlaždice Rychlého nastavení & Widget plochy:** Systémová Quick Settings dlaždice (`QuickLogTileService`) a widget na plochu (`TelemetryWidgetProvider`) se stavem záznamu, SIM 1 RSRP a Risk Indexem.
  * **F18 – Lokální šifrování SQLCipher & biometrický zámek (`CryptoVaultManager`):** Volitelné zašifrování lokální databáze Room pomocí **SQLCipher** (klíč v Android Keystore) a biometrické uzamčení aplikace při spuštění (`BiometricPrompt`).
  * **Room DB v9 (`MIGRATION_8_9`) & Manuál `v1.10`:** Bezpečná migrace schématu s předmigrační zálohou SQLite, aktualizovaný dialog *O aplikaci* a ilustrovaný PDF manuál (`GNSS_Net_Logger_v1.10_Manual_CS.pdf` / `_EN.pdf`).

---

### 🌐 English

* **Forensic Anti-Spoofing, Environment Profiles & Calibration (F1–F6, F13, F17):**
  * **F1 – On-Device Learned Cell Map (`cell_observations`):** Incrementally learns observed `(plmn, rat, ci, pci, tac, arfcn)` tuples inside a 6-char Geohash grid (9-cell neighborhood), flagging unknown cells in mapped areas and PCI/TAC conflicts on known Cell IDs (`sim1_unknown_cell`, `sim2_unknown_cell`), with a clear-data control in *Settings*.
  * **F2 – Forensic Input Snapshots & Session Re-Evaluation:** Stores compact per-sample input JSON (`securityInputsJson`) in Room v9 and lets users re-evaluate any recorded session under different environment profiles or check toggles (`SecurityInputSerializer.reEvaluateSession`).
  * **F3 – Persistent Incident Log, Verdict Annotation (FP%) & Exports:** Persists alerts in `security_incidents`, supports *True Positive / False Positive / Uncertain* verdicts with notes, tracks per-check false-positive rates (`FP%`) in *Settings*, and exports incidents to **CSV** (formula-injection safe) and **GeoJSON**.
  * **F4 – Environment Profiles (`AUTO` / `CITY` / `RURAL` / `HIGHWAY` / `TRAIN` / `INDOOR`):** Dynamically or manually adapts detector thresholds to urban canyons, tunnels, high-speed rail/highway travel, or indoor multipath.
  * **F5 & F17 – Alert Hysteresis, Sound Modes & TTS Voice Alerts:** Configurable confirmation hysteresis (`0–30 s`), `Sound` / `Vibrate` / `Silent` modes, hands-free TTS voice announcements (`SecurityAlertNotifier`), and per-check enable/disable switches across all 31 security checks.
  * **F6 – External Bluetooth NMEA GNSS Reference:** Connects external BT SPP/NMEA receivers (`ExternalGnssEngine`), parsing `$GGA`/`$RMC` sentences and cross-checking internal GNSS (`gnss_external_ref`).
  * **F13 – Auto Timing Advance Calibration (`1×` vs. `2×`):** Collects TA-to-BTS distance ratios (`TaCalibrationStats`) across exact masts and recommends switching to `2×` step sizing once median agreement warrants it.
* **Analytics, 50 m Coverage Heatmap, Synced Replay & Raw GNSS (F7–F12):**
  * **F7 – Multi-Session 50 m Coverage Grid (`coverage_grid`):** Aggregates median RSRP/SINR into 50 m map polygons with an interactive **Map** overlay and **GeoJSON** export (`≥ 3` samples filter).
  * **F8 – Deep Session Analytics (`SessionAnalytics`):** Computes RAT technology shares (`5G SA`, `5G NSA`, `4G`, `3G`, `2G`, `No Service`), 10-bin RSRP/SINR histograms, handover coordinates, longest no-service outages, battery drain (`%/h`), and multi-session **CSV** summary export.
  * **F9 – Charts Comparison Mode:** Overlay **SIM 1 vs. SIM 2** or compare any **2 recorded sessions (A vs. B)** inside the touch-scrubbing Charts view.
  * **F10 – Synced Session Replay Player (`SessionReplayPlayer`):** Scrubbable `0.5×–10×` playback synchronized between **Map** and **Charts**.
  * **F11 – Raw GNSS (`.txt`) & RINEX 3.03 (`.obs`) Export:** Logs raw pseudorange, Doppler, and carrier-phase measurements with SAF file export.
  * **F12 – Auto-Waypoints (`waypointType`):** Automatically inserts categorized markers on signal outages, critical security incidents, and major RAT transitions.
* **Field Readiness, Offline Maps, Backups & Encrypted Vault (F14–F18):**
  * **F14 – Offline OSM Tile Downloader & Offline-Only Mode:** Bounded region tile downloader (`OfflineMapManager`) with size limits, cache stats/purge, and an *Offline Map Only* toggle.
  * **F15 – Full ZIP Backup/Restore & CSV Import:** Exports database + preferences to an optional **AES-256 encrypted ZIP**, restores from ZIP, and imports CSV tracks directly into **History**.
  * **F16 – Quick Settings Tile & Home Screen Widget:** System Quick Settings tile (`QuickLogTileService`) and launcher widget (`TelemetryWidgetProvider`) displaying recording status, SIM 1 RSRP, and Threat Risk Index.
  * **F18 – Optional SQLCipher Encryption & Biometric App Lock (`CryptoVaultManager`):** Keystore-backed SQLCipher database encryption and optional `BiometricPrompt` gate on launch.
  * **Room DB v9 (`MIGRATION_8_9`) & `v1.10` PDF Manual:** Schema migration with pre-migration SQLite backup, refreshed *About* notes, and updated **`GNSS_Net_Logger_v1.10_Manual_CS.pdf` / `_EN.pdf`**.
