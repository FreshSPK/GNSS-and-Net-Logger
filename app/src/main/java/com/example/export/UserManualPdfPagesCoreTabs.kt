package com.example.export

import android.graphics.Color
import com.example.export.ManualPdfStyle.AMBER
import com.example.export.ManualPdfStyle.BODY_TOP_Y
import com.example.export.ManualPdfStyle.CRIMSON
import com.example.export.ManualPdfStyle.CYAN
import com.example.export.ManualPdfStyle.CYAN_BG
import com.example.export.ManualPdfStyle.DARK_NAVY
import com.example.export.ManualPdfStyle.EMERALD
import com.example.export.ManualPdfStyle.LIGHT_BG
import com.example.export.ManualPdfStyle.LatexEq
import com.example.export.ManualPdfStyle.PAGE_HEIGHT
import com.example.export.ManualPdfStyle.PAGE_WIDTH
import com.example.export.ManualPdfStyle.PURPLE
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
import com.example.export.ManualPdfStyle.withAlpha

internal object UserManualPdfPagesCoreTabs {

    fun drawPages7To11(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        drawPage7GnssTabAndSkyPlot(sink, isCs, totalPages)
        drawPage8RawGnssAgcAndExternal(sink, isCs, totalPages)
        drawPage9MapTabAndHeatmap(sink, isCs, totalPages)
        drawPage10ChartsAndCompare(sink, isCs, totalPages)
        drawPage11SpoofingShieldAndProfiles(sink, isCs, totalPages)
    }

    // =========================================================================
    // PAGE 7: Tab 3 (GNSS) — Constellations, L1+L5, DOP Math & SkyPlot (Fig. 3)
    // =========================================================================
    private fun drawPage7GnssTabAndSkyPlot(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(7, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 3.1 • ZÁLOŽKA 3: SATELITY GNSS (L1+L5, DOP & SKYPLOT)"
                else "CHAPTER 3.1 • TAB 3: GNSS SATELLITES (L1+L5, DOP & SKYPLOT)"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Multi-konstelační příjem, filtrace chyb a geometrické DOP"
                else "Multi-Constellation Tracking, Quality Gates & Geometric DOP",
                CYAN
            )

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

            y = drawParagraph(
                c, y,
                if (isCs) {
                    "Intuice pro nespecialisty: DOP měří kvalitu rozmístění družic na obloze (pokud jsou všechny satelity v jednom rohu ulice, chyba triangulace násobně roste → vysoké DOP; při rovnoměrném rozložení klesá DOP pod 1,5). Výška h_WGS84 navíc platí k matematickému elipsoidu a je v ČR o ~45 m vyšší než nadmořská výška hladiny moře (H_MSL) z NMEA \$GNGGA."
                } else {
                    "Engineering intuition: DOP quantifies satellite sky geometry — satellites clustered on one side of an urban canyon inflate triangulation error (high PDOP), whereas well-spread satellites keep PDOP < 1.5. Ellipsoidal height h_WGS84 sits ~45 m above Mean Sea Level (H_MSL) in Central Europe, so Geoid separation N is subtracted automatically."
                },
                fontSize = 8.0f
            )

            drawPageFooter(c, 7, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 8: Raw GNSS Measurements, AGC Jamming, RINEX 3.03 & BT Reference
    // =========================================================================
    private fun drawPage8RawGnssAgcAndExternal(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(8, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 3.2 • SUROVÝ GNSS, AGC RUŠENÍ, RINEX 3.03 & BT NMEA"
                else "CHAPTER 3.2 • RAW GNSS, AGC JAMMING, RINEX 3.03 & BT REFERENCE"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Surová měření (GnssMeasurements) & detekce rušení přes AGC"
                else "Raw HAL Measurements, Doppler, ADR Phase & AGC Jamming Monitor",
                AMBER
            )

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
                eqFontSize = 9.1f,
                footerLegend = if (isCs) {
                    "Kde ρ̇ = pseudorangeRate (m/s), f₀ = nosný kmitočet (Hz), t_ns = timeNanos, b_full = fullBiasNanos, b_sub = biasNanos, N_leap = přestupné sekundy."
                } else {
                    "Where ρ̇ = pseudorangeRate (m/s), f₀ = carrier frequency (Hz), t_ns = timeNanos, b_full = fullBiasNanos, b_sub = biasNanos, N_leap = leapSeconds."
                }
            ) + 6f

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "Jak funguje blok AGC? (Proč odhalí rušičku dříve než výpadek polohy)"
                else "How the AGC Loop Works (Detecting Jammers Before 3D Fix Loss)",
                if (isCs) {
                    "Signál z družic dopadá na Zemi extrémně slabý (~ −130 dBm). Před digitálním převodníkem (ADC) proto sedí obvod Automatického řízení zisku (AGC), který funguje jako rychlý regulátor hlasitosti: v tichém prostředí zesiluje naplno (např. 45 dB). Jakmile zapnete rušičku, pásmo zaplaví širokopásmový šum — aby se ADC nepřehltil, AGC okamžitě stáhne zisk dolů. Pokles AGC o 13+ dB vyvolá kritické skóre > 65 % dříve, než přijímač ztratí satelity!"
                } else {
                    "Space GNSS arrives far below thermal noise (~ −130 dBm), so an Automatic Gain Control (AGC) amplifier before the ADC acts like a rapid volume knob. Under clean skies it holds high steady gain. When a jammer floods the band with noise, AGC immediately throttles gain down to avoid ADC saturation — triggering > 65% score after a 13 dB drop before 3D fix even collapses."
                },
                LIGHT_BG, AMBER, 8.4f, 7.7f
            ) + 6f

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "Fáze nosné ADR (milimetrová přesnost) & párování NMEA (±150 ms)"
                else "Carrier Phase ADR (Millimeter Wavelength Ticks) & NMEA Pairing (±150 ms)",
                if (isCs) {
                    "• Kód vs. Fáze nosné (ADR): Běžné GPS měří zpoždění kódu (přesnost v metrech), zatímco ADR počítá přesné periody samotné nosné vlny L1 (λ ≈ 19 cm). Vysoké ADR % znamená čistý koherentní příjem bez fázového rozpadu.\n" +
                    "• NMEA Listener ověřuje kontrolní součet XOR (*XX) každé věty \$GNGGA/\$GNRMC a v okně ±150 ms porovnává surové baseband souřadnice proti Android Location API."
                } else {
                    "• Code vs. Carrier Phase (ADR): Standard ranges use coarse modulation bits (~meter scale), whereas ADR tracks integer + fractional carrier wave cycles (L1 λ ≈ 19 cm) for millimeter continuity and PPK processing.\n" +
                    "• NMEA Listener verifies XOR checksums (*XX) on \$GNGGA/\$GNRMC sentences and matches baseband fixes within ±150 ms against Android LocationManager."
                },
                LIGHT_BG, CYAN, 8.4f, 7.7f
            ) + 6f

            y = drawSectionHeading(
                c, y,
                if (isCs) "Zápis Raw GNSS (.txt / RINEX 3.03) & Externí Bluetooth GNSS (F6)"
                else "Raw GNSS (.txt / RINEX 3.03 .obs) Logging & External BT GNSS (F6)",
                PURPLE
            )

            drawTwoColumnCards(
                c, y,
                if (isCs) "Raw GNSS .txt & RINEX 3.03 .obs (F11)" else "Raw .txt & RINEX 3.03 .obs Files (F11)",
                if (isCs) {
                    "Zapnutím v Nastavení zapisuje RawGnssLogger souběžně s relací dva soubory:\n" +
                    "• session_X_gnss.txt: Standardní Google GnssLogger formát (# Raw, Fix).\n" +
                    "• session_X.obs: RINEX 3.03 Observation Data s hlavičkou APPROX POSITION XYZ, kódy L1C/L5X, pseudovzdáleností C, fází L a Dopplerem D pro RTKLIB."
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

            drawPageFooter(c, 8, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 9: Tab 4 (Map) — 8 Modes, Offline OSM, 50m Heatmap & Synced Replay
    // =========================================================================
    private fun drawPage9MapTabAndHeatmap(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(9, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 4 • ZÁLOŽKA 4: MAPA (8 VRSTEV, OFFLINE OSM & 50m MŘÍŽKA)"
                else "CHAPTER 4 • TAB 4: MAP (8 MODES, OFFLINE OSM & 50m COVERAGE GRID)"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "8 vizualizačních režimů mapy a ovládací prvky"
                else "8 Map Visualization Modes & Interactive Controls",
                EMERALD
            )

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

            drawCalloutCard(
                c, y,
                if (isCs) "Čitelnost barevné stopy v živé mapě i při přehrávání" else "Map Legibility Design (Live & Replay Polyline)",
                if (isCs) {
                    "Trasa na mapě používá zaoblené segmenty barevně kódované přímo dle zvolené metriky bez neprůhledných bodových překryvů, takže okamžitě vidíte přesnou úroveň RSRP, PDOP či přesnosti v každém úseku jízdy. Klepnutí na barevnou křivku přesně zaměří nejbližší naměřený bod."
                } else {
                    "Tracks use smooth rounded color-graded segments without opaque dot overlays so signal tiers (RSRP, Speed, Satellites, PDOP, Accuracy) remain completely clear across dense drives, while tapping anywhere on the polyline resolves the nearest sample."
                },
                CYAN_BG.withAlpha(110), CYAN
            )

            drawPageFooter(c, 9, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 10: Tab 5 (Charts) — 11 Waveforms, Cursor Sync & Compare Mode
    // =========================================================================
    private fun drawPage10ChartsAndCompare(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(10, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 5 • ZÁLOŽKA 5: GRAFY (11 PRŮBĚHŮ, KURZOR & COMPARE)"
                else "CHAPTER 5 • TAB 5: CHARTS (11 WAVEFORMS, SCRUBBING & COMPARE)"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Přehled všech 11 telemetrických grafů" else "All 11 Multi-Domain Telemetry Waveforms",
                PURPLE
            )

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

            y = drawSectionHeading(
                c, y,
                if (isCs) "Interaktivní kurzor, synchronní Replay & Režim Porovnání (F9)"
                else "Touch Scrubbing, Map-Synced Cursor & Compare Mode (F9)",
                CYAN
            )

            drawTwoColumnCards(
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

            drawPageFooter(c, 10, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 11: Tab 6 (Spoofing) — Risk Index Formula, Profiles, Hysteresis, Geohash
    // =========================================================================
    private fun drawPage11SpoofingShieldAndProfiles(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(11, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 6 • ZÁLOŽKA 6: PODVODY (RISK INDEX, PROFILY & GEOHASH)"
                else "CHAPTER 6 • TAB 6: SPOOFING SHIELD (RISK INDEX, PROFILES & GEOHASH)"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Výpočet Threat Risk Indexu a interpretace stupňů závažnosti"
                else "Threat Risk Index Mathematical Model & Severity Tiers",
                CRIMSON
            )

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

            y = drawSectionHeading(
                c, y,
                if (isCs) "Profily prostředí (F4) — Adaptivní prahy proti falešným poplachům"
                else "Adaptive Environment Profiles (F4) — Anti-False-Positive Multipliers",
                CYAN
            )

            y = drawParagraph(
                c, y,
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

            drawTwoColumnCards(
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

            drawPageFooter(c, 11, totalPages, isCs)
        }
    }
}
