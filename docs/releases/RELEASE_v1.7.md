# 📡 GNSS & Net Logger – Release v1.7

**Tag / Version:** `v1.7` (`versionCode = 12`)  
**Release Title:** `GNSS & Net Logger v1.7 – Multi-Sensor & RF Forensics Shield (Gyro/Mag/Step Fusion, NMEA/ADR/Orbital Physics, FSPL Ceiling, Dual-SIM Cross-Check & Cellular DNS Audit)`  
**Author:** Ing. Jan Kufa, Ph.D. — Department of Radio Electronics (UREL), FEKT, Brno University of Technology (VUT Brno)  
**Repository:** [https://github.com/FreshSPK/GNSS-and-Net-Logger](https://github.com/FreshSPK/GNSS-and-Net-Logger)  
**Package:** [`APK/GNSS_Net_Logger_v1.7.apk.zip`](../../APK/GNSS_Net_Logger_v1.7.apk.zip)

---

## 🚀 What's New in Version 1.7 / Co je nového ve verzi 1.7

### 🌐 English

* **Extended Sensor Fusion (Gyroscope, Magnetometer & Step Cadence):**
  * **Gyroscope ΔYaw vs. GNSS Bearing (`gnss_gyro_heading`):** Integrates vertical gyroscope yaw rate over a 4.5 s window and compares turns against GNSS course (`> 28°` / `> 40°`) alongside ambient magnetic flux (`18–95 µT`).
  * **Walking Cadence vs. GNSS Speed (`imu_step_speed`):** Zero-permission step detection (`6 s` window) flagging walking at `> 35 km/h` or frozen GNSS `< 0.5 km/h`.
* **Deep GNSS Signal Forensics:**
  * **Raw NMEA vs. Android Location API (`gnss_nmea_vs_location`):** Compares `$GNGGA` / `$GNRMC` modem sentences against `LocationManager` (`> 35 m` divergence flags OS location hooking).
  * **Carrier Phase ADR, Opposite Doppler, Sky Freeze & C/N₀ Step (`gnss_adr_doppler_freeze`):** Tracks `ADR_STATE_VALID` collapse, inverted Doppler sign vs. elevation (`≥ 3` SVs), `≥ 60 s` frozen sky geometry, and stationary `C/N₀` takeover steps (`≥ +9 dB`).
  * **Multi-Constellation Drop (`gnss_constellation_drop`):** Flags sudden loss of Galileo/GLONASS/BeiDou leaving strong GPS-only signals (`≥ 7` SVs, `> 33 dB-Hz`).
* **RF Propagation Ceiling, Test IDs, Dual-SIM & Cellular DNS Audit:**
  * **FSPL Ceiling, Test IDs, Narrow SDR BW & CQI (`sim*_fspl_and_cqi`):** Checks RSRP vs. free-space path-loss ceiling (`ΔFSPL > +12 dB`), reserved test IDs (`00101`/`999*`, `TAC 0/1`), narrow LTE channels (`1.4/3 MHz`), and poor `CQI` at strong RSRP.
  * **Stationary IMU TA Drop (`sim*_imu_ta_drop`), Dual-SIM Cross-Check (`dual_sim_cross_check`) & Cellular DNS (`net_integrity`):** Detects TA drops while stationary, single-SIM `2G + TA=0`, `> 40 km` BTS divergence, private RFC 1918 cellular DNS, Captive Portal, and `DATA_SUSPENDED`, plus **`GNSS_Net_Logger_v1.7_Manual_*.pdf`**.

---

### 🇨🇿 Česky

* **Pokročilá fúze senzorů (Gyroskop, Magnetometr & Krokoměr):**
  * **Gyroskop ΔYaw vs. kurz GNSS (`gnss_gyro_heading`):** Integruje vertikální úhlovou rychlost gyroskopu (4,5s okno) a porovnává zatáčení s kurzem GNSS (`> 28°` / `> 40°`) spolu s kontrolou magnetického pole (`18–95 µT`).
  * **Detekce chůze vs. rychlost GNSS (`imu_step_speed`):** Počítá kadenci kroků bez zvláštních oprávnění (`6s` okno) a odhaluje chůzi při `> 35 km/h` či zamrzlou polohu `< 0,5 km/h`.
* **Hloubková forenzní analýza GNSS signálu:**
  * **Surové věty NMEA vs. Location API (`gnss_nmea_vs_location`):** Porovnává `$GNGGA` / `$GNRMC` s `LocationManager` (odchylka `> 35 m` značí SW hooking polohy).
  * **Fáze nosné ADR, opačný Doppler, zamrzlé nebe & skok C/N₀ (`gnss_adr_doppler_freeze`):** Hlídá výpadek `ADR_STATE_VALID`, opačné znaménko Dopplera vůči elevaci (`≥ 3` družice), zamrzlou oblohu `≥ 60 s` a skok `C/N₀` v klidu (`≥ +9 dB`).
  * **Úbytek konstelací (`gnss_constellation_drop`):** Hlídá náhlý výpadek Galileo/GLONASS/BeiDou při silném signálu samotného GPS.
* **Fyzika šíření RF, Testovací ID, Dual-SIM & Mobilní DNS:**
  * **Strop FSPL, Test ID, úzký kanál & CQI (`sim*_fspl_and_cqi`):** Ověřuje strop RSRP (`ΔFSPL > +12 dB`), testovací identifikátory (`00101`/`999*`, `TAC 0/1`), úzké LTE kanály (`1,4/3 MHz`) a nízké `CQI` při silném signálu.
  * **Skok TA v klidu (`sim*_imu_ta_drop`), Křížová korelace Dual-SIM (`dual_sim_cross_check`) & Audit DNS (`net_integrity`):** Odhaluje pokles TA v klidu, jednostranné `2G + TA=0`, rozestup BTS `> 40 km`, privátní DNS na mobilních datech i `CAPTIVE_PORTAL`, včetně manuálu **`GNSS_Net_Logger_v1.7_Manual_*.pdf`**.

---

### Anti-Spoofing Matrix Additions / Nové detektory (v1.7)

| Domain / Doména | Check ID | Trigger Condition / Podmínka | Severity / Závažnost |
| :--- | :--- | :--- | :--- |
| **GNSS** | `gnss_constellation_drop` | Multi-GNSS lost; `GPS ≥ 7` (`Ø C/N₀ > 33 dB-Hz`) & `non-GPS == 0` | Critical |
| **GNSS** | `gnss_nmea_vs_location` | Raw `$GNGGA/$GNRMC` vs. `LocationManager` `> 35 m` | Critical |
| **GNSS** | `gnss_adr_doppler_freeze` | Sky frozen `≥ 60 s` (Crit) or `ADR = 0%`, `OppDop ≥ 3`, `ΔC/N₀ ≥ +9 dB` (Warn) | Warning / Critical |
| **GNSS + IMU** | `gnss_gyro_heading` | 4.5 s GNSS vs. Gyro `ΔYaw` (`> 40°` Crit / `> 28°` Warn) or `\|B\| ∉ 18..95 µT` | Warning / Critical |
| **GNSS + IMU** | `imu_step_speed` | Walking (`6 s` steps) with GNSS `> 35 km/h` or `< 0.5 km/h` | Warning |
| **Cell RF** | `sim*_fspl_and_cqi` | Test `PLMN/TAC/eNB` or `ΔFSPL > +12 dB` (Crit); `1.4/3 MHz` BW or `CQI 1–3` (Warn) | Warning / Critical |
| **Cell RF + IMU** | `sim*_imu_ta_drop` | Stationary IMU + sudden TA drop (`TA ≤ 1` isolated = Crit) | Warning / Critical |
| **Dual-SIM RF** | `dual_sim_cross_check` | Single-SIM `2G + TA=0`, BTS distance `> 40 km`, or dual-SIM jamming | Critical |
| **Network** | `net_integrity` | Private cellular DNS (Crit); Captive Portal / `DATA_SUSPENDED` (Warn) | Warning / Critical |
