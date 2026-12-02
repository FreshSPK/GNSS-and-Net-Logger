# Security Policy

## Supported Versions

| Version | Supported | Notes |
| :--- | :---: | :--- |
| **1.11.x** | ✅ | Current release: AES-256-GCM ZIP v2 backups, SQLCipher recovery hardening, Room v10 |
| **< 1.11** | ❌ | Upgrade to `v1.11` (uses legacy AES-CBC v1 backup format & Room ≤ v9) |

---

## Reporting a Vulnerability

Please report security vulnerabilities **privately** rather than opening a public GitHub issue:

* **Email:** [`kufa@vut.cz`](mailto:kufa@vut.cz) or [`kufa@vutbr.cz`](mailto:kufa@vutbr.cz)
* **Subject prefix:** `[SECURITY] GNSS & Net Logger — <brief summary>`

Please include:
1. App version (`versionName` / `versionCode`) and Android API level / device model.
2. Affected subsystem (e.g., `CryptoVaultManager`, `AppDatabase` / SQLCipher, `AppBackupManager`, `BtsCsvImporter`, `Exporter`, foreground service / permissions).
3. Minimal reproduction steps or proof-of-concept input file (anonymize any personal GNSS coordinates or identifiers before sending).

You can expect an acknowledgement within **7 days** and a coordinated fix or advisory timeline once verified.

---

## Security Scope Notes

* All telemetry, BTS records, and cryptographic keys remain strictly **local to the device** (`android:allowBackup` excludes Room DB, preferences, and encrypted vault prefs).
* Detection verdicts in the **Spoofing** tab are **heuristic RF/GNSS diagnostics**; they are intended for research and field inspection and are not cryptographic proof of adversarial interference.
