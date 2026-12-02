# 📡 GNSS & Net Logger – Release v1.8

**Tag / Version:** `v1.8` (`versionCode = 15`)  
**Release Title:** `GNSS & Net Logger v1.8 – High-Precision BTS GPS Localization (ČÚZK RÚIAN, BeaconDB, NetMonster NTM / CLF / CellMapper eNB / KML / ZIP & Multi-Band Mast Propagation + IMU Stationary Filter)`  
**Author:** Ing. Jan Kufa, Ph.D. — Department of Radio Electronics (UREL), FEKT, Brno University of Technology (VUT Brno)  
**Repository:** [https://github.com/FreshSPK/GNSS-and-Net-Logger](https://github.com/FreshSPK/GNSS-and-Net-Logger)  
**Package:** [`APK/GNSS_Net_Logger_v1.8.apk.zip`](../../APK/GNSS_Net_Logger_v1.8.apk.zip)

---

## 🚀 What's New in Version 1.8 / Co je nového ve verzi 1.8

### 🌐 English

* **Building-Level Czech Tower Geocoding via Official ČÚZK RÚIAN (`~2–10 m`):** `BtsGeoUtils.buildRuianAddressQueries` strips tower jargon (`stožár`, `komín`, `indoor`, `k.ú.`, `č.p.`) and queries **ČÚZK RÚIAN `GeocodeSOE`** (`ags.cuzk.gov.cz`, `outSR=4326`) without API keys.
* **Cross-Band Multi-Sector Mast GPS Propagation (`eNodeB` + Shared Address):** `BtsDao.propagateKnownSiteCoordinates` (Room DB v7 with `locationName` indices) propagates resolved GPS across co-located bands/sectors sharing an `eNodeB` or normalized address.
* **Keyless Rural Mast Lookup via OSM Overpass (`OSM_MAST`) & BeaconDB (`api.beacondb.net`):** Resolves streetless/rural towers physically via **Overpass API** (never storing town centers) or **BeaconDB** with **CETIN MOCN** partner retry (`23001 ↔ 23002`), plus DMS paste (`Loc: 49°20'36.18"N 16°24'34.73"E`).
* **Universal 9-Format Streaming BTS Importer (`.csv`, `.clf`, `.ntm`, `.kml`, `.gpx`, `.geojson`, `.csv.gz`, `.zip`):** Supports NetMonster `.ntm`, CLF v3/v4, CellMapper, KML, GPX, GeoJSON, OpenCelliD, and `.zip` archives while enforcing `coordSourcePriority`.
* **Precision-Aware `ΔTA` Tolerance & Realistic Clock Windows:** Strict `|ΔTA| ≤ 1,500 m` (Critical `> 3,500 m`) for exact mast pins vs. `4,500 m` for coarse centroids (`BEACONDB`, `OPENCELLID`); nominal clock limits widened (`|GNSS − NTP| ≤ 2,000 ms`, `|GNSS − NITZ| ≤ 2,500 ms`, `|NITZ − NTP| ≤ 3,500 ms`) with active-3D-fix `GnssClock` gating (`>= 2` jumps).
* **Smart Multi-Sensor IMU Stationary Filter & L1+L5 Accuracy Map Layer:** Suppresses idle GPS wander after 4 s stationary (`IMU STILL • Hold`) and adds a 5-tier **Accuracy (`≤ 2.0 m` to `> 25 m`)** map layer with live CEP68 circle, plus **`GNSS_Net_Logger_v1.8_Manual_*.pdf`**.

---

### 🇨🇿 Česky

* **Přesné zaměření českých vysílačů z GSMwebu pomocí ČÚZK RÚIAN (`~2–10 m`):** `BtsGeoUtils.buildRuianAddressQueries` odfiltruje stožárový žargon (`stožár`, `komín`, `indoor`, `k.ú.`, `č.p.`) a dohledá přesnou WGS84 polohu budovy přes **ČÚZK RÚIAN `GeocodeSOE`** bez API klíče.
* **Propagace souřadnic napříč pásmy a sektory stožáru (`eNodeB` + sdílená adresa):** `BtsDao.propagateKnownSiteCoordinates` (Room DB v7) lokálně kopíruje souřadnice mezi pásmy jednoho stožáru bez duplicitních síťových dotazů.
* **Fyzické dohledání přes OSM Overpass (`OSM_MAST`), BeaconDB & DMS vkládání:** Mimoměstské stožáry dohledá přes **Overpass API** nebo **BeaconDB** (vč. MOCN partnera `23001 ↔ 23002`), podporuje přímé vložení DMS souřadnic z *GSMweb Mapy* (`Loc: ...`).
* **Univerzální importér 9 formátů BTS (`.csv`, `.clf`, `.ntm`, `.kml`, `.gpx`, `.geojson`, `.csv.gz`, `.zip`):** Zpracuje NetMonster `.ntm`, CLF v3/v4, CellMapper, KML, GPX, GeoJSON, OpenCelliD i `.zip` archivy s ochranou priority přesnosti `coordSourcePriority`.
* **Tolerance `ΔTA` dle zdroje & realistické časové limity:** Přesné stožáry hlídají `|ΔTA| ≤ 1 500 m` (kriticky `> 3 500 m`), hrubé centroidy rozšiřují toleranci na `4 500 m`; zelené limity času `|GNSS − NTP| ≤ 2 000 ms`, `|GNSS − NITZ| ≤ 2 500 ms` a stabilní hlídání `GnssClock` (`>= 2` skoky při 3D fixu).
* **Chytrý IMU filtr klidového stavu & vrstva „Přesnost (L1+L5)“:** Potlačuje šum polohy při stání (`IMU KLID • Hold`) a přidává mapovou vrstvu **Přesnost (`≤ 2,0 m` až `> 25 m`)** s živou kružnicí CEP68 i aktualizovaný manuál **`GNSS_Net_Logger_v1.8_Manual_*.pdf`**.

---

### Coordinate Precision Hierarchy / Hierarchie přesnosti souřadnic (v1.8)

| Priority | `coordSource` | Origin / Zdroj | Typical Accuracy / Typická přesnost |
| :-: | :--- | :--- | :--- |
| **100** | `MANUAL` | User pin / DMS paste in DB dialog | Exact user pin (~1–5 m) |
| **85** | `CLF`, `NTM`, `KML`, `GPX`, `GEOJSON`, `IMPORT` | Verified CLF v3/v4, NetMonster `.ntm`, KML/GPX/GeoJSON | Exact mast (~2–15 m) |
| **80** | `RUIAN` | Official Czech ČÚZK RÚIAN `GeocodeSOE` | Building cadastre (~2–10 m) |
| **75** | `OSM_MAST` | OpenStreetMap Overpass physical mast lookup | Physical mast (~5–25 m) |
| **70** | `CELLMAPPER` | CellMapper verified eNodeB / gNodeB tower pins | Tower pin (~10–50 m) |
| **55** | `GEOCODER`, `NOMINATIM` | Android Geocoder / OSM Nominatim (street-only) | Street (~20–150 m) |
| **45** | `BEACONDB` | BeaconDB Wireless Geolocate API | Cell coverage centroid |
| **40** | `OPENCELLID` | OpenCelliD `230.csv.gz` cell dump | Coverage centroid (coarse) |
| **25** | `CELLMAPPER_LOG` | Raw CellMapper UE measurement trail points | UE measurement position |
