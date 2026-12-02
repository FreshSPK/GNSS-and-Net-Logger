# Third-Party Notices & Attributions

This document lists open-source libraries, map tiles, and optional external data sources used by **GNSS & Net Logger**.

---

## 1. Software Libraries

| Component | Purpose | License | Project / Upstream |
| :--- | :--- | :--- | :--- |
| **osmdroid** (`org.osmdroid:osmdroid-android`) | Map view, viewed-tile cache, local `.mbtiles` / `.sqlite` archive support | Apache License 2.0 | https://github.com/osmdroid/osmdroid |
| **SQLCipher for Android** (`net.zetetic:sqlcipher-android`) | Optional full AES SQLite database encryption via Android Keystore | Zetetic BSD-Style License | https://www.zetetic.net/sqlcipher/ |
| **AndroidX & Jetpack Compose** (Core, Lifecycle, Room, Biometric, DocumentFile, Navigation, Material 3, Material Icons) | UI framework, local SQLite ORM (`Room`), biometric lock, SAF document I/O | Apache License 2.0 | https://developer.android.com/jetpack |
| **Kotlin & Kotlinx Coroutines / Serialization** | Language runtime, structured concurrency, JSON serialization | Apache License 2.0 | https://kotlinlang.org/ |

---

## 2. Map Tiles & Geolocation Data Sources

### OpenStreetMap (OSM) & Overpass API
* **Copyright:** © OpenStreetMap contributors (`https://www.openstreetmap.org/copyright`)
* **License:** Open Database License (**ODbL 1.0**) — map tiles are viewed and cached passively on-device; bulk OSM tile scraping has been removed. Offline regional maps can be imported cleanly by the user via local `.mbtiles` / `.sqlite` archives.

### Czech & Crowdsourced BTS Registries (User-Imported / Opt-In)
* **OpenCelliD (`opencellid.org`):** Licensed under **Creative Commons Attribution-ShareAlike 4.0 International (CC BY-SA 4.0)**. Community-sourced cell coverage centroids imported by the user (`230.csv` / `230.csv.gz`).
* **ČÚZK RÚIAN (`ags.cuzk.gov.cz`):** Official Czech State Administration of Land Surveying and Cadastre (`GeocodeSOE`) open address geocoding (opt-in only; `autoGeocodeBts = false` by default).
* **BeaconDB (`api.beacondb.net`):** Community wireless geolocation fallback (opt-in only).
* **GSMweb.cz & CellMapper / NetMonster exports:** Imported locally by the user via SAF (`BtsCsvImporter`); subject to each respective service's terms and attribution rules.

---

## 3. Infrastructure & Network Endpoints

* **SNTP RFC 4330 (`UDP:123`):** Default servers `tik.cesnet.cz`, `tak.cesnet.cz` (CESNET z.s.p.o.), `time.cloudflare.com`, and `cz.pool.ntp.org` (toggleable in Settings).
* **Connectivity Ping:** Configurable TCP connect check (default `8.8.8.8:53`, toggleable and host-configurable in Settings).
