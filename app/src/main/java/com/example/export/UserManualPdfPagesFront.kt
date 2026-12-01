package com.example.export

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.example.R
import com.example.export.ManualPdfStyle.AMBER
import com.example.export.ManualPdfStyle.BODY_TOP_Y
import com.example.export.ManualPdfStyle.CRIMSON
import com.example.export.ManualPdfStyle.CYAN
import com.example.export.ManualPdfStyle.DARK_NAVY
import com.example.export.ManualPdfStyle.EMERALD
import com.example.export.ManualPdfStyle.LIGHT_BG
import com.example.export.ManualPdfStyle.LatexEq
import com.example.export.ManualPdfStyle.MARGIN
import com.example.export.ManualPdfStyle.PAGE_HEIGHT
import com.example.export.ManualPdfStyle.PAGE_WIDTH
import com.example.export.ManualPdfStyle.PURPLE
import com.example.export.ManualPdfStyle.SLATE
import com.example.export.ManualPdfStyle.VUT_RED
import com.example.export.ManualPdfStyle.drawArchitectureDiagram
import com.example.export.ManualPdfStyle.drawBtsTaGeometryDiagram
import com.example.export.ManualPdfStyle.drawKeyValueRowBox
import com.example.export.ManualPdfStyle.drawLatexFormulaBox
import com.example.export.ManualPdfStyle.drawPageFooter
import com.example.export.ManualPdfStyle.drawParagraph
import com.example.export.ManualPdfStyle.drawRunningHeader
import com.example.export.ManualPdfStyle.drawSectionHeading
import com.example.export.ManualPdfStyle.drawTable
import com.example.export.ManualPdfStyle.drawTwoColumnCards
import com.example.export.ManualPdfStyle.fillPaint
import com.example.export.ManualPdfStyle.textPaint

internal object UserManualPdfPagesFront {

    fun drawPages1To6(
        context: Context,
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        drawPage1Cover(context, sink, isCs, totalPages)
        drawPage2TocAndIndex(sink, isCs, totalPages)
        drawPage3QuickStartAndPermissions(sink, isCs, totalPages)
        drawPage4OverviewTab(sink, isCs, totalPages)
        drawPage5CellularRfTab(sink, isCs, totalPages)
        drawPage6BtsDbAndTaGeometry(sink, isCs, totalPages)
    }

    // =========================================================================
    // PAGE 1: Cover, Philosophy, Architecture Diagram & 7-Tab Overview Matrix
    // =========================================================================
    private fun drawPage1Cover(
        context: Context,
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(1, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)

            c.drawRect(RectF(0f, 0f, PAGE_WIDTH.toFloat(), 126f), fillPaint(DARK_NAVY))
            c.drawRect(0f, 122f, PAGE_WIDTH.toFloat(), 127f, fillPaint(VUT_RED))

            runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.app_logo)?.let { bmp ->
                    val dest = RectF(MARGIN, 22f, MARGIN + 66f, 88f)
                    c.drawBitmap(bmp, null, dest, Paint(Paint.FILTER_BITMAP_FLAG))
                }
            }

            val tx = MARGIN + 80f
            c.drawText("GNSS & Net Logger v1.10", tx, 41f, textPaint(19f, Color.WHITE, bold = true))
            c.drawText(
                if (isCs) "Uživatelský manuál & technický popis výpočetních modelů (23 stran)"
                else "User Manual & Technical Reference of Measurement Models (23 Pages)",
                tx, 60f, textPaint(10.8f, Color.parseColor("#38BDF8"), bold = true)
            )
            c.drawText(
                "Ing. Jan Kufa, Ph.D. • ÚREL FEKT VUT v Brně (Brno University of Technology)",
                tx, 78f, textPaint(8.9f, Color.parseColor("#CBD5E1"))
            )
            c.drawText(
                "GitHub: github.com/FreshSPK/GNSS-and-Net-Logger  •  kufa@vut.cz",
                tx, 92f, textPaint(8.9f, Color.parseColor("#CBD5E1"))
            )
            c.drawText(
                if (isCs) "100 % lokální architektura • Room v9 + SQLCipher • 31 forenzních kontrol • Zero-Cloud"
                else "100% On-Device Architecture • Room v9 + SQLCipher • 31 Forensic Checks • Zero-Cloud",
                tx, 109f, textPaint(8.5f, Color.parseColor("#34D399"), bold = true)
            )

            var y = 140f
            y = drawSectionHeading(
                c, y,
                if (isCs) "1. Filozofie systému a bloková architektura" else "1. System Philosophy & Block Architecture",
                CYAN
            )

            y = drawParagraph(
                c, y,
                if (isCs) {
                    "GNSS & Net Logger je terénní měřicí přístroj pro RF drive-testing mobilních sítí 2G–5G SA, vícekonstelační diagnostiku GNSS (L1+L5/E5a) a forenzní detekci spoofingu a rušení v reálném čase. Všechna data jsou vzorkována přímo z hardwarových rozhraní Androidu (Location HAL, GnssMeasurements, DSDS TelephonyManager, IMU, barometr) a ukládána výhradně lokálně bez cloudových účtů či externích API klíčů."
                } else {
                    "GNSS & Net Logger is a field engineering instrument for 2G–5G SA cellular drive-testing, multi-constellation GNSS diagnostics (L1+L5/E5a), and real-time spoofing/jamming forensics. All telemetry is sampled straight from Android hardware HALs (Location, GnssMeasurements, DSDS TelephonyManager, IMU, barometer) and persisted strictly on-device with zero cloud accounts or paid API keys."
                },
                fontSize = 8.7f
            ) + 6f

            y = drawArchitectureDiagram(c, y, isCs) + 9f

            y = drawSectionHeading(
                c, y,
                if (isCs) "2. Přehled 7 hlavních záložek aplikace" else "2. Overview of the 7 Application Tabs",
                DARK_NAVY
            )

            val headers = if (isCs) listOf("Záložka", "Hlavní účel", "Klíčové funkce a výstupy")
            else listOf("Tab", "Primary Role", "Key Capabilities & Outputs")
            val rows = if (isCs) listOf(
                listOf("1. Přehled\n(Měření)", "Centrální HUD &\novládání záznamu", "Start/Pauza/Stop na pozadí, stopky, km, HO SIM1/2, ruční i auto waypointy, režim Jízda (velké dlaždice), filtr ukládaných polí, RSRP/GNSS/baro/ping HUD."),
                listOf("2. RF parametry\n(Mobily)", "Dual-SIM DSDS &\ndatabáze BTS ČR", "Izolace Data vs. Standby, 4G/5G NSA/SA (SS & CSI), rozklad CA (PCC/SCC/SCG), párování BTS ČR (23001/02/03 + MOCN), ΔTA, Auto-TA, FSPL, sousedé LTE/NR."),
                listOf("3. Satelity\n(GNSS)", "Vícepásmový GNSS\n& Raw logování", "GPS/GAL/GLO/BDS/QZSS/SBAS/NavIC, SkyPlot (podle konstelace / C/N0), HDOP/VDOP/PDOP, geoid N, Doppler, AGC jamming, NMEA, Raw .txt / RINEX 3.03 & BT NMEA."),
                listOf("4. Mapa\n(OSM)", "Geo-vizualizace &\n50m heatmapa", "OSM + offline regiony (Pouze offline), vrstva BTS ČR + Jen BTS, RF linky, barevné stopy (RSRP/ΔS1-S2/Rychlost/Sat/PDOP/Přesnost), 50m mřížka & Replay."),
                listOf("5. Grafy\n(Charts)", "Časové průběhy &\nPorovnání", "11 dotykových grafů v reálném čase i při přehrávání, synchronní kurzor s Mapou a režim Porovnání (SIM 1 vs. SIM 2 nebo Relace A vs. Relace B)."),
                listOf("6. Podvody\n(Spoofing)", "Bezpečnostní štít\n(31 kontrol)", "Risk Index (0–100 %), profily (AUTO–INDOOR), 3× čas (GNSS/NITZ/NTP), fyzika TA vs. FSPL, IMSI Catcher skóre, Geohash mapa buněk, deník incidentů & Demo útoky."),
                listOf("7. Historie\n(History)", "Analytika relací,\nReplay & Exporty", "Vyhledávání, analytika (RAT podíly, histogramy, %/h), zpětné přehodnocení rizika, bodový prohlížeč od #1, záloha ZIP (AES-256) & 7 exportních formátů.")
            ) else listOf(
                listOf("1. Overview", "Telemetry HUD &\nrecording control", "Background Start/Pause/Stop service, chronometer, odometer, HO SIM1/2, manual & auto waypoints, Driving Mode, selective Fields, GNSS/Dual-SIM/Baro/Ping HUD."),
                listOf("2. Cellular RF", "Dual-SIM DSDS &\nCzech BTS DB", "Data vs. Standby isolation, 4G/5G NSA/SA (SS & CSI), CA decoder (PCC/SCC/SCG), BTS matching (23001/02/03 + MOCN), ΔTA, Auto-TA, FSPL & LTE/NR neighbors."),
                listOf("3. GNSS", "Multi-band GNSS\n& Raw logging", "GPS/GAL/GLO/BDS/QZSS/SBAS/NavIC, SkyPlot (Constellation / C/N0), HDOP/VDOP/PDOP, Geoid N, Doppler, AGC jamming, NMEA, Raw .txt / RINEX 3.03 & BT NMEA."),
                listOf("4. Map", "OSM layers &\n50m heatmap", "OSM + offline regions (Offline-only toggle), Czech BTS pins + BTS Only mode, serving RF links, colored tracks (RSRP/ΔS1-S2/Speed/Sats/PDOP/Acc), 50m grid & Replay."),
                listOf("5. Charts", "Waveforms &\nCompare Mode", "11 touch-scrubbing charts (live & replay), Map-synced cursor, plus Compare Mode (SIM 1 vs. SIM 2 or historical Session A vs. Session B)."),
                listOf("6. Spoofing", "Security Shield\n(31 forensic checks)", "Risk Index (0–100%), Profiles (AUTO–INDOOR), 3-clock UTC (GNSS/NITZ/NTP), TA vs. FSPL physics, IMSI Catcher score, Geohash cell map, Incident log & Demo simulator."),
                listOf("7. History", "Session analytics,\nReplay & Exports", "Search, analytics (RAT share, histograms, %/h), historical re-evaluation, point inspector #1+, AES-256 ZIP backup/CSV import & 7 streaming export formats.")
            )

            drawTable(c, y, headers, rows, listOf(0.18f, 0.22f, 0.60f), DARK_NAVY, fontSize = 7.3f, cellPadV = 3.5f)
            drawPageFooter(c, 1, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 2: Comprehensive Table of Contents (23 Pages) & A–Z Subject Index
    // =========================================================================
    private fun drawPage2TocAndIndex(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(2, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "OBSAH MANUÁLU (23 STRAN) • SEZNAM SCHÉMAT & VĚCNÝ REJSTŘÍK"
                else "TABLE OF CONTENTS (23 PAGES) • LIST OF FIGURES & SUBJECT INDEX"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Obsah technického a uživatelského manuálu (strany 1–23)"
                else "Complete 23-Page Technical & User Manual Contents",
                CYAN
            )

            val tocHeaders = if (isCs) listOf("Str.", "Kapitola / Téma", "Str.", "Kapitola / Téma")
            else listOf("Pg.", "Chapter / Topic", "Pg.", "Chapter / Topic")
            val tocRows = if (isCs) listOf(
                listOf("1", "Titulní strana, filozofie, Obr. 1 & 7 záložek", "13", "6.2 Doppler, dual-band L1+L5 & multi-GNSS"),
                listOf("2", "Obsah manuálu, seznam obrázků & věcný rejstřík", "14", "6.3 IMU kinematika, barometr, gyroskop & BTS"),
                listOf("3", "Rychlý start, Widget, QS Tile & oprávnění", "15", "6.4 Surové NMEA, fáze nosné ADR & BT GNSS"),
                listOf("4", "Kap. 1 • Záložka 1 (Přehled): HUD & Jízda", "16", "6.5 Trojúhelník 3 hodin UTC & TCXO (Obr. 5)"),
                listOf("5", "Kap. 2.1 • Záložka 2 (RF): DSDS, 5G & CA", "17", "6.6 Timing Advance (ΔTA) & FSPL (Obr. 6)"),
                listOf("6", "Kap. 2.2 • Databáze BTS ČR, MOCN & Obr. 2", "18", "6.7 RF rušení, IMSI Catcher, Geohash & síť"),
                listOf("7", "Kap. 3.1 • Záložka 3 (GNSS): DOP & Obr. 3", "19", "6.8 Souhrnný katalog všech 31 kontrol"),
                listOf("8", "Kap. 3.2 • Raw GNSS, AGC, RINEX & BT", "20", "Kap. 7 • Záložka 7 (Historie): Analytika & FP%"),
                listOf("9", "Kap. 4 • Záložka 4 (Mapa): 8 vrstev & 50m", "21", "Kap. 8 • Room v9, SQLCipher, ZIP & 7 exportů"),
                listOf("10", "Kap. 5 • Záložka 5 (Grafy): 11 křivek & Compare", "22", "Kap. 9 • Kompletní Nastavení & 5 Demo útoků"),
                listOf("11", "Kap. 6 • Záložka 6 (Podvody): Risk & profily", "23", "Kap. 10 • Barevné legendy, FAQ & kontakty"),
                listOf("12", "6.1 Fyzika GNSS #1–#3, AGC & C/N0 (Obr. 4)", "—", "Viz věcný rejstřík a mapu rovnic (1)–(26) níže")
            ) else listOf(
                listOf("1", "Cover, Philosophy, Fig. 1 & 7-Tab Matrix", "13", "6.2 Doppler, L1+L5 Dual-Band & Multi-GNSS"),
                listOf("2", "Table of Contents, Figures & Subject Index", "14", "6.3 IMU Kinematics, Barometer, Gyro & BTS"),
                listOf("3", "Quick Start, Widget, QS Tile & Permissions", "15", "6.4 Baseband NMEA, Carrier ADR & BT Reference"),
                listOf("4", "Ch. 1 • Tab 1 (Overview): HUD & Driving Mode", "16", "6.5 3-Clock UTC Forensics & TCXO (Fig. 5)"),
                listOf("5", "Ch. 2.1 • Tab 2 (Cellular RF): DSDS, 5G & CA", "17", "6.6 Timing Advance (ΔTA) & FSPL (Fig. 6)"),
                listOf("6", "Ch. 2.2 • Czech BTS DB, MOCN & Fig. 2", "18", "6.7 RF Jamming, IMSI Catcher, Geohash & Net"),
                listOf("7", "Ch. 3.1 • Tab 3 (GNSS): DOP Math & Fig. 3", "19", "6.8 Master Reference Table: All 31 Checks"),
                listOf("8", "Ch. 3.2 • Raw HAL, AGC, RINEX & BT Ref.", "20", "Ch. 7 • Tab 7 (History): Analytics & FP%"),
                listOf("9", "Ch. 4 • Tab 4 (Map): 8 Layers & 50m Grid", "21", "Ch. 8 • Room v9, SQLCipher, ZIP & 7 Exports"),
                listOf("10", "Ch. 5 • Tab 5 (Charts): 11 Curves & Compare", "22", "Ch. 9 • Settings Reference & 5 Demo Attacks"),
                listOf("11", "Ch. 6 • Tab 6 (Spoofing): Risk & Profiles", "23", "Ch. 10 • Consolidated Legends, FAQ & Credits"),
                listOf("12", "6.1 GNSS Detectors #1–#3, AGC & C/N0 (Fig. 4)", "—", "See Subject Index & Eq. Map (1)–(26) below")
            )
            y = drawTable(c, y, tocHeaders, tocRows, listOf(0.055f, 0.445f, 0.055f, 0.445f), DARK_NAVY, fontSize = 6.9f, cellPadV = 2.0f) + 6f

            y = drawTwoColumnCards(
                c, y,
                if (isCs) "Seznam vektorových schémat (Obr. 1–6)" else "List of Technical Figures (Fig. 1–6)",
                if (isCs) {
                    "• Obr. 1 (str. 1): Blokový datový tok HAL → SecurityAnalyzer → Room v9\n" +
                    "• Obr. 2 (str. 6): Geometrie BTS sektoru, okružnice ΔTA a dosah\n" +
                    "• Obr. 3 (str. 7): Polární SkyPlot & profil C/N0 podle elevace\n" +
                    "• Obr. 4 (str. 12): Autentické nebe vs. pozemní SDR spoofer\n" +
                    "• Obr. 5 (str. 16): Trojúhelník 3 hodin UTC (GNSS · NITZ · NTP)\n" +
                    "• Obr. 6 (str. 17): Fyzikální koridor RSRP vs. TA & strop FSPL"
                } else {
                    "• Fig. 1 (p. 1): End-to-End HAL → SecurityAnalyzer → Room v9 Flow\n" +
                    "• Fig. 2 (p. 6): BTS Sector Azimuth, ΔTA Ring & Range Geometry\n" +
                    "• Fig. 3 (p. 7): Polar SkyPlot & Elevation C/N0 Signature\n" +
                    "• Fig. 4 (p. 12): Authentic Multi-GNSS vs. Ground SDR Spoofer\n" +
                    "• Fig. 5 (p. 16): Three-Clock UTC Triangle (GNSS · NITZ · NTP)\n" +
                    "• Fig. 6 (p. 17): RSRP vs. TA Corridor & FSPL Ceiling Boundary"
                },
                CYAN,
                if (isCs) "Mapa číslovaných rovnic (1)–(26)" else "Indexed Equations Map (1)–(26)",
                if (isCs) {
                    "• (1)–(3) str. 5: Bitový rozklad LTE ECI, 5G NCI & kmitočty EARFCN\n" +
                    "• (4)–(6) str. 6: Haversine vzdálenost, ΔTA a autokalibrace 1×/2×\n" +
                    "• (7)–(9) str. 7: 4×4 kovariance DOP (HDOP/VDOP/PDOP) & Geoid N\n" +
                    "• (10)–(13) str. 8: Dopplerův posuv, GnssClock UTC & EMA AGC\n" +
                    "• (14)–(15) str. 11: Agregace Threat Risk Indexu (0–100 %)\n" +
                    "• (16)–(19) str. 12–15: Disperze C/N0, baro výška, gyro Δψ & NMEA\n" +
                    "• (20)–(26) str. 16–18: SNTP, TA & FSPL strop, RSSI−RSRP & IMSI"
                } else {
                    "• (1)–(3) p. 5: Bitwise LTE ECI, 5G NR NCI & EARFCN Frequency\n" +
                    "• (4)–(6) p. 6: Haversine Range, TA Ring & Auto-TA Calibration\n" +
                    "• (7)–(9) p. 7: 4×4 Covariance DOP Matrix & Geoid Undulation N\n" +
                    "• (10)–(13) p. 8: Doppler Shift, GnssClock UTC & EMA AGC Loop\n" +
                    "• (14)–(15) p. 11: Multi-Domain Threat Risk Index Aggregation\n" +
                    "• (16)–(19) pp. 12–15: C/N0 σ, Baro Hypsometry, Gyro Δψ & NMEA\n" +
                    "• (20)–(26) pp. 16–18: SNTP, TA/FSPL Ceiling, RSSI Gap & IMSI"
                },
                EMERALD
            ) + 6f

            y = drawSectionHeading(
                c, y,
                if (isCs) "Věcný rejstřík pojmů, detektorů a zkratek (A–Z)"
                else "Alphabetical Subject, Detector & Acronym Index (A–Z)",
                PURPLE
            )

            val idxHeaders = if (isCs) listOf("Pojem / Zkratka / Detektor", "Str.", "Pojem / Zkratka / Detektor", "Str.")
            else listOf("Term / Detector / Acronym", "Pg.", "Term / Detector / Acronym", "Pg.")
            val idxRows = if (isCs) listOf(
                listOf("ADR (Fáze nosné vlny GNSS)", "8, 15, 19", "IMSI Catcher & 2G Downgrade", "18, 19, 22"),
                listOf("AGC (Automatické řízení zisku)", "8, 12, 19", "IMU (Akcelerometr, Gyro, Kroky)", "3, 14, 19"),
                listOf("Auto-TA kalibrace (1× / 2×)", "6, 22, 23", "Mock Location (gnss_mock)", "12, 19"),
                listOf("Barometr & QNH výška", "4, 14, 22", "MOCN sdílení (CETIN 23001/02)", "6, 17"),
                listOf("BTS databáze ČR & 9 importů", "6, 17, 23", "NMEA (\$GNGGA/\$GNRMC & BT)", "7, 8, 15"),
                listOf("CA (PCC / SCC / SCG agregace)", "5", "Offline OSM mapy (F14)", "9, 22"),
                listOf("C/N0 profil & inverze elevace", "7, 12, 19", "Profily prostředí (AUTO–VLAK)", "11, 19, 22"),
                listOf("Compare režim (SIM1/2, A vs. B)", "10, 20", "RINEX 3.03 (.obs) & Raw .txt", "8, 21"),
                listOf("DOP (HDOP / VDOP / PDOP)", "7, 9, 10", "Risk Index & Hystereze", "11, 19"),
                listOf("Dopplerův posuv & rozptyl", "8, 13, 15", "Room v9 + SQLCipher + Biometrie", "3, 21, 22"),
                listOf("DSDS (Dual-SIM izolace slotů)", "5, 18", "RSRP / RSRQ / RSSI / SINR", "5, 9, 18, 23"),
                listOf("ECI / NCI & EARFCN výpočty", "5", "RÚIAN (ČÚZK) & OSM_MAST", "6, 17, 23"),
                listOf("FSPL (Útlum ve volném prostoru)", "17, 19, 22", "SNTP (UDP:123) & NITZ hodiny", "16, 19, 22"),
                listOf("Geohash mapa buněk (F1)", "11, 18, 19", "Timing Advance (ΔTA = 78,12 m)", "6, 17, 19"),
                listOf("Geoid N (WGS84 vs. H_MSL)", "7", "Waypointy (Ruční & Auto F12)", "4, 20, 21"),
                listOf("GnssClock & krystal TCXO", "8, 16, 19", "50m heatmapa pokrytí (F7)", "9, 21, 23")
            ) else listOf(
                listOf("ADR (Carrier Phase Lock)", "8, 15, 19", "IMSI Catcher & 2G Downgrade", "18, 19, 22"),
                listOf("AGC (Automatic Gain Control)", "8, 12, 19", "IMU (Accel, Gyro, Step Fusion)", "3, 14, 19"),
                listOf("Auto-TA Calibration (1× / 2×)", "6, 22, 23", "Mock Location (gnss_mock)", "12, 19"),
                listOf("Barometer & QNH Altitude", "4, 14, 22", "MOCN Sharing (23001 / 23002)", "6, 17"),
                listOf("Bluetooth SPP NMEA Reference", "8, 15, 19", "NMEA (\$GNGGA/\$GNRMC Pair)", "7, 8, 15"),
                listOf("CA (PCC / SCC / SCG Decoder)", "5", "Offline OSM Regions (F14)", "9, 22"),
                listOf("C/N0 Profile & Inversion", "7, 12, 19", "RF Band Jamming (RSSI − RSRP)", "18, 19"),
                listOf("Compare Mode (SIM1/2, A vs. B)", "10, 20", "RINEX 3.03 (.obs) & Raw .txt", "8, 21"),
                listOf("Czech BTS Registry (9 Importers)", "6, 17, 23", "Risk Index & Alert Hysteresis", "11, 19"),
                listOf("DOP (HDOP / VDOP / PDOP)", "7, 9, 10", "Room v9 + SQLCipher + Biometrics", "3, 21, 22"),
                listOf("Doppler Shift & Orbital Spread", "8, 13, 15", "RSRP / RSRQ / RSSI / SINR", "5, 9, 18, 23"),
                listOf("DSDS Dual-SIM Isolation", "5, 18", "RÚIAN & OSM_MAST Geocoding", "6, 17, 23"),
                listOf("ECI / NCI Bitwise & EARFCN", "5", "SNTP (UDP:123) & Carrier NITZ", "16, 19, 22"),
                listOf("Environment Profiles (AUTO–TRAIN)", "11, 19, 22", "Timing Advance (ΔTA = 78.12 m)", "6, 17, 19"),
                listOf("FSPL Free-Space Ceiling", "17, 19, 22", "Waypoints (Manual & Auto F12)", "4, 20, 21"),
                listOf("Geohash Learned Cells & Geoid N", "7, 11, 18", "50m Coverage Heatmap (F7)", "9, 21, 23")
            )
            drawTable(c, y, idxHeaders, idxRows, listOf(0.39f, 0.11f, 0.39f, 0.11f), PURPLE, fontSize = 6.95f, cellPadV = 2.0f)

            drawPageFooter(c, 2, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 3: Quick Start, Background Service, QS Tile, Widget & Permissions
    // =========================================================================
    private fun drawPage3QuickStartAndPermissions(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(3, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "RYCHLÝ START, WIDGET, DLAŽDICE & OPRÁVNĚNÍ ANDROIDU"
                else "QUICK START WORKFLOW, WIDGET, QS TILE & ANDROID PERMISSIONS"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "První měření v terénu, běh na pozadí, Dlaždice & Widget"
                else "5-Step Field Workflow, Background Service, QS Tile & Widget",
                EMERALD
            )

            y = drawTwoColumnCards(
                c, y,
                if (isCs) "5 kroků prvního terénního měření" else "5-Step Field Workflow",
                if (isCs) {
                    "1. Povolte GPS (Přesná poloha), Telefon (názvy SIM) a Aktivitu (kroky IMU); v Nastavení vypněte optimalizaci baterie.\n" +
                    "2. V Nastavení vyberte profil prostředí (výchozí AUTO) a spouštěcí předvolbu (Pěší 5s/10m, Auto 10s/50m, Statické 10s).\n" +
                    "3. Stiskněte „Spustit záznam“ — běží trvalá notifikace se službou na popředí (TelemetryLoggingService) a WakeLock ochranou.\n" +
                    "4. Během trasy přidávejte rychlé značky (+ Značka: Tunel, Rušení, BTS) a sledujte záložky RF, Mapa a Podvody.\n" +
                    "5. Po ukončení („Stop“) otevřete Historii pro analytiku, Replay 0,5×–10× nebo export do CSV / KML / GPX / GeoJSON."
                } else {
                    "1. Grant Fine Location (GNSS), Phone State (SIM carrier labels), and Activity Recognition; exempt battery optimization.\n" +
                    "2. Choose Environment Profile (default AUTO) and sampling preset (Walk 5s/10m, Drive 10s/50m, Static 10s).\n" +
                    "3. Tap 'Start Logging' — launches a persistent foreground service (TelemetryLoggingService) with timed WakeLock.\n" +
                    "4. Tag terrain events (+ Mark: Tunnel, Interference, BTS) and monitor Cellular RF, Map & Spoofing tabs.\n" +
                    "5. Tap 'Stop' to inspect Analytics, 0.5×–10× Synced Replay, or stream-export CSV / KML / GPX / GeoJSON."
                },
                EMERALD,
                if (isCs) "Dlaždice Rychlého nastavení & Widget (F16)" else "Quick Settings Tile & Home Widget (F16)",
                if (isCs) {
                    "• Quick Settings Tile (QuickLogTileService): Přidejte dlaždici do horní roletky Androidu — jedním klepnutím spustíte/zastavíte logování bez otevírání aplikace.\n" +
                    "• Domovský Widget (TelemetryWidgetProvider): Zobrazuje živý stav záznamu, počet bodů, RSRP SIM 1 a Risk Index spoofingu s tlačítky Start / Stop.\n" +
                    "• Průběžná trasa na pozadí: Od spuštění aplikace kreslí Mapa živou trasu (až několik tisíc bodů), i když zrovna neběží zápis relace do DB."
                } else {
                    "• Quick Settings Tile (QuickLogTileService): Add the tile to Android's pull-down shade to Start/Stop logging cleanly without switching apps.\n" +
                    "• Home Screen Widget (TelemetryWidgetProvider): Shows recording state, sample count, SIM 1 RSRP & live Risk Index with instant Start/Stop buttons.\n" +
                    "• Always-On Live Breadcrumb: Map keeps a live trail from app launch even before committing a saved Room session."
                },
                CYAN
            ) + 10f

            y = drawSectionHeading(
                c, y,
                if (isCs) "Jak funguje vzorkovací smyčka & ochrana proti ztrátě dat"
                else "How the Acquisition Loop & Anti-Throttling Architecture Work",
                SLATE
            )

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "Hybridní spoušť zápisu (Čas + Vzdálenost + Waypointy + IMU klid)" else "Hybrid Persistence Trigger (Time + Distance + Waypoints + IMU Rest)",
                if (isCs) {
                    "• Telemetrické enginy běží nepřetržitě s frekvencí ~1 Hz v RAM, aby živé grafy, Radar a bezpečnostní detektory reagovaly okamžitě.\n" +
                    "• Zápis do databáze Room v9 je řízen inteligentní spouští: v režimu Hybrid se řádek uloží po uplynutí nastaveného času (např. 10 s) NEBO po ujetí vzdálenosti (např. 50 m).\n" +
                    "• Pokud telefon leží nehybně na stole nebo stojíte na křižovatce (≥ 4 s bez pohybu dle IMU) a je zapnutý Smart Stationary Filter, zápis se pozastaví (odznak IMU KLID) — šetří místo i baterii bez ztráty bezpečnostního dohledu."
                } else {
                    "• Hardware engines continuously stream at ~1 Hz in RAM so live gauges, SkyPlot, and security detectors react instantaneously.\n" +
                    "• Database commits use smart throttling: in Hybrid mode a row saves once the timer elapses (e.g., 10s) OR Haversine distance exceeds threshold (e.g., 50 m).\n" +
                    "• When Smart Stationary Filter detects ≥ 4s rest on IMU sensors, redundant identical rows are suppressed ('IMU STILL') while real-time threat monitoring remains fully active."
                },
                LIGHT_BG, CYAN, 8.6f, 7.9f
            ) + 10f

            y = drawSectionHeading(
                c, y,
                if (isCs) "Přehled oprávnění Androidu & garance 100% soukromí"
                else "Android Permissions & Least-Privilege Privacy Matrix",
                PURPLE
            )
            val pHeaders = if (isCs) listOf("Oprávnění", "Typ", "Účel a striktní omezení přístupu")
            else listOf("Permission", "Scope", "Purpose & Strict Privacy Boundary")
            val pRows = if (isCs) listOf(
                listOf("ACCESS_FINE_LOCATION", "Runtime", "Hardware GPS_PROVIDER, surová GNSS měření (AGC, Doppler, ADR), NMEA & mobilní buňky."),
                listOf("ACCESS_BACKGROUND_LOCATION", "Runtime", "Umožňuje pokračovat v záznamu polohy a buněk po zhasnutí obrazovky či přepnutí aplikace."),
                listOf("READ_PHONE_STATE", "Runtime", "Pouze čtení názvů Dual-SIM operátorů / subId. Žádný přístup k hovorům, SMS ani IMSI/IMEI."),
                listOf("ACTIVITY_RECOGNITION", "Runtime", "Hardwarový krokoměr (Android 10+) pro IMU filtr klidu a detekci falešné rychlosti chůze."),
                listOf("BLUETOOTH_CONNECT", "Runtime", "Volitelné párování externího Bluetooth SPP NMEA přijímače (Android 12+)."),
                listOf("FOREGROUND_SERVICE*", "Manifest", "Spuštění služby TelemetryLoggingService (location|dataSync|connectedDevice) na popředí."),
                listOf("USE_BIOMETRIC / INTERNET", "Manifest", "Biometrický zámek při startu; síť jen pro dlaždice OSM, SNTP UDP:123, ping 8.8.8.8:53 a volitelný BTS lookup.")
            ) else listOf(
                listOf("ACCESS_FINE_LOCATION", "Runtime", "Hardware GPS_PROVIDER fixes, raw GnssMeasurements (AGC, Doppler, ADR), NMEA & CellInfo."),
                listOf("ACCESS_BACKGROUND_LOCATION", "Runtime", "Sustains foreground drive-test GNSS/Cell logging with screen turned off or minimized."),
                listOf("READ_PHONE_STATE", "Runtime", "Resolves Dual-SIM carrier names & subId only. Zero access to calls, SMS, contacts, or IMEI."),
                listOf("ACTIVITY_RECOGNITION", "Runtime", "Hardware STEP_DETECTOR (Android 10+) for IMU stationary filter and walking spoofing cross-check."),
                listOf("BLUETOOTH_CONNECT", "Runtime", "Optional pairing with external Bluetooth SPP NMEA reference receivers (Android 12+)."),
                listOf("FOREGROUND_SERVICE*", "Manifest", "Runs TelemetryLoggingService uninterrupted with screen off or app minimized."),
                listOf("USE_BIOMETRIC / INTERNET", "Manifest", "Optional startup BiometricPrompt; network used strictly for OSM tiles, SNTP UDP:123, ping & opt-in BTS lookup.")
            )
            drawTable(c, y, pHeaders, pRows, listOf(0.30f, 0.12f, 0.58f), PURPLE, fontSize = 7.25f, cellPadV = 3.2f)

            drawPageFooter(c, 3, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 4: Tab 1 (Overview) Detailed Guide
    // =========================================================================
    private fun drawPage4OverviewTab(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(4, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 1 • ZÁLOŽKA 1: PŘEHLED (ŽIVÝ TELEMETRICKÝ HUD)"
                else "CHAPTER 1 • TAB 1: OVERVIEW (LIVE TELEMETRY HUD)"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Ovládací karta záznamu, stopky a telemetrické bloky"
                else "Recording Control Banner, Chronometer & HUD Blocks",
                EMERALD
            )

            y = drawParagraph(
                c, y,
                if (isCs) {
                    "První záložka („Přehled“) slouží jako hlavní přístrojová deska v terénu. Horní karta mění barvu podle stavu služby TelemetryLoggingService (zelená = aktivní záznam, jantarová = pozastaveno, tmavá = neaktivní) a zobrazuje živý stav všech kritických snímačů."
                } else {
                    "The Overview tab acts as the primary field cockpit. Its top control card shifts tint dynamically with TelemetryLoggingService state (emerald = active, amber = paused, dark = idle) while summarizing GNSS, Dual-SIM, barometer, and battery telemetry."
                }
            ) + 6f

            val cards = if (isCs) listOf(
                "1. Tlačítka Spustit / Pozastavit / Pokračovat / Stop & optimalizace baterie" to
                    "• Spustit: Vytvoří novou relaci LogSession v Room v9 a spustí nepřerušovaný servis na pozadí.\n" +
                    "• Pozastavit / Pokračovat: Udržuje otevřenou relaci (stejné sessionId), ale dočasně přeruší zápis bodů (např. při zastávce).\n" +
                    "• Banner baterie: Pokud systém Android optimalizuje baterii aplikace, karta zobrazí varování s přímým odkazem na výjimku.",
                "2. Stopky, ujetá vzdálenost, handovery HO SIM1 / SIM2 & odznak IMU KLID" to
                    "• Stopky (HH:MM:SS), čítač uložených vzorků a Haversine ujetá vzdálenost (km).\n" +
                    "• HO SIM1 / SIM2: Samostatné počítadlo změn buňky (Cell ID nebo PCI/RAT) pro každý slot i celkový součet.\n" +
                    "• Odznak „IMU KLID • Hold“: Svítí, pokud je zapnutý Smart Stationary Filter a telefon leží ≥ 4 s v klidu – potlačuje duplicitní body.",
                "3. Ruční & Automatické Waypointy (+ Značka, F12)" to
                    "• Ruční značka (+ Značka): Okamžitě uloží bod s vybraným štítkem (Tunel, Rušení, BTS, vlastní poznámka) mimo hlavní časový interval.\n" +
                    "• Automatické waypointy (F12): Služba sama označí výpadek signálu (AUTO_OUTAGE), kritický bezpečnostní alarm (AUTO_CRITICAL) a skokovou změnu technologie RAT (AUTO_RAT) pro rychlé filtrování v Historii.",
                "4. Režim „Jízda“ (Driving Mode) & Volba ukládaných položek (Položky)" to
                    "• Čip Jízda: Přepne rozhraní na 6 velkých vysoce kontrastních dlaždic (≥ 28 sp): Rychlost, RSRP S1, RSRP S2, Satelity, Risk Index a Značky jedním klepnutím.\n" +
                    "• Tlačítko Položky (Fields): Umožňuje selektivně zapínat/vypínat ukládané datové skupiny (GNSS, SIM 1/2, sousedé, senzory, ping a logSpoofing).",
                "5. Karta GNSS & Dual-SIM HUD (Ochrana proti neplatným hodnotám)" to
                    "• Pokud má přijímač < 4 družice ve fixu (nebo fix vypršel po 2,5–10 s), HUD čistě zobrazí „—“ místo zamrzlých starých čísel rychlosti či DOP.\n" +
                    "• Rozlišuje počet unikátních fyzických družic vs. celkový počet rádiových signálů (např. 18 unik. / 30 signálů L1+L5) a pruhy SIM 1 / SIM 2 s agregací CA:.\n" +
                    "• Doplněno kartou Barometru (hPa + výška s ruční kalibrací QNH), napětím/teplotou baterie a Socket Pingem na 8.8.8.8:53 přes mobilní síť."
            ) else listOf(
                "1. Start / Pause / Resume / Stop Controls & Battery Exemption" to
                    "• Start: Opens a new LogSession in Room v9 and begins background foreground-service acquisition.\n" +
                    "• Pause / Resume: Keeps the active sessionId open while halting DB commits (useful at stops).\n" +
                    "• Battery Banner: Warns when Android Doze/battery optimization threatens background recording with a direct settings shortcut.",
                "2. Chronometer, Odometer, HO SIM1 / SIM2 & IMU STILL Hold Badge" to
                    "• Live HH:MM:SS timer, persisted sample counter, and cumulative Haversine trip odometer (km).\n" +
                    "• HO SIM1 / SIM2: Independent serving Cell ID handover counters per SIM slot plus combined total.\n" +
                    "• 'IMU STILL • Hold' Badge: Illuminates when Smart Stationary Filter detects ≥ 4s rest, pausing redundant stationary commits.",
                "3. Manual & Categorized Auto-Waypoints (+ Mark, F12)" to
                    "• Manual (+ Mark): Commits an instant annotated sample (Tunnel, Interference, BTS, or custom text) bypassing timer/distance throttling.\n" +
                    "• Auto-Waypoints (F12): Automatically flags signal loss (AUTO_OUTAGE), critical security alerts (AUTO_CRITICAL), and RAT shifts (AUTO_RAT).",
                "4. Driving Mode Toggle & Selective Field Recording (Fields)" to
                    "• Drive Chip: Replaces scrolling cards with 6 high-visibility tiles (≥ 28 sp): Speed, SIM 1 RSRP, SIM 2 RSRP, Satellites, Risk Score & one-tap markers.\n" +
                    "• Fields Button: Granular toggle dialog enabling/disabling GNSS, SIM 1/2, neighbors, IMU/baro sensors, ping RTT, and security JSON snapshots.",
                "5. Filtered GNSS & Dual-SIM HUD Readouts" to
                    "• Stale Suppression: Whenever < 4 SVs are locked or fix ages out (2.5–10s), speed and DOP display cleanly as '—' rather than stale figures.\n" +
                    "• Displays unique physical satellites vs. total L1+L5 signals, stacked SIM 1 / SIM 2 RSRP bars with CA:, Barometer QNH, Battery °C/mV, and cellular TCP/53 Ping RTT."
            )
            for ((idx, pair) in cards.withIndex()) {
                val accent = when (idx) {
                    0 -> EMERALD
                    1 -> CYAN
                    2 -> AMBER
                    3 -> PURPLE
                    else -> SLATE
                }
                y = drawKeyValueRowBox(c, y, pair.first, pair.second, LIGHT_BG, accent, 8.6f, 7.9f) + 6f
            }

            drawPageFooter(c, 4, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 5: Tab 2 (Cellular RF) — DSDS, 5G NSA/SA, Bitwise IDs, CA & Neighbors
    // =========================================================================
    private fun drawPage5CellularRfTab(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(5, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 2.1 • ZÁLOŽKA 2: RF PARAMETRY (DSDS, 5G NSA/SA & CA)"
                else "CHAPTER 2.1 • TAB 2: CELLULAR RF (DSDS, 5G NSA/SA & CA)"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Izolace Dual-SIM DSDS a dekódování generací 4G / 5G NSA / 5G SA"
                else "Dual-SIM DSDS Slot Isolation & 4G / 5G NSA / 5G SA Decoder",
                EMERALD
            )

            y = drawParagraph(
                c, y,
                if (isCs) {
                    "Záložka „RF parametry“ (Mobily) používá horní přepínač slotů [ SIM 1 | SIM 2 | Obě SIM ]. Engine CellularTelemetryEngine váže pro každé subscriptionId samostatný TelephonyManager a TelephonyCallback, čímž striktně odděluje aktivní datovou SIM (DATA AKTIVNÍ / RRC Connected) od pohotovostní SIM (HLAS & SMS / DSDS Standby)."
                } else {
                    "The Cellular RF tab features a top selector [ SIM 1 | SIM 2 | Both SIMs ]. CellularTelemetryEngine creates a dedicated TelephonyManager and TelephonyCallback per subscriptionId, strictly isolating the active data SIM (DATA ACTIVE / RRC Connected) from the standby slot (VOICE & SMS / DSDS Standby)."
                }
            ) + 6f

            y = drawTwoColumnCards(
                c, y,
                if (isCs) "Stavy 5G NSA vs. 5G SA (3GPP)" else "5G NSA vs. 5G SA Classification",
                if (isCs) {
                    "• 5G NSA (EN-DC LTE Kotva): Primární buňka je LTE (anchor) s indikací DCNR / OVERRIDE_NR_NSA, ale sekundární NR větev zatím spí.\n" +
                    "• 5G NSA (EN-DC NR Aktivní): Aktivní sekundární NR buňka nebo PhysicalChannelConfig NR či živé metriky SS-RSRP/CSI-RSRP.\n" +
                    "• 5G SA (Standalone): Čistá 5G buňka CellInfoNr bez LTE kotvy; zobrazuje SS-RSRP, SS-RSRQ, SS-SINR i CSI-RSRP/RSRQ/SINR."
                } else {
                    "• 5G NSA (EN-DC LTE Anchor): Serving cell is LTE with OVERRIDE_NR_NSA / non-restricted DCNR while the NR leg is idle.\n" +
                    "• 5G NSA (EN-DC NR Active): Registered secondary NR cell, NR PhysicalChannelConfig, or live SS-RSRP/CSI-RSRP signals.\n" +
                    "• 5G SA (Standalone): Pure CellInfoNr serving cell without an LTE anchor, exposing SS-* and CSI-* beam metrics."
                },
                CYAN,
                if (isCs) "Intuitivní význam rádiových metrik LTE & NR" else "Intuitive Meaning of Core RF Metrics",
                if (isCs) {
                    "• RSRP / SS-RSRP (dBm): Výkon čistého referenčního signálu (−45 silný až −130 dBm slabý) — neobsahuje provoz ani šum.\n" +
                    "• RSSI (dBm): Celkový součet energie v celém kanálu (užitečný signál + ostatní uživatelé + případná rušička).\n" +
                    "• RSRQ (dB): Podíl N × RSRP / RSSI (−3 čistý kanál až −20 dB silně zatížený).\n" +
                    "• SINR (dB) & CQI (1–15): Odstup signálu od šumu a rušení + index modulace."
                } else {
                    "• RSRP / SS-RSRP (dBm): Pure reference-signal power (−45 strong to −130 dBm edge), excluding traffic and noise.\n" +
                    "• RSSI (dBm): Total wideband energy across the channel (signal + traffic + potential interference).\n" +
                    "• RSRQ (dB): Ratio N × RSRP / RSSI (−3 dB clean to −20 dB congested).\n" +
                    "• SINR (dB) & CQI (1–15): Signal-to-Interference-plus-Noise Ratio & Channel Quality Indicator."
                },
                EMERALD
            ) + 7f

            y = drawSectionHeading(
                c, y,
                if (isCs) "Bitový rozklad Cell ID (ECI/NCI), kmitočty (EARFCN) a CA"
                else "Bitwise Cell ID (ECI/NCI), Frequency (EARFCN) & CA Math",
                AMBER
            )

            y = drawLatexFormulaBox(
                c, y,
                if (isCs) "Bitový rozklad 28bitového LTE ECI, 36bitového 5G NR NCI & výpočet EARFCN"
                else "Bitwise 28-bit LTE ECI, 36-bit 5G NR NCI & 3GPP EARFCN Frequency Equations",
                listOf(
                    LatexEq(
                        "\\mathrm{eNB}_{\\mathrm{ID}} = \\mathrm{ECI} \\gg 8, \\qquad \\mathrm{Sector}_{\\mathrm{ID}} = \\mathrm{ECI} \\mathbin{\\&} \\mathrm{FF}_{16}",
                        "1",
                        if (isCs) "28bitové LTE ECI" else "28-bit LTE ECI"
                    ),
                    LatexEq(
                        "\\mathrm{gNB}_{\\mathrm{ID}} = \\mathrm{NCI} \\gg \\left(36 - L_{\\mathrm{gNB}}\\right), \\qquad L_{\\mathrm{gNB}} \\in [22,\\, 32]\\;\\mathrm{bit}",
                        "2",
                        if (isCs) "36bitové 5G NR NCI dle PLMN" else "36-bit 5G NR NCI per PLMN"
                    ),
                    LatexEq(
                        "f_{\\mathrm{DL}} = F_{\\mathrm{DL,low}} + 0.1\\left(N_{\\mathrm{DL}} - N_{\\mathrm{Offs,DL}}\\right) \\;\\; [\\mathrm{MHz}]",
                        "3",
                        if (isCs) "např. B3: 1805 + 0,1·(N_DL − 1200)" else "e.g. B3: 1805 + 0.1·(N_DL − 1200)"
                    )
                ),
                AMBER,
                eqFontSize = 9.2f
            ) + 7f

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "Proč se ID buňky dělí bitovým posunem & co dělá Carrier Aggregation (CA)" else "Why Cell IDs Split Bitwise & How Carrier Aggregation (CA) Works",
                if (isCs) {
                    "• Operátor nevysílá zvlášť číslo stožáru a sektoru, nýbrž jedno velké binární číslo (ECI v LTE, NCI v 5G). Horních 20 bitů určuje fyzický stožár (eNodeB/gNodeB) a spodní bity konkrétní anténní sektor (směr 0°, 120°, 240°) — proto můžeme v DB seskupit všechny sektory téhož stožáru.\n" +
                    "• Carrier Aggregation (CA): Aplikace čte PhysicalChannelConfig (Android 9+) a ServiceState. Rozlišuje hlavní nosnou PCC, přidaná LTE pásma SCC1/SCC2 i 5G SCG a sčítá pásmo v MHz (např. B3+B20+n78 • 100 MHz)."
                } else {
                    "• Networks pack base-station ID and sector direction into a single binary integer (28-bit LTE ECI or 36-bit 5G NCI). Right-shifting isolates the physical tower (eNodeB/gNodeB), while masking extracts the antenna sector — letting the app group co-located cells.\n" +
                    "• Carrier Aggregation (CA): Parses PhysicalChannelConfig (Android 9+) to separate PCC, LTE SCC1/SCC2, and 5G NR SCG carriers, summing total MHz bandwidth."
                },
                LIGHT_BG, CYAN, 8.3f, 7.6f
            ) + 6f

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "Sousední buňky (Neighbors) & porovnání ΔdB s obsluhující" else "Neighbor Cells Filter & Serving Delta (ΔdB)",
                if (isCs) {
                    "Tabulka sousedů obsahuje filtrační čipy [ Vše | 4G LTE | 5G NR ], řadí buňky sestupně podle RSRP a zobrazuje PCI, EARFCN/NR-ARFCN, pásmo, kmitočet a rozdíl Δ = RSRP_soused − RSRP_obslužná. Okamžitě tak odhalíte blížící se handover nebo nulové sousedy u IMSI Catcheru."
                } else {
                    "Includes quick filter chips [ All | 4G LTE | 5G NR ] sorted by RSRP descending, showing PCI, EARFCN/NR-ARFCN, band, MHz, and Δ = RSRP_neighbor − RSRP_serving to spot pending handovers or empty-neighbor Stingrays."
                },
                LIGHT_BG, PURPLE, 8.3f, 7.6f
            )

            drawPageFooter(c, 5, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 6: Czech BTS Database, 9 Importers, MOCN, TA Geometry (Fig. 2)
    // =========================================================================
    private fun drawPage6BtsDbAndTaGeometry(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(6, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 2.2 • DATABÁZE BTS ČR, MOCN & GEOMETRIE TA"
                else "CHAPTER 2.2 • CZECH BTS REGISTRY, MOCN & TA GEOMETRY"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Databáze BTS ČR (T-Mobile / O2 / Vodafone) a 9 formátů importu"
                else "Czech BTS Registry (23001/02/03), MOCN & 9-Format Streaming Importer",
                CRIMSON
            )

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "9 streamovaných vstupních formátů & ochrana priority souřadnic" else "9 Streaming Import Formats & Coordinate Priority Ranking",
                if (isCs) {
                    "Správce DB BTS (tlačítko v Přehledu, RF nebo Nastavení) importuje miliony řádků bez přetečení paměti: CSV (GSMweb CP1250/UTF-8), NetMonster .ntm, CLF v3/v4, CellMapper CSV/logs, KML, GPX, GeoJSON, OpenCelliD 230.csv.gz i ZIP archivy. Podporuje vložení DMS souřadnic přímo z mapy GSMweb („Loc: 49°20'36.18\\\"N 16°24'34.73\\\"E“)."
                } else {
                    "Streams multi-million-row datasets without OOM: GSMweb CSV (CP1250/UTF-8), NetMonster .ntm, CLF v3/v4, CellMapper CSV/logs, KML, GPX, GeoJSON, OpenCelliD 230.csv.gz, and .zip archives. Also parses DMS/DM coordinates pasted from maps."
                },
                LIGHT_BG, CRIMSON
            ) + 5f

            val pHeaders = if (isCs) listOf("Zdroj souřadnic (coordSource)", "Priorita", "Typ & typická přesnost")
            else listOf("Coordinate Source", "Priority", "Classification & Accuracy")
            val pRows = if (isCs) listOf(
                listOf("MANUAL", "100", "Přesný stožár — ruční GPS/DMS zadání uživatelem (~1–5 m)"),
                listOf("CLF / NTM / KML / GPX / GEOJSON / DEMO", "85", "Přesný stožár — ověřené souřadnice z komunitního exportu (~5–20 m)"),
                listOf("RUIAN (ČÚZK GeocodeSOE)", "80", "Přesný stožár — oficiální registr adres ČR pouze s ulicí/č.p. (~2–10 m)"),
                listOf("OSM_MAST (Overpass API)", "75", "Přesný stožár — mimo zastavěné adresy (kopce, vysílače, věže ~10 m)"),
                listOf("CELLMAPPER / BEACONDB / OPENCELLID", "70 / 45 / 40", "Hrubý centroid buňky z naměřených logů (~500–3 500 m)")
            ) else listOf(
                listOf("MANUAL", "100", "Exact mast — user-verified GPS or pasted DMS coordinates (~1–5 m)"),
                listOf("CLF / NTM / KML / GPX / GEOJSON / DEMO", "85", "Exact mast — imported tower coordinates (~5–20 m)"),
                listOf("RUIAN (ČÚZK GeocodeSOE)", "80", "Exact mast — official Czech cadastre street+number (~2–10 m)"),
                listOf("OSM_MAST (Overpass API)", "75", "Exact mast — rural hills/masts/water-towers from OSM (~10 m)"),
                listOf("CELLMAPPER / BEACONDB / OPENCELLID", "70 / 45 / 40", "Coarse coverage centroid from crowd-sourced logs (~500–3,500 m)")
            )
            y = drawTable(c, y, pHeaders, pRows, listOf(0.37f, 0.11f, 0.52f), SLATE, fontSize = 7.1f, cellPadV = 2.6f) + 7f

            y = drawBtsTaGeometryDiagram(c, y, isCs) + 7f

            y = drawLatexFormulaBox(
                c, y,
                if (isCs) "Geodetická vzdálenost (Haversine), Timing Advance & F13 Autokalibrace TA"
                else "Haversine Geodesic Range, Timing Advance & F13 Auto-TA Calibration",
                listOf(
                    LatexEq(
                        "a = \\sin^{2}\\!\\left(\\frac{\\Delta\\varphi}{2}\\right) + \\cos\\varphi_1\\cos\\varphi_2\\sin^{2}\\!\\left(\\frac{\\Delta\\lambda}{2}\\right), \\qquad d_{\\mathrm{BTS}} = 2\\,R_{\\oplus}\\,\\arctan2\\!\\left(\\sqrt{a},\\,\\sqrt{1-a}\\right)",
                        "4",
                        if (isCs) "R⊕ = 6 371 000 m" else "R⊕ = 6,371,000 m"
                    ),
                    LatexEq(
                        "d_{\\mathrm{TA}} = \\mathrm{TA}\\cdot\\Delta d_{\\mathrm{step}}, \\qquad \\Delta d_{\\mathrm{step}} \\in \\{78.12\\;\\mathrm{m}\\;(1\\times),\\; 156.24\\;\\mathrm{m}\\;(2\\times)\\}",
                        "5"
                    ),
                    LatexEq(
                        "r_{\\mathrm{TA}} = \\frac{d_{\\mathrm{BTS}}}{\\mathrm{TA}\\cdot 78.12} \\;\\Rightarrow\\; \\mathrm{Mode} = 2\\times \\quad \\mathrm{if}\\; \\mathrm{median}(r_{\\mathrm{TA}}) \\in [1.7,\\, 2.3]",
                        "6",
                        if (isCs) "F13: N ≥ 20, ≥ 3 buňky" else "F13: N ≥ 20, ≥ 3 cells"
                    )
                ),
                AMBER,
                eqFontSize = 9.0f,
                footerLegend = if (isCs) {
                    "MOCN sdílení: 23001 (T-Mobile) ↔ 23002 (O2/CETIN) záloha + související sektory téhož eNodeB."
                } else {
                    "MOCN sharing: 23001 (T-Mobile) ↔ 23002 (O2/CETIN) fallback + co-located eNodeB sibling bands."
                }
            ) + 6f

            y = drawParagraph(
                c, y,
                if (isCs) {
                    "Křížové párování DB BTS postupuje hierarchicky: přesné CI → CI partnera MOCN (sdílená síť CETIN mezi T-Mobile a O2) → shoda PCI+TAC → ostatní pásma téhož stožáru eNodeB. Každý novější import respektuje prioritu souřadnic (přesný RÚIAN/MANUAL údaj nikdy nebude přepsán hrubým centroidem)."
                } else {
                    "BTS lookup resolves hierarchically: exact CI → CETIN MOCN partner CI (shared T-Mobile/O2 infrastructure) → PCI+TAC match → sibling eNodeB sectors. Higher-priority exact coordinates are never overwritten by coarser crowd-sourced centroids."
                },
                fontSize = 8.0f
            )

            drawPageFooter(c, 6, totalPages, isCs)
        }
    }
}
