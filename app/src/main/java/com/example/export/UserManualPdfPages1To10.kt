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
import com.example.export.ManualPdfStyle.CONTENT_WIDTH
import com.example.export.ManualPdfStyle.CRIMSON
import com.example.export.ManualPdfStyle.CYAN
import com.example.export.ManualPdfStyle.CYAN_BG
import com.example.export.ManualPdfStyle.DARK_NAVY
import com.example.export.ManualPdfStyle.EMERALD
import com.example.export.ManualPdfStyle.EMERALD_BG
import com.example.export.ManualPdfStyle.LIGHT_BG
import com.example.export.ManualPdfStyle.MARGIN
import com.example.export.ManualPdfStyle.MUTED
import com.example.export.ManualPdfStyle.PAGE_HEIGHT
import com.example.export.ManualPdfStyle.PAGE_WIDTH
import com.example.export.ManualPdfStyle.PURPLE
import com.example.export.ManualPdfStyle.PURPLE_BG
import com.example.export.ManualPdfStyle.SLATE
import com.example.export.ManualPdfStyle.TEAL
import com.example.export.ManualPdfStyle.VUT_RED
import com.example.export.ManualPdfStyle.LatexEq
import com.example.export.ManualPdfStyle.drawArchitectureDiagram
import com.example.export.ManualPdfStyle.drawBtsTaGeometryDiagram
import com.example.export.ManualPdfStyle.drawCalloutCard
import com.example.export.ManualPdfStyle.drawKeyValueRowBox
import com.example.export.ManualPdfStyle.drawLatexFormulaBox
import com.example.export.ManualPdfStyle.drawPageFooter
import com.example.export.ManualPdfStyle.drawParagraph
import com.example.export.ManualPdfStyle.drawRunningHeader
import com.example.export.ManualPdfStyle.drawSectionHeading
import com.example.export.ManualPdfStyle.drawSkyPlotAndCn0Diagram
import com.example.export.ManualPdfStyle.drawTable
import com.example.export.ManualPdfStyle.drawTwoColumnCards
import com.example.export.ManualPdfStyle.fillPaint
import com.example.export.ManualPdfStyle.textPaint
import com.example.export.ManualPdfStyle.withAlpha

internal object UserManualPdfPages1To10 {

    fun drawPages1To10(context: Context, sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        drawPage1Cover(context, sink, isCs, totalPages)
        drawPage2TocAndQuickStart(sink, isCs, totalPages)
        drawPage3OverviewTab(sink, isCs, totalPages)
        drawPage4CellularRfTab(sink, isCs, totalPages)
        drawPage5BtsDbAndTaGeometry(sink, isCs, totalPages)
        drawPage6GnssTabAndSkyPlot(sink, isCs, totalPages)
        drawPage7RawGnssAgcAndExternal(sink, isCs, totalPages)
        drawPage8MapTabAndHeatmap(sink, isCs, totalPages)
        drawPage9ChartsAndCompare(sink, isCs, totalPages)
        drawPage10SpoofingShieldAndProfiles(sink, isCs, totalPages)
    }

    // =========================================================================
    // PAGE 1: Cover, Philosophy, Architecture Diagram & 7-Tab Overview Matrix
    // =========================================================================
    private fun drawPage1Cover(context: Context, sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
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
            if (isCs) "Uživatelský manuál & technický popis výpočetních modelů (20 stran)"
            else "User Manual & Technical Reference of Measurement Models (20 Pages)",
            tx, 60f, textPaint(10.8f, Color.parseColor("#38BDF8"), bold = true)
        )
        c.drawText("Ing. Jan Kufa, Ph.D. • ÚREL FEKT VUT v Brně (Brno University of Technology)", tx, 78f, textPaint(8.9f, Color.parseColor("#CBD5E1")))
        c.drawText("GitHub: github.com/FreshSPK/GNSS-and-Net-Logger  •  kufa@vut.cz", tx, 92f, textPaint(8.9f, Color.parseColor("#CBD5E1")))
        c.drawText(
            if (isCs) "100 % lokální architektura • Room v9 + SQLCipher • 31 forenzních kontrol • Zero-Cloud"
            else "100% On-Device Architecture • Room v9 + SQLCipher • 31 Forensic Checks • Zero-Cloud",
            tx, 109f, textPaint(8.5f, Color.parseColor("#34D399"), bold = true)
        )

        var y = 140f
        y = drawSectionHeading(c, y,
            if (isCs) "1. Filozofie systému a bloková architektura" else "1. System Philosophy & Block Architecture", CYAN)

        y = drawParagraph(c, y,
            if (isCs) {
                "GNSS & Net Logger je terénní měřicí přístroj pro RF drive-testing mobilních sítí 2G–5G SA, vícekonstelační diagnostiku GNSS (L1+L5/E5a) a forenzní detekci spoofingu a rušení v reálném čase. Všechna data jsou vzorkována přímo z hardwarových rozhraní Androidu (Location HAL, GnssMeasurements, DSDS TelephonyManager, IMU, barometr) a ukládána výhradně lokálně bez cloudových účtů či externích API klíčů."
            } else {
                "GNSS & Net Logger is a field engineering instrument for 2G–5G SA cellular drive-testing, multi-constellation GNSS diagnostics (L1+L5/E5a), and real-time spoofing/jamming forensics. All telemetry is sampled straight from Android hardware HALs (Location, GnssMeasurements, DSDS TelephonyManager, IMU, barometer) and persisted strictly on-device with zero cloud accounts or paid API keys."
            },
            fontSize = 8.7f
        ) + 6f

        y = drawArchitectureDiagram(c, y, isCs) + 9f

        y = drawSectionHeading(c, y,
            if (isCs) "2. Přehled 7 hlavních záložek aplikace" else "2. Overview of the 7 Application Tabs", DARK_NAVY)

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
    // PAGE 2: Table of Contents (20p), Quick Start, Widget/Tile & Permissions
    // =========================================================================
    private fun drawPage2TocAndQuickStart(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(2, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "OBSAH MANUÁLU (20 STRAN) • RYCHLÝ START & OPRÁVNĚNÍ" else "TABLE OF CONTENTS (20 PAGES) • QUICK START & PERMISSIONS")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Obsah technického a uživatelského manuálu" else "Complete 20-Page Manual Table of Contents", CYAN)

        val tocHeaders = if (isCs) listOf("Str.", "Kapitola / Téma", "Str.", "Kapitola / Téma")
        else listOf("Pg.", "Chapter / Topic", "Pg.", "Chapter / Topic")
        val tocRows = if (isCs) listOf(
            listOf("1", "Titulní strana, filozofie, Obr. 1 & matice 7 záložek", "11", "Fyzika bezpečnosti I: GNSS testy #1–6 + Obr. 4"),
            listOf("2", "Obsah, rychlý start, Widget, QS Tile & oprávnění", "12", "Fyzika bezpečnosti II: Fáze, NMEA, IMU, BT #7–13"),
            listOf("3", "Záložka 1 (Přehled): HUD, waypointy, Jízda, pole", "13", "Fyzika bezpečnosti III: Audit 3 časů UTC + Obr. 5"),
            listOf("4", "Záložka 2 (RF): DSDS, 5G NSA/SA, CA, ECI/NCI", "14", "Fyzika bezpečnosti IV: TA vs. BTS, RSRP & FSPL + Obr. 6"),
            listOf("5", "BTS databáze ČR, importéry, MOCN, ΔTA + Obr. 2", "15", "Fyzika bezpečnosti V: Jamming, IMSI, Geohash, Dual-SIM"),
            listOf("6", "Záložka 3 (GNSS): SkyPlot, L1+L5, DOP + Obr. 3", "16", "Souhrnná referenční tabulka všech 31 kontrol"),
            listOf("7", "Surový GNSS, AGC rušení, RINEX 3.03 & BT NMEA", "17", "Záložka 7 (Historie): Analytika, Replay, verdikty FP%"),
            listOf("8", "Záložka 4 (Mapa): 8 vrstev, Offline OSM, 50m heatmapa", "18", "Ukládání Room v9, SQLCipher, ZIP trezor & 7 exportů"),
            listOf("9", "Záložka 5 (Grafy): 11 křivek, kurzor & Compare", "19", "Kompletní Nastavení & 5 scénářů Demo útoků"),
            listOf("10", "Záložka 6 (Podvody): Risk Index, profily & Geohash", "20", "Barevné legendy, řešení potíží (FAQ) & kontakty")
        ) else listOf(
            listOf("1", "Cover, Philosophy, Fig. 1 Architecture & 7-Tab Matrix", "11", "Security Physics I: GNSS Checks #1–6 + Fig. 4"),
            listOf("2", "Contents, Quick Start, Widget, QS Tile & Permissions", "12", "Security Physics II: ADR Phase, NMEA, IMU, BT #7–13"),
            listOf("3", "Tab 1 (Overview): HUD, Waypoints, Drive Mode, Fields", "13", "Security Physics III: 3-Clock UTC Audit + Fig. 5"),
            listOf("4", "Tab 2 (Cellular RF): DSDS, 5G NSA/SA, CA, ECI/NCI", "14", "Security Physics IV: TA vs. BTS, RSRP & FSPL + Fig. 6"),
            listOf("5", "Czech BTS Registry, 9 Importers, MOCN, ΔTA + Fig. 2", "15", "Security Physics V: RF Jam, IMSI Catcher, Geohash, DS"),
            listOf("6", "Tab 3 (GNSS): SkyPlot, L1+L5, DOP Math + Fig. 3", "16", "Master Reference Table: All 31 Forensic Checks"),
            listOf("7", "Raw GNSS, AGC Jamming, RINEX 3.03 & BT Reference", "17", "Tab 7 (History): Analytics, Replay & FP% Verdicts"),
            listOf("8", "Tab 4 (Map): 8 Layers, Offline OSM, 50m Heatmap", "18", "Room v9, SQLCipher, AES-256 ZIP Vault & 7 Exports"),
            listOf("9", "Tab 5 (Charts): 11 Waveforms, Cursor & Compare Mode", "19", "Full Settings Reference & 5 Demo Attack Scenarios"),
            listOf("10", "Tab 6 (Spoofing): Risk Index, Profiles & Cell Map", "20", "Consolidated Legends, Troubleshooting FAQ & Credits")
        )
        y = drawTable(c, y, tocHeaders, tocRows, listOf(0.06f, 0.44f, 0.06f, 0.44f), SLATE, fontSize = 7.2f, cellPadV = 2.6f) + 8f

        y = drawSectionHeading(c, y, if (isCs) "Rychlý start, běh na pozadí, Dlaždice & Widget" else "Quick Start, Background Service, QS Tile & Widget", EMERALD)

        y = drawTwoColumnCards(
            c, y,
            if (isCs) "5 kroků prvního terénního měření" else "5-Step Field Workflow",
            if (isCs) {
                "1. Povolte GPS (Přesná poloha), Telefon (názvy SIM) a Aktivitu (kroky IMU); v Nastavení vypněte optimalizaci baterie.\n" +
                "2. V Nastavení vyberte profil prostředí (výchozí AUTO) a spouštěcí předvolbu (Pěší 5s/10m, Auto 10s/50m, Statické 10s).\n" +
                "3. Stiskněte „Spustit záznam“ — běží trvalá notifikace se službou na popředí a WakeLock ochranou.\n" +
                "4. Během trasy přidávejte rychlé značky (+ Značka: Tunel, Rušení, BTS) a sledujte záložky RF, Mapa a Podvody.\n" +
                "5. Po ukončení („Stop“) otevřete Historii pro analytiku, Replay nebo export do CSV / KML / GPX / GeoJSON."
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
        ) + 8f

        y = drawSectionHeading(c, y, if (isCs) "Přehled oprávnění Androidu & garance soukromí" else "Android Permissions & Least-Privilege Privacy Matrix", PURPLE)
        val pHeaders = if (isCs) listOf("Oprávnění", "Typ", "Účel a striktní omezení přístupu")
        else listOf("Permission", "Scope", "Purpose & Strict Privacy Boundary")
        val pRows = if (isCs) listOf(
            listOf("ACCESS_FINE_LOCATION", "Runtime", "Hardware GPS_PROVIDER, surová GNSS měření (AGC, Doppler, ADR), NMEA & mobilní buňky."),
            listOf("READ_PHONE_STATE", "Runtime", "Pouze čtení názvů Dual-SIM operátorů / subId. Žádný přístup k hovorům, SMS ani IMSI/IMEI."),
            listOf("ACTIVITY_RECOGNITION", "Runtime", "Hardwarový krokoměr (Android 10+) pro IMU filtr klidu a detekci falešné rychlosti chůze."),
            listOf("BLUETOOTH_CONNECT", "Runtime", "Volitelné párování externího Bluetooth SPP NMEA přijímače (Android 12+)."),
            listOf("FOREGROUND_SERVICE*", "Manifest", "Spuštění služby TelemetryLoggingService (location|dataSync|connectedDevice) při zhasnutém displeji."),
            listOf("USE_BIOMETRIC / INTERNET", "Manifest", "Biometrický zámek při startu; síť jen pro dlaždice OSM, SNTP UDP:123, ping 8.8.8.8:53 a volitelný BTS lookup.")
        ) else listOf(
            listOf("ACCESS_FINE_LOCATION", "Runtime", "Hardware GPS_PROVIDER fixes, raw GnssMeasurements (AGC, Doppler, ADR), NMEA & CellInfo."),
            listOf("READ_PHONE_STATE", "Runtime", "Resolves Dual-SIM carrier names & subId only. Zero access to calls, SMS, contacts, or IMEI."),
            listOf("ACTIVITY_RECOGNITION", "Runtime", "Hardware STEP_DETECTOR (Android 10+) for IMU stationary filter and walking spoofing cross-check."),
            listOf("BLUETOOTH_CONNECT", "Runtime", "Optional pairing with external Bluetooth SPP NMEA reference receivers (Android 12+)."),
            listOf("FOREGROUND_SERVICE*", "Manifest", "Runs TelemetryLoggingService uninterrupted with screen off or app minimized."),
            listOf("USE_BIOMETRIC / INTERNET", "Manifest", "Optional startup BiometricPrompt; network used strictly for OSM tiles, SNTP UDP:123, ping & opt-in BTS lookup.")
        )
        drawTable(c, y, pHeaders, pRows, listOf(0.28f, 0.13f, 0.59f), PURPLE, fontSize = 7.2f, cellPadV = 2.8f)

        drawPageFooter(c, 2, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 3: Tab 1 (Overview) Detailed Guide
    // =========================================================================
    private fun drawPage3OverviewTab(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(3, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 1 • ZÁLOŽKA 1: PŘEHLED (ŽIVÝ TELEMETRICKÝ HUD)" else "CHAPTER 1 • TAB 1: OVERVIEW (LIVE TELEMETRY HUD)")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Ovládací karta záznamu, stopky a počítadla" else "Recording Control Banner, Chronometer & Counters", EMERALD)

        y = drawParagraph(c, y,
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
            "4. Režim „Jízda“ (Driving Mode) & Volba ukládaných položek (Pole)" to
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

        drawPageFooter(c, 3, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 4: Tab 2 (Cellular RF) — DSDS, 5G NSA/SA, Bitwise IDs, CA & Neighbors
    // =========================================================================
    private fun drawPage4CellularRfTab(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(4, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 2 • ZÁLOŽKA 2: RF PARAMETRY (DSDS, 5G NSA/SA & CA)" else "CHAPTER 2 • TAB 2: CELLULAR RF (DSDS, 5G NSA/SA & CA)")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Izolace Dual-SIM DSDS a dekódování generací 4G / 5G NSA / 5G SA" else "Dual-SIM DSDS Slot Isolation & 4G / 5G NSA / 5G SA Decoder", EMERALD)

        y = drawParagraph(c, y,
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
            if (isCs) "Význam rádiových metrik LTE & NR" else "Core LTE & NR RF Metrics",
            if (isCs) {
                "• RSRP / SS-RSRP (dBm): Výkon referenčního signálu jednoho resource elementu (orientačně −45 až −130 dBm).\n" +
                "• RSRQ (dB): Kvalita RS = N × RSRP / RSSI (−3 výborné až −20 dB zatíženo/rušeno).\n" +
                "• RSSI (dBm): Celkový širokopásmový výkon v kanálu (včetně rušivých signálů a okolního provozu).\n" +
                "• SINR (dB) & CQI (1–15): Odstup signálu od šumu a rušení + index modulace (MCS)."
            } else {
                "• RSRP / SS-RSRP (dBm): Reference signal power per resource element (~ −45 to −130 dBm).\n" +
                "• RSRQ (dB): Ratio N × RSRP / RSSI (−3 dB clean to −20 dB congested/interfered).\n" +
                "• RSSI (dBm): Total wideband received power across all resource blocks (sensitive to jammers).\n" +
                "• SINR (dB) & CQI (1–15): Signal-to-Interference-plus-Noise Ratio & Channel Quality Indicator."
            },
            EMERALD
        ) + 7f

        y = drawSectionHeading(c, y, if (isCs) "Matematický rozklad Cell ID (ECI/NCI), kmitočtů (EARFCN) a CA" else "Bitwise Cell ID (ECI/NCI), Frequency (EARFCN) & CA Math", AMBER)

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
            if (isCs) "Rozklad Carrier Aggregation (CA) & přímé fyzické kanály" else "Carrier Aggregation (CA) Breakdown & Physical Channels",
            if (isCs) {
                "Aplikace čte PhysicalChannelConfig (Android 9+) a ServiceState. Rozlišuje primární nosnou PCC (Primary Component Carrier), sekundární přidané LTE nosné SCC1/SCC2 i 5G SCG (Secondary Cell Group). Sčítá agregovanou šířku pásma v kHz/MHz (např. B3+B20+n78 • 100 MHz) a vypisuje přesný DL/UL kmitočet v MHz."
            } else {
                "Parses PhysicalChannelConfig (Android 9+) and ServiceState to tag PCC (Primary Component Carrier), LTE SCC1/SCC2, and 5G NR SCG legs. Sums total aggregated bandwidth in kHz/MHz (e.g., B3+B20+n78 • 100 MHz) and computes exact DL/UL MHz via BandMapper."
            },
            LIGHT_BG, CYAN
        ) + 6f

        y = drawKeyValueRowBox(
            c, y,
            if (isCs) "Sousední buňky (Neighbors) & porovnání ΔdB s obsluhující" else "Neighbor Cells Filter & Serving Delta (ΔdB)",
            if (isCs) {
                "Tabulka sousedů obsahuje filtrační čipy [ Vše | 4G LTE | 5G NR ], řadí buňky sestupně podle RSRP a zobrazuje PCI, EARFCN/NR-ARFCN, pásmo, kmitočet a rozdíl Δ = RSRP_soused − RSRP_obslužná. Okamžitě tak odhalíte blížící se handover nebo chybějící sousedy při IMSI Catcheru."
            } else {
                "Includes quick filter chips [ All | 4G LTE | 5G NR ] sorted by RSRP descending, showing PCI, EARFCN/NR-ARFCN, band, MHz, and Δ = RSRP_neighbor − RSRP_serving to spot pending handovers or empty-neighbor Stingrays."
            },
            LIGHT_BG, PURPLE
        )

        drawPageFooter(c, 4, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 5: Czech BTS Database, 9 Importers, MOCN, TA Geometry (Fig. 2)
    // =========================================================================
    private fun drawPage5BtsDbAndTaGeometry(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(5, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 2.2 • DATABÁZE BTS ČR, MOCN & GEOMETRIE TA" else "CHAPTER 2.2 • CZECH BTS REGISTRY, MOCN & TA GEOMETRY")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Databáze BTS ČR (T-Mobile / O2 / Vodafone) a 9 formátů importu" else "Czech BTS Registry (23001/02/03), MOCN & 9-Format Streaming Importer", CRIMSON)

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

        y = drawParagraph(c, y,
            if (isCs) {
                "Křížové párování DB BTS postupuje hierarchicky: přesné CI → CI partnera MOCN (CETIN) → shoda PCI+TAC → související sektory téhož eNodeB. Pokud živý PCI nebo TAC nesouhlasí s databází, zobrazí se varování nesouladu."
            } else {
                "BTS resolution follows a strict hierarchy: exact CI → CETIN MOCN partner CI → PCI+TAC match → co-located eNodeB bands. Any live PCI or TAC divergence against the stored record triggers a mismatch indicator."
            },
            fontSize = 8.1f
        )

        drawPageFooter(c, 5, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 6: Tab 3 (GNSS) — Constellations, L1+L5, DOP Math & SkyPlot (Fig. 3)
    // =========================================================================
    private fun drawPage6GnssTabAndSkyPlot(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(6, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 3 • ZÁLOŽKA 3: SATELITY GNSS (L1+L5, DOP & SKYPLOT)" else "CHAPTER 3 • TAB 3: GNSS SATELLITES (L1+L5, DOP & SKYPLOT)")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Multi-konstelační příjem, filtrace chyb a geometrické DOP" else "Multi-Constellation Tracking, Quality Gates & Geometric DOP", CYAN)

        y = drawSkyPlotAndCn0Diagram(c, y, isCs) + 7f

        y = drawTwoColumnCards(
            c, y,
            if (isCs) "Deduplikace L1 + L5/E5a & Filtry kvality" else "L1 + L5/E5a Deduplication & Outlier Gates",
            if (isCs) {
                "• Moderní čipy přijímají z jedné družice dva signály (např. GPS G05 na L1 1575,42 MHz i L5 1176,45 MHz). Funkce deduplicateSatellites() odděluje počet fyzických těles od počtu rádiových kanálů.\n" +
                "• Filtr polohy zahazuje neplatné fixy se zhoršením hAcc > 25 m i skoky rychlosti > 65 m/s (multipath teleportace), přičemž počítadlo skoků předává do antispofing enginu.\n" +
                "• Timeout výpadku: 2,5 s (0 satelitů), 5 s (< 4 satelity), 8 s bez aktualizace → vynuluje zobrazenou rychlost a DOP na „—“."
            } else {
                "• Dual-frequency receivers track two signals per satellite (e.g., L1 1575.42 MHz & L5 1176.45 MHz). deduplicateSatellites() separates physical spacecraft count from total tracked RF channels.\n" +
                "• Location gate rejects horizontal uncertainty > 25 m and > 65 m/s coordinate jumps while logging jump counts for anti-spoofing.\n" +
                "• Fix-loss timers (2.5s / 5s / 8s) clear stale velocity/accuracy/DOP readouts cleanly."
            },
            CYAN,
            if (isCs) "Interaktivní SkyPlot & Tabulka družic" else "Interactive SkyPlot & Satellite Table",
            if (isCs) {
                "• Režim Podle konstelace: GPS (zelená), Galileo (azurová), GLONASS (modrá), BeiDou (žlutá), QZSS/NavIC (purpurová).\n" +
                "• Režim Podle C/N0: Zelená ≥ 35 dB-Hz, Azurová 25–34, Žlutá < 25 dB-Hz.\n" +
                "• Symboly: Plný kruh ● = ve fixu, prstenec ○ = jen viditelný, vnější zelená svatozář ◎ = dvoupásmová L5/E5a/B2a družice.\n" +
                "• Klepnutí na bod zobrazí PRN, azimut, elevaci, C/N0, pásmo i Dopplerovu rychlost."
            } else {
                "• By Constellation: GPS (emerald), Galileo (cyan), GLONASS (blue), BeiDou (amber), QZSS/NavIC (violet).\n" +
                "• By C/N0: Green ≥ 35 dB-Hz, Cyan 25–34 dB-Hz, Amber < 25 dB-Hz.\n" +
                "• Markers: Solid ● = used in fix, Ring ○ = visible only, Green Halo ◎ = dual-band L5/E5a/B2a signal.\n" +
                "• Tap any SV marker for PRN, Azimuth, Elevation, C/N0, MHz, and pseudorange rate."
            },
            EMERALD
        ) + 7f

        y = drawLatexFormulaBox(
            c, y,
            if (isCs) "Matematický model DOP (4×4 kovarianční matice) & undulace geoidu N"
            else "Geometric DOP Estimation (4×4 Covariance Matrix) & Geoid Undulation N",
            listOf(
                LatexEq(
                    "\\mathbf{G}_i = \\begin{bmatrix} \\cos(\\mathrm{El}_i)\\sin(\\mathrm{Az}_i) & \\cos(\\mathrm{El}_i)\\cos(\\mathrm{Az}_i) & \\sin(\\mathrm{El}_i) & 1 \\end{bmatrix}, \\qquad \\mathbf{Q} = \\left(\\mathbf{G}^{\\mathsf{T}}\\mathbf{G}\\right)^{-1}",
                    "7"
                ),
                LatexEq(
                    "\\mathrm{HDOP} = \\sqrt{Q_{xx} + Q_{yy}}, \\qquad \\mathrm{VDOP} = \\sqrt{Q_{zz}}, \\qquad \\mathrm{PDOP} = \\sqrt{\\mathrm{HDOP}^{2} + \\mathrm{VDOP}^{2}}",
                    "8"
                ),
                LatexEq(
                    "H_{\\mathrm{MSL}} = h_{\\mathrm{WGS84}} - N_{\\mathrm{geoid}} \\qquad \\left(N_{\\mathrm{geoid}} \\approx +43\\ldots +47\\;\\mathrm{m}\\right)",
                    "9",
                    if (isCs) "Z NMEA \$GNGGA (ČR)" else "From NMEA \$GNGGA (CZ)"
                )
            ),
            CYAN,
            eqFontSize = 9.0f
        ) + 6f

        y = drawParagraph(c, y,
            if (isCs) {
                "Poznámka k přesnosti výšky: Surový GNSS vrací elipsoidní výšku h_WGS84, která je v ČR o ~45 m vyšší než reálná nadmořská výška nad mořem (H_MSL). Aplikace proto parsuje pole 11 z NMEA věty \$GNGGA (geoid separation N) a obě hodnoty zobrazuje odděleně."
            } else {
                "Altitude note: Raw GPS reports WGS84 ellipsoidal height h_WGS84, which sits ~45 m above Mean Sea Level (MSL) in Central Europe. The engine parses Geoid Separation N from NMEA \$GNGGA and displays H_MSL separately."
            },
            fontSize = 8.1f
        )

        drawPageFooter(c, 6, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 7: Raw GNSS Measurements, AGC Jamming, RINEX 3.03 & BT Reference
    // =========================================================================
    private fun drawPage7RawGnssAgcAndExternal(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(7, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 3.2 • SUROVÝ GNSS, AGC RUŠENÍ, RINEX 3.03 & BT NMEA" else "CHAPTER 3.2 • RAW GNSS, AGC JAMMING, RINEX 3.03 & BT REFERENCE")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Surová měření (GnssMeasurements) & detekce rušení přes AGC" else "Raw HAL Measurements, Doppler, ADR Phase & AGC Jamming Monitor", AMBER)

        y = drawLatexFormulaBox(
            c, y,
            if (isCs) "Dopplerův posuv, hardwarové hodiny UTC (GnssClock) & adaptivní skóre rušení AGC"
            else "Carrier Doppler Shift, GnssClock Hardware UTC & Adaptive AGC Jamming Score",
            listOf(
                LatexEq(
                    "f_{\\mathrm{D}} = -\\frac{\\dot{\\rho} \\cdot f_0}{c} \\;\\; [\\mathrm{Hz}], \\qquad c = 299\\,792\\,458\\;\\mathrm{m/s}",
                    "10",
                    if (isCs) "Dopplerův kmitočtový posuv" else "Relativistic carrier Doppler"
                ),
                LatexEq(
                    "T_{\\mathrm{UTC,hw}} = \\frac{t_{\\mathrm{ns}} - b_{\\mathrm{full}} - b_{\\mathrm{sub}}}{10^{6}} + 315\\,964\\,800\\,000 - 1000\\,N_{\\mathrm{leap}} \\;\\; [\\mathrm{ms}]",
                    "11"
                ),
                LatexEq(
                    "B_t = 0.99\\,B_{t-1} + 0.01\\,\\mathrm{AGC}_t \\qquad \\left(C/N_0 \\ge 35\\;\\mathrm{dB\\text{-}Hz} \\;\\land\\; N_{\\mathrm{SV}} \\ge 8\\right)",
                    "12",
                    if (isCs) "Klidová EMA základna" else "Clean-sky EMA baseline"
                ),
                LatexEq(
                    "S_{\\mathrm{AGC}} = \\mathrm{clamp}\\!\\left(5\\,(B_t - \\mathrm{AGC}_t),\\, 0,\\, 100\\right) \\;\\; [\\%]",
                    "13",
                    if (isCs) "Alarm > 65 % po n ≥ 60 vz." else "Alarm > 65% after n ≥ 60"
                )
            ),
            AMBER,
            eqFontSize = 9.2f,
            footerLegend = if (isCs) {
                "Kde ρ̇ = pseudorangeRate (m/s), f₀ = nosný kmitočet (Hz), t_ns = timeNanos, b_full = fullBiasNanos, b_sub = biasNanos, N_leap = přestupné sekundy."
            } else {
                "Where ρ̇ = pseudorangeRate (m/s), f₀ = carrier frequency (Hz), t_ns = timeNanos, b_full = fullBiasNanos, b_sub = biasNanos, N_leap = leapSeconds."
            }
        ) + 7f

        y = drawKeyValueRowBox(
            c, y,
            if (isCs) "Proč AGC odhalí rušičku dříve než výpadek polohy?" else "Why AGC Compression Detects Jammers Faster Than Fix Loss",
            if (isCs) {
                "Automatické řízení zisku (AGC) v RF front-endu telefonu zesiluje slabý signál z vesmíru (~ −130 dBm). Jakmile se v okolí objeví širokopásmová rušička (např. cigaretová rušička GPS v autě), celkový vstupní výkon stoupne o desítky dB a obvod AGC okamžitě stáhne zisk dolů. Pokles AGC o 13+ dB vyvolá kritické skóre > 65 % ještě před ztrátou fixu."
            } else {
                "The RF front-end AGC amplifier keeps weak space signals (~ −130 dBm) inside ADC range. When a nearby jammer raises the RF noise floor, AGC immediately drops receiver gain. A > 13 dB gain compression triggers > 65% jamming score even before 3D fix drops."
            },
            LIGHT_BG, AMBER
        ) + 6f

        y = drawKeyValueRowBox(
            c, y,
            if (isCs) "Fáze nosné ADR (Accumulated Delta Range) & párování NMEA (±150 ms)" else "Carrier Phase ADR & Raw NMEA Verification (±150 ms)",
            if (isCs) {
                "• ADR_STATE_VALID vyjadřuje procento družic s uzamčenou fází nosné vlny (přesnost v řádu milimetrů pro post-processing PPK).\n" +
                "• NMEA Listener ověřuje kontrolní součet XOR (*XX) každé věty \$GNGGA/\$GNRMC a v časovém okně ±150 ms páruje surové NMEA souřadnice proti Android Location API."
            } else {
                "• ADR_STATE_VALID tracks the percentage of satellites maintaining millimeter-level carrier-phase lock.\n" +
                "• NMEA listener validates XOR checksums (*XX) on \$GNGGA/\$GNRMC and pairs timestamps within ±150 ms against Android LocationManager fixes."
            },
            LIGHT_BG, CYAN
        ) + 7f

        y = drawSectionHeading(c, y, if (isCs) "Zápis Raw GNSS (.txt / RINEX 3.03) & Externí Bluetooth GNSS (F6)" else "Raw GNSS (.txt / RINEX 3.03 .obs) Logging & External BT GNSS (F6)", PURPLE)

        y = drawTwoColumnCards(
            c, y,
            if (isCs) "Raw GNSS .txt & RINEX 3.03 .obs (F11)" else "Raw .txt & RINEX 3.03 .obs Files (F11)",
            if (isCs) {
                "Zapnutím v Nastavení zapisuje RawGnssLogger souběžně s relací dva soubory:\n" +
                "• session_X_gnss.txt: Standardní Google GnssLogger formát (# Raw, Fix).\n" +
                "• session_X.obs: RINEX 3.03 Observation Data s hlavičkou APPROX POSITION XYZ, kódy L1C/L5X, pseudovzdáleností C, fází nosné L a Dopplerem D pro RTKLIB / PPK analýzu."
            } else {
                "When enabled in Settings, RawGnssLogger streams two parallel files per session:\n" +
                "• session_X_gnss.txt: Google GnssLogger CSV (# Raw, Fix rows).\n" +
                "• session_X.obs: Standard RINEX 3.03 Observation file (APPROX POSITION XYZ, C/L/D observables) ready for RTKLIB."
            },
            PURPLE,
            if (isCs) "Externí Bluetooth SPP NMEA GNSS (F6)" else "External Bluetooth SPP NMEA GNSS (F6)",
            if (isCs) {
                "• Připojte spárovaný externí přijímač (např. u-blox F9P na střeše vozidla přes Bluetooth SPP RFCOMM).\n" +
                "• ExternalGnssEngine parsuje živé věty \$GPGGA/\$GNGGA/\$GPRMC a porovnává polohu i UTC s interním GNSS telefonu (kontrola gnss_external_ref)."
            } else {
                "• Connect any paired Bluetooth SPP NMEA receiver (e.g., vehicle roof u-blox F9P).\n" +
                "• ExternalGnssEngine parses \$GGA/\$RMC in real time to verify phone GNSS position and UTC (gnss_external_ref)."
            },
            EMERALD
        )

        drawPageFooter(c, 7, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 8: Tab 4 (Map) — 8 Modes, Offline OSM, 50m Heatmap & Synced Replay
    // =========================================================================
    private fun drawPage8MapTabAndHeatmap(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(8, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 4 • ZÁLOŽKA 4: MAPA (8 VRSTEV, OFFLINE OSM & 50m MŘÍŽKA)" else "CHAPTER 4 • TAB 4: MAP (8 MODES, OFFLINE OSM & 50m COVERAGE GRID)")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "8 vizualizačních režimů mapy a ovládací prvky" else "8 Map Visualization Modes & Interactive Controls", EMERALD)

        val mHeaders = if (isCs) listOf("Režim (čip)", "Význam & Barevná škála / Geometrie") else listOf("Mode Chip", "Color Scale / Overlay Meaning")
        val mRows = if (isCs) listOf(
            listOf("RSRP (S1 / S2)", "Zelená ≥ −80 dBm (Výborný) • Limetková −80..−90 • Oranžová −90..−105 • Červená < −105 dBm."),
            listOf("Δ S1−S2", "Rozdíl síly signálu SIM 1 − SIM 2: Zelená > +5 dB (S1 silnější) • Azurová −5..+5 dB • Růžová < −5 dB (S2)."),
            listOf("Pokrytí (50m)", "F7 Agregované 50m čtverce mediánového RSRP ze všech/vybraných relací (filtr SIM, PLMN, RAT)."),
            listOf("Rychlost", "Modrá < 10 km/h (chůze) • Azurová 10–50 (město) • Zelená 50–90 (silnice) • Červená > 90 km/h (dálnice)."),
            listOf("Satelity", "Počet použitých ve fixu: Červená < 5 • Oranžová 5–20 • Azurová/Žlutá 21–30 • Zelená 31–50 • Modrofialová > 50."),
            listOf("PDOP", "Geometrie družic: Zelená < 0,7 • Žlutá 0,7–1,5 • Oranžová 1,5–2,5 • Fialová 2,5–3,5 • Červená > 3,5."),
            listOf("Přesnost (L1+L5)", "Zelená ≤ 2 m • Žlutá 2–5 m • Oranžová 5–12 m • Fialová 12–25 m • Červená > 25 m + živá kružnice CEP68."),
            listOf("Jen BTS", "Skryje trasu a zobrazí pouze stožáry z DB BTS ČR (TM fialová, O2 modrá, VF červená) s popup detaily.")
        ) else listOf(
            listOf("RSRP (S1 / S2)", "Green ≥ −80 dBm (Excellent) • Lime −80..−90 • Amber −90..−105 • Red < −105 dBm."),
            listOf("Δ S1−S2", "Difference SIM 1 − SIM 2: Green > +5 dB (SIM 1 stronger) • Cyan −5..+5 dB • Magenta < −5 dB (SIM 2)."),
            listOf("Coverage (50m)", "F7 Multi-session 50 m × 50 m median RSRP squares with SIM / PLMN / RAT filters & GeoJSON export."),
            listOf("Speed", "Blue < 10 km/h • Cyan 10–50 km/h • Green 50–90 km/h • Red > 90 km/h."),
            listOf("Satellites", "Used SVs: Red < 5 • Amber 5–20 • Cyan/Yellow 21–30 • Green 31–50 • Blue/Violet > 50."),
            listOf("PDOP", "Geometry quality: Green < 0.7 • Yellow 0.7–1.5 • Orange 1.5–2.5 • Purple 2.5–3.5 • Red > 3.5."),
            listOf("Accuracy (L1+L5)", "Green ≤ 2 m • Yellow 2–5 m • Orange 5–12 m • Purple 12–25 m • Red > 25 m (+ live CEP68 circle)."),
            listOf("BTS Only", "Hides tracks to focus solely on Czech BTS towers (TM magenta, O2 blue, VF red) with sector popups.")
        )
        y = drawTable(c, y, mHeaders, mRows, listOf(0.22f, 0.78f), DARK_NAVY, fontSize = 7.2f, cellPadV = 2.7f) + 8f

        y = drawTwoColumnCards(
            c, y,
            if (isCs) "Prvky ovládání mapy & Offline OSM (F14)" else "Map Controls & Offline OSM Regions (F14)",
            if (isCs) {
                "• Tmavý/Světlý režim mapy, +/- zoom, Auto-sledování polohy a přepínač SIM 1 / SIM 2.\n" +
                "• Čárkovaná RF linka spojuje telefon s právě obsluhujícími stožáry SIM 1 / SIM 2.\n" +
                "• Offline stahovač (ikona mraku): Umožní stáhnout viditelný výřez OSM dlaždic do interní cache (s ochranou limitu velikosti) a přepnout do režimu „Pouze offline mapa“ bez internetového provozu."
            } else {
                "• Dark/Light tile theme, zoom +/- buttons, follow-me lock, and SIM 1 / SIM 2 slot toggle.\n" +
                "• Dashed RF Link Lines connect live position directly to matched serving BTS pins.\n" +
                "• Cloud Download icon (F14): Caches visible OSM bounding box tiles locally with tile-cap protection and supports zero-network 'Offline Map Only' mode."
            },
            CYAN,
            if (isCs) "50m mřížka pokrytí (F7) & Synchronní Replay (F10)" else "50m Coverage Grid (F7) & Synced Replay (F10)",
            if (isCs) {
                "• 50m mřížka: Rozdělí území po krocích ≈ 50 m (lat/lon dle cos(lat)) a ukládá medián RSRP a SINR v tabulce coverage_grid. GeoJSON export vyžaduje ≥ 3 vzorky na buňku.\n" +
                "• Replay z Historie: Vykreslí souvislou barevnou lomenou čáru bez zakrývajících bodů; klepnutím kdekoli na trasu zobrazíte detail nejbližšího bodu a lišta dole přehrává trasu rychlostí 0,5× až 10×."
            } else {
                "• 50m Grid: Buckets coordinates into ~50 m metric squares per (SIM, PLMN, RAT) computing median RSRP/SINR; GeoJSON export filters ≥ 3 samples/cell.\n" +
                "• Session Replay: Renders a crisp unobstructed color polyline; tap anywhere along the track to inspect the nearest point, or scrub/play at 0.5×–10×."
            },
            EMERALD
        ) + 7f

        y = drawCalloutCard(
            c, y,
            if (isCs) "Tip pro čisté čtení mapy v režimu Replay i živé trasy" else "Map Legibility Design (Live & Replay Polyline)",
            if (isCs) {
                "Trasa na mapě používá zaoblené segmenty barevně kódované přímo dle zvolené metriky bez neprůhledných bodových překryvů, takže okamžitě vidíte přesnou úroveň RSRP, PDOP či přesnosti v každém úseku jízdy. Klepnutí na barevnou křivku přesně zaměří nejbližší naměřený bod."
            } else {
                "Tracks use smooth rounded color-graded segments without opaque dot overlays so signal tiers (RSRP, Speed, Satellites, PDOP, Accuracy) remain completely clear across dense drives, while tapping anywhere on the polyline resolves the nearest sample."
            },
            CYAN_BG.withAlpha(110), CYAN
        )

        drawPageFooter(c, 8, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 9: Tab 5 (Charts) — 11 Waveforms, Cursor Sync & Compare Mode
    // =========================================================================
    private fun drawPage9ChartsAndCompare(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(9, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 5 • ZÁLOŽKA 5: GRAFY (11 PRŮBĚHŮ, KURZOR & COMPARE)" else "CHAPTER 5 • TAB 5: CHARTS (11 WAVEFORMS, SCRUBBING & COMPARE)")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Přehled všech 11 telemetrických grafů" else "All 11 Multi-Domain Telemetry Waveforms", PURPLE)

        val cHeaders = if (isCs) listOf("Graf / Senzor", "Jednotka", "Co sleduje a proč je důležitý") else listOf("Waveform", "Unit", "What It Monitors & Diagnostic Purpose")
        val cRows = if (isCs) listOf(
            listOf("1. RSRP SIM 1 & SIM 2", "dBm", "Dvě překryté křivky výkonu obsluhující buňky obou SIM pro okamžité srovnání operátorů."),
            listOf("2. SINR SIM 1 & SIM 2", "dB", "Odstup signálu od šumu; pokles SINR při vysokém RSRP prozrazuje rušení nebo přetížený sektor."),
            listOf("3. Rychlost pohybu", "km/h", "Rychlost ze satelitu GNSS (filtrováno při ztrátě fixu) pro korelaci handoverů a Dopplera."),
            listOf("4. Satelity (Ve fixu / Vid.)", "počet", "Porovnává použité vs. celkové družice – náhlý rozestup signalizuje multipath nebo spoofing."),
            listOf("5. PDOP geometrie", "index", "Kvalita prostorového rozložení konstelací (< 1,5 výborná, > 3,5 zhoršená geometrie)."),
            listOf("6. AGC Rušení pásma", "%", "Skóre komprese vstupního zisku GNSS přijímače (výstraha > 65 %)."),
            listOf("7. Mobilní Ping RTT", "ms", "Latence TCP spojení 8.8.8.8:53 přes aktivní datovou SIM (detekce pasivního IMSI Catcheru)."),
            listOf("8. Akcelerometr |a|", "m/s²", "Celkové zrychlení √(ax²+ay²+az²); klid = 9,81 m/s² bez vibrací."),
            listOf("9. Gyroskop ω_z", "rad/s", "Úhlová rychlost otáčení telefonu pro křížovou kontrolu směru jízdy proti kurzu GNSS."),
            listOf("10. Kompas (Azimut)", "°", "Geomagnetický azimut (0–360°) odvozený z vektoru gravitace a magnetometru."),
            listOf("11. Teplota baterie", "°C", "Tepelná zátěž modemu při vysokém TX výkonu nebo nabíjení v držáku na skle.")
        ) else listOf(
            listOf("1. SIM 1 & SIM 2 RSRP", "dBm", "Dual serving RSRP overlay for instant multi-carrier coverage comparison."),
            listOf("2. SIM 1 & SIM 2 SINR", "dB", "Signal quality; low SINR paired with strong RSRP exposes interference or sector congestion."),
            listOf("3. GNSS Speed", "km/h", "Filtered satellite speed curve correlated with handovers and Doppler spread."),
            listOf("4. Satellites (Used / View)", "count", "Tracks locked vs. visible spacecraft; sudden divergence flags multipath or spoofing."),
            listOf("5. PDOP Geometry", "index", "3D constellation dilution of precision (< 1.5 optimal, > 3.5 degraded sky view)."),
            listOf("6. AGC Jamming Score", "%", "GNSS RF front-end gain compression index (critical alert > 65%)."),
            listOf("7. Cellular Ping RTT", "ms", "TCP 8.8.8.8:53 round-trip latency over active cellular data bearer."),
            listOf("8. Accelerometer |a|", "m/s²", "Total acceleration magnitude √(ax²+ay²+az²); stationary rests near 9.81 m/s²."),
            listOf("9. Gyroscope ω_z", "rad/s", "Angular rotation rate used against GNSS course turns."),
            listOf("10. Compass Azimuth", "°", "Tilt-compensated magnetic heading (0–360°) from gravity + magnetometer."),
            listOf("11. Battery Temperature", "°C", "Thermal behavior under sustained 5G uplink load or windshield sun.")
        )
        y = drawTable(c, y, cHeaders, cRows, listOf(0.28f, 0.11f, 0.61f), PURPLE, fontSize = 7.2f, cellPadV = 2.9f) + 8f

        y = drawSectionHeading(c, y, if (isCs) "Interaktivní kurzor, synchronní Replay & Režim Porovnání (F9)" else "Touch Scrubbing, Map-Synced Cursor & Compare Mode (F9)", CYAN)

        y = drawTwoColumnCards(
            c, y,
            if (isCs) "Dotyková inspekce & Synchronní přehrávač" else "Touch-Scrubbing & Map-Synced Playback",
            if (isCs) {
                "• Tažením prstu po libovolném grafu se zobrazí svislý kurzor s přesným časem a hodnotami obou křivek.\n" +
                "• Při přehrávání relace z Historie (F10) sdílí záložka Grafy i Mapa společnou osu indexu — přesun na grafu ihned posune značku vozidla na mapě."
            } else {
                "• Dragging across any chart reveals a live crosshair tooltip with exact timestamps and metric values.\n" +
                "• During Session Replay (F10), Charts and Map lock to the same sample index so scrubbing waveforms moves the map cursor."
            },
            CYAN,
            if (isCs) "Režim Porovnání (F9): SIM1/SIM2 & Relace A vs. B" else "Compare Mode (F9): SIM1/SIM2 & Session A vs. B",
            if (isCs) {
                "• Přepínač Živě / Replay / Porovnání umožňuje překrýt buď SIM 1 vs. SIM 2 v jedné relaci, nebo libovolné dvě historické relace (Relace A vs. Relace B) z téže trasy.\n" +
                "• Relace jsou automaticky normalizovány podle uplynulého času (0–100 %) pro snadné odhalení zlepšení či zhoršení sítě po čase."
            } else {
                "• Toggle Live / Replay / Compare to overlay either SIM 1 vs. SIM 2 or any two historical sessions (Session A vs. Session B) driven along the same route.\n" +
                "• Independent recordings align by elapsed progress for direct before/after drive-test comparison."
            },
            EMERALD
        )

        drawPageFooter(c, 9, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 10: Tab 6 (Spoofing) — Risk Index Formula, Profiles, Hysteresis, Geohash
    // =========================================================================
    private fun drawPage10SpoofingShieldAndProfiles(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(10, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 6 • ZÁLOŽKA 6: PODVODY (RISK INDEX, PROFILY & GEOHASH)" else "CHAPTER 6 • TAB 6: SPOOFING SHIELD (RISK INDEX, PROFILES & GEOHASH)")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Výpočet Threat Risk Indexu a interpretace stupňů závažnosti" else "Threat Risk Index Mathematical Model & Severity Tiers", CRIMSON)

        y = drawLatexFormulaBox(
            c, y,
            if (isCs) "Agregace celkového indexu rizika ze 31 forenzních kontrol"
            else "31-Check Threat Risk Aggregation Model (NOT_EVALUATED & Disabled Contribute 0)",
            listOf(
                LatexEq(
                    "R_{\\mathrm{GNSS}} = \\min\\!\\left(100,\\; \\sum_{k \\in \\mathcal{G}} w_k\\right), \\quad R_{\\mathrm{RF}} = \\min\\!\\left(100,\\; \\sum_{k \\in \\mathcal{C}} w_k\\right), \\quad R_{\\mathrm{Time}} = \\min\\!\\left(100,\\; \\sum_{k \\in \\mathcal{T}} w_k\\right)",
                    "14"
                ),
                LatexEq(
                    "R_{\\mathrm{Total}} = \\mathrm{clamp}\\!\\left(\\max\\!\\left(w_{\\max},\\; 0.4\\,R_{\\mathrm{GNSS}} + 0.4\\,R_{\\mathrm{RF}} + 0.25\\,R_{\\mathrm{Time}}\\right),\\, 0,\\, 100\\right) \\;\\; [\\%]",
                    "15",
                    if (isCs) "CRIT ≥ 65 % | WARN ≥ 25 %" else "CRIT ≥ 65% | WARN ≥ 25%"
                )
            ),
            CRIMSON,
            eqFontSize = 9.0f,
            footerLegend = if (isCs) {
                "Kde w_k je scoreImpact(k) aktivních kontrol v kategoriích GNSS (G), Mobilní RF (C) a Čas (T); w_max je nejvyšší dílčí dopad."
            } else {
                "Where w_k is scoreImpact(k) for active checks across GNSS (G), Cellular RF (C), and Time (T); w_max is peak single impact."
            }
        ) + 7f

        y = drawSectionHeading(c, y, if (isCs) "Profily prostředí (F4) — Adaptivní prahy proti falešným poplachům" else "Adaptive Environment Profiles (F4) — Anti-False-Positive Multipliers", CYAN)

        y = drawParagraph(c, y,
            if (isCs) {
                "Rychlá jízda po dálnici či ve vlaku způsobuje přirozeně vyšší ΔTA, odrazy signálu a hladkou akceleraci bez chůze. Režim AUTO automaticky přepíná profil každou epochu podle pravidla: > 90 km/h → DÁLNICE; 7–90 km/h a 1–4 BTS do 2 km → VENKOV; < 7 km/h a < 8 satelitů → BUDOVA; jinak MĚSTO."
            } else {
                "High-speed highway or rail travel naturally widens Timing Advance tolerance and suppresses walking motion. When set to AUTO, resolveProfile selects: speed > 90 km/h → HIGHWAY; 7–90 km/h & 1–4 BTS within 2 km → RURAL; < 7 km/h & 1–7 SVs → INDOOR; else CITY."
            }
        ) + 5f

        val profHeaders = if (isCs) listOf("Profil", "TA násobitel", "Skok C/N0", "NMEA násobitel", "IMU klid min.", "FSPL rezerva", "Vypnout IMU?")
        else listOf("Profile", "TA Mult", "C/N0 Step", "NMEA Mult", "Min IMU Rest", "FSPL Margin", "Suppress IMU?")
        val profRows = listOf(
            listOf(if (isCs) "MĚSTO (CITY)" else "CITY", "1.0× (1.5/3.5 km)", "+9.0 dB", "1.0× (≥ 35 m)", "10 s", "+10 dB", "Ne / No"),
            listOf(if (isCs) "VENKOV (RURAL)" else "RURAL", "1.4× (2.1/4.9 km)", "+9.0 dB", "1.1× (≥ 38 m)", "10 s", "+12 dB", "Ne / No"),
            listOf(if (isCs) "DÁLNICE (HIGHWAY)" else "HIGHWAY", "1.6× (2.4/5.6 km)", "+11.0 dB", "1.5× (≥ 52 m)", "12 s", "+14 dB", "Ne / No"),
            listOf(if (isCs) "VLAK (TRAIN)" else "TRAIN", "1.8× (2.7/6.3 km)", "+12.0 dB", "1.8× (≥ 63 m)", "999 s", "+16 dB", "Ano / Yes"),
            listOf(if (isCs) "BUDOVA (INDOOR)" else "INDOOR", "1.2× (1.8/4.2 km)", "+10.0 dB", "1.6× (≥ 56 m)", "10 s", "+10 dB", "Ne / No")
        )
        y = drawTable(c, y, profHeaders, profRows, listOf(0.18f, 0.19f, 0.12f, 0.15f, 0.12f, 0.12f, 0.12f), DARK_NAVY, fontSize = 7.0f, cellPadV = 2.8f) + 7f

        y = drawTwoColumnCards(
            c, y,
            if (isCs) "Hystereze alarmů, TTS & vypínače kontrol (F5/F17)" else "Alarm Hysteresis, TTS Voice & Per-Check Toggles",
            if (isCs) {
                "• Hystereze (0–30 s): Nový poplach se vyhlásí až po nepřetržitém trvání po zvolenou dobu (eliminuje 1s zákmit při přejezdu mostu), s cooldownem 30 s.\n" +
                "• Režim výstrah: Zvuk (tón + volitelné hlasové TTS hlášení typu hrozby), Vibrace nebo Tichý.\n" +
                "• Každý z 31 testů lze v Nastavení individuálně vypnout — vypnutý test má stav NOT_EVALUATED a přispívá 0 %."
            } else {
                "• Hysteresis (0–30s): Threats must persist continuously before triggering sound/notification alerts (eliminating single-epoch spikes), with a 30s cooldown.\n" +
                "• Alert Modes: Sound (audible beep + optional TTS voice callout), Vibrate, or Silent.\n" +
                "• Each of the 31 checks can be toggled individually in Settings — disabled checks report NOT_EVALUATED (0% risk)."
            },
            AMBER,
            if (isCs) "Lokální naučená mapa buněk – Geohash (F1)" else "On-Device Learned Cell Map – 6-Char Geohash (F1)",
            if (isCs) {
                "• Aplikace si při každém fixu tiše buduje lokální mapu (cell_observations) v 6znakové mřížce Geohash (~1,2 × 0,6 km) a vyhodnocuje 9buňkové okolí (střed + 8 sousedů).\n" +
                "• Pokud má oblast ≥ 5 naučených buněk a najednou se objeví zcela neznámé Cell ID nebo změna PCI/TAC/ARFCN u známého CI, spustí se kontrola sim*_unknown_cell."
            } else {
                "• Silently records observed (plmn, rat, ci, pci, tac, arfcn) tuples inside a 6-char Geohash grid (~1.2 × 0.6 km) plus its 8 neighbors.\n" +
                "• Once an area has ≥ 5 historical cells, unseen Cell IDs or PCI/TAC/ARFCN conflicts immediately raise sim*_unknown_cell."
            },
            PURPLE
        )

        drawPageFooter(c, 10, totalPages, isCs)
        }
    }
}
