---
name: Forensic False Positive / Threshold Report
about: Report an inaccurate Spoofing, Jamming, Clock, or IMSI Catcher alert
title: "[False Positive]: "
labels: forensics, false-positive
---

## Alert Details
* **Check ID:** (e.g., `sim1_ta_vs_bts`, `sim1_power_vs_ta`, `time_triple_sync`, `gnss_adr_doppler_freeze`, `sim1_unknown_cell`)
* **Reported Severity:** `INFO` / `WARNING` / `CRITICAL`
* **Environment Profile:** `AUTO` / `CITY` / `RURAL` / `HIGHWAY` / `TRAIN` / `INDOOR`
* **App Version & Device:** (e.g., `v1.11`, Android 15, chipset/device)

## Scenario & Measured Values
* **Movement state:** Stationary / Walking / Driving / Rail / Indoor
* **Measured output from Check Detail dialog:** (paste the full *Measured Values* string)
* **BTS source (`coordSource`) & TA step (`1×`/`2×`):** (if cellular check)

## Exported Context
If possible, share a **1–5 row anonymized** slice of the session CSV or Incident JSON export (strip exact home coordinates if private).
