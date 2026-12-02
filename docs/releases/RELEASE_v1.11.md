# 📡 GNSS & Net Logger – Release v1.11

**Tag / Version:** `v1.11` (`versionCode = 18`)  
**Release Title:** `GNSS & Net Logger v1.11 – Portable Encrypted ZIP v2 Vault, SQLCipher Recovery, Offline MBTiles, 5-Day Geohash Map, Forensic & Manual Audit`  
**Author:** Ing. Jan Kufa, Ph.D. — Department of Radio Electronics (UREL), FEKT, Brno University of Technology (VUT Brno)  
**Repository:** [https://github.com/FreshSPK/GNSS-and-Net-Logger](https://github.com/FreshSPK/GNSS-and-Net-Logger)  
**Binaries & Manuals:** Release APKs (with SHA-256 checksums) are published on [GitHub Releases](https://github.com/FreshSPK/GNSS-and-Net-Logger/releases). Both **27-page User & Technical Manual (`CS/EN`)** and **2-page Field Quick Guide (`CS/EN`)** PDFs can be exported directly inside the app via **Info ⓘ**.

---

## 🔄 Upgrade Notes (`v1.10` → `v1.11`)

* **Automatic Room `v9 → v10` Migration:** `MIGRATION_9_10` safely adds `seenDays` and `lastSeenDay` tracking to `cell_observations` without data loss.
* **Backup Recommendation:** Export a backup via *Settings → Full ZIP Backup* before upgrading (especially with SQLCipher enabled).
* **Cross-Device Encrypted Backups (`v2`):** Encrypted ZIP archives exported in `v1.11` use PBKDF2-HMAC-SHA256 (600,000 iterations) + 1 MB chunked AES-256-GCM (`SGLE v2`) with zero Android Keystore binding, enabling restores across different phones. Older `v1.10` v1 archives remain readable on their source device.

---

## 🚀 What's New in Version 1.11 / Co je nového ve verzi 1.11

### 🌐 English

#### 🔐 Cryptographic Vault, Room v10 & SQLCipher Hardening (`A1–A5, A14`)
* **Portable Chunked AES-256-GCM ZIP v2 (`A1`, `A14`):** Replaces Keystore-coupled v1 archives with portable `SGLE v2` PBKDF2 (600k) + 1 MB chunked AES-256-GCM; enforces `≥ 8`-character passwords with live strength feedback.
* **SQLCipher Recovery Flow (`A4`):** Refuses silent plaintext fallback when Keystore keys fail; surfaces an explicit recovery prompt (*Retry* / *Reset Encrypted DB*).
* **Active Logging Restore Lock & Vault Auto-Lock (`A2`, `A3`):** Blocks backup restores while recording is running and re-locks the biometric vault after a configurable background timeout (default 120 s).
* **Room v10 Maintenance (`A5`, `A6`):** Adds composite-key cleanup queries and daily calendar tracking (`seenDays`, `lastSeenDay`) for learned cells.

#### 🛰️ GNSS, RF & Time Forensics Precision (`A6–A10, A13, A15–A19, A22`)
* **5-Day Geohash Learned Cell Maturity (`A6`):** Requires `≥ 5` distinct calendar days before warning on unknown cells, expires `> 180`-day conflicts, and escalates conflicts to `CRITICAL` only alongside another cellular anomaly.
* **Accurate Legacy Snapshot Re-Evaluation (`A8`) & Jump Decay (`A9`):** Avoids spurious `CRITICAL` alerts when re-evaluating `v1.10` JSON snapshots (`legacySnapshotCount`) and clears stale 120 s jump counters after 300 s stationary calm.
* **Bluetooth NMEA Modulo-Day UTC & RINEX 3.03 GLONASS TOD (`A10`, `A13`):** Fixes midnight UTC rollover false positives in `gnss_external_ref`, aligns GLONASS TOD pseudoranges (`GPS_UTC_LEAP_S = 18` + `10,800 s`), filters invalid measurements, and fixes blank 14-char missing ADR fields.
* **12-Month BTS Freshness, Configurable Ping/SNTP & Band `n38` (`A15–A18, A22`):** Downgrades stale (`> 12` mo) or coarse DB `PCI/TAC` mismatches to `INFO` (`+0` IMSI score), makes Ping (`pingHost` default `8.8.8.8:53`) and SNTP independently toggleable, replaces `time.google.com` with CESNET/Cloudflare/`cz.pool.ntp.org`, flags `> 500 ms` NTP spread as `INFO`, and fixes `n38` upper bound (`523999`) so `n7` is never shadowed.

#### 🗺️ Offline MBTiles & Documentation Overhaul (`A11, A12, A20, M1–M18, G1–G10`)
* **Local Offline `.mbtiles` / `.sqlite` Import (`A11`, `A20`):** Removes bulk OSM scraping in favor of passive viewed-tile caching + SAF `.mbtiles` archive import (`OfflineMapManager`).
* **27-Page Manual + 2-Page Quick Guide (`M1–M18`):** Adds a 2-page Pocket Field Card (standalone Quick Guide PDF), `NOT_EVALUATED` diagnostic matrix, Step 0 Czech BTS onboarding, exact manifest/network disclosures, and **GPL-3.0 / Third-Party Notices** (`G1–G10`).

---

### 🇨🇿 Česky

#### 🔐 Krypto trezor, Room v10 & SQLCipher pojistky (`A1–A5, A14`)
* **Přenositelný ZIP v2 s AES-256-GCM (`A1`, `A14`):** Zálohy nově používají přenositelné PBKDF2-HMAC-SHA256 (600 000 iterací) + 1 MB chunkované šifrování AES-256-GCM (`SGLE v2`) bez vazby na Android Keystore zdrojového telefonu; vyžaduje heslo `≥ 8` znaků se silou hesla.
* **Obnova SQLCipher při chybě Keystore (`A4`):** Aplikace nikdy tiše nepřejde na nešifrovanou DB; nabídne dialog *Zkusit znovu* nebo *Reset šifrované DB*.
* **Blokace obnovy za běhu & zámek na pozadí (`A2`, `A3`):** Zálohu nelze obnovit při běžícím záznamu a biometrický zámek se aktivuje i po uplynutí času na pozadí (výchozí 120 s).

#### 🛰️ Zpřesnění GNSS, RF & časové forenziky (`A6–A10, A13, A15–A19, A22`)
* **5denní práh naučené mapy buněk (`A6`):** Vyžaduje `≥ 5` unikátních kalendářních dnů před varováním neznámé buňky, ignoruje konflikty starší `180` dnů a na `CRITICAL` eskaluje jen při souběžné RF anomálii.
* **Přesné přehodnocení v1.10 snapshotů (`A8`) & doznívání skoků (`A9`):** Starší snapshoty již nespouštějí falešné `CRITICAL` stavy a 120s počítadlo skoků se čistí po 300 s klidu IMU.
* **BT NMEA modulo-day UTC & RINEX GLONASS TOD (`A10`, `A13`):** Opraven přechod půlnoci UTC u BT GNSS, výpočet pseudovzdálenosti GLONASS TOD (`18 s` přestupná + `10 800 s`), filtrování neplatných měření a prázdné 14znakové ADR pole.
* **Stáří BTS DB (< 12 m), vypínatelný Ping/SNTP & pásmo `n38` (`A15–A18, A22`):** Starší či hrubý nesoulad `PCI/TAC` dává jen `INFO` (`+0` IMSI skóre); Ping (`8.8.8.8:53`) a SNTP (CESNET / Cloudflare / `cz.pool.ntp.org` s kontrolou rozptylu `> 500 ms`) lze vypnout v Nastavení; opravena horní hranice `n38` (`523999`) pro správné rozpoznání `n7`.

#### 🗺️ Offline MBTiles & Kompletní revize manuálu (`A11, A12, A20, M1–M18, G1–G10`)
* **Lokální import `.mbtiles` / `.sqlite` (`A11`, `A20`):** Místo hromadného stahování OSM dlaždic nabízí aplikace automatickou cache prohlížených map a import vlastních `.mbtiles` souborů přes systémový výběr.
* **27stránkový manuál + 2stránkový terénní tahák PDF (`M1–M18`):** Nová kapesní karta (`QuickGuide`), diagnostická matice `NOT_EVALUATED`, Krok 0 BTS, přesná tabulka oprávnění/síťových koncových bodů a dialog **Licence & Atribuce třetích stran** (GPL-3.0 / OSM ODbL).
