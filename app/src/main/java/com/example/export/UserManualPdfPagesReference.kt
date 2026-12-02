package com.example.export

import android.graphics.Color
import com.example.export.ManualPdfStyle.AMBER
import com.example.export.ManualPdfStyle.AMBER_BG
import com.example.export.ManualPdfStyle.BODY_TOP_Y
import com.example.export.ManualPdfStyle.CRIMSON
import com.example.export.ManualPdfStyle.CRIMSON_BG
import com.example.export.ManualPdfStyle.CYAN
import com.example.export.ManualPdfStyle.CYAN_BG
import com.example.export.ManualPdfStyle.DARK_NAVY
import com.example.export.ManualPdfStyle.EMERALD
import com.example.export.ManualPdfStyle.LIGHT_BG
import com.example.export.ManualPdfStyle.PAGE_HEIGHT
import com.example.export.ManualPdfStyle.PAGE_WIDTH
import com.example.export.ManualPdfStyle.PURPLE
import com.example.export.ManualPdfStyle.SLATE
import com.example.export.ManualPdfStyle.VUT_RED
import com.example.export.ManualPdfStyle.drawCalloutCard
import com.example.export.ManualPdfStyle.drawKeyValueRowBox
import com.example.export.ManualPdfStyle.drawPageFooter
import com.example.export.ManualPdfStyle.drawParagraph
import com.example.export.ManualPdfStyle.drawRunningHeader
import com.example.export.ManualPdfStyle.drawSectionHeading
import com.example.export.ManualPdfStyle.drawTable
import com.example.export.ManualPdfStyle.drawTwoColumnCards
import com.example.export.ManualPdfStyle.withAlpha

internal object UserManualPdfPagesReference {

    fun drawPages20To27(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        drawPage20Master31ChecksTable(sink, isCs, totalPages)
        drawPage21AlertResponseAndFalsePositives(sink, isCs, totalPages)
        drawPage22NotEvaluatedMatrix(sink, isCs, totalPages)
        drawPage23HistoryAnalyticsAndVerdicts(sink, isCs, totalPages)
        drawPage24PersistenceVaultAndExports(sink, isCs, totalPages)
        drawPage25SettingsAndDemoScenarios(sink, isCs, totalPages)
        drawPage26LegendsFaqAndNetworkPrivacy(sink, isCs, totalPages)
        drawPage27VersionHistoryLimitationsAndCredits(sink, isCs, totalPages)
    }

    /**
     * Entry point for Page 2 of the standalone 2-page Quick Guide PDF (M17).
     */
    fun drawQuickGuidePage2(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalQuickPages: Int
    ) {
        sink.drawPage(2, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "RYCHLÁ PŘÍRUČKA • PROČ CHYBÍ KONTROLA (NOT_EVALUATED), LEGENDY & KONTAKTY"
                else "QUICK GUIDE • NOT_EVALUATED REASONS, LEGENDS & CREDITS"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Kdy kontrola hlásí NOT_EVALUATED & jak poznat planý poplach"
                else "When Checks Report NOT_EVALUATED & Common False Positives",
                AMBER
            )

            val qHeaders = if (isCs) listOf("Kontrola / Skupina", "Proč bývá NOT_EVALUATED nebo spouští planý poplach")
            else listOf("Check / Group", "Why It Reports NOT_EVALUATED or Triggers False Positives")
            val qRows = if (isCs) listOf(
                listOf("TA (sim*_ta_vs_bts / power)", "Modem hlásí TA jen při aktivním datovém spojení (RRC Connected) — na pohotovostní 2. SIM v DSDS téměř vždy chybí."),
                listOf("AGC / ADR / Doppler", "Vyžaduje podporu Raw GnssMeasurements v hardwaru (ověřte v záložce GNSS). AGC chce ≥ 60 čistých vzorků; ADR chce vypnutý duty-cycling."),
                listOf("BTS kontroly & Naučená mapa", "BTS testy potřebují importovanou DB s přesnými stožáry; naučená mapa Geohash vyžaduje pozorování z ≥ 5 různých dnů."),
                listOf("Čas UTC / Ping / BT Ref", "SNTP či Ping mohou být vypnuté v Nastavení nebo bez dat; externí BT ref vyžaduje spárovaný BT NMEA přijímač."),
                listOf("Typické falešné poplachy", "Vlak (zapněte profil VLAK ručně!), tunely, garáže, pokovené vyhřívané čelní sklo auta a hrubý centroid OpenCelliD.")
            ) else listOf(
                listOf("TA (sim*_ta_vs_bts / power)", "Modem exposes TA only when RRC Connected — almost always missing on the DSDS standby SIM."),
                listOf("AGC / ADR / Doppler", "Requires hardware Raw GnssMeasurements support (check GNSS tab). AGC needs ≥ 60 clean samples; ADR needs duty-cycling OFF."),
                listOf("BTS Checks & Learned Map", "BTS checks need an imported DB with exact masts; Learned Cell Map activates only after ≥ 5 distinct days."),
                listOf("UTC / Ping / BT Ref", "SNTP or Ping may be disabled in Settings or offline; BT Ref needs a paired Bluetooth SPP NMEA receiver."),
                listOf("Common False Positives", "Trains (select TRAIN profile manually!), tunnels, parking garages, metallized windshields, and coarse OpenCelliD centroids.")
            )
            y = drawTable(c, y, qHeaders, qRows, listOf(0.28f, 0.72f), AMBER, fontSize = 7.05f, cellPadV = 2.7f) + 8f

            y = drawSectionHeading(
                c, y,
                if (isCs) "Kompletní legenda mapy, SkyPlotu & Offline map"
                else "Complete Map, SkyPlot & Offline Map Legends",
                EMERALD
            )

            val lHeaders = if (isCs) listOf("Prvek", "Barevné prahy & symboly") else listOf("Element", "Color Tiers & Symbols")
            val lRows = if (isCs) listOf(
                listOf("RSRP & 50m mřížka", "Zelená ≥ −80 dBm • Limetková −80..−90 • Oranžová −90..−105 • Červená < −105 dBm."),
                listOf("Rychlost / Satelity", "Rychlost: <10 modrá, 10–50 azur., 50–90 zel., >90 červ.  |  Satelity: <5 červ., 5–20 oranž., 21–30 žlutá, 31–50 zel., >50 fial."),
                listOf("PDOP / Přesnost", "PDOP: <0,7 zel., 0,7–1,5 žl., 1,5–2,5 oranž., 2,5–3,5 fial., >3,5 červ.  |  Přesnost: ≤2m, 2–5m, 5–12m, 12–25m, >25m."),
                listOf("BTS & SkyPlot", "TM fial. (23001) • O2 modrá (23002) • VF červ. (23003) | SkyPlot: ● fix, ○ viditelný, ◎ L5/E5a/B2a."),
                listOf("Offline mapy", "Prohlížené dlaždice OSM se cachují do limitu; celé regiony importujte přes .mbtiles/.sqlite. © přispěvatelé OSM (ODbL).")
            ) else listOf(
                listOf("RSRP & 50m Grid", "Green ≥ −80 dBm • Lime −80..−90 • Amber −90..−105 • Red < −105 dBm."),
                listOf("Speed / Satellites", "Speed: <10 Blue, 10–50 Cyan, 50–90 Green, >90 Red  |  Sats: <5 Red, 5–20 Amber, 21–30 Yellow, 31–50 Green, >50 Violet."),
                listOf("PDOP / Accuracy", "PDOP: <0.7 Grn, 0.7–1.5 Yel, 1.5–2.5 Org, 2.5–3.5 Purp, >3.5 Red  |  Acc: ≤2m, 2–5m, 5–12m, 12–25m, >25m."),
                listOf("BTS & SkyPlot", "TM Magenta (23001) • O2 Blue (23002) • VF Red (23003) | SkyPlot: ● Used, ○ Visible, ◎ L5/E5a/B2a."),
                listOf("Offline Maps", "Viewed OSM tiles cache up to cap; import full regions via .mbtiles/.sqlite archives. © OpenStreetMap contributors (ODbL).")
            )
            y = drawTable(c, y, lHeaders, lRows, listOf(0.24f, 0.76f), EMERALD, fontSize = 7.05f, cellPadV = 2.7f) + 8f

            y = drawTwoColumnCards(
                c, y,
                if (isCs) "Právní upozornění & Trezor v1.11" else "Legal Notice & Vault v1.11",
                if (isCs) {
                    "• Rušení GNSS i mobilních sítí je v ČR trestné; aplikace útoky pouze simuluje v Demo režimu.\n" +
                    "• Zálohy ZIP (v2 AES-GCM, heslo ≥ 8 znaků) obsahují i při zapnutém SQLCipher přenositelnou SQLite kopii pro obnovu na jiném telefonu."
                } else {
                    "• RF jamming/spoofing is illegal; Demo Mode simulates scenarios safely in-memory only.\n" +
                    "• Password-protected ZIP backups (v2 AES-GCM, ≥ 8 chars) embed a portable SQLite copy even when SQLCipher DB encryption is active."
                },
                CRIMSON,
                if (isCs) "Síťová komunikace (100% transparentní)" else "Network Endpoints Disclosure",
                if (isCs) {
                    "• Mapa: tile.openstreetmap.org (vypínatelné).\n" +
                    "• SNTP (60 s): tik/tak.cesnet.cz, cloudflare, cz.pool.ntp.org.\n" +
                    "• Ping (10 s): TCP :53 na 8.8.8.8 (změnitelné/vypínatelné).\n" +
                    "• BTS lookup (výchozí VYP): ČÚZK RÚIAN, Overpass, BeaconDB."
                } else {
                    "• Map: tile.openstreetmap.org (toggleable).\n" +
                    "• SNTP (60s): tik/tak.cesnet.cz, cloudflare, cz.pool.ntp.org.\n" +
                    "• Ping (10s): TCP :53 to 8.8.8.8 (configurable/toggleable).\n" +
                    "• BTS lookup (OFF by default): RÚIAN, Overpass, BeaconDB."
                },
                CYAN
            ) + 8f

            drawCalloutCard(
                c, y,
                if (isCs) "GNSS & Net Logger v1.11 • Kompletní 27stránkový manuál & Autor"
                else "GNSS & Net Logger v1.11 • Full 27-Page Manual & Author",
                if (isCs) {
                    "Podrobná fyzika všech 31 detektorů, rovnice (1)–(26) a plná tabulka diagnostiky jsou v kompletním 27stránkovém PDF manuálu v dialogu O aplikaci.\n" +
                    "Autor: Ing. Jan Kufa, Ph.D. (ÚREL FEKT VUT v Brně) • kufa@vut.cz • github.com/FreshSPK/GNSS-and-Net-Logger"
                } else {
                    "Full physics of all 31 detectors, equations (1)–(26), and complete diagnostic tables are available in the 27-page PDF handbook via About.\n" +
                    "Author: Ing. Jan Kufa, Ph.D. (UREL FEKT VUT Brno) • kufa@vut.cz • github.com/FreshSPK/GNSS-and-Net-Logger"
                },
                DARK_NAVY, VUT_RED, titleColor = Color.WHITE, bodyColor = Color.parseColor("#E2E8F0"),
                titleSize = 8.6f, bodySize = 7.6f
            )

            drawPageFooter(c, 2, totalQuickPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 20: Master Reference Table — All 31 Security Checks
    // =========================================================================
    private fun drawPage20Master31ChecksTable(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(20, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 6.8 • SOUHRNNÁ TABULKA VŠECH 31 FORENZNÍCH KONTROL"
                else "CHAPTER 6.8 • MASTER REFERENCE TABLE: ALL 31 FORENSIC CHECKS"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Kompletní katalog 31 kontrol (SecurityCheckCatalog.ALL)"
                else "Complete Catalog of All 31 Security Checks (SecurityCheckCatalog.ALL)",
                DARK_NAVY
            )

            val headers = if (isCs) listOf("ID kontroly", "Kategorie", "Dopad W/C", "Klíčový spouštěcí práh / Vstupní HAL")
            else listOf("Check ID", "Category", "Impact W/C", "Core Trigger Threshold / Required HAL Input")

            val rows = if (isCs) listOf(
                listOf("gnss_mock", "GNSS_SPOOF", "— / 85", "Location.isMock == true (Location HAL)"),
                listOf("gnss_agc_jam", "GNSS_JAM", "35 / 80", "(B_EMA − AGC)·5 ≥ 35 % / ≥ 65 % (≥ 60 vzorků Raw AGC)"),
                listOf("gnss_cn0_profile", "GNSS_SPOOF", "35 / 70", "avg>43.5 & σ<2.3 (N≥6, El≥30°) | LowEl ≥ HighEl+5 & >38 dB-Hz"),
                listOf("gnss_doppler", "GNSS_SPOOF", "45 / —", "σ(pseudorangeRate) < 45 m/s (≥ 5 sat., unc < 10 m/s)"),
                listOf("gnss_dual_band", "GNSS_SPOOF", "40 / —", "L5/E5a bylo dříve, pak L5 = 0 po ≥ 10 s (≥ 8 L1 > 32 dB-Hz)"),
                listOf("gnss_imu_kinematics", "GNSS_SPOOF", "35 / 65", "Bezp. klid ≥10s & v>20 | 1 skok=35, ≥2/120s=65 | Δh_baro > 40 m"),
                listOf("gnss_vs_bts_geo", "GNSS_SPOOF", "0* / 75", "Přesný CI/MOCN stožár > 45 km (*INFO 1 SIM; CRIT obě SIM)"),
                listOf("gnss_constellation_drop", "GNSS_SPOOF", "— / 65", "Po multi-GNSS zmizí ne-GPS po ≥ 10 s při ≥ 7 GPS (> 33 dB-Hz)"),
                listOf("gnss_nmea_vs_location", "GNSS_SPOOF", "— / 75", "|NMEA−Location| > max(35, 3·hAcc)·mult po ≥ 3 epochy (±150 ms)"),
                listOf("gnss_adr_doppler_freeze", "GNSS_SPOOF", "35–40 / 70", "Zamrzlé nebe ≥ 60s (<0.05°) | OppDop≥3 | Skok C/N0 | ADR=0% ≥ 15s"),
                listOf("gnss_gyro_heading", "GNSS_SPOOF", "25–35 / 65", "|ΔCourse−ΔYaw_gyro| > 28°/40° (>14 km/h) | |B| ∉ [18, 95] µT"),
                listOf("imu_step_speed", "GNSS_SPOOF", "35 / —", "Chůze & GNSS > 35 km/h | ≥ 8 kroků/6s & GNSS < 0.5 km/h"),
                listOf("gnss_external_ref", "GNSS_SPOOF", "40 / 85", "ΔPos BT > max(30, 3·hAcc) (≥3 ep.) | |ΔUTC| > 1.5s (1=INFO, 3=40)"),
                listOf("time_triple_sync", "TIME", "20 / 70", "|GNSS−NTP| > 2/5s | |GNSS−OS| > 2.5/6s | |OS−NTP| > 3.5/8s | spread>500ms INFO"),
                listOf("gnss_hw_clock", "TIME", "25 / —", "In-fix GnssClock diskontinuita ≥ 2 | |drift| > 50 000 ns/s"),
                listOf("sim1_ta_vs_bts", "CELL_SPOOF", "25–35 / 65", "Přesná BTS: |TA−BTS| > 1.5/3.5 km·taMult (centroid 4.5 km)"),
                listOf("sim1_power_vs_ta", "CELL_SPOOF", "35 / 65", "RSRP > FSPL_max + margin (≥ 5 s) | Near-field TA≤1 & >−55 dBm"),
                listOf("sim1_rf_jamming", "CELL_JAM", "30 / 70", "(RSSI−RSRP) > 10log10(12·N_RB)+9 dB & SINR < 0 dB (≥ 5 s)"),
                listOf("sim1_imsi_catcher", "CELL_SPOOF", "45 / 85", "IMSI skóre ≥ 2/4 | čerstvá DB (<12m) +1 | TAC Δ≥3 | Ping (je-li ZAP)"),
                listOf("sim1_unknown_cell", "CELL_SPOOF", "40 / 75", "F1 Geohash (≥5 dnů): neznámé CI (40) nebo konflikt PCI/TAC (40/75)"),
                listOf("sim1_fspl_and_cqi", "CELL_SPOOF", "35 / 65–75", "Test PLMN/TAC/eNB (75) | FSPL přesný (65) | BW≤3 MHz / CQI≤3 (35)"),
                listOf("sim1_imu_ta_drop", "CELL_SPOOF", "35 / 55", "IMU bezp. klid & skok TA dolů → ≤ 1 na izolované buňce (55)"),
                listOf("sim2_ta_vs_bts", "CELL_SPOOF", "25–35 / 65", "Stejná fyzikální kontrola TA vs. BTS nezávisle pro slot SIM 2"),
                listOf("sim2_power_vs_ta", "CELL_SPOOF", "35 / 65", "Stejná kontrola výkonu RSRP vs. TA & FSPL stropu pro SIM 2"),
                listOf("sim2_rf_jamming", "CELL_JAM", "30 / 70", "Stejná šířkopásmová kontrola RSSI−RSRP & SINR pro SIM 2"),
                listOf("sim2_imsi_catcher", "CELL_SPOOF", "45 / 85", "Nezávislé IMSI Catcher skóre pro pohotovostní / aktivní SIM 2"),
                listOf("sim2_unknown_cell", "CELL_SPOOF", "40 / 75", "Nezávislá Geohash kontrola neznámých/konfliktních buněk SIM 2"),
                listOf("sim2_fspl_and_cqi", "CELL_SPOOF", "35 / 65–75", "Nezávislá kontrola FSPL stropu, testovacích ID a CQI pro SIM 2"),
                listOf("sim2_imu_ta_drop", "CELL_SPOOF", "35 / 55", "Nezávislá kontrola skokového poklesu TA v klidu pro SIM 2"),
                listOf("dual_sim_cross_check", "CELL_SPOOF", "45 / —", "Cílený útok 1 SIM | ΔBTS > 40 km | Obě SIM SINR < −1 dB (≥ 10 s)"),
                listOf("net_integrity", "INTEGRITY", "35 / —", "Privátní DNS bez internetu | Captive | DATA_SUSPENDED | VPN (INFO)")
            ) else listOf(
                listOf("gnss_mock", "GNSS_SPOOF", "— / 85", "Location.isMock == true (Location HAL)"),
                listOf("gnss_agc_jam", "GNSS_JAM", "35 / 80", "(B_EMA − AGC)·5 ≥ 35% / ≥ 65% (≥ 60 Raw AGC samples)"),
                listOf("gnss_cn0_profile", "GNSS_SPOOF", "35 / 70", "avg>43.5 & σ<2.3 (N≥6, El≥30°) | LowEl ≥ HighEl+5 & >38 dB-Hz"),
                listOf("gnss_doppler", "GNSS_SPOOF", "45 / —", "σ(pseudorangeRate) < 45 m/s (≥ 5 SVs, unc < 10 m/s)"),
                listOf("gnss_dual_band", "GNSS_SPOOF", "40 / —", "Dual-band previously seen, then L5 = 0 for ≥ 10s (≥ 8 L1 > 32)"),
                listOf("gnss_imu_kinematics", "GNSS_SPOOF", "35 / 65", "Sec. rest ≥10s & v>20 | 1 jump=35, ≥2/120s=65 | Δh_baro > 40 m"),
                listOf("gnss_vs_bts_geo", "GNSS_SPOOF", "0* / 75", "Exact CI/MOCN tower > 45 km (*INFO single SIM; CRIT both SIMs)"),
                listOf("gnss_constellation_drop", "GNSS_SPOOF", "— / 65", "Multi-GNSS previously seen, non-GPS = 0 for ≥ 10s (≥ 7 GPS > 33)"),
                listOf("gnss_nmea_vs_location", "GNSS_SPOOF", "— / 75", "|NMEA−Location| > max(35, 3·hAcc)·mult for ≥ 3 epochs (±150 ms)"),
                listOf("gnss_adr_doppler_freeze", "GNSS_SPOOF", "35–40 / 70", "Sky Freeze ≥ 60s (<0.05°) | OppDop≥3 | C/N0 Step | ADR=0% ≥ 15s"),
                listOf("gnss_gyro_heading", "GNSS_SPOOF", "25–35 / 65", "|ΔCourse−ΔYaw_gyro| > 28°/40° (>14 km/h) | |B| ∉ [18, 95] µT"),
                listOf("imu_step_speed", "GNSS_SPOOF", "35 / —", "Walking & GNSS > 35 km/h | ≥ 8 steps/6s & GNSS < 0.5 km/h"),
                listOf("gnss_external_ref", "GNSS_SPOOF", "40 / 85", "ΔPos BT > max(30, 3·hAcc) (≥3 ep.) | |ΔUTC| > 1.5s (1=INFO, 3=40)"),
                listOf("time_triple_sync", "TIME", "20 / 70", "|GNSS−NTP| > 2/5s | |GNSS−OS| > 2.5/6s | |OS−NTP| > 3.5/8s | spread>500ms INFO"),
                listOf("gnss_hw_clock", "TIME", "25 / —", "In-fix GnssClock discontinuity ≥ +2 | |drift| > 50,000 ns/s"),
                listOf("sim1_ta_vs_bts", "CELL_SPOOF", "25–35 / 65", "Exact BTS: |TA−BTS| > 1.5/3.5 km·taMult (coarse 4.5 km)"),
                listOf("sim1_power_vs_ta", "CELL_SPOOF", "35 / 65", "RSRP > FSPL_max + margin (≥ 5s) | Near-field TA≤1 & >−55 dBm"),
                listOf("sim1_rf_jamming", "CELL_JAM", "30 / 70", "(RSSI−RSRP) > 10log10(12·N_RB)+9 dB & SINR < 0 dB (≥ 5s)"),
                listOf("sim1_imsi_catcher", "CELL_SPOOF", "45 / 85", "IMSI score ≥ 2/4 | fresh DB (<12m) +1 | TAC Δ≥3 | Ping (if enabled)"),
                listOf("sim1_unknown_cell", "CELL_SPOOF", "40 / 75", "F1 Geohash (≥5 days): unseen CI (40) or PCI/TAC conflict (40/75)"),
                listOf("sim1_fspl_and_cqi", "CELL_SPOOF", "35 / 65–75", "Test PLMN/TAC/eNB (75) | Exact FSPL (65) | BW≤3 MHz / CQI≤3 (35)"),
                listOf("sim1_imu_ta_drop", "CELL_SPOOF", "35 / 55", "Sec. IMU rest & sudden TA drop ≤ 1 on isolated cell (55)"),
                listOf("sim2_ta_vs_bts", "CELL_SPOOF", "25–35 / 65", "Independent TA vs. BTS distance verification for SIM slot 2"),
                listOf("sim2_power_vs_ta", "CELL_SPOOF", "35 / 65", "Independent RSRP vs. TA & FSPL ceiling check for SIM slot 2"),
                listOf("sim2_rf_jamming", "CELL_JAM", "30 / 70", "Independent wideband RSSI−RSRP & SINR jamming check for SIM 2"),
                listOf("sim2_imsi_catcher", "CELL_SPOOF", "45 / 85", "Independent IMSI Catcher scoring model for SIM slot 2"),
                listOf("sim2_unknown_cell", "CELL_SPOOF", "40 / 75", "Independent Geohash unseen/conflicting cell check for SIM slot 2"),
                listOf("sim2_fspl_and_cqi", "CELL_SPOOF", "35 / 65–75", "Independent FSPL ceiling, test ID & CQI audit for SIM slot 2"),
                listOf("sim2_imu_ta_drop", "CELL_SPOOF", "35 / 55", "Independent stationary TA drop anomaly check for SIM slot 2"),
                listOf("dual_sim_cross_check", "CELL_SPOOF", "45 / —", "Single-SIM targeted attack | ΔBTS > 40 km | Dual-SIM SINR < −1 dB (10s)"),
                listOf("net_integrity", "INTEGRITY", "35 / —", "Private DNS lacking internet | Captive | DATA_SUSPENDED | VPN (INFO)")
            )
            drawTable(c, y, headers, rows, listOf(0.24f, 0.13f, 0.11f, 0.52f), DARK_NAVY, fontSize = 6.45f, cellPadV = 1.6f)

            drawPageFooter(c, 20, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 21: 6.9 Responding to CRITICAL Alerts (M13) & Typical False Positives
    // =========================================================================
    private fun drawPage21AlertResponseAndFalsePositives(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(21, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 6.9 • CO DĚLAT PŘI ALARMU CRITICAL & PLANÉ POPLACHY"
                else "CHAPTER 6.9 • RESPONDING TO ALERTS & COMMON FALSE POSITIVES"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Postup při červeném poplachu CRITICAL (M13)"
                else "Recommended Protocol When a CRITICAL Alert Triggers (M13)",
                CRIMSON
            )

            val steps = if (isCs) listOf(
                "1. Nepanikařit — alarm je fyzikální heuristika, nikoli důkaz" to
                    "Detektory hledají odchylky od idealizovaných modelů šíření a pohybu. Jediný izolovaný poplach při složitém odrazu signálu ještě neznamená cílený útok.",
                "2. Zkontrolovat souběh kontrol napříč skupinami (GNSS + RF + Čas)" to
                    "Otevřete záložku Podvody a podívejte se, kolik nezávislých bloků hlásí zároveň. Reálný spoofing nebo IMSI Catcher téměř vždy zasáhne více fyzikálních rovin najednou.",
                "3. Porovnat s druhou SIM kartou a případně s druhým telefonem" to
                    "Při podezření na GNSS spoofing porovnejte druhý přijímač (nebo externí BT GNSS); u mobilní sítě sledujte, zda druhá SIM zůstala normálně v 4G/5G.",
                "4. Okamžitě vložit značku (+ Značka) s popisem okolního prostředí" to
                    "Poznamenejte si např. „Nadjezd“, „Garaz“, „Vlak“ nebo „U vysílače“ — při pozdější analýze v Historii ihned oddělíte prostředí od anomálie.",
                "5. U podezření na falešnou BTS na chvíli přepnout Režim Letadlo" to
                    "Zapněte Režim Letadlo na ~10 sekund a vypněte jej: modem tím zahodí dočasnou registraci a ukáže, zda se telefon přihlásí zpět na běžnou 4G/5G buňku operátora.",
                "6. Po ukončení relace označit incident v Historii verdiktem" to
                    "Otevřete Historie → Incidenty a označte výstrahu jako Skutečný útok / Falešný poplach / Nevím (zpřesní statistiku FP% v Nastavení).",
                "7. Pro forenzní archivaci exportovat incidenty i kompletní surová data" to
                    "V Historii exportujte incidenty (CSV / GeoJSON) spolu se záznamem relace (CSV) a surovým RINEX 3.03 (.obs) / Raw GNSS (.txt)."
            ) else listOf(
                "1. Stay Calm — Alerts Are Heuristics, Not Standalone Proof" to
                    "Checks flag departures from physical propagation and motion invariants. One isolated trigger in complex multipath environments rarely proves a malicious attack.",
                "2. Inspect Cross-Domain Agreement (GNSS + Cellular RF + Time)" to
                    "Open the Spoofing tab and count how many independent detectors fire together. Real SDR spoofing or an active Stingray breaks multiple physical invariants simultaneously.",
                "3. Cross-Check With SIM 2 or a Second Handset" to
                    "For suspected GNSS spoofing compare a second phone or Bluetooth GNSS; for cellular alerts check whether SIM 2 remains attached normally on 4G/5G.",
                "4. Tag Terrain Immediately via + Mark" to
                    "Attach a contextual note ('Tunnel', 'Garage', 'Rail yard') so later review in History immediately distinguishes benign environmental effects.",
                "5. Toggle Airplane Mode (~10 s) on Rogue BTS Alerts" to
                    "A brief Airplane toggle forces full cell reselection and reveals whether the modem re-camps onto legitimate 4G/5G or stays trapped on a suspicious 2G cell.",
                "6. Assign Incident Verdicts in History After Logging" to
                    "Tag each stored security_incident as True Positive / False Positive / Uncertain so per-check FP% diagnostics in Settings stay accurate.",
                "7. Archive Evidence Using Lossless Multi-Format Exports" to
                    "Export Security Incidents (CSV / GeoJSON) alongside full session Telemetry CSV and Raw GNSS (.txt) / RINEX 3.03 (.obs)."
            )
            for ((k, v) in steps) {
                y = drawKeyValueRowBox(c, y, k, v, LIGHT_BG, CRIMSON, 7.85f, 7.05f) + 3.2f
            }

            y += 3f
            y = drawCalloutCard(
                c, y,
                if (isCs) "Typické zdroje planých poplachů & Právní upozornění" else "Common Environmental False Positives & Legal Notice",
                if (isCs) {
                    "• Plané poplachy: Vlak (zapněte ručně profil VLAK!), dlouhé tunely, podzemní garáže, pokovené/vyhřívané čelní sklo automobilu (útlum L5 a skokové odrazy C/N0) a neověřené hrubé centroidy OpenCelliD.\n" +
                    "• Právní upozornění: Rušení GNSS i mobilních sítí je v ČR trestné, aplikace útoky jen simuluje v Demo režimu."
                } else {
                    "• Benign Triggers: Rail travel (select TRAIN profile manually!), tunnels, parking garages, metallized/heated windshields (L5 attenuation + C/N0 scatter), and unverified OpenCelliD centroids.\n" +
                    "• Legal Notice: Jamming or spoofing GNSS and cellular networks is illegal; the app only simulates attacks safely in Demo Mode."
                },
                AMBER_BG.withAlpha(110), AMBER, titleSize = 8.15f, bodySize = 7.25f
            )

            drawPageFooter(c, 21, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 22: 6.10 Diagnostic Matrix — When Checks Cannot Run (NOT_EVALUATED, M14)
    // =========================================================================
    private fun drawPage22NotEvaluatedMatrix(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(22, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 6.10 • KDY KONTROLA NEMŮŽE FUNGOVAT (NOT_EVALUATED)"
                else "CHAPTER 6.10 • DIAGNOSTIC MATRIX: WHEN CHECKS ARE NOT_EVALUATED"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Požadavky jednotlivých kontrol & důvody stavu NOT_EVALUATED (M14)"
                else "Per-Check Hardware/DB Prerequisites & NOT_EVALUATED Causes (M14)",
                PURPLE
            )

            y = drawParagraph(
                c, y,
                if (isCs) {
                    "Stav NOT_EVALUATED neznamená chybu aplikace — kontrola pouze nemá v danou sekundu platný hardwarový vstup (nebo je vypnutá v Nastavení) a přispívá do Risk Indexu 0 %. Zda váš telefon podporuje Raw GNSS, AGC či ADR, ověříte přímo na záložce Satelity (GNSS) v horní diagnostické kartě surových měření."
                } else {
                    "NOT_EVALUATED is not a fault — it simply means the required hardware HAL input, DB mast, or network feed is unavailable right now (or toggled OFF in Settings) and contributes 0% risk. Verify whether your handset exposes Raw GNSS, AGC, and ADR directly on the GNSS Satellites tab status card."
                },
                fontSize = 7.9f
            ) + 6f

            val neHeaders = if (isCs) listOf("Kontrola / Skupina", "Nutný vstup", "Nejčastější příčina NOT_EVALUATED")
            else listOf("Check / Group", "Required Input", "Primary Reason for NOT_EVALUATED")
            val neRows = if (isCs) listOf(
                listOf("sim*_ta_vs_bts\nsim*_power_vs_ta", "Timing Advance (TA)\n+ BTS DB", "Modem hlásí TA jen v připojeném stavu (RRC Connected); u pohotovostní SIM v DSDS TA téměř vždy chybí. Navíc vyžaduje BTS DB."),
                listOf("gnss_agc_jam", "Raw GnssMeasurements\ns AGC + ≥ 60 vzorků", "Starší čip/ROM neposkytuje agcLevelDb, nebo probíhá zahřívací fáze prvních 60 čistých epoch (C/N0 ≥ 35 dB-Hz)."),
                listOf("gnss_adr_doppler_freeze\ngnss_doppler", "Raw GnssMeasurements\n(ADR / ρ̇)", "Chybí Raw GNSS HAL v systému; ADR navíc vyžaduje v Možnostech pro vývojáře zapnout „Vynutit úplná měření GNSS“ (vypne duty cycling)."),
                listOf("gnss_dual_band", "L5 / E5a / B2a čip", "Telefon musí mít dvoupásmový GNSS přijímač a během relace již někdy dříve zachytit L5 signál."),
                listOf("gnss_cn0_profile\ngnss_nmea_vs_location", "≥ 6 sat. (ΔEl ≥ 30°)\nNMEA \$GGA/\$RMC", "V místnosti je málo družic nebo chybí přímý NMEA stream z modemu (některé ROM ho blokují)."),
                listOf("gnss_vs_bts_geo", "Přesný stožár v DB\n(RÚIAN/OSM/CLF/MAN)", "Prázdná DB BTS nebo pouze hrubý centroid (OpenCelliD/BeaconDB se do testu horizontu nepočítá)."),
                listOf("sim*_unknown_cell", "Naučená mapa buněk\n(cell_observations)", "V 9 okolních polích Geohash (~3,6×1,8 km) zatím nejsou data z ≥ 5 různých dnů; na 2G se učí jen pasivně po odjezdu."),
                listOf("gnss_imu_kinematics\ngnss_gyro_heading\nimu_step_speed", "Akcelerometr, Gyro,\nBaro, Krokoměr", "Chybějící senzor (např. levný telefon bez barometru/gyroskopu) nebo zvolený profil VLAK (úmyslně vypíná IMU test pohybu)."),
                listOf("gnss_external_ref", "Bluetooth SPP NMEA", "Externí BT GNSS přijímač je v Nastavení vypnutý nebo momentálně není připojen."),
                listOf("time_triple_sync", "SNTP UDP:123 +\nGNSS UTC + AutoTime", "Vypnutý SNTP v Nastavení, režim offline bez internetu, stáří fixu GNSS > 3 s nebo vypnuté „Automatické datum a čas“ v Androidu."),
                listOf("net_integrity & Ping", "Mobilní data +\nPing TCP:53", "Ping vypnutý v Nastavení / Položkách, aktivní Wi-Fi místo mobilních dat nebo vypnutý datový přenos."),
                listOf("dual_sim_cross_check", "2 aktivní SIM (DSDS)", "V telefonu je vložena jen jedna SIM karta nebo je druhá SIM bez registrované obsluhující buňky.")
            ) else listOf(
                listOf("sim*_ta_vs_bts\nsim*_power_vs_ta", "Timing Advance (TA)\n+ BTS DB", "Modem only populates TA when RRC Connected; almost always absent on DSDS standby SIM. Also needs imported BTS DB."),
                listOf("gnss_agc_jam", "Raw GnssMeasurements\nAGC + ≥ 60 samples", "Chipset/ROM does not expose agcLevelDb, or initial 60-sample clear-sky baseline warm-up is still running."),
                listOf("gnss_adr_doppler_freeze\ngnss_doppler", "Raw GnssMeasurements\n(ADR / ρ̇)", "Hardware lacks Raw GNSS HAL; continuous carrier ADR also requires Android Developer Option 'Force full GNSS measurements'."),
                listOf("gnss_dual_band", "L5 / E5a / B2a radio", "Device lacks dual-band GNSS hardware or has not yet locked L5/E5a earlier in the session."),
                listOf("gnss_cn0_profile\ngnss_nmea_vs_location", "≥ 6 SVs (ΔEl ≥ 30°)\nNMEA \$GGA/\$RMC", "Deep indoor sky blockage or modem suppresses NMEA listener output on vendor ROM."),
                listOf("gnss_vs_bts_geo", "Exact DB Mast\n(RÚIAN/OSM/CLF/MAN)", "No BTS DB imported or serving cell resolved only to a coarse centroid (excluded from 45 km horizon check)."),
                listOf("sim*_unknown_cell", "Learned Cell Map\n(cell_observations)", "Fewer than 5 distinct calendar days collected inside the 9-cell Geohash neighborhood (~3.6×1.8 km)."),
                listOf("gnss_imu_kinematics\ngnss_gyro_heading\nimu_step_speed", "Accel, Gyro, Baro,\nStep Detector", "Budget handset missing hardware barometer/gyroscope, or TRAIN profile enabled (intentionally suppresses IMU motion check)."),
                listOf("gnss_external_ref", "Bluetooth SPP NMEA", "External BT GNSS receiver toggle is OFF in Settings or receiver is disconnected."),
                listOf("time_triple_sync", "SNTP UDP:123 +\nGNSS UTC + AutoTime", "SNTP disabled in Settings, offline with no internet, stale GNSS fix > 3s, or Android Automatic Time disabled."),
                listOf("net_integrity & Ping", "Cellular Data +\nTCP:53 Ping", "Ping disabled in Settings / Fields, device currently on Wi-Fi instead of cellular data, or data turned off."),
                listOf("dual_sim_cross_check", "2 Active SIMs (DSDS)", "Single-SIM device or second SIM currently without an active registered serving cell.")
            )
            drawTable(c, y, neHeaders, neRows, listOf(0.24f, 0.21f, 0.55f), PURPLE, fontSize = 6.7f, cellPadV = 2.0f)

            drawPageFooter(c, 22, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 23: Tab 7 (History) — Analytics, Replay, Re-Evaluation (A8) & Verdicts
    // =========================================================================
    private fun drawPage23HistoryAnalyticsAndVerdicts(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(23, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 7 • ZÁLOŽKA 7: HISTORIE (ANALYTIKA, REPLAY & VERDIKTY)"
                else "CHAPTER 7 • TAB 7: HISTORY (ANALYTICS, REPLAY & VERDICTS)"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Správa relací, hloubková analytika (F8) a bodový inspektor"
                else "Session Browser, Deep Analytics Panel (F8) & Point Inspector",
                CYAN
            )

            val histCards = if (isCs) listOf(
                "1. Vyhledávání, přejmenování, mazání (5s Undo) & Import CSV (F15)" to
                    "• Seznam relací podporuje fulltextové vyhledávání podle názvu, úpravu titulku tužkou, smazání s 5sekundovým tlačítkem Zpět (Undo) a přímý import cizí CSV trasy ze souborů Androidu.",
                "2. Filtrační čipy Waypointů (F12) & Bodový inspektor od #1" to
                    "• Přehledné filtry [ Vše | Ruční | Výpadky | Kritické alarmy | Změny RAT ] vyberou klíčové události relace.\n" +
                    "• Každý naměřený záznam je očíslován od #1 výše; klepnutí zobrazí kompletní technický detail (GNSS, SIM1/2, BTS, ΔTA, skóre rizika) a tlačítko „Zobrazit na Mapě“ zaměří bod přímo do Replay mapy.",
                "3. Panel hloubkové analytiky relace (F8) & Summary CSV" to
                    "Po rozkliknutí karty relace spočítá SessionAnalytics: procentuální podíl technologií RAT (5G SA / 5G NSA / 4G / 3G / 2G), 10pásmové (5 dB) histogramy RSRP a SINR, souřadnice všech handoverů, nejdelší výpadek „No Service“ v sekundách, průměrnou přesnost GNSS i vybíjení baterie v %/h. Všechny relace lze hromadně vyexportovat do jedné tabulky Summary CSV.",
                "4. Zpětné přehodnocení relace pod jiným profilem (F2 / A8)" to
                    "Tlačítko „Přehodnotit bezpečnost“ načte uložené forenzní snapshoty (securityInputsJson) a znovu je vyhodnotí pod libovolným profilem (např. MĚSTO → VLAK) či vypnutými kontrolami. Pozn.: U starších relací před v1.11 bez uložených časovačů trvání (5s/10s/15s) aplikace přepočet bezpečně označí jako orientační, aby nevznikaly falešné kritické poplachy.",
                "5. Trvalý deník incidentů, verdikty FP% & Synchronní Replay (F3 / F10)" to
                    "• Incidenty z tabulky security_incidents přežijí restart a lze je označit uživatelským verdiktem: Skutečný útok / Falešný poplach / Nevím (zobrazí souhrnné FP% přímo v Nastavení).\n" +
                    "• Tlačítko „Přehrát (Replay)“ spustí synchronizovaný přehrávač 0,5×–10× současně na záložkách Mapa i Grafy."
            ) else listOf(
                "1. Search, Rename, 5-Second Undo Delete & CSV Track Import (F15)" to
                    "• Filter recorded drives by title, rename inline, recover accidental deletions within 5s via Undo Snackbar, or import external CSV logs directly into History.",
                "2. Categorized Waypoint Filter Chips (F12) & Point Inspector #1+" to
                    "• Filter samples instantly with [ All | Manual | Outages | Critical Alarms | RAT Changes ].\n" +
                    "• Samples are indexed sequentially starting at #1; tapping opens full GNSS/RF/BTS/Security telemetry with a 'View on Map' shortcut.",
                "3. Deep Session Analytics Panel (F8) & Multi-Session Summary CSV" to
                    "SessionAnalytics calculates per-session RAT share percentages (5G SA / 5G NSA / 4G / 3G / 2G), 10-bin (5 dB) RSRP/SINR histograms, handover coordinates, longest no-service outage (s), average GNSS hAcc, and battery drain (%/h), exportable across all drives via Summary CSV.",
                "4. Historical Security Snapshot Re-Evaluation (F2 / A8)" to
                    "Tapping 'Re-evaluate Security' replays persisted securityInputsJson snapshots through SecurityAnalyzer under any Environment Profile (e.g., CITY → TRAIN) or disabled-check mask. Note: Pre-v1.11 snapshots lacking sustained-duration flags (5s/10s/15s) are safely treated as advisory to prevent spurious critical alarms.",
                "5. Persistent Incident Verdicts (FP%) & 0.5×–10× Synced Replay (F3 / F10)" to
                    "• Tag saved security_incidents as True Positive / False Positive / Uncertain to compute per-check FP% diagnostics inside Settings, and export CSV/GeoJSON.\n" +
                    "• 'Play Replay' drives synchronized 0.5×–10× playback across both Map and Charts tabs."
            )
            for ((idx, pair) in histCards.withIndex()) {
                val col = listOf(CYAN, EMERALD, PURPLE, AMBER, CRIMSON)[idx]
                y = drawKeyValueRowBox(c, y, pair.first, pair.second, LIGHT_BG, col, 8.2f, 7.55f) + 5.5f
            }

            drawPageFooter(c, 23, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 24: Room v10 Persistence, Vault Encryption (M2) & 7 Exports (M5)
    // =========================================================================
    private fun drawPage24PersistenceVaultAndExports(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(24, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 8 • DATABÁZE ROOM v10, ŠIFROVANÝ TREZOR & 7 EXPORTŮ"
                else "CHAPTER 8 • ROOM v10 PERSISTENCE, ENCRYPTED VAULT & 7 EXPORTS"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Lokální databáze Room v10, SQLCipher a přenositelná záloha ZIP (F15/F18)"
                else "Room v10 Local Schema, SQLCipher Vault & Cross-Device AES-GCM ZIP (F15/F18)",
                PURPLE
            )

            y = drawTwoColumnCards(
                c, y,
                if (isCs) "6 tabulek Room v10 (MIGRATION_9_10)" else "6 Entities in Room v10 (MIGRATION_9_10)",
                if (isCs) {
                    "• log_sessions: Hlavičky měřicích relací.\n" +
                    "• telemetry_records: Vzorky polohy, RF SIM1/2, CA, TA, barometru, IMU, Ping, waypointy a securityInputsJson.\n" +
                    "• bts_towers: Česká DB BTS (s časem importu importedAtMs pro stáří).\n" +
                    "• cell_observations: F1 Geohash mapa buněk (sloupec lastSeenDay).\n" +
                    "• security_incidents: F3 Trvalý deník výstrah s verdikty.\n" +
                    "• coverage_grid: F7 50m mediánová heatmapa pokrytí."
                } else {
                    "• log_sessions: Drive-test session metadata.\n" +
                    "• telemetry_records: GNSS, Dual-SIM RF, CA, TA, sensors, ping, waypoints & securityInputsJson.\n" +
                    "• bts_towers: Czech BTS DB (tracks importedAtMs age).\n" +
                    "• cell_observations: F1 Geohash learned cells (lastSeenDay).\n" +
                    "• security_incidents: F3 Persistent alerts + verdicts.\n" +
                    "• coverage_grid: F7 50 m median RSRP/SINR polygons."
                },
                PURPLE,
                if (isCs) "SQLCipher, Zámek & Přenositelná záloha v1.11 (M2)" else "SQLCipher, App Lock & Portable Vault v1.11 (M2)",
                if (isCs) {
                    "• SQLCipher: Náhodný 256bitový klíč DB je uložen zašifrovaný (wrapped) klíčem z Android Keystore (AES-GCM).\n" +
                    "• Zámek aplikace: Biometrika nebo PIN/gesto (DEVICE_CREDENTIAL) s automatickým uzamčením na pozadí (0 / 1 / 5 min) a skrytím náhledu (FLAG_SECURE).\n" +
                    "• Záloha ZIP v2 (A1/A14): Streamovaný AES-GCM (600 000 iterací PBKDF2, heslo ≥ 8 znaků) — exportuje přenositelnou SQLite kopii i při zapnutém SQLCipher, takže obnova funguje na jiném telefonu."
                } else {
                    "• SQLCipher: A random 256-bit DB key is stored encrypted (wrapped) by an Android Keystore AES-GCM key.\n" +
                    "• App Lock: Biometric or PIN/pattern (DEVICE_CREDENTIAL) with auto-relock timeout (0 / 1 / 5 min) & FLAG_SECURE Recents mask.\n" +
                    "• Portable ZIP v2 (A1/A14): Chunked AES-GCM (600k PBKDF2, ≥ 8 chars) embeds a portable SQLite copy even when SQLCipher is active, enabling cross-device restore."
                },
                CRIMSON
            ) + 6f

            y = drawSectionHeading(
                c, y,
                if (isCs) "Všech 7 streamovaných exportních formátů (Download/GNSS_Net_Logger/)"
                else "All 7 Memory-Safe Streaming Export Formats",
                EMERALD
            )

            val exHeaders = if (isCs) listOf("Formát", "Přípona", "Obsah, standard & ochrana paměti")
            else listOf("Format", "Ext.", "Schema Contents, Standards & Streaming Safety")
            val exRows = if (isCs) listOf(
                listOf("1. Telemetrický CSV", ".csv", "Stránkovaný stream po 1 000 řádcích (bez OOM); GNSS, SIM1/2 RF/BTS/ΔTA/FSPL, CA, senzory, sec_* sloupce. Ochrana proti CSV injection ('=+-@)."),
                listOf("2. Souhrnný Summary CSV", ".csv", "Multi-relační tabulka pro srovnání drive-testů: délka, km, RAT podíly %, medián RSRP, handovery, výpadek s, vybíjení %/h."),
                listOf("3. Google Earth 3D KML", ".kml", "Barevně segmentovaná 3D trasa podle RSRP, extrudovaná nadmořská výška a špendlíky ručních i automatických waypointů."),
                listOf("4. Otevřený track GPX 1.1", ".gpx", "Standardní GPS Exchange (<trkpt> + <wpt>) s rozšířenými RF/GNSS tagy pro OsmAnd, BaseCamp a GPS nástroje."),
                listOf("5. GIS GeoJSON (3 typy)", ".geojson", "FeatureCollection pro QGIS/ArcGIS: a) bodové/liniové trasy, b) 50m mřížka pokrytí (jen buňky ≥ 3 vzorky), c) deník incidentů."),
                listOf("6. Surový GNSS log", "_gnss.txt", "Standardní Google GnssLogger formát (# Raw, Fix) se surovým Clock bias, Cn0, PseudorangeRate a ADR stavy."),
                listOf("7. RINEX 3.03 Observables", ".obs", "Vědecký geodetický formát RINEX 3.03 (pásmo L1/E1/B1): C1C/L1C/D1C/S1C (GPS, Galileo, GLONASS s FCN & UTC+3h TOD) a C2I/L2I/D2I/S2I (BeiDou B1I), filtrace stavu & LLI=1.")
            ) else listOf(
                listOf("1. Telemetry CSV", ".csv", "1,000-row paged streaming (zero OOM); full GNSS, SIM1/2 RF/BTS/ΔTA/FSPL, CA, sensors, sec_* columns & formula-injection sanitization."),
                listOf("2. Multi-Session Summary CSV", ".csv", "Cross-session analytics table: duration, km, RAT %, median RSRP, handovers, longest outage, GNSS avg hAcc, battery %/h."),
                listOf("3. 3D Google Earth KML", ".kml", "Color-coded 3D path by signal tier, altitude extrusion, and annotated manual/auto waypoint placemarks."),
                listOf("4. GPX 1.1 Tracklog", ".gpx", "Universal GPS Exchange (<trkpt> + <wpt>) with RF/telemetry extensions for QGIS, OsmAnd & GIS toolchains."),
                listOf("5. GeoJSON (3 Schemas)", ".geojson", "RFC 7946 FeatureCollection for tracks, 50 m Coverage Grid polygons (filtered ≥ 3 samples/cell), and Security Incidents."),
                listOf("6. Raw GNSS Log", "_gnss.txt", "Google GnssLogger CSV (# Raw, Fix) recording full GnssClock counters, pseudorange rates, C/N0, and ADR."),
                listOf("7. RINEX 3.03 Observation", ".obs", "Single-band L1/E1/B1 RINEX 3.03: C1C/L1C/D1C/S1C (GPS, Galileo, GLONASS w/ FCN & UTC+3h TOD) & C2I/L2I/D2I/S2I (BeiDou B1I), state filtering & LLI=1.")
            )
            y = drawTable(c, y, exHeaders, exRows, listOf(0.23f, 0.11f, 0.66f), EMERALD, fontSize = 6.9f, cellPadV = 2.65f) + 6f

            drawCalloutCard(
                c, y,
                if (isCs) "Ukládání přes MediaStore / Storage Access Framework (Android 10+)" else "Scoped Storage Compliance (MediaStore + SAF Share)",
                if (isCs) {
                    "Všechny exporty se zapisují přímo přes MediaStore do složky Download/GNSS_Net_Logger/ nebo pomocí systémového okna Sdílet/Uložit (SAF FileProvider) bez nutnosti žádat o oprávnění ke všem souborům."
                } else {
                    "All exports stream cleanly via MediaStore directly into Download/GNSS_Net_Logger/ or Android's Share/SAF picker without requesting broad external storage permissions."
                },
                CYAN_BG.withAlpha(110), CYAN, titleSize = 8.4f, bodySize = 7.6f
            )

            drawPageFooter(c, 24, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 25: Settings Reference (M3, A16) & 5 Interactive Demo Scenarios (M4)
    // =========================================================================
    private fun drawPage25SettingsAndDemoScenarios(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(25, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 9 • KOMPLETNÍ NASTAVENÍ & 5 DEMO ÚTOKŮ"
                else "CHAPTER 9 • COMPLETE SETTINGS REFERENCE & 5 DEMO SCENARIOS"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Referenční přehled všech voleb v dialogu Nastavení" else "Complete Settings Dialog Reference",
                SLATE
            )

            val sHeaders = if (isCs) listOf("Skupina v Nastavení", "Volby a přesné hodnoty / funkce")
            else listOf("Settings Section", "Parameters, Ranges & Exact Behavior")
            val sRows = if (isCs) listOf(
                listOf("Rychlé profily & Spoušť", "Pěší (Hybrid 5 s / 10 m + IMU klid) • Auto (Hybrid 10 s / 50 m + IMU klid) • Statické (Čas 10 s) • Posuvníky intervalu (1–60 s) & kroku (5–200 m)."),
                listOf("Jazyk & Přístupnost", "Jazyk (Auto / Čeština / English) • Vysoký kontrast • Velikost písma (100 / 125 / 150 %) • Režim Jízda • Nezhasínat displej • Tmavá/Světlá mapa."),
                listOf("Bezpečnost & Síť (A16)", "Profil (AUTO–VLAK) • Hystereze (0–30 s) • Režim (Zvuk/Vibrace/Tichý) + TTS • Vypínače 31 kontrol + FP% • Konfigurovatelný cíl Pingu (8.8.8.8 / 1.1.1.1 / vlastní) a vypínač Pingu i SNTP."),
                listOf("Kalibrace RF & Barometru", "Krok TA (1× = 78,12 m / 2× = 156,24 m) + F13 Autokalibrace TA • Délka gNB ID pro 5G NR (22–32 bitů dle PLMN) • QNH barometru (1013,25 hPa) • Opt-in BTS dohledání."),
                listOf("Externí GNSS, Raw & Offline", "Externí BT SPP NMEA (F6) • Raw .txt + RINEX 3.03 .obs (F11) • Limit cache mapy (200/500/1000 MB), import .mbtiles/.sqlite & Pouze offline mapa (A7)."),
                listOf("Záloha, Trezor & Demo", "Přenosná záloha/obnova ZIP (AES-GCM v2, ≥ 8 znaků) • Šifrování DB SQLCipher (F18) • Zámek (Biometrika/PIN + timeout 0/1/5 min) • Vymazat naučené buňky • Demo režim.")
            ) else listOf(
                listOf("Presets & Trigger Criterion", "Walk (Hybrid 5s / 10m + IMU rest) • Drive (Hybrid 10s / 50m + IMU rest) • Static (Time 10s) • Time (1–60s) & Distance (5–200m) sliders."),
                listOf("Language & Accessibility", "App Language (Auto / CS / EN) • High Contrast • Font Scale (100% / 125% / 150%) • Driving Mode • Keep Screen On • Dark/Light OSM toggle."),
                listOf("Security & Network (A16)", "Profile (AUTO–TRAIN) • Hysteresis (0–30s) • Sound/Vibrate/Silent + TTS • 31 individual switches + FP% • Configurable Ping target (8.8.8.8 / 1.1.1.1 / custom) + Ping & SNTP toggles."),
                listOf("RF, TA & Barometer Calibration", "TA Step (1× = 78.12 m / 2× = 156.24 m) + F13 Auto-TA Calibration • Per-PLMN 5G NR gNB length (22–32 bits) • Barometer QNH (1013.25 hPa) • Opt-in BTS lookup."),
                listOf("External GNSS, Raw & Offline", "External BT SPP NMEA (F6) • Raw .txt + RINEX 3.03 .obs (F11) • Viewed-tile cache cap (200/500/1000 MB), .mbtiles/.sqlite import & Offline-Only mode (A7)."),
                listOf("Backup, Vault & Demo Mode", "Portable ZIP Backup/Restore (v2 AES-GCM, ≥ 8 chars) • SQLCipher DB encryption (F18) • App Lock (Biometric/PIN + 0/1/5 min lock) • Clear Learned Cells • Demo Mode.")
            )
            y = drawTable(c, y, sHeaders, sRows, listOf(0.25f, 0.75f), SLATE, fontSize = 6.95f, cellPadV = 2.55f) + 7f

            y = drawSectionHeading(
                c, y,
                if (isCs) "Demo režim (Brno VUT FEKT) & 5 scénářů Simulátoru útoků (M4)"
                else "Demo Mode (Brno VUT FEKT) & 5 Interactive Attack Simulator Scenarios (M4)",
                AMBER
            )

            y = drawParagraph(
                c, y,
                if (isCs) {
                    "Zapnutím volby „Simulační / Demo režim“ v Nastavení generuje DemoSimulationEngine realistickou jízdu kolem kampusu VUT FEKT (Technická 3082/12, 49.2266° N, 16.5750° E) a na záložce Podvody zpřístupní bezpečný simulátor pěti typů kyberneticko-fyzikálních útoků:"
                } else {
                    "Enabling 'Simulation / Demo Mode' in Settings synthesizes a realistic drive around Brno VUT FEKT campus (49.2266° N, 16.5750° E) and unlocks a 5-scenario Attack Simulator on the Spoofing tab for training and verification:"
                },
                fontSize = 8.0f
            ) + 5f

            val demoScenarios = if (isCs) listOf(
                "1. GNSS Spoof" to "Vloží pouze 8 GPS L1 družic (bez L5/Galileo/GLONASS/ADR) s umělým C/N0 = 47,2 dB-Hz (σ = 0), kolapsem Dopplera (12,4 m/s), 2 skoky polohy, odchylkou NMEA 420 m, skokem +11,2 dB a konfliktem kurzu gyroskopu (52° vs 1,5°).",
                "2. GNSS Jamming" to "Srazí C/N0 všech družic k 16,5 dB-Hz, sníží AGC o −18 dB pod baseline a nastaví AGC skóre na 90 % (5 × 18 → kritické zarušení L1/L5).",
                "3. 2G IMSI Catcher" to "Vynutí downgrade SIM 1 na 2G GSM (TAC 1, PCI 0, TA=0, −51 dBm, 0 sousedů, 100% ztráta pingu, privátní DNS 192.168.42.1 v neznámé buňce → kritické IMSI skóre + TA drop).",
                "4. TA + Výkon" to "Simuluje TA = 36 (~2,81 km), přitom extrémní RSRP = −45 dBm nad limitem FSPL po ≥ 5 s, úzký kanál 3 MHz, RSSI −5 dBm (Δ = 40 dB), SINR = −5,4 dB a CQI = 2.",
                "5. Časový útok" to "Vloží časový rozestup hodin GNSS (−6,82 s pod NTP) i posunutý OS/NITZ čas (+4,50 s nad NTP) → okamžitý kritický rozpor na trojúhelníku hodin."
            ) else listOf(
                "1. GNSS Spoof" to "Injects 8 GPS-L1-only SVs (zero L5/Galileo/GLONASS/ADR) at uniform 47.2 dB-Hz, collapsed Doppler spread (12.4 m/s), 2 jumps, 420 m NMEA divergence, +11.2 dB takeover jump & 52° vs 1.5° gyro turn conflict.",
                "2. GNSS Jamming" to "Crushes tracked C/N0 to 16.5 dB-Hz while dropping AGC −18 dB below baseline (90% interference score = 5 × 18 & critical jam alert).",
                "3. 2G IMSI Catcher" to "Forces SIM 1 downgrade to 2G GSM (TAC 1, TA=0, −51 dBm, 0 neighbors, 100% ping loss, private DNS 192.168.42.1 & unknown cell → critical IMSI Catcher + TA drop).",
                "4. TA + Power" to "Injects TA = 36 (~2.81 km) paired with physically impossible −45 dBm RSRP > FSPL for ≥ 5s, narrow 3 MHz LTE BW, RSSI −5 dBm (40 dB gap), SINR −5.4 dB & CQI 2.",
                "5. Time Drift" to "Skews GNSS UTC −6.82s behind SNTP while shifting OS/NITZ +4.50s ahead — triggering immediate critical 3-clock triangle faults."
            )
            for ((k, v) in demoScenarios) {
                y = drawKeyValueRowBox(c, y, k, v, AMBER_BG.withAlpha(105), AMBER, 7.95f, 7.25f) + 3.2f
            }

            drawPageFooter(c, 25, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 26: Consolidated Legends (M12), FAQ (M12) & Network Endpoints / Wipe (M16)
    // =========================================================================
    private fun drawPage26LegendsFaqAndNetworkPrivacy(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(26, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 10 • BAREVNÉ LEGENDY, FAQ, SÍŤOVÉ CÍLE & VÝMAZ DAT"
                else "CHAPTER 10 • FIELD LEGENDS, FAQ, NETWORK ENDPOINTS & DATA WIPE"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Kapesní tahák barevných škál, symbolů a stavů v1.11 (M12)"
                else "Consolidated Field Legends (Map, SkyPlot, Security & BTS)",
                EMERALD
            )

            val lHeaders = if (isCs) listOf("Prvek UI", "Barevné prahy & vizuální symboly") else listOf("UI Component", "Color Tiers & Visual Symbols")
            val lRows = if (isCs) listOf(
                listOf("Mapa: RSRP & 50m mřížka", "Zelená ≥ −80 dBm  •  Limetková −80..−90  •  Oranžová −90..−105  •  Červená < −105 dBm."),
                listOf("Mapa: Rychlost / Satelity", "Rychlost: <10 modrá, 10–50 azur., 50–90 zel., >90 červ.  |  Satelity: <5 červ., 5–20 oranž., 21–30 žlutá, 31–50 zel., >50 fial."),
                listOf("Mapa: PDOP / Přesnost", "PDOP: <0.7 zel., 0.7–1.5 žl., 1.5–2.5 oranž., 2.5–3.5 fial., >3.5 červ.  |  Přesnost: ≤2m, 2–5m, 5–12m, 12–25m, >25m."),
                listOf("Mapa: BTS & Δ S1−S2", "TM = fialová (23001), O2 = modrá (23002), VF = červená (23003), — čárkovaná RF linka.  |  Δ S1−S2: >+5dB zel., ±5dB azur., <−5dB růž."),
                listOf("SkyPlot Radar & Bezp.", "● fix • ○ mimo fix • ◎ L5/E5a/B2a • C/N0: ≥35 zel., 25–34 azur., <25 žl.  |  Stavy: OK (zel.), INFO (modrá), WARN (≥25), CRIT (≥65), NOT_EVAL (šedá).")
            ) else listOf(
                listOf("Map: RSRP & 50m Grid", "Green ≥ −80 dBm  •  Lime −80..−90  •  Amber −90..−105  •  Red < −105 dBm."),
                listOf("Map: Speed / Satellites", "Speed: <10 Blue, 10–50 Cyan, 50–90 Green, >90 Red  |  Sats: <5 Red, 5–20 Amber, 21–30 Yellow, 31–50 Green, >50 Violet."),
                listOf("Map: PDOP / Accuracy", "PDOP: <0.7 Grn, 0.7–1.5 Yel, 1.5–2.5 Org, 2.5–3.5 Purp, >3.5 Red  |  Acc: ≤2m, 2–5m, 5–12m, 12–25m, >25m."),
                listOf("Map: BTS & Δ S1−S2", "TM = Magenta (23001), O2 = Blue (23002), VF = Red (23003), - - - RF link.  |  Δ S1−S2: >+5dB Grn, ±5dB Cyan, <−5dB Pink."),
                listOf("SkyPlot & Security Tiers", "● Used • ○ Visible • ◎ L5/E5a/B2a • C/N0: ≥35 Grn, 25–34 Cyan, <25 Amb. | OK (Grn), INFO (Blue), WARN (≥25), CRIT (≥65), NOT_EVAL (Gray).")
            )
            y = drawTable(c, y, lHeaders, lRows, listOf(0.24f, 0.76f), EMERALD, fontSize = 6.95f, cellPadV = 2.3f) + 6f

            y = drawSectionHeading(c, y, if (isCs) "Časté otázky a řešení potíží (FAQ)" else "Field Troubleshooting FAQ", CYAN)

            val faqItems = if (isCs) listOf(
                "Proč je „AGC Jamming“ nebo „ADR fáze“ ve stavu NOT_EVALUATED?" to
                    "Čip potřebuje 60 čistých vzorků pro učení AGC baseline (nebo starší telefon nepodporuje Raw GnssMeasurements). Pro nepřetržité ADR zapněte v Možnostech pro vývojáře Androidu volbu „Vynutit úplná měření GNSS“.",
                "Proč v autě či vlaku naskakují varování TA nebo IMU?" to
                    "Pro dálnici zvolte AUTO (přepíná > 90 km/h); ve vlaku zvolte ručně VLAK (AUTO vlak nikdy nevybírá). Pokud modem krokuje TA po 156 m, přepněte krok TA na 2× nebo nechte autokalibraci doporučit (potřebuje ≥ 20 vzorků u ≥ 3 přesných stožárů).",
                "Jak zajistit spolehlivý záznam na pozadí při zhasnutém displeji?" to
                    "Na záložce Přehled klepněte na žlutou výzvu baterie (nebo v Android Nastavení → Informace o aplikaci → Baterie) a nastavte „Bez omezení / Neoptimalizovat“."
            ) else listOf(
                "Why do 'AGC Jamming' or 'Carrier ADR' show NOT_EVALUATED?" to
                    "AGC baseline requires 60 clean-sky warm-up samples (or Raw HAL support). For continuous carrier ADR, enable 'Force full GNSS measurements' in Android Developer Options.",
                "How do I minimize false alarms on highways or high-speed trains?" to
                    "Keep Profile on AUTO for highways (> 90 km/h), or choose TRAIN manually on rail (AUTO never chooses TRAIN). If your modem steps TA in 156.24 m increments, switch TA step to 2× or let Auto-TA calibrate (needs ≥ 20 samples across ≥ 3 exact masts).",
                "How do I prevent Android from throttling overnight drive-test logs?" to
                    "Tap the battery banner on Overview (or Android App Info → Battery) and select 'Unrestricted' so Doze cannot throttle GPS or TelephonyCallback."
            )
            for ((k, v) in faqItems) {
                y = drawKeyValueRowBox(c, y, k, v, LIGHT_BG, CYAN, 7.8f, 7.1f) + 3.5f
            }

            y += 3f
            y = drawSectionHeading(
                c, y,
                if (isCs) "Přesný seznam síťových cílů, úložiště & úplné smazání dat (M16)"
                else "Exact Network Endpoints, On-Device Storage & Full Data Wipe (M16)",
                PURPLE
            )

            val netHeaders = if (isCs) listOf("Služba / Cíl", "Kdy komunikuje & Co posílá", "Jak vypnout / ovládat")
            else listOf("Service / Endpoint", "When Sent & Data Shared", "Opt-Out / Control")
            val netRows = if (isCs) listOf(
                listOf("OSM Dlaždice\ntile.openstreetmap.org", "Při prohlížení online mapy (souřadnice dlaždic z/x/y; User-Agent aplikace).", "Zapněte „Pouze offline mapa“ + importujte .mbtiles."),
                listOf("SNTP Čas (UDP:123)\ntik/tak.cesnet.cz, cloudflare, cz.pool.ntp.org", "Každých 60 s během bezpečnostního monitoringu (jen NTP dotaz času).", "Přepínač „SNTP časová synchronizace“ v Nastavení."),
                listOf("Mobilní Ping (TCP:53)\nVýchozí 8.8.8.8 (nebo 1.1.1.1 / vlastní)", "Každých 10 s během měření přes aktivní mobilní data (TCP handshake).", "Vypínač Pingu v Nastavení nebo v Položkách (Fields)."),
                listOf("RÚIAN / Overpass / Nominatim /\nBeaconDB (Opt-in)", "Pouze po ručním zapnutí: dotaz na adresu stožáru nebo CI/TAC (= přibližná poloha buňky).", "Ve výchozím stavu VYPNUTO; ovládá se v DB BTS / Nastavení.")
            ) else listOf(
                listOf("OSM Tiles\ntile.openstreetmap.org", "When panning online map (tile coordinates z/x/y + app User-Agent).", "Enable 'Offline Map Only' + import .mbtiles."),
                listOf("SNTP Time (UDP:123)\ntik/tak.cesnet.cz, cloudflare, cz.pool.ntp.org", "Every 60s during monitoring (time packets only, zero telemetry).", "Toggle 'SNTP Time Sync' in Settings."),
                listOf("Cellular Ping (TCP:53)\nDefault 8.8.8.8 (or 1.1.1.1 / custom)", "Every 10s while logging over active cellular data (TCP handshake).", "Toggle Ping in Settings or Overview Fields dialog."),
                listOf("RÚIAN / Overpass / Nominatim /\nBeaconDB (Opt-in)", "Only if enabled: mast address text or Cell ID/TAC (= approx. tower location).", "Default OFF; controlled in BTS Manager & Settings.")
            )
            y = drawTable(c, y, netHeaders, netRows, listOf(0.32f, 0.43f, 0.25f), PURPLE, fontSize = 6.65f, cellPadV = 2.05f) + 4f

            drawParagraph(
                c, y,
                if (isCs) {
                    "Kde jsou data uložena & výmaz: Interní DB Room v10 leží v /data/data/<app>/databases/, surový GNSS v files/raw_gnss/, offline mapy v files/offline_maps/ a exporty v Download/GNSS_Net_Logger/. Vše smažete vymazáním úložiště aplikace v Androidu a smazáním složky Download/GNSS_Net_Logger/."
                } else {
                    "Storage paths & full wipe: Room v10 DB lives in private app databases/, raw GNSS in files/raw_gnss/, offline maps in files/offline_maps/, and public exports in Download/GNSS_Net_Logger/. Erase everything via Android App Info → Storage → Clear Data and deleting Download/GNSS_Net_Logger/."
                },
                fontSize = 7.35f
            )

            drawPageFooter(c, 26, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 27: Version History (v1.8–v1.11), Limitations, Licenses & Credits (M18, G2)
    // =========================================================================
    private fun drawPage27VersionHistoryLimitationsAndCredits(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(27, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 11 • HISTORIE VERZÍ, OMEZENÍ SYSTÉMU & LICENCE"
                else "CHAPTER 11 • VERSION HISTORY, LIMITATIONS & THIRD-PARTY LICENSES"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Historie hlavních verzí (v1.8 → v1.11) (M18)" else "Major Release History (v1.8 → v1.11) (M18)",
                CYAN
            )

            val vHeaders = if (isCs) listOf("Verze", "Hlavní milníky a vylepšení") else listOf("Version", "Key Milestones & Improvements")
            val vRows = if (isCs) listOf(
                listOf("v1.8", "ČÚZK RÚIAN GeocodeSOE + OSM Overpass pro přesné BTS stožáry, BeaconDB fallback, lokální DB BTS ČR a výpočet ΔTA + FSPL."),
                listOf("v1.9", "Dual-SIM izolace DSDS, 31 forenzních kontrol spoofingu/rušení, trojúhelník hodin (GNSS/NITZ/NTP), vylepšení SkyPlotu a 3D KML/GPX/GeoJSON exporty."),
                listOf("v1.10", "Naučená Geohash mapa buněk (F1), forenzní snapshoty + přehodnocení (F2), profily prostředí (F4), 50m mřížka (F7), Compare (F9), Replay (F10), RINEX 3.03, SQLCipher."),
                listOf("v1.11", "Room v10 + bezpečný přenosný ZIP v2 (AES-GCM, 600k PBKDF2, obnova SQLCipher mezi telefony), .mbtiles SAF import (bez bulk OSM), opravy RINEX GLONASS/ADR, 5denní Geohash, konfigurace Ping/SNTP, normální váhy Risk Indexu 0.4/0.4/0.2, 27s manuál + 2s Rychlá příručka.")
            ) else listOf(
                listOf("v1.8", "ČÚZK RÚIAN GeocodeSOE + OSM Overpass exact mast resolution, BeaconDB fallback, Czech BTS DB & ΔTA + FSPL physics."),
                listOf("v1.9", "Dual-SIM DSDS isolation, 31 forensic spoofing/jamming checks, 3-clock UTC triangle, SkyPlot upgrades & 3D KML/GPX/GeoJSON."),
                listOf("v1.10", "Learned Geohash cell map (F1), forensic snapshots + re-evaluation (F2), environment profiles (F4), 50m heatmap (F7), Compare (F9), Replay (F10), RINEX 3.03, SQLCipher."),
                listOf("v1.11", "Room v10 + portable v2 AES-GCM ZIP (600k PBKDF2, cross-device SQLCipher restore), .mbtiles SAF import, GLONASS/ADR RINEX fixes, 5-day Geohash, configurable Ping/SNTP, 0.4/0.4/0.2 Risk Index weights, 27-page handbook + 2-page Quick Guide.")
            )
            y = drawTable(c, y, vHeaders, vRows, listOf(0.11f, 0.89f), CYAN, fontSize = 6.9f, cellPadV = 2.4f) + 7f

            y = drawSectionHeading(
                c, y,
                if (isCs) "Známá omezení & kompatibilita hardwaru telefonů (M18)"
                else "Known System Limitations & Handset HAL Compatibility Matrix (M18)",
                AMBER
            )

            val hHeaders = if (isCs) listOf("Platforma / Modem", "Raw GNSS", "AGC", "ADR", "TA", "Poznámka k chování")
            else listOf("Platform / Modem", "Raw GNSS", "AGC", "ADR", "TA", "Behavior Notes")
            val hRows = if (isCs) listOf(
                listOf("Android 8–9 (API 26–28)", "Částečně", "Vzácně", "Částečně", "Ano*", "Chybí novější NR PhysicalChannelConfig a části 5G SA API; *jen RRC Connected."),
                listOf("Qualcomm Snapdragon (7/8 řada)", "Ano", "Ano", "Ano**", "Ano*", "Plná podpora na Pixel/Xiaomi/Samsung EU; **pro stálé ADR vypněte duty-cycling."),
                listOf("Google Tensor (Pixel 6–9)", "Ano", "Ano", "Ano**", "Ano*", "Spolehlivé L1+L5, AGC i Doppler; na Pixelu ověřte krok TA (1× vs. 2×) přes Auto-TA."),
                listOf("MediaTek Dimensity / Exynos", "Ano", "Dle ROM", "Dle ROM", "Ano*", "Některé firmwary omezují AGC nebo NMEA; ověřte v záložce Satelity (GNSS)."),
                listOf("Omezení databází & SIM", "—", "—", "—", "—", "BTS registry a RÚIAN cílí primárně na ČR (23001/02/03); Dual-SIM vyžaduje režim DSDS.")
            ) else listOf(
                listOf("Android 8–9 (API 26–28)", "Partial", "Rare", "Partial", "Yes*", "Lacks newer 5G NR PhysicalChannelConfig & SA APIs; *RRC Connected only."),
                listOf("Qualcomm Snapdragon (7/8 series)", "Yes", "Yes", "Yes**", "Yes*", "Broad HAL support; **disable GNSS duty cycling in Developer Options for continuous ADR."),
                listOf("Google Tensor (Pixel 6–9)", "Yes", "Yes", "Yes**", "Yes*", "Reliable L1+L5, AGC & Doppler; run Auto-TA calibration to verify 1× vs. 2× modem steps."),
                listOf("MediaTek Dimensity / Exynos", "Yes", "Vendor", "Vendor", "Yes*", "Certain vendor ROMs restrict agcLevelDb or NMEA; inspect the GNSS tab diagnostics card."),
                listOf("DB & Dual-SIM Scope", "—", "—", "—", "—", "Pre-tuned Czech BTS/RÚIAN tooling (23001/02/03); Dual-SIM requires DSDS standby.")
            )
            y = drawTable(c, y, hHeaders, hRows, listOf(0.27f, 0.09f, 0.08f, 0.08f, 0.07f, 0.41f), AMBER, fontSize = 6.7f, cellPadV = 2.25f) + 7f

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "Licence & Atribuce třetích stran (G1 / G2)" else "Open-Source License & Third-Party Notices (G1 / G2)",
                if (isCs) {
                    "• Kód aplikace GNSS & Net Logger je licencován pod GNU GPL v3.0 (viz soubor LICENSE a THIRD_PARTY_NOTICES.md).\n" +
                    "• Mapové dlaždice: © přispěvatelé OpenStreetMap (licence ODbL) • osmdroid (Apache-2.0) • SQLCipher for Android (licence Zetetic LLC).\n" +
                    "• Android Jetpack / Room / Compose (Apache-2.0) • OpenCelliD (CC BY-SA 4.0 při importu) • ČÚZK RÚIAN, BeaconDB & GSMweb (dle podmínek poskytovatelů)."
                } else {
                    "• GNSS & Net Logger source code is licensed under GNU GPL v3.0 (see LICENSE and THIRD_PARTY_NOTICES.md).\n" +
                    "• Map tiles: © OpenStreetMap contributors (ODbL) • osmdroid (Apache-2.0) • SQLCipher for Android (Zetetic BSD-style license).\n" +
                    "• Android Jetpack / Room / Compose (Apache-2.0) • OpenCelliD (CC BY-SA 4.0 upon import) • ČÚZK RÚIAN, BeaconDB & GSMweb (per provider terms)."
                },
                LIGHT_BG, PURPLE, 8.0f, 7.15f
            ) + 6f

            drawCalloutCard(
                c, y,
                if (isCs) "Autor, ochrana soukromí a repozitář projektu" else "Author Attribution, Privacy Guarantee & Open Repository",
                if (isCs) {
                    "• 100 % lokální zpracování (Room v10 + SQLCipher & Zámek) — žádný cloud, analytika ani externí API klíče.\n" +
                    "• Autor: Ing. Jan Kufa, Ph.D. — Ústav radioelektroniky (ÚREL), FEKT, Vysoké učení technické v Brně.\n" +
                    "• Kontakt & Web: kufa@vut.cz  •  https://www.vut.cz/lide/jan-kufa-125512\n" +
                    "• Zdrojový kód, manuály PDF & Vydání: https://github.com/FreshSPK/GNSS-and-Net-Logger"
                } else {
                    "• 100% On-Device Forensics (Room v10 + SQLCipher & App Lock) — zero cloud, analytics, or API keys.\n" +
                    "• Author: Ing. Jan Kufa, Ph.D. — Dept. of Radio Electronics (UREL), FEKT, Brno University of Technology.\n" +
                    "• Contact: kufa@vut.cz  •  https://www.vut.cz/lide/jan-kufa-125512\n" +
                    "• Source Code, PDF Handbooks & Releases: https://github.com/FreshSPK/GNSS-and-Net-Logger"
                },
                DARK_NAVY, VUT_RED, titleColor = Color.WHITE, bodyColor = Color.parseColor("#E2E8F0"),
                titleSize = 8.6f, bodySize = 7.45f
            )

            drawPageFooter(c, 27, totalPages, isCs)
        }
    }
}
