package com.example.export

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.example.R
import com.example.export.ManualPdfStyle.AMBER
import com.example.export.ManualPdfStyle.AMBER_BG
import com.example.export.ManualPdfStyle.BODY_TOP_Y
import com.example.export.ManualPdfStyle.CRIMSON
import com.example.export.ManualPdfStyle.CRIMSON_BG
import com.example.export.ManualPdfStyle.CYAN
import com.example.export.ManualPdfStyle.CYAN_BG
import com.example.export.ManualPdfStyle.DARK_NAVY
import com.example.export.ManualPdfStyle.EMERALD
import com.example.export.ManualPdfStyle.EMERALD_BG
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
import com.example.export.ManualPdfStyle.drawCalloutCard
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
import com.example.export.ManualPdfStyle.withAlpha

internal object UserManualPdfPagesFront {

    fun drawPages1To7(
        context: Context,
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        drawPage1Cover(context, sink, isCs, totalPages)
        drawPage2PocketFieldCard(sink, isCs, totalPages, pageNumber = 2)
        drawPage3TocAndIndex(sink, isCs, totalPages)
        drawPage4QuickStartAndPermissions(sink, isCs, totalPages)
        drawPage5OverviewTab(sink, isCs, totalPages)
        drawPage6CellularRfTab(sink, isCs, totalPages)
        drawPage7BtsDbAndTaGeometry(sink, isCs, totalPages)
    }

    /**
     * Entry point for Page 1 of the standalone 2-page Quick Guide PDF (M17).
     */
    fun drawQuickGuidePage1(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalQuickPages: Int
    ) {
        drawPage2PocketFieldCard(sink, isCs, totalQuickPages, pageNumber = 1)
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
            c.drawText("GNSS & Net Logger v1.11", tx, 41f, textPaint(19f, Color.WHITE, bold = true))
            c.drawText(
                if (isCs) "Uživatelský manuál & technický popis výpočetních modelů ($totalPages stran)"
                else "User Manual & Technical Reference of Measurement Models ($totalPages Pages)",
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
                if (isCs) "100 % lokální architektura • Room v10 + SQLCipher • 31 forenzních kontrol • Zero-Cloud"
                else "100% On-Device Architecture • Room v10 + SQLCipher • 31 Forensic Checks • Zero-Cloud",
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
                listOf("1. Přehled\n(Měření)", "Centrální HUD &\novládání záznamu", "Start/Pauza/Stop na pozadí, stopky, km, HO SIM1/2, ruční i auto waypointy, režim Jízda (6 velkých dlaždic), filtr ukládaných polí, RSRP/GNSS/baro/ping HUD."),
                listOf("2. RF parametry\n(Mobily)", "Dual-SIM DSDS &\ndatabáze BTS ČR", "Izolace Data vs. Standby, 4G/5G NSA/SA (SS & CSI), rozklad CA (PCC/SCC/SCG), párování BTS ČR (23001/02/03 + MOCN), ΔTA, Auto-TA, FSPL, sousedé LTE/NR."),
                listOf("3. Satelity\n(GNSS)", "Vícepásmový GNSS\n& Raw logování", "GPS/GAL/GLO/BDS/QZSS/SBAS/NavIC, SkyPlot (podle konstelace / C/N0), HDOP/VDOP/PDOP, geoid N, Doppler, AGC jamming, NMEA, Raw .txt / RINEX 3.03 & BT NMEA."),
                listOf("4. Mapa\n(OSM)", "Geo-vizualizace &\n50m heatmapa", "OSM cache prohlížených dlaždic + import .mbtiles (Pouze offline), vrstva BTS ČR + Jen BTS, RF linky, barevné stopy (RSRP/ΔS1-S2/Rychlost/Sat/PDOP/Přesnost), 50m mřížka & Replay."),
                listOf("5. Grafy\n(Charts)", "Časové průběhy &\nPorovnání", "11 dotykových grafů v reálném čase i při přehrávání, synchronní kurzor s Mapou a režim Porovnání (SIM 1 vs. SIM 2 nebo Relace A vs. Relace B)."),
                listOf("6. Podvody\n(Spoofing)", "Bezpečnostní štít\n(31 kontrol)", "Risk Index (0–100 %), profily (AUTO–INDOOR), 3× čas (GNSS/NITZ/NTP), fyzika TA vs. FSPL, IMSI Catcher skóre, Geohash mapa buněk (≥ 5 dnů), deník incidentů & Demo útoky."),
                listOf("7. Historie\n(History)", "Analytika relací,\nReplay & Exporty", "Vyhledávání, analytika (RAT podíly, histogramy, %/h), zpětné přehodnocení rizika, bodový prohlížeč od #1, přenosná záloha ZIP (AES-GCM v2) & 7 exportů.")
            ) else listOf(
                listOf("1. Overview", "Telemetry HUD &\nrecording control", "Background Start/Pause/Stop service, chronometer, odometer, HO SIM1/2, manual & auto waypoints, Driving Mode (6 tiles), selective Fields, GNSS/Dual-SIM/Baro/Ping HUD."),
                listOf("2. Cellular RF", "Dual-SIM DSDS &\nCzech BTS DB", "Data vs. Standby isolation, 4G/5G NSA/SA (SS & CSI), CA decoder (PCC/SCC/SCG), BTS matching (23001/02/03 + MOCN), ΔTA, Auto-TA, FSPL & LTE/NR neighbors."),
                listOf("3. GNSS", "Multi-band GNSS\n& Raw logging", "GPS/GAL/GLO/BDS/QZSS/SBAS/NavIC, SkyPlot (Constellation / C/N0), HDOP/VDOP/PDOP, Geoid N, Doppler, AGC jamming, NMEA, Raw .txt / RINEX 3.03 & BT NMEA."),
                listOf("4. Map", "OSM cache, MBTiles\n& 50m heatmap", "OSM viewed-tile cache + .mbtiles import (Offline-only), Czech BTS pins + BTS Only mode, RF links, colored tracks (RSRP/ΔS1-S2/Speed/Sats/PDOP/Acc), 50m grid & Replay."),
                listOf("5. Charts", "Waveforms &\nCompare Mode", "11 touch-scrubbing charts (live & replay), Map-synced cursor, plus Compare Mode (SIM 1 vs. SIM 2 or historical Session A vs. Session B)."),
                listOf("6. Spoofing", "Security Shield\n(31 forensic checks)", "Risk Index (0–100%), Profiles (AUTO–INDOOR), 3-clock UTC (GNSS/NITZ/NTP), TA vs. FSPL physics, IMSI Catcher score, Geohash cell map (≥ 5 days), Incident log & Demo simulator."),
                listOf("7. History", "Session analytics,\nReplay & Exports", "Search, analytics (RAT share, histograms, %/h), historical re-evaluation, point inspector #1+, cross-device AES-GCM v2 ZIP backup & 7 export formats.")
            )

            drawTable(c, y, headers, rows, listOf(0.18f, 0.22f, 0.60f), DARK_NAVY, fontSize = 7.3f, cellPadV = 3.5f)
            drawPageFooter(c, 1, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 2 (and Quick Guide Page 1): Field Quick Pocket Card (M17)
    // =========================================================================
    private fun drawPage2PocketFieldCard(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int,
        pageNumber: Int
    ) {
        sink.drawPage(pageNumber, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPESNÍ KARTA DO TERÉNU (RYCHLÝ PŘEHLED) • OVLÁDÁNÍ, STAVY & ALARM"
                else "FIELD QUICK POCKET CARD • CONTROLS, STATUS COLORS & ALARM RESPONSE"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Rychlá obsluha v terénu (1stránkový tahák)"
                else "Field Operations at a Glance (1-Page Quick Reference)",
                EMERALD
            )

            y = drawTwoColumnCards(
                c, y,
                if (isCs) "Ovládání záznamu & Rychlé zkratky" else "Recording Controls & Field Shortcuts",
                if (isCs) {
                    "• Spustit / Pauza / Pokračovat / Stop: Řídí trvalou službu na pozadí i při zhasnutém displeji.\n" +
                    "• + Značka (Waypoint): Okamžitě uloží bod (Tunel, Rušení, BTS, vlastní text).\n" +
                    "• Režim Jízda: 6 velkých dlaždic (SIM 1 RSRP, SIM 2 RSRP, Síť/Pásmo, Satelity, Přesnost GNSS, Risk Index) + Start/Pauza, +Značka, Konec.\n" +
                    "• QS Dlaždice & Widget: Start/Stop jedním klepnutím z roletky nebo plochy."
                } else {
                    "• Start / Pause / Resume / Stop: Controls foreground service continuously with screen off.\n" +
                    "• + Mark (Waypoint): Saves an immediate tagged sample (Tunnel, Interference, BTS, note).\n" +
                    "• Driving Mode: 6 large tiles (SIM 1 RSRP, SIM 2 RSRP, Net/Band, Satellites, GNSS Acc, Risk Index) + Start/Pause, +Mark, Stop buttons.\n" +
                    "• QS Tile & Widget: One-tap Start/Stop from Quick Settings or Home Screen."
                },
                EMERALD,
                if (isCs) "Stavy bezpečnosti & Barvy Risk Indexu" else "Security Severity & Risk Index Colors",
                if (isCs) {
                    "• OK (Zelená, 0 %): Všechna měření odpovídají fyzikálním modelům.\n" +
                    "• INFO (Modrá, 0 %): Informativní nález (např. VPN, jednorázový skok BT UTC).\n" +
                    "• WARNING (Jantarová, 25–64 %): Podezřelá odchylka — ověřte souvislosti.\n" +
                    "• CRITICAL (Červená, ≥ 65 %): Silný rozpor ve fyzice nebo souběh hrozeb.\n" +
                    "• NOT_EVALUATED (Šedá, 0 %): Chybí vstup HAL/DB nebo vypnuto v Nastavení."
                } else {
                    "• OK (Green, 0%): Telemetry agrees with all active physical invariants.\n" +
                    "• INFO (Blue, 0%): Advisory condition (e.g., active VPN, single-epoch BT UTC skew).\n" +
                    "• WARNING (Amber, 25–64%): Suspicious anomaly — inspect context & other checks.\n" +
                    "• CRITICAL (Red, ≥ 65%): Strong physical impossibility or multi-check alarm.\n" +
                    "• NOT_EVALUATED (Gray, 0%): Missing HAL/DB/network input or disabled in Settings."
                },
                CRIMSON
            ) + 8f

            y = drawSectionHeading(
                c, y,
                if (isCs) "5 nejdůležitějších forenzních kontrol a co znamenají"
                else "Top 5 Forensic Checks & How to Read Them",
                CYAN
            )

            val topHeaders = if (isCs) listOf("Kontrola", "Co hlídá", "Typická příčina poplachu vs. planý poplach")
            else listOf("Check", "What It Audits", "True Threat vs. Common False Positive")
            val topRows = if (isCs) listOf(
                listOf("1. time_triple_sync", "GNSS vs. OS/NITZ vs. SNTP UDP:123", "Spoofing/Replay času (GNSS ≠ NTP) nebo podvržený NITZ vs. dočasně špatný systémový čas."),
                listOf("2. gnss_agc_jam &\ngnss_cn0_profile", "Zisk AGC & rozptyl C/N0 podle elevace", "RF rušička (pokles AGC ≥ 13 dB) nebo pozemní SDR spoofer (ploché C/N0 > 43,5 dB-Hz) vs. start před zahřátím."),
                listOf("3. sim*_ta_vs_bts &\npower_vs_ta", "Vzdálenost TA vs. stožár BTS & FSPL", "Falešná BTS/opakovač/podvržené GNSS vs. hrubý centroid OpenCelliD či 2× TA krok na modemu."),
                listOf("4. sim*_imsi_catcher", "2G downgrade, 0 sousedů, TAC skoky, ping", "Aktivní Stingray/falešná 2G věž bez internetu vs. slabý okraj pokrytí ve sklepě bez sousedů."),
                listOf("5. gnss_imu_kinematics\n& gnss_gyro_heading", "Klid IMU/baro/kroky/gyro vs. GNSS trasa", "Falešná poloha/rychlost/otočka při jiném reálném pohybu vs. jízda ve vlaku (použijte profil VLAK).")
            ) else listOf(
                listOf("1. time_triple_sync", "GNSS vs. OS/NITZ vs. SNTP UDP:123", "GNSS Replay (GNSS ≠ NTP) or rogue NITZ vs. stale manual OS time."),
                listOf("2. gnss_agc_jam &\ngnss_cn0_profile", "AGC compression & C/N0 vs. elevation", "Broadband jammer (≥ 13 dB AGC drop) or single-antenna SDR spoofer vs. pre-warmup."),
                listOf("3. sim*_ta_vs_bts &\npower_vs_ta", "Speed-of-light TA vs. BTS & FSPL ceiling", "Rogue BTS / illegal repeater / spoofed GNSS vs. coarse centroid or 2× TA modem stepping."),
                listOf("4. sim*_imsi_catcher", "2G fallback, 0 neighbors, TAC hops, ping", "Active Stingray / fake 2G cell blocking internet vs. deep basement single-cell edge."),
                listOf("5. gnss_imu_kinematics\n& gnss_gyro_heading", "IMU rest, baro, steps, gyro ΔYaw vs. GNSS", "Spoofed speed/route while phone rests or turns differently vs. rail travel (use TRAIN).")
            )
            y = drawTable(c, y, topHeaders, topRows, listOf(0.24f, 0.28f, 0.48f), DARK_NAVY, fontSize = 7.15f, cellPadV = 2.8f) + 8f

            y = drawCalloutCard(
                c, y,
                if (isCs) "Postup v 5 krocích při červeném alarmu CRITICAL" else "5-Step Field Action Checklist on CRITICAL Alert",
                if (isCs) {
                    "1. Zachovejte klid: Aplikace používá fyzikální heuristiky, ne soudní důkaz — jeden izolovaný poplach bývá falešný.\n" +
                    "2. Zkontrolujte souběh: Kolik skupin hlásí najednou (GNSS + RF + Čas)? Skutečný útok téměř vždy spustí více kontrol současně.\n" +
                    "3. Porovnejte druhou SIM / jiný telefon & přidejte + Značku s popisem místa (tunel, nádraží, centrum).\n" +
                    "4. U podezření na falešnou BTS zapněte na 10 s Režim Letadlo a zpět — sledujte, zda se telefon přihlásí zpět do 4G/5G.\n" +
                    "5. V Historii označte incident verdiktem (Skutečný / Falešný poplach) a při potřebě exportujte CSV/GeoJSON/RINEX."
                } else {
                    "1. Stay calm: Alerts are heuristic indicators, not standalone proof — a single isolated flag is often a false positive.\n" +
                    "2. Check cross-domain agreement: Did GNSS + Cellular RF + Time trigger together? Real attacks rarely break only one check.\n" +
                    "3. Cross-check with SIM 2 or a second device and tap + Mark to record terrain context (tunnel, station, bridge).\n" +
                    "4. If a rogue BTS is suspected, toggle Airplane Mode for 10s and see if the handset re-attaches normally to 4G/5G.\n" +
                    "5. Label the incident verdict in History (True / False Positive) and export CSV, GeoJSON, and RINEX if archiving evidence."
                },
                CRIMSON_BG.withAlpha(110), CRIMSON, titleSize = 8.8f, bodySize = 7.75f
            ) + 8f

            drawKeyValueRowBox(
                c, y,
                if (isCs) "Rychlá legenda mapy & SkyPlotu (vše v jednom pruhu)" else "Mini Legend Strip (Map Track, BTS & SkyPlot)",
                if (isCs) {
                    "• RSRP: Zelená ≥ −80 dBm  •  Limetková −80..−90  •  Oranžová −90..−105  •  Červená < −105 dBm.\n" +
                    "• BTS & Satelity: TM fialová (23001) • O2 modrá (23002) • VF červená (23003)  |  Satelity: <5 červ., 5–20 oranž., 21–30 žlutá, 31–50 zel., >50 fialová.\n" +
                    "• SkyPlot: ● ve fixu • ○ mimo fix • ◎ zelený kroužek = duální pásmo L5/E5a/B2a."
                } else {
                    "• RSRP: Green ≥ −80 dBm  •  Lime −80..−90  •  Amber −90..−105  •  Red < −105 dBm.\n" +
                    "• BTS & Sats: TM magenta (23001) • O2 blue (23002) • VF red (23003)  |  Sats: <5 Red, 5–20 Amber, 21–30 Yellow, 31–50 Green, >50 Violet.\n" +
                    "• SkyPlot: ● Used in fix • ○ Visible only • ◎ Green halo = Dual-band L5/E5a/B2a."
                },
                LIGHT_BG, CYAN, 8.1f, 7.4f
            )

            drawPageFooter(c, pageNumber, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 3: Comprehensive Table of Contents (27 Pages) & A–Z Subject Index
    // =========================================================================
    private fun drawPage3TocAndIndex(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(3, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "OBSAH MANUÁLU ($totalPages STRAN) • SEZNAM SCHÉMAT & VĚCNÝ REJSTŘÍK"
                else "TABLE OF CONTENTS ($totalPages PAGES) • LIST OF FIGURES & SUBJECT INDEX"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Obsah technického a uživatelského manuálu (strany 1–$totalPages)"
                else "Complete $totalPages-Page Technical & User Manual Contents",
                CYAN
            )

            val tocHeaders = if (isCs) listOf("Str.", "Kapitola / Téma", "Str.", "Kapitola / Téma")
            else listOf("Pg.", "Chapter / Topic", "Pg.", "Chapter / Topic")
            val tocRows = if (isCs) listOf(
                listOf("1", "Titulní strana, filozofie, Obr. 1 & 7 záložek", "15", "6.3 IMU klid, barometr, gyroskop & BTS (17–18)"),
                listOf("2", "Kapesní karta do terénu (1stránkový tahák)", "16", "6.4 Baseband NMEA, fáze ADR & BT GNSS (19)"),
                listOf("3", "Obsah manuálu, schémata, rovnice & rejstřík", "17", "6.5 Trojúhelník 3 hodin UTC & GNSSCLOCK (Obr. 5)"),
                listOf("4", "Rychlý start (krok 0 DB BTS), Tile & oprávnění", "18", "6.6 Timing Advance (ΔTA) & strop FSPL (Obr. 6)"),
                listOf("5", "Kap. 1 • Záložka 1 (Přehled): HUD & Jízda", "19", "6.7 RF rušení, IMSI Catcher, Geohash & síť"),
                listOf("6", "Kap. 2.1 • Záložka 2 (RF): DSDS, 5G & CA", "20", "6.8 Souhrnný katalog všech 31 kontrol"),
                listOf("7", "Kap. 2.2 • Databáze BTS ČR, MOCN & Obr. 2", "21", "6.9 Co dělat při alarmu & plané poplachy"),
                listOf("8", "Kap. 3.1 • Záložka 3 (GNSS): DOP & Obr. 3", "22", "6.10 Kdy kontrola nemůže fungovat (NOT_EVAL.)"),
                listOf("9", "Kap. 3.2 • Raw GNSS, AGC, RINEX & BT Ref", "23", "Kap. 7 • Historie: Analytika, Replay & FP%"),
                listOf("10", "Kap. 4 • Mapa: Cache, .mbtiles, 8 vrstev & 50m", "24", "Kap. 8 • Room v10, SQLCipher, ZIP & 7 exportů"),
                listOf("11", "Kap. 5 • Záložka 5 (Grafy): 11 křivek & Compare", "25", "Kap. 9 • Nastavení & 5 Demo scénářů útoků"),
                listOf("12", "Kap. 6 • Záložka 6 (Podvody): Risk & profily", "26", "Kap. 10 • Barevné legendy, FAQ & síťové cíle"),
                listOf("13", "6.1 Fyzika GNSS #1–#3, AGC & C/N0 (Obr. 4)", "27", "Kap. 11 • Historie verzí, omezení & licence"),
                listOf("14", "6.2 Doppler, dual-band L1+L5 & multi-GNSS", "—", "Viz věcný rejstřík a mapu rovnic (1)–(26) níže")
            ) else listOf(
                listOf("1", "Cover, Philosophy, Fig. 1 & 7-Tab Matrix", "15", "6.3 IMU Rest, Barometer, Gyro & BTS (Eq. 17–18)"),
                listOf("2", "Field Quick Pocket Card (1-Page Reference)", "16", "6.4 Baseband NMEA, Carrier ADR & BT Ref (19)"),
                listOf("3", "Table of Contents, Figures, Equations & Index", "17", "6.5 3-Clock UTC Triangle & GNSSCLOCK (Fig. 5)"),
                listOf("4", "First-Day Quick Start, BTS DB, QS Tile & Perms", "18", "6.6 Timing Advance (ΔTA) & FSPL Ceiling (Fig. 6)"),
                listOf("5", "Ch. 1 • Tab 1 (Overview): HUD & Driving Mode", "19", "6.7 RF Jamming, IMSI Catcher, Geohash & Net"),
                listOf("6", "Ch. 2.1 • Tab 2 (Cellular RF): DSDS, 5G & CA", "20", "6.8 Master Reference Table: All 31 Checks"),
                listOf("7", "Ch. 2.2 • Czech BTS DB, MOCN & Fig. 2", "21", "6.9 Responding to Alerts & False Positives"),
                listOf("8", "Ch. 3.1 • Tab 3 (GNSS): DOP Math & Fig. 3", "22", "6.10 Diagnostic Matrix: NOT_EVALUATED Checks"),
                listOf("9", "Ch. 3.2 • Raw HAL, AGC, RINEX & BT Ref.", "23", "Ch. 7 • Tab 7 (History): Analytics, Replay & FP%"),
                listOf("10", "Ch. 4 • Map: Cache, MBTiles, 8 Layers & 50m", "24", "Ch. 8 • Room v10, SQLCipher, ZIP & 7 Exports"),
                listOf("11", "Ch. 5 • Tab 5 (Charts): 11 Curves & Compare", "25", "Ch. 9 • Settings Reference & 5 Demo Attacks"),
                listOf("12", "Ch. 6 • Tab 6 (Spoofing): Risk & Profiles", "26", "Ch. 10 • Legends, FAQ, Endpoints & Wipe"),
                listOf("13", "6.1 GNSS Detectors #1–#3, AGC & C/N0 (Fig. 4)", "27", "Ch. 11 • Version History, Limits & Licenses"),
                listOf("14", "6.2 Doppler, L1+L5 Dual-Band & Multi-GNSS", "—", "See Subject Index & Eq. Map (1)–(26) below")
            )
            y = drawTable(c, y, tocHeaders, tocRows, listOf(0.055f, 0.445f, 0.055f, 0.445f), DARK_NAVY, fontSize = 6.75f, cellPadV = 1.85f) + 5f

            y = drawTwoColumnCards(
                c, y,
                if (isCs) "Seznam vektorových schémat (Obr. 1–6)" else "List of Technical Figures (Fig. 1–6)",
                if (isCs) {
                    "• Obr. 1 (str. 1): Blokový datový tok HAL → SecurityAnalyzer → Room v10\n" +
                    "• Obr. 2 (str. 7): Geometrie BTS sektoru, okružnice ΔTA a dosah\n" +
                    "• Obr. 3 (str. 8): Polární SkyPlot & profil C/N0 podle elevace\n" +
                    "• Obr. 4 (str. 13): Autentické nebe vs. pozemní SDR spoofer\n" +
                    "• Obr. 5 (str. 17): Trojúhelník 3 hodin UTC (GNSS · NITZ · NTP)\n" +
                    "• Obr. 6 (str. 18): Fyzikální koridor RSRP vs. TA & strop FSPL"
                } else {
                    "• Fig. 1 (p. 1): End-to-End HAL → SecurityAnalyzer → Room v10 Flow\n" +
                    "• Fig. 2 (p. 7): BTS Sector Azimuth, ΔTA Ring & Range Geometry\n" +
                    "• Fig. 3 (p. 8): Polar SkyPlot & Elevation C/N0 Signature\n" +
                    "• Fig. 4 (p. 13): Authentic Multi-GNSS vs. Ground SDR Spoofer\n" +
                    "• Fig. 5 (p. 17): Three-Clock UTC Triangle (GNSS · NITZ · NTP)\n" +
                    "• Fig. 6 (p. 18): RSRP vs. TA Corridor & FSPL Ceiling Boundary"
                },
                CYAN,
                if (isCs) "Mapa číslovaných rovnic (1)–(26)" else "Indexed Equations Map (1)–(26)",
                if (isCs) {
                    "• (1)–(3) str. 6: Bitový rozklad LTE ECI, 5G NCI & kmitočty EARFCN\n" +
                    "• (4)–(6) str. 7: Haversine vzdálenost, ΔTA a autokalibrace 1×/2×\n" +
                    "• (7)–(9) str. 8: 4×4 kovariance DOP (HDOP/VDOP/PDOP) & Geoid N\n" +
                    "• (10)–(13) str. 9: Dopplerův posuv, GnssClock UTC & EMA AGC\n" +
                    "• (14)–(15) str. 12: Agregace Threat Risk Indexu (0.4 / 0.4 / 0.2)\n" +
                    "• (16)–(19) str. 13–16: Disperze C/N0, baro výška, gyro Δψ & NMEA\n" +
                    "• (20)–(26) str. 17–19: SNTP, TA & FSPL strop, RSSI−RSRP & IMSI"
                } else {
                    "• (1)–(3) p. 6: Bitwise LTE ECI, 5G NR NCI & EARFCN Frequency\n" +
                    "• (4)–(6) p. 7: Haversine Range, TA Ring & Auto-TA Calibration\n" +
                    "• (7)–(9) p. 8: 4×4 Covariance DOP Matrix & Geoid Undulation N\n" +
                    "• (10)–(13) p. 9: Doppler Shift, GnssClock UTC & EMA AGC Loop\n" +
                    "• (14)–(15) p. 12: Threat Risk Index Weights (0.4 / 0.4 / 0.2)\n" +
                    "• (16)–(19) pp. 13–16: C/N0 σ, Baro Hypsometry, Gyro Δψ & NMEA\n" +
                    "• (20)–(26) pp. 17–19: SNTP, TA/FSPL Ceiling, RSSI Gap & IMSI"
                },
                EMERALD
            ) + 5f

            y = drawSectionHeading(
                c, y,
                if (isCs) "Věcný rejstřík pojmů, detektorů a zkratek (A–Z)"
                else "Alphabetical Subject, Detector & Acronym Index (A–Z)",
                PURPLE
            )

            val idxHeaders = if (isCs) listOf("Pojem / Zkratka / Detektor", "Str.", "Pojem / Zkratka / Detektor", "Str.")
            else listOf("Term / Detector / Acronym", "Pg.", "Term / Detector / Acronym", "Pg.")
            val idxRows = if (isCs) listOf(
                listOf("ADR (Fáze nosné vlny GNSS)", "9, 16, 20, 22", "IMSI Catcher & 2G Downgrade", "19, 20, 25"),
                listOf("AGC (Automatické řízení zisku)", "9, 13, 20, 22", "IMU (Úspora zápisu vs. Bezp. klid)", "4, 5, 15, 20"),
                listOf("Alarm: postup při CRITICAL", "2, 21", "Kapesní karta (Quick Guide)", "2"),
                listOf("Auto-TA kalibrace (1× / 2×)", "7, 25, 26", "Mock Location (gnss_mock)", "13, 20"),
                listOf("Barometr & QNH výška", "5, 15, 25", "MOCN sdílení (CETIN 23001/02)", "7, 18"),
                listOf("BTS databáze ČR & 9 importů", "4, 7, 18, 26", "NMEA (\$GNGGA/\$GNRMC & BT)", "8, 9, 16"),
                listOf("CA (PCC / SCC / SCG agregace)", "6", "NOT_EVALUATED diagnostika", "2, 22"),
                listOf("C/N0 profil & inverze elevace", "8, 13, 20", "Offline mapy (.mbtiles & cache)", "10, 25, 27"),
                listOf("Compare režim (SIM1/2, A vs. B)", "11, 23", "Profily prostředí (AUTO–VLAK)", "12, 20, 25"),
                listOf("DOP (HDOP / VDOP / PDOP)", "8, 10, 11", "RINEX 3.03 (.obs) & Raw .txt", "9, 24"),
                listOf("Dopplerův posuv & rozptyl", "9, 14, 16, 22", "Risk Index & Hystereze", "12, 20"),
                listOf("DSDS (Dual-SIM izolace slotů)", "6, 19, 22", "Room v10 + SQLCipher + Zámek", "4, 24, 25"),
                listOf("ECI / NCI & EARFCN výpočty", "6", "RSRP / RSRQ / RSSI / SINR", "6, 10, 19, 26"),
                listOf("FSPL (Útlum ve volném prostoru)", "18, 20, 25", "RÚIAN / OSM_MAST / OpenCelliD", "4, 7, 18, 26"),
                listOf("Geohash mapa buněk (≥ 5 dnů)", "12, 19, 20", "SNTP (UDP:123) & NITZ hodiny", "17, 20, 25, 26"),
                listOf("GnssClock & krystal GNSSCLOCK", "9, 17, 20", "Timing Advance & 50m heatmapa", "7, 10, 18, 24")
            ) else listOf(
                listOf("ADR (Carrier Phase Lock)", "9, 16, 20, 22", "IMSI Catcher & 2G Downgrade", "19, 20, 25"),
                listOf("AGC (Automatic Gain Control)", "9, 13, 20, 22", "IMU (Write Throttle vs. Security Rest)", "4, 5, 15, 20"),
                listOf("Alerts: CRITICAL Action Guide", "2, 21", "Mock Location (gnss_mock)", "13, 20"),
                listOf("Auto-TA Calibration (1× / 2×)", "7, 25, 26", "MOCN Sharing (23001 / 23002)", "7, 18"),
                listOf("Barometer & QNH Altitude", "5, 15, 25", "NMEA (\$GNGGA/\$GNRMC Pair)", "8, 9, 16"),
                listOf("Bluetooth SPP NMEA Reference", "9, 16, 20", "NOT_EVALUATED Check Matrix", "2, 22"),
                listOf("CA (PCC / SCC / SCG Decoder)", "6", "Offline Maps (.mbtiles & Cache)", "10, 25, 27"),
                listOf("C/N0 Profile & Inversion", "8, 13, 20", "Pocket Field Quick Card", "2"),
                listOf("Compare Mode (SIM1/2, A vs. B)", "11, 23", "RF Band Jamming (RSSI − RSRP)", "19, 20"),
                listOf("Czech BTS Registry (9 Importers)", "4, 7, 18, 26", "RINEX 3.03 (.obs) & Raw .txt", "9, 24"),
                listOf("DOP (HDOP / VDOP / PDOP)", "8, 10, 11", "Risk Index & Alert Hysteresis", "12, 20"),
                listOf("Doppler Shift & Orbital Spread", "9, 14, 16, 22", "Room v10 + SQLCipher + Lock", "4, 24, 25"),
                listOf("DSDS Dual-SIM Isolation", "6, 19, 22", "RSRP / RSRQ / RSSI / SINR", "6, 10, 19, 26"),
                listOf("ECI / NCI Bitwise & EARFCN", "6", "RÚIAN / OSM_MAST / OpenCelliD", "4, 7, 18, 26"),
                listOf("Environment Profiles (AUTO–TRAIN)", "12, 20, 25", "SNTP (UDP:123) & Carrier NITZ", "17, 20, 25, 26"),
                listOf("FSPL & Geohash Learned Cells", "12, 18, 19, 25", "Timing Advance & 50m Heatmap", "7, 10, 18, 24")
            )
            drawTable(c, y, idxHeaders, idxRows, listOf(0.38f, 0.12f, 0.38f, 0.12f), PURPLE, fontSize = 6.75f, cellPadV = 1.75f)

            drawPageFooter(c, 3, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 4: First-Day Quick Start (Step 0 BTS DB), Widget & Exact Permissions
    // =========================================================================
    private fun drawPage4QuickStartAndPermissions(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(4, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "RYCHLÝ START PRVNÍ DEN (DB BTS), WIDGET, DLAŽDICE & OPRÁVNĚNÍ"
                else "FIRST-DAY QUICK START (BTS DB), WIDGET, QS TILE & PERMISSIONS"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "První spuštění (vč. Kroku 0: DB BTS), běh na pozadí & Zkratky"
                else "First-Day Setup (Step 0 BTS DB), Background Service & Shortcuts",
                EMERALD
            )

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "Krok 0 (První den): Import databáze BTS & nastavení souřadnic"
                else "Step 0 (First Day): Import Local BTS DB & Coordinate Sources",
                if (isCs) {
                    "• Odkud vzít data: GSMweb CSV (CP1250/UTF-8), NetMonster .ntm, CLF v3/v4, nebo OpenCelliD 230.csv.gz (vyžaduje registraci zdarma; data OpenCelliD podléhají licenci CC BY-SA 4.0).\n" +
                    "• Kde & jak rychle: Klepněte na tlačítko „Databáze BTS“ (záložka Přehled, RF parametry nebo Nastavení). Streamovaný import 100 tis.–1 mil. řádků trvá obvykle 5–30 s.\n" +
                    "• Přesné stožáry & soukromí: Doplnění RÚIAN (ČÚZK), OSM Overpass a BeaconDB je ve výchozím stavu VYPNUTO. Po zapnutí aplikace posílá jen ID buňky / TAC (BeaconDB) nebo dotaz na adresu stožáru (RÚIAN/OSM). Případně vložte DMS souřadnice ručně."
                } else {
                    "• Supported sources: GSMweb CSV (CP1250/UTF-8), NetMonster .ntm, CLF v3/v4, or OpenCelliD 230.csv.gz (OpenCelliD data is licensed CC BY-SA 4.0).\n" +
                    "• Where & speed: Tap 'BTS Database' (Overview, Cellular RF, or Settings). Streaming import of 100k–1M rows finishes in ~5–30 s without OOM.\n" +
                    "• Exact coordinates & privacy: Online RÚIAN, OSM Overpass, Nominatim, and BeaconDB lookups default to OFF. When enabled, only Cell ID/TAC (approximate tower area) or mast queries leave the phone; or paste exact DMS offline."
                },
                LIGHT_BG, AMBER, 8.2f, 7.25f
            ) + 5f

            y = drawTwoColumnCards(
                c, y,
                if (isCs) "Kroky 1–4 prvního terénního měření" else "Steps 1–4 Field Workflow",
                if (isCs) {
                    "1. Povolte Přesnou polohu, Telefon, Notifikace a Aktivitu; na Přehledu klepněte na žlutý banner baterie („Bez omezení“).\n" +
                    "2. V Nastavení zvolte profil prostředí (výchozí AUTO) a předvolbu zápisu (Pěší 5s/10m, Auto 10s/50m, Statické 10s).\n" +
                    "3. Stiskněte „Spustit záznam“ — běží služba na popředí (typ location) s notifikací i při zhasnutém displeji.\n" +
                    "4. Přidávejte značky (+ Značka), sledujte Podvody a po Stopu exportujte v Historii."
                } else {
                    "1. Grant Fine Location, Phone State, Notifications & Activity; tap the Overview battery banner ('Unrestricted').\n" +
                    "2. Select Environment Profile (AUTO) & sampling preset (Walk 5s/10m, Drive 10s/50m, Static 10s).\n" +
                    "3. Tap 'Start Logging' — runs foreground service (type location) cleanly with screen turned off.\n" +
                    "4. Add field markers (+ Mark), monitor Spoofing tab, and after Stop inspect Analytics or export in History."
                },
                EMERALD,
                if (isCs) "Dlaždice Rychlého nastavení & Widget" else "Quick Settings Tile & Home Widget",
                if (isCs) {
                    "• Quick Settings Tile (QuickLogTileService): Přidejte do horní roletky Androidu — spustí/zastaví záznam bez otevírání aplikace.\n" +
                    "• Widget (TelemetryWidgetProvider): Živý stav záznamu, počet bodů, RSRP SIM 1 a Risk Index s okamžitým Start / Stop.\n" +
                    "• Hybridní spoušť & IMU KLID: Engine běží v RAM ~1 Hz; zápis do Room v10 šetří místo pozastavením při nehybnosti ≥ 4 s."
                } else {
                    "• Quick Settings Tile (QuickLogTileService): Add to Android's shade for one-tap Start/Stop without opening the UI.\n" +
                    "• Home Widget (TelemetryWidgetProvider): Live logging status, sample counter, SIM 1 RSRP & Risk Index with Start/Stop.\n" +
                    "• Hybrid Trigger & IMU STILL: Engines run at ~1 Hz in RAM; DB writes pause automatically after ≥ 4s rest."
                },
                CYAN
            ) + 6f

            y = drawSectionHeading(
                c, y,
                if (isCs) "Oprávnění AndroidManifest.xml & hranice soukromí (1:1 s kódem)"
                else "AndroidManifest.xml Permissions & Privacy Boundary (1:1 Match)",
                PURPLE
            )
            val pHeaders = if (isCs) listOf("Oprávnění", "Typ", "Přesný účel v aplikaci GNSS & Net Logger")
            else listOf("Permission", "Scope", "Exact Purpose in GNSS & Net Logger")
            val pRows = if (isCs) listOf(
                listOf("ACCESS_FINE_LOCATION /\nACCESS_COARSE_LOCATION", "Runtime", "GNSS poloha, surová měření čipu (AGC, Doppler, ADR), NMEA & informace o mobilních buňkách."),
                listOf("READ_PHONE_STATE /\nREAD_BASIC_PHONE_STATE", "Runtime", "Pouze názvy Dual-SIM operátorů a subscriptionId. Žádné hovory, SMS, kontakty ani IMEI/IMSI."),
                listOf("POST_NOTIFICATIONS", "Runtime", "Zobrazení trvalé notifikace běžící služby TelemetryLoggingService (povinné na Androidu 13+)."),
                listOf("ACTIVITY_RECOGNITION", "Runtime", "Hardwarový krokoměr (Android 10+) pro IMU filtr klidu a detekci falešné rychlosti chůze."),
                listOf("BLUETOOTH_CONNECT /\nBLUETOOTH (≤ API 30)", "Runtime /\nManifest", "Volitelné připojení externího Bluetooth SPP NMEA GNSS přijímače (API ≤ 30 používá BLUETOOTH)."),
                listOf("FOREGROUND_SERVICE &\nFOREGROUND_SERVICE_LOCATION", "Manifest", "Typ location — služba TelemetryLoggingService na popředí s notifikací; záznam běží i se zhasnutým displejem (nevyžaduje ACCESS_BACKGROUND_LOCATION)."),
                listOf("USE_BIOMETRIC & WAKE_LOCK", "Manifest", "Volitelné odemčení biometrikou/PINem; časově omezený WAKE_LOCK při aktivním záznamu."),
                listOf("INTERNET &\nACCESS_NETWORK_STATE", "Manifest", "Dlaždice OSM, konfigurovatelný SNTP (UDP:123) a Ping (výchozí 8.8.8.8:53), plus volitelný BTS lookup.")
            ) else listOf(
                listOf("ACCESS_FINE_LOCATION /\nACCESS_COARSE_LOCATION", "Runtime", "GNSS position, raw chipset measurements (AGC, Doppler, ADR), NMEA & cellular CellInfo."),
                listOf("READ_PHONE_STATE /\nREAD_BASIC_PHONE_STATE", "Runtime", "Dual-SIM carrier labels & subscriptionId only. Zero access to calls, SMS, contacts, or IMEI/IMSI."),
                listOf("POST_NOTIFICATIONS", "Runtime", "Persistent notification for active TelemetryLoggingService (required on Android 13+)."),
                listOf("ACTIVITY_RECOGNITION", "Runtime", "Hardware step counter (Android 10+) for IMU stationary filter & walking speed cross-check."),
                listOf("BLUETOOTH_CONNECT /\nBLUETOOTH (≤ API 30)", "Runtime /\nManifest", "Optional external Bluetooth SPP NMEA GNSS receiver pairing (legacy BLUETOOTH capped at API 30)."),
                listOf("FOREGROUND_SERVICE &\nFOREGROUND_SERVICE_LOCATION", "Manifest", "Type location only — keeps TelemetryLoggingService running with notification while screen is off (no ACCESS_BACKGROUND_LOCATION needed)."),
                listOf("USE_BIOMETRIC & WAKE_LOCK", "Manifest", "Optional biometric/device credential lock; timed WAKE_LOCK during active field recording."),
                listOf("INTERNET &\nACCESS_NETWORK_STATE", "Manifest", "OSM map tiles, toggleable SNTP (UDP:123) & Ping (default 8.8.8.8:53), plus opt-in BTS geocoding.")
            )
            drawTable(c, y, pHeaders, pRows, listOf(0.32f, 0.11f, 0.57f), PURPLE, fontSize = 6.9f, cellPadV = 2.35f)

            drawPageFooter(c, 4, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 5: Tab 1 (Overview) Detailed Guide (M6, M7, M10, M12 fixes)
    // =========================================================================
    private fun drawPage5OverviewTab(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(5, PAGE_WIDTH, PAGE_HEIGHT) { c ->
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
                    "• Spustit: Vytvoří novou relaci LogSession v Room v10 a spustí nepřerušovanou službu na popředí.\n" +
                    "• Pozastavit / Pokračovat: Udržuje otevřenou relaci (stejné sessionId), ale dočasně přeruší zápis bodů.\n" +
                    "• Optimalizace baterie: Pokud Android aplikaci omezuje, karta na Přehledu zobrazí žlutou výzvu s odkazem (případně ji nastavíte v Android Nastavení → Informace o aplikaci → Baterie → Bez omezení).",
                "2. Stopky, ujetá vzdálenost, handovery HO SIM1 / SIM2 & Úspora zápisu (IMU KLID)" to
                    "• Stopky (HH:MM:SS), čítač uložených vzorků a Haversine ujetá vzdálenost (km) + samostatné počítadlo HO SIM1 / SIM2.\n" +
                    "• Odznak „IMU KLID • Hold“ (ImuStationaryTracker): Řídí POUZE pozastavení zápisu do DB při nehybnosti ≥ 4 s (< 0,75 m/s², < 0,25 rad/s, 0 kroků, ΔB < 4 µT, ΔAz < 15°). Přísnější bezpečnostní klid detektorů popisuje kap. 6.3.",
                "3. Ruční & Automatické Waypointy (+ Značka, F12)" to
                    "• Ruční značka (+ Značka): Okamžitě uloží bod s vybraným štítkem (Tunel, Rušení, BTS, vlastní poznámka) mimo hlavní interval.\n" +
                    "• Automatické waypointy (F12): Označí výpadek signálu (AUTO_OUTAGE), kritický alarm (AUTO_CRITICAL) a změnu RAT/TAC (AUTO_RAT / AUTO_TAC).",
                "4. Režim „Jízda“ (6 velkých dlaždic) & Volba ukládaných položek (Položky)" to
                    "• Čip Jízda: Přepne horní část na 6 vysoce kontrastních dlaždic (≥ 28 sp): SIM 1 RSRP, SIM 2 RSRP, Síť/Pásmo, Satelity, Přesnost GNSS a Risk Index; pod nimi jsou zvlášť tlačítka Start/Pauza, +Značka a Konec.\n" +
                    "• Tlačítko Položky (Fields): Nezávisle zapíná/vypíná GNSS, SIM 1/2, sousedy, senzory, Ping i security snapshoty (logSpoofing).",
                "5. Karta GNSS, Dual-SIM HUD & Mobilní Ping TCP :53" to
                    "• Při < 4 družicích ve fixu (nebo po vypršení 2,5–8 s) HUD čistě zobrazí „—“ místo zamrzlých starých hodnot rychlosti či DOP.\n" +
                    "• Rozlišuje unikátní fyzické družice vs. signály (L1+L5), vrstvené SIM 1 / SIM 2 RSRP s CA:, QNH barometr, baterii a mobilní Ping (TCP :53 na výchozí 8.8.8.8; v Nastavení lze cíl změnit či vypnout — odhaluje aktivní falešnou BTS blokující internet)."
            ) else listOf(
                "1. Start / Pause / Resume / Stop Controls & Battery Exemption" to
                    "• Start: Opens a new LogSession in Room v10 and launches uninterrupted foreground acquisition.\n" +
                    "• Pause / Resume: Keeps the active sessionId open while halting DB commits.\n" +
                    "• Battery Exemption: When Android Doze threatens background logging, a yellow banner appears on Overview (or configure Android App Info → Battery → Unrestricted).",
                "2. Chronometer, Odometer, HO SIM1 / SIM2 & Write Throttling (IMU STILL)" to
                    "• Live HH:MM:SS timer, persisted sample counter, Haversine trip odometer (km), and independent HO SIM1 / SIM2 counters.\n" +
                    "• 'IMU STILL • Hold' Badge (ImuStationaryTracker): Controls DB write-throttling ONLY after ≥ 4s rest (< 0.75 m/s², < 0.25 rad/s, 0 steps, Δ|B| < 4 µT, ΔAz < 15°). Stricter forensic security rest is detailed in Ch. 6.3.",
                "3. Manual & Categorized Auto-Waypoints (+ Mark, F12)" to
                    "• Manual (+ Mark): Commits an instant annotated sample (Tunnel, Interference, BTS, or custom text) bypassing timer/distance throttling.\n" +
                    "• Auto-Waypoints (F12): Automatically tags signal outages (AUTO_OUTAGE), critical alerts (AUTO_CRITICAL), and RAT/TAC shifts.",
                "4. Driving Mode (6 Large Tiles) & Selective Recording (Fields)" to
                    "• Drive Chip: Shows 6 high-contrast tiles (≥ 28 sp): SIM 1 RSRP, SIM 2 RSRP, Net/Band, Satellites, GNSS Acc, and Risk Index — plus separate Start/Pause, +Mark, and Stop action buttons.\n" +
                    "• Fields Button: Granular toggle dialog for GNSS, SIM 1/2, neighbors, IMU/baro sensors, Ping RTT, and logSpoofing snapshots.",
                "5. Filtered GNSS, Dual-SIM HUD & Cellular TCP :53 Ping" to
                    "• Whenever < 4 SVs are locked or fix ages out (2.5–8s), speed and DOP read cleanly as '—' instead of stale numbers.\n" +
                    "• Displays unique spacecraft vs. L1+L5 signals, stacked SIM 1 / SIM 2 RSRP with CA:, Barometer QNH, Battery °C/mV, and cellular TCP :53 Ping (default 8.8.8.8, configurable/toggleable in Settings to catch active fake BTS blocking internet)."
            )
            for ((idx, pair) in cards.withIndex()) {
                val accent = when (idx) {
                    0 -> EMERALD
                    1 -> CYAN
                    2 -> AMBER
                    3 -> PURPLE
                    else -> SLATE
                }
                y = drawKeyValueRowBox(c, y, pair.first, pair.second, LIGHT_BG, accent, 8.4f, 7.65f) + 5.5f
            }

            drawPageFooter(c, 5, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 6: Tab 2 (Cellular RF) — DSDS, 5G NSA/SA, Bitwise IDs, CA & Neighbors
    // =========================================================================
    private fun drawPage6CellularRfTab(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(6, PAGE_WIDTH, PAGE_HEIGHT) { c ->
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

            drawKeyValueRowBox(
                c, y,
                if (isCs) "Sousední buňky (Neighbors) & porovnání ΔdB s obsluhující" else "Neighbor Cells Filter & Serving Delta (ΔdB)",
                if (isCs) {
                    "Tabulka sousedů obsahuje filtrační čipy [ Vše | 4G LTE | 5G NR ], řadí buňky sestupně podle RSRP a zobrazuje PCI, EARFCN/NR-ARFCN, pásmo, kmitočet a rozdíl Δ = RSRP_soused − RSRP_obslužná. Okamžitě tak odhalíte blížící se handover nebo nulové sousedy u IMSI Catcheru."
                } else {
                    "Includes quick filter chips [ All | 4G LTE | 5G NR ] sorted by RSRP descending, showing PCI, EARFCN/NR-ARFCN, band, MHz, and Δ = RSRP_neighbor − RSRP_serving to spot pending handovers or empty-neighbor Stingrays."
                },
                LIGHT_BG, PURPLE, 8.3f, 7.6f
            )

            drawPageFooter(c, 6, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 7: Czech BTS Database, 9 Importers, MOCN, TA Geometry (Fig. 2) (M12)
    // =========================================================================
    private fun drawPage7BtsDbAndTaGeometry(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(7, PAGE_WIDTH, PAGE_HEIGHT) { c ->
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
                    "Správce DB BTS (tlačítko v Přehledu, RF nebo Nastavení) importuje miliony řádků bez přetečení paměti: CSV (GSMweb CP1250/UTF-8), NetMonster .ntm, CLF v3/v4, CellMapper CSV/logs, KML, GPX, GeoJSON, OpenCelliD 230.csv.gz (CC BY-SA 4.0) i ZIP. Podporuje vložení DMS („Loc: 49°20'36.18\\\"N 16°24'34.73\\\"E“)."
                } else {
                    "Streams multi-million-row datasets without OOM: GSMweb CSV (CP1250/UTF-8), NetMonster .ntm, CLF v3/v4, CellMapper CSV/logs, KML, GPX, GeoJSON, OpenCelliD 230.csv.gz (CC BY-SA 4.0), and .zip archives. Also parses DMS/DM coordinates pasted from maps."
                },
                LIGHT_BG, CRIMSON, 8.2f, 7.5f
            ) + 5f

            val pHeaders = if (isCs) listOf("Zdroj souřadnic (coordSource)", "Priorita", "Typ & typická přesnost")
            else listOf("Coordinate Source", "Priority", "Classification & Accuracy")
            val pRows = if (isCs) listOf(
                listOf("MANUAL", "100", "Přesný stožár — ruční GPS/DMS zadání uživatelem (~1–5 m)"),
                listOf("CLF / NTM / KML / GPX / GEOJSON / DEMO", "85", "Přesný stožár — ověřené souřadnice z komunitního exportu (~5–20 m)"),
                listOf("RUIAN (ČÚZK GeocodeSOE)", "80", "Přesný stožár — oficiální registr adres ČR pouze s ulicí/č.p. (~2–10 m)"),
                listOf("OSM_MAST (Overpass API)", "75", "Přesný stožár — mimo zastavěné adresy (kopce, vysílače, věže ~10 m)"),
                listOf("CELLMAPPER (70) / GEOCODER-NOMINATIM (55)", "70 / 55", "CSV CellMapper / hrubá obec či městská část přes Nominatim (~300–1 500 m)"),
                listOf("BEACONDB (45) / OPENCELLID (40) / CELLMAPPER_LOG (25)", "45 / 40 / 25", "Hrubý centroid buňky z naměřených logů (~500–3 500 m)")
            ) else listOf(
                listOf("MANUAL", "100", "Exact mast — user-verified GPS or pasted DMS coordinates (~1–5 m)"),
                listOf("CLF / NTM / KML / GPX / GEOJSON / DEMO", "85", "Exact mast — imported tower coordinates (~5–20 m)"),
                listOf("RUIAN (ČÚZK GeocodeSOE)", "80", "Exact mast — official Czech cadastre street+number (~2–10 m)"),
                listOf("OSM_MAST (Overpass API)", "75", "Exact mast — rural hills/masts/water-towers from OSM (~10 m)"),
                listOf("CELLMAPPER (70) / GEOCODER-NOMINATIM (55)", "70 / 55", "CellMapper CSV / coarse town-level Nominatim fallback (~300–1,500 m)"),
                listOf("BEACONDB (45) / OPENCELLID (40) / CELLMAPPER_LOG (25)", "45 / 40 / 25", "Coarse coverage centroid from crowd-sourced logs (~500–3,500 m)")
            )
            y = drawTable(c, y, pHeaders, pRows, listOf(0.41f, 0.11f, 0.48f), SLATE, fontSize = 6.9f, cellPadV = 2.35f) + 6f

            y = drawBtsTaGeometryDiagram(c, y, isCs) + 6f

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
                        if (isCs) "F13: N ≥ 20 vzorků, ≥ 3 přesné stožáry" else "F13: N ≥ 20 samples, ≥ 3 exact masts"
                    )
                ),
                AMBER,
                eqFontSize = 8.9f,
                footerLegend = if (isCs) {
                    "MOCN sdílení: 23001 (T-Mobile) ↔ 23002 (O2/CETIN) záloha + související sektory téhož eNodeB."
                } else {
                    "MOCN sharing: 23001 (T-Mobile) ↔ 23002 (O2/CETIN) fallback + co-located eNodeB sibling bands."
                }
            ) + 5f

            drawParagraph(
                c, y,
                if (isCs) {
                    "Křížové párování DB BTS postupuje hierarchicky: přesné CI → CI partnera MOCN (sdílená síť CETIN mezi T-Mobile a O2) → shoda PCI+TAC → ostatní pásma téhož stožáru eNodeB. Vyšší priorita přesného zdroje (RÚIAN/MANUAL) není nikdy přepsána hrubým centroidem."
                } else {
                    "BTS lookup resolves hierarchically: exact CI → CETIN MOCN partner CI (shared T-Mobile/O2 infrastructure) → PCI+TAC match → sibling eNodeB sectors. Higher-priority exact coordinates are never overwritten by coarser crowd-sourced centroids."
                },
                fontSize = 7.8f
            )

            drawPageFooter(c, 7, totalPages, isCs)
        }
    }
}
