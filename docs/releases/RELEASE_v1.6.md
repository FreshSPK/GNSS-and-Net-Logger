# 📡 GNSS & Net Logger – Release v1.6

**Tag / Version:** `v1.6` (`versionCode = 11`)  
**Release Title:** `GNSS & Net Logger v1.6 – Spoofing & Jamming Shield, 3-Clock UTC Audit, TA-RSRP Physics, Spoofing Telemetry Logging & PDF Manual`  
**Author:** Ing. Jan Kufa, Ph.D. — Department of Radio Electronics (UREL), FEKT, Brno University of Technology (VUT Brno)  
**Repository:** [https://github.com/FreshSPK/GNSS-and-Net-Logger](https://github.com/FreshSPK/GNSS-and-Net-Logger)  
**Package:** [`APK/GNSS_Net_Logger_v1.6.apk.zip`](../../APK/GNSS_Net_Logger_v1.6.apk.zip)

---

## 🚀 What's New in Version 1.6 / Co je nového ve verzi 1.6

### 🌐 English

* **New "Spoofing" Tab (Anti-Spoofing, Jamming & Security Shield):** Real-time **Threat Risk Index (`0–100%`)** across **GNSS**, **Cell RF**, and **Clock**, bottom-bar warning badge, **Deep Scan**, and timestamped **Incident Log**.
* **3-Clock UTC Audit (`GNSS · Cellular NITZ · Internet NTP`):** Built-in RFC 4330 SNTP UDP:123 client (`time.google.com`, `tik.cesnet.cz`, `pool.ntp.org`, `time.cloudflare.com`) with RTT compensation compared against hardware `GnssClock` UTC, fix time, and NITZ time, plus TCXO oscillator drift and discontinuity tracking.
* **RF Propagation Physics (`TA vs. RSRP` & `BTS Distance`):** Cross-checks Timing Advance against Haversine BTS distance (`ΔTA`), validates RSRP against empirical path-loss (`-72 dBm @ 150 m / 1800 MHz`, `34 dB/decade`), and flags wideband jamming (`RSSI − RSRP > 38 dB` + SINR), 2G downgrades, isolated cells, TAC oscillations, data blackholes, and BTS `PCI/TAC` mismatches.
* **Deep GNSS Anti-Spoofing & Sensor Fusion:** Checks `Location.isMock`, AGC compression vs. C/N₀, uniform C/N₀ (`σ < 2.3 dB-Hz`), elevation inversion, Doppler spread collapse (`σ_v < 45 m/s`), L1-only spoofing (missing L5/E5a), IMU/barometer kinematics (`Δh > 40 m`), teleport jumps (`> 65 m/s`), and GNSS-vs-BTS distance (`> 45 km`).
* **Spoofing Telemetry Logging, Room DB v6 & Exports:** Added toggleable **Spoofing & Jamming Telemetry** (`logSpoofing`) with non-destructive **`MIGRATION_5_6`**, session risk summaries in *History*, and 10 exported security columns across **CSV, GPX 1.1, and GeoJSON**.
* **Demo Attack Simulator & Illustrated PDF Manual:** One-tap Demo scenarios (*GNSS Spoof*, *GNSS Jamming*, *2G IMSI Catcher*, *TA + Power*, *Time Drift*), downloadable 6-page vector PDF manual (`CS/EN`), and Android API 26–36 compatibility hardening.

---

### 🇨🇿 Česky

* **Nová záložka „Podvody“ (Anti-Spoofing, Jamming & Bezpečnostní štít):** Souhrnný **Threat Risk Index (`0–100 %`)** pro **GNSS**, **RF sítě** a **Čas**, varovný štítek ve spodní liště, **Hloubkový sken** a chronologický **Deník incidentů**.
* **Audit přesného času ze 3 zdrojů (`GNSS · NITZ · Internet NTP`):** Vestavěný klient **SNTP v4 (UDP:123)** s kompenzací RTT porovnává `GnssClock` UTC, čas fixu a síťový čas NITZ spolu se sledováním driftu a diskontinuit oscilátoru.
* **RF Fyzika (`Timing Advance vs. RSRP` & `poloha BTS`):** Kontroluje odchylku vzdálenosti `ΔTA`, porovnává RSRP s empirickým útlumem trasy (`-72 dBm @ 150 m / 1800 MHz`, `34 dB/dekáda`) a odhaluje rušení (`RSSI − RSRP > 38 dB`), 2G downgrade, izolované buňky, oscilace TAC i nesoulad `PCI/TAC`.
* **Pokročilý GNSS Anti-Spoofing & fúze senzorů:** Kontroluje `Location.isMock`, kompresi AGC, jednotné C/N₀ (`σ < 2,3 dB-Hz`) a inverzi elevace, kolaps Dopplerova rozptylu, vymizení L5/E5a, kinematiku IMU/barometru (`Δh > 40 m`), skoky polohy (`> 65 m/s`) i kontrolu **GNSS vs. BTS (`> 45 km`)**.
* **Logování spoofingu, Room DB v6 & rozšířené exporty:** Přidána položka `logSpoofing`, bezpečná migrace **`MIGRATION_5_6`**, souhrn rizika v *Historii* a 10 nových sloupců v **CSV, GPX 1.1 a GeoJSON**.
* **Demo Simulátor útoků & Ilustrovaný PDF manuál:** 5 testovacích scénářů v Demo režimu, 6stránkový ilustrovaný PDF manuál (`CS/EN`) a pojistky API pro Android 8–16.

---

### Anti-Spoofing & Jamming Matrix / Přehled detektorů (v1.6)

| Domain / Doména | Detector / Detektor | Trigger Threshold / Prahová podmínka | Severity / Závažnost |
| :--- | :--- | :--- | :--- |
| **GNSS** | Mock Location (`isMock`) | `Location.isMock == true` | Critical |
| **GNSS** | AGC Band Jamming | AGC score `≥ 35%` / `≥ 65%` or alert | Warning / Critical |
| **GNSS** | C/N₀ Uniformity & Elev. Inversion | `Ø > 43.5 dB-Hz` & `σ < 2.3` / `LowEl ≥ HighEl + 2.5 dB-Hz` | Critical / Warning |
| **GNSS** | Orbital Doppler Spread | `≥ 5 sats` & `σ_v < 45 m/s` | Warning |
| **GNSS** | L1-Only Dual-Band Drop | `L5/E5a == 0` when L1 `≥ 8 sats` & `Ø > 32 dB-Hz` | Warning |
| **GNSS** | IMU & Barometer Kinematics | Stationary IMU `≥ 4 s` & GNSS `> 12 km/h` / `Δh > 40 m` / `> 65 m/s` | Critical / Warning |
| **GNSS + BTS** | Spatial Cross-Check | GNSS distance to known serving BTS `> 45 km` | Critical |
| **Time / Čas** | 3-Clock Drift (`GNSS · NITZ · NTP`) | `\|GNSS − NTP\| > 800 ms` / `> 2 000 ms` | Warning / Critical |
| **Time / Čas** | Hardware Oscillator Stability | Discontinuity delta `> 0` or `\|drift\| > 50 000 ns/s` | Warning |
| **Cell RF** | `ΔTA` vs. BTS Haversine | `\|TA_dist − BTS_dist\| > 1 500 m` / `> 3 500 m` | Warning / Critical |
| **Cell RF** | `TA vs. RSRP` Path-Loss Physics | `TA ≤ 1 & RSRP > -55 dBm` or `residual > +28 dB` | Critical / Warning |
| **Cell RF** | Wideband RF Jamming | `RSSI − RSRP > 38 dB` with `SINR < 5 dB` or `RSRQ < -15 dB` | Critical |
| **Cell RF** | IMSI Catcher / Anomalies | 2G downgrade, isolated cell, TAC oscillation, `PCI/TAC` mismatch | Warning / Critical |
