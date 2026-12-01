package com.example.export

import android.graphics.Color
import com.example.export.ManualPdfStyle.AMBER
import com.example.export.ManualPdfStyle.AMBER_BG
import com.example.export.ManualPdfStyle.BODY_TOP_Y
import com.example.export.ManualPdfStyle.CRIMSON
import com.example.export.ManualPdfStyle.CYAN
import com.example.export.ManualPdfStyle.CYAN_BG
import com.example.export.ManualPdfStyle.DARK_NAVY
import com.example.export.ManualPdfStyle.EMERALD
import com.example.export.ManualPdfStyle.EMERALD_BG
import com.example.export.ManualPdfStyle.LIGHT_BG
import com.example.export.ManualPdfStyle.PAGE_HEIGHT
import com.example.export.ManualPdfStyle.PAGE_WIDTH
import com.example.export.ManualPdfStyle.PURPLE
import com.example.export.ManualPdfStyle.SLATE
import com.example.export.ManualPdfStyle.TEAL
import com.example.export.ManualPdfStyle.VUT_RED
import com.example.export.ManualPdfStyle.LatexEq
import com.example.export.ManualPdfStyle.drawCalloutCard
import com.example.export.ManualPdfStyle.drawClockVerificationDiagram
import com.example.export.ManualPdfStyle.drawKeyValueRowBox
import com.example.export.ManualPdfStyle.drawLatexFormulaBox
import com.example.export.ManualPdfStyle.drawPageFooter
import com.example.export.ManualPdfStyle.drawParagraph
import com.example.export.ManualPdfStyle.drawRunningHeader
import com.example.export.ManualPdfStyle.drawSectionHeading
import com.example.export.ManualPdfStyle.drawSpoofingCn0DopplerChart
import com.example.export.ManualPdfStyle.drawTaVsRsrpChart
import com.example.export.ManualPdfStyle.drawTable
import com.example.export.ManualPdfStyle.drawTwoColumnCards
import com.example.export.ManualPdfStyle.withAlpha

internal object UserManualPdfPages11To20 {

    fun drawPages11To20(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        drawPage11SecurityPhysicsGnss1(sink, isCs, totalPages)
        drawPage12SecurityPhysicsGnss2(sink, isCs, totalPages)
        drawPage13SecurityPhysicsClocks(sink, isCs, totalPages)
        drawPage14SecurityPhysicsTaAndFspl(sink, isCs, totalPages)
        drawPage15SecurityPhysicsCellularAndNet(sink, isCs, totalPages)
        drawPage16Master31ChecksTable(sink, isCs, totalPages)
        drawPage17HistoryAnalyticsAndVerdicts(sink, isCs, totalPages)
        drawPage18PersistenceVaultAndExports(sink, isCs, totalPages)
        drawPage19SettingsAndDemoScenarios(sink, isCs, totalPages)
        drawPage20LegendsFaqAndCredits(sink, isCs, totalPages)
    }

    // =========================================================================
    // PAGE 11: Security Physics I — GNSS Spoofing & Jamming Checks #1–#6 + Fig. 4
    // =========================================================================
    private fun drawPage11SecurityPhysicsGnss1(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(11, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 6.1 • FYZIKA BEZPEČNOSTNÍCH TESTŮ GNSS (#1–#6)" else "CHAPTER 6.1 • GNSS SECURITY PHYSICS (#1–#6)")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Fyzikální principy prvních 6 detektorů GNSS (Obr. 4)" else "Physical Principles of Core GNSS Detectors #1–#6 (Fig. 4)", CRIMSON)

        y = drawSpoofingCn0DopplerChart(c, y, isCs) + 7f

        val items = if (isCs) listOf(
            "1. Mock Location / Fake GPS (gnss_mock • Skóre 85)" to
                "Fyzika / OS vrstva: Kontroluje příznak Location.isMock (API 31+) nebo isFromMockProvider(). Softwarové podvržení polohy v Androidu obchází RF přijímač, takže vrací okamžitý CRITICAL.",
            "2. AGC Zarušení pásma (gnss_agc_jam • Skóre 35 / 80)" to
                "Fyzika přijímače: Přijímač udržuje konstantní amplitudu před ADC pomocí AGC. Při čistém nebi (C/N0 ≥ 35 dB-Hz & ≥ 8 družic) se učí EMA baseline B = 0,99·B + 0,01·AGC. Rušička zvedne šum ⇒ AGC klesá ⇒ Skóre = (B − AGC)·5 (≥ 35 % WARN, ≥ 65 % CRIT po ≥ 60 vzorcích).",
            "3. Profil C/N0 & Inverze elevace (gnss_cn0_profile • Skóre 35 / 70)" to
                "Friisova rovnice útlumu: Reálné satelity v zenitu (El ≥ 45°) mají kratší dráhu atmosférou a vyšší zisk antény než družice u obzoru (5–20°). Levný SDR spoofer vysílá všechny kanály z jedné pozemní antény shodným výkonem (avg > 43,5 dB-Hz & σ < 2,3 dB-Hz při rozpětí elevace ≥ 30° → CRIT 70), případně nízké satelity přehluší zenit o ≥ 5 dB (> 38 dB-Hz → WARN 35).",
            "4. Orbitální Dopplerův rozptyl (gnss_doppler • Skóre 45)" to
                "Nebeská mechanika: Družice MEO (20 200 km) letí ~3,9 km/s; radiální rychlost k uživateli se mění v rozsahu ±800 m/s, tedy směrodatná odchylka pseudorangeRate je reálně σ = 150–650 m/s. Pokud spoofer generuje statickou polohu bez orbitální dynamiky, klesne σ < 45 m/s (při ≥ 5 družicích s nejistotou < 10 m/s).",
            "5. Konzistence L1/E1 vs. L5/E5a (gnss_dual_band • Skóre 40)" to
                "Vícepásmová odolnost: Jednokonstelační levný SDR spoofer vysílá pouze civilní signál L1 (1575,42 MHz). Jestliže telefon v relaci již L5/E5a zachytil, ale následně při silném příjmu L1 (≥ 8 sat., > 32 dB-Hz) po ≥ 10 s L5/E5a zcela zmizí → podezření na jednokanálový spoofer.",
            "6. Fúze GNSS vs. IMU & Barometr (gnss_imu_kinematics • Skóre 35 / 65)" to
                "Inerciální fyzika: ImuStationaryTracker vyžaduje ≥ 4 s klidu (0 kroků, | |a|−9,81 | < 0,75 m/s², |ω| < 0,25 rad/s, ΔB < 4 µT, ΔAz < 15°). Jestliže je telefon ≥ 10 s v klidu a GNSS hlásí rychlost > 20 km/h (Δv > 2 m/s) nebo skoky > 65 m/s (≥ 2 za 120 s → CRIT 65), případně výška GNSS ujede oproti barometru h = 44330·(1−(P/QNH)^0,1903) o > 40 m za 5 s → poplach."
        ) else listOf(
            "1. Mock Location / Fake GPS (gnss_mock • Impact 85)" to
                "OS Verification: Inspects Location.isMock (API 31+) / isFromMockProvider(). Software injection bypasses RF hardware completely, yielding instant CRITICAL.",
            "2. AGC Jamming Monitor (gnss_agc_jam • Impact 35 / 80)" to
                "Front-End AGC Physics: Learns clean-sky EMA baseline B = 0.99·B + 0.01·AGC (when C/N0 ≥ 35 dB-Hz & ≥ 8 SVs). Jammer power forces gain down: Score = (B − AGC)·5 (≥ 35% WARN, ≥ 65% CRIT after ≥ 60 samples).",
            "3. C/N0 Dispersion & Elevation Inversion (gnss_cn0_profile • Impact 35 / 70)" to
                "Atmospheric Attenuation Physics: True zenith SVs (≥ 45°) pass through less atmosphere and gain peak antenna efficiency compared to low horizon SVs (5–20°). Single-antenna SDR spoofers radiate uniform overpower (avg > 43.5 dB-Hz & σ < 2.3 across ≥ 30° elev span → CRIT 70) or invert low > zenith + 5 dB (WARN 35).",
            "4. Orbital Doppler Spread (gnss_doppler • Impact 45)" to
                "Orbital Mechanics: MEO GNSS satellites orbit at ~3.9 km/s, creating radial Doppler spread σ ≈ 150–650 m/s across the sky. Naive/static spoofers collapse spread to σ < 45 m/s (≥ 5 SVs, unc < 10 m/s).",
            "5. Dual-Band L1 vs. L5/E5a Consistency (gnss_dual_band • Impact 40)" to
                "Multi-Frequency Physics: Low-cost SDR spoofers replay single-band L1 (1575.42 MHz). Once dual-band capability is observed, total loss of L5/E5a for ≥ 10s despite ≥ 8 strong L1 SVs (> 32 dB-Hz) flags single-band L1 spoofing.",
            "6. GNSS vs. IMU Kinematics & Barometer (gnss_imu_kinematics • Impact 35 / 65)" to
                "Inertial Fusion: ImuStationaryTracker confirms rest over 4s (0 steps, accelDev < 0.75 m/s², |ω| < 0.25 rad/s, ΔB < 4 µT, ΔAz < 15°). Conflict > 20 km/h after ≥ 10s rest, ≥ 2 teleport jumps (> 65 m/s in 120s → CRIT 65), or > 40 m GNSS vs. baro Δh alerts."
        )
        for ((k, v) in items) {
            y = drawKeyValueRowBox(c, y, k, v, LIGHT_BG, CRIMSON, 8.2f, 7.45f) + 4.2f
        }

        y = drawLatexFormulaBox(
            c, y + 2f,
            if (isCs) "Kvantitativní kritéria disperze C/N0, Dopplera & barometrické výšky"
            else "Quantitative C/N0 Dispersion, Doppler Spread & Barometric Altitude Criteria",
            listOf(
                LatexEq(
                    "\\sigma_{C/N_0} = \\sqrt{\\frac{1}{N}\\sum_{i=1}^{N}\\left(C/N_{0,i} - \\overline{C/N_0}\\right)^{2}} < 2.3\\;\\mathrm{dB\\text{-}Hz}, \\qquad \\sigma_{\\dot{\\rho}} < 45\\;\\mathrm{m/s}",
                    "16",
                    if (isCs) "SDR spoofer (ΔEl ≥ 30°)" else "SDR spoofer (ΔEl ≥ 30°)"
                ),
                LatexEq(
                    "h_{\\mathrm{baro}} = 44\\,330\\left[1 - \\left(\\frac{p}{p_0}\\right)^{0.1903}\\right] \\;\\; [\\mathrm{m}], \\qquad \\left|\\Delta h_{\\mathrm{GNSS}} - \\Delta h_{\\mathrm{baro}}\\right| > 40\\;\\mathrm{m}",
                    "17",
                    if (isCs) "Barometrická fúze (5 s)" else "Baro altitude gate (5s)"
                )
            ),
            CRIMSON,
            eqFontSize = 9.0f
        )

        drawPageFooter(c, 11, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 12: Security Physics II — Checks #7–#13 (Raw Phase, NMEA, Gyro, BT)
    // =========================================================================
    private fun drawPage12SecurityPhysicsGnss2(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(12, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 6.2 • POKROČILÁ FYZIKA GNSS, FÚZE GYRO & BT (#7–#13)" else "CHAPTER 6.2 • ADVANCED GNSS PHASE, NMEA, GYRO & BT PHYSICS (#7–#13)")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Detektory surové fáze, NMEA párování, IMU směru a BT reference" else "Carrier Phase, Paired NMEA, Inertial Heading & External GNSS (#7–#13)", PURPLE)

        y = drawLatexFormulaBox(
            c, y,
            if (isCs) "Projekce gyroskopu na vektor gravitace & Haversine brána NMEA"
            else "Gravity-Projected Gyroscope Integration & Paired NMEA Consistency Gate",
            listOf(
                LatexEq(
                    "\\omega_{\\mathrm{vert}} = -\\frac{\\mathbf{g} \\cdot \\boldsymbol{\\omega}}{\\left\\|\\mathbf{g}\\right\\|}, \\qquad \\Delta\\psi_{4\\mathrm{s}} = \\sum_{k} \\omega_{\\mathrm{vert},k}\\,\\Delta t_k",
                    "18",
                    if (isCs) "Srovnání s ΔCourse (v > 14 km/h)" else "Vs. GNSS course (v > 14 km/h)"
                ),
                LatexEq(
                    "\\Theta_{\\mathrm{NMEA}} = \\max\\!\\left(35\\;\\mathrm{m},\\; 3.0\\,\\sigma_{\\mathrm{hor}}\\right) \\cdot m_{\\mathrm{NMEA}}",
                    "19",
                    if (isCs) "Párování UTC ±150 ms, ≥ 3 epochy" else "UTC ±150 ms pairing, ≥ 3 epochs"
                )
            ),
            PURPLE,
            eqFontSize = 9.2f
        ) + 7f

        val advItems = if (isCs) listOf(
            "7. Prostorová křížová kontrola GNSS vs. přesná BTS (gnss_vs_bts_geo • Skóre 75 / INFO)" to
                "Fyzikální omezení šíření: Pozemní mobilní vysílač má praktický rádiový dosah < 35 km (s rezervou 45 km). Kontrola bere POUZE přesné CI/MOCN stožáry (RÚIAN/OSM/CLF/MANUAL). Překročí-li vzdálenost > 45 km na OBOU SIM → CRITICAL (75); jen na jedné → INFO (chyba souřadnice v DB).",
            "8. Výpadek vícekonstelačního příjmu (gnss_constellation_drop • Skóre 65)" to
                "Divergence konstelací: Pokud telefon v relaci již sledoval ≥ 3 ne-GPS družice (Galileo/GLONASS/BeiDou) a následně po ≥ 10 s všechny zmizí při silném příjmu ≥ 7 GPS satelitů (> 33 dB-Hz), odhaluje to jednokonstelační GPS spoofer.",
            "9. Konzistence NMEA vs. Android Location API (gnss_nmea_vs_location • Skóre 75)" to
                "Dvouvrstvá kontrola firmware: Surové věty \$GNGGA/\$GNRMC se párují s Location API podle UTC (±150 ms). Pokud se poloha liší > max(35 m, 3·hAcc)·nmeaMult po ≥ 3 po sobě jdoucí epochy → manipulace v aplikační vrstvě LocationManageru.",
            "10. Fáze nosné ADR, Opačný Doppler & Zamrzlé nebe (gnss_adr_doppler_freeze • Skóre 35/40/70)" to
                "• Zamrzlé nebe (CRIT 70): Po ≥ 60 s se azimut i elevace družic pohnou o < 0,05° (zacyklený statický simulátor).\n" +
                "• Opačný Doppler (WARN 40): V 60s okně se ≥ 3 družice zjevně přibližují (roste elevace), ale mají zápornou radiální rychlost (nebo naopak) – chyba jednoduchého simulátoru bez reálné dráhy.\n" +
                "• Skok C/N0 (WARN 40): Skokový nárůst průměrného C/N0 v klidu o ≥ +9..+12 dB (převzetí spooferem).\n" +
                "• Ztráta ADR (WARN 35): Nulová validní fáze nosné ADR při ≥ 6 silných družicích (> 38 dB-Hz) po ≥ 15 s (či duty cycling).",
            "11. Fúze směru: Gyroskop vs. GNSS & Magnetometr (gnss_gyro_heading • Skóre 25/35/65)" to
                "Porovnává integrovanou vertikální rotaci z gyroskopu ΔYaw proti změně kurzu GNSS za 4 s při jízdě (> 14 km/h): odchylka > 28° WARN (35), > 40° CRIT (65). Dále hlídá magnetické pole |B| mimo rozsah Země 18–95 µT (WARN 25).",
            "12. Krokoměr vs. rychlost GNSS (imu_step_speed • Skóre 35)" to
                "Hardwarový krokoměr (6s okno): chůze při GNSS > 35 km/h nebo ≥ 8 kroků při zamrzlém GNSS < 0,5 km/h (hAcc < 8 m).",
            "13. Externí BT GNSS reference (gnss_external_ref • Skóre 40 / 85)" to
                "Nezávislý přijímač (Bluetooth SPP \$GGA/\$RMC): ΔPos > max(30 m, 3·hAcc) po ≥ 3 epochy → CRITICAL (85); rozdíl UTC |ΔUTC| > 1 000 ms → WARNING (40)."
        ) else listOf(
            "7. Spatial Cross-Check: GNSS vs. Exact BTS (gnss_vs_bts_geo • Impact 75 / INFO)" to
                "RF Horizon Bound: Practical cellular range sits well under 45 km. Evaluates strictly exact CI/MOCN pins; both SIMs > 45 km → CRITICAL (75), single SIM > 45 km → INFO (likely DB error).",
            "8. Multi-Constellation Drop (gnss_constellation_drop • Impact 65)" to
                "Constellation Diversity: Once multi-GNSS (Galileo/GLONASS/BeiDou ≥ 3) was seen, complete loss of all non-GPS SVs for ≥ 10s while ≥ 7 strong GPS SVs remain (> 33 dB-Hz) unmasks a GPS-only spoofer.",
            "9. Raw NMEA vs. Android Location API (gnss_nmea_vs_location • Impact 75)" to
                "Pairs checksum-verified \$GNGGA/\$GNRMC fixes within ±150 ms UTC against LocationManager. Divergence > max(35 m, 3·hAcc)·nmeaMult for ≥ 3 epochs exposes framework-layer tampering.",
            "10. Carrier ADR, Opposite Doppler & Sky Freeze (gnss_adr_doppler_freeze • Impact 35/40/70)" to
                "• Sky Freeze (CRIT 70): Azimuth/Elevation across SVs moves < 0.05° over ≥ 60s (looped/static recording).\n" +
                "• Opposite Doppler (WARN 40): ≥ 3 SVs show Doppler radial sign contradicting observed 60s elevation slope.\n" +
                "• Takeover Step (WARN 40): Sudden stationary avg C/N0 surge ≥ cn0JumpDelta (+9..+12 dB).\n" +
                "• Missing ADR (WARN 35): 0% carrier phase lock for ≥ 15s despite ≥ 6 SVs > 38 dB-Hz.",
            "11. Heading Fusion: Gyro Yaw vs. GNSS & Mag (gnss_gyro_heading • Impact 25/35/65)" to
                "Compares 4s gravity-projected gyroscope ΔYaw vs. GNSS course change above 14 km/h (> 28° WARN 35, > 40° CRIT 65) plus geomagnetic flux |B| ∉ [18, 95] µT (WARN 25).",
            "12. Walking Step Cadence vs. GNSS Speed (imu_step_speed • Impact 35)" to
                "6s rolling STEP_DETECTOR: walking flagged above 35 km/h or ≥ 8 steps while GNSS freezes < 0.5 km/h (hAcc < 8 m).",
            "13. External BT GNSS Reference (gnss_external_ref • Impact 40 / 85)" to
                "Independent Bluetooth SPP receiver: ΔPos > max(30 m, 3·hAcc) for ≥ 3 epochs → CRITICAL (85); |ΔUTC| > 1,000 ms → WARNING (40)."
        )
        for ((k, v) in advItems) {
            y = drawKeyValueRowBox(c, y, k, v, LIGHT_BG, PURPLE, 8.1f, 7.35f) + 4f
        }

        drawPageFooter(c, 12, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 13: Security Physics III — 3-Clock UTC Forensics + Fig. 5
    // =========================================================================
    private fun drawPage13SecurityPhysicsClocks(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(13, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 6.3 • FORENZNÍ AUDIT 3 HODIN UTC & GNSSSCLOCK (#14–#15)" else "CHAPTER 6.3 • 3-CLOCK UTC FORENSICS & GNSSSCLOCK (#14–#15)")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Odhalení časového útoku a replay útoku (Meaconing) — Obr. 5" else "Detecting GNSS Meaconing & Carrier NITZ Skew via Three Clocks (Fig. 5)", AMBER)

        y = drawClockVerificationDiagram(c, y, isCs) + 7f

        y = drawLatexFormulaBox(
            c, y,
            if (isCs) "RFC 4330 SNTP klient (UDP:123), korekce latence & prahy shody 3 hodin"
            else "RFC 4330 SNTP Client (UDP:123), Monotonic Drift Compensation & Thresholds",
            listOf(
                LatexEq(
                    "\\theta_{\\mathrm{NTP}} = \\frac{(T_2 - T_1) + (T_3 - T_4)}{2}, \\qquad \\delta_{\\mathrm{RTT}} = (T_4 - T_1) - (T_3 - T_2)",
                    "20",
                    if (isCs) "Medián nejnižších RTT ze SNTP" else "Lowest-RTT pool median"
                ),
                LatexEq(
                    "T_{\\mathrm{GNSS,sync}} = T_{\\mathrm{GNSS,raw}} + \\left(t_{\\mathrm{mono,now}} - t_{\\mathrm{mono,fix}}\\right), \\qquad \\Delta T_{\\mathrm{crit}} > \\{5.0,\\, 6.0,\\, 8.0\\}\\;\\mathrm{s}",
                    "21",
                    if (isCs) "Stáří fixu ≤ 3 s • CRIT 70" else "Fix age ≤ 3 s • CRIT 70"
                )
            ),
            AMBER,
            eqFontSize = 9.1f,
            footerLegend = if (isCs) {
                "Kritické prahy: |GNSS − NTP| > 5,0 s (CRIT 70), |GNSS − OS| > 6,0 s, |OS − NTP| > 8,0 s při AutoTime=ON; varování od 2,0 / 2,5 / 3,5 s (20)."
            } else {
                "Critical thresholds: |GNSS − NTP| > 5.0 s (Impact 70), |GNSS − OS| > 6.0 s, |OS − NTP| > 8.0 s (AutoTime=ON); warnings at 2.0 / 2.5 / 3.5 s (20)."
            }
        ) + 7f

        y = drawTwoColumnCards(
            c, y,
            if (isCs) "Zdroje času a imunita proti manipulaci" else "3 Independent Clocks & Pool Architecture",
            if (isCs) {
                "1. GNSS UTC: Prioritně z hardwarových čítačů GnssClock (FullBiasNanos, přesnost ~ns), záložně z fixTimestampMs (s kontrolou stáří ≤ 3 000 ms).\n" +
                "2. Systém / Mobilní NITZ: Čas operačního systému Android (typicky synchronizovaný přes zprávu operátora NITZ v LTE/5G síti).\n" +
                "3. Internet SNTP (UDP:123): SntpTimeClient každých 60 s dotazuje více serverů (tik.cesnet.cz, tak.cesnet.cz, time.cloudflare.com, pool.ntp.org) a bere medián nejnižších RTT."
            } else {
                "1. GNSS UTC: Derived preferentially from GnssClock hardware counters (FullBiasNanos) or fixTimestampMs gated by ≤ 3,000 ms age.\n" +
                "2. Android OS / Carrier NITZ: System time (controlled by cellular Network Identity and Time Zone).\n" +
                "3. Internet SNTP (UDP:123): Refreshed every 60s across tik.cesnet.cz, tak.cesnet.cz, time.cloudflare.com & pool.ntp.org using lowest-RTT median."
            },
            CYAN,
            if (isCs) "Kontrola #15: Stabilita oscilátoru GnssClock (Skóre 25)" else "Check #15: GnssClock TCXO Stability (Impact 25)",
            if (isCs) {
                "• Kontroluje dva hardwarové parametry čipu GNSS během platného 3D fixu (≥ 4 družice):\n" +
                "1. Skokový přírůstek čítače hardwareClockDiscontinuityCount ≥ 2 od chvíle získání prvního fixu (reset interního čítače při přechodu na jiný zdroj signálu).\n" +
                "2. Rychlost posuvu hodin |clockDriftNanosPerSec| > 50 000 ns/s (±50 ppm, mimo toleranci krystalu TCXO v mobilu)."
            } else {
                "• Audits two raw GNSS chipset oscillator telemetry metrics after acquiring a ≥ 4-SV 3D fix:\n" +
                "1. In-fix jumps of hardwareClockDiscontinuityCount ≥ +2 relative to initial fix lock (indicates sudden clock-domain takeover).\n" +
                "2. Hardware oscillator drift |clockDriftNanosPerSec| > 50,000 ns/s (exceeds normal phone TCXO drift)."
            },
            AMBER
        ) + 7f

        y = drawCalloutCard(
            c, y,
            if (isCs) "Proč je 3násobná časová kontrola klíčová proti záznamovým spooferům?" else "Why Three Clocks Defeat GNSS Replay (Meaconing) Attacks",
            if (isCs) {
                "Útočník, který v laboratoři nebo v terénu vysílá předtočený GNSS záznam ze včerejška nebo manipuluje s časem lokální buňky, nedokáže změnit čas na atomových NTP serverech ani ovlivnit všechny 3 vrstvy souběžně. Jakmile je aktivní Auto-čas operátora (isAutoTimeEnabled) a odchylka přesáhne 5 s, aplikace okamžitě rozezná, zda je podvržený GNSS či síťový čas NITZ."
            } else {
                "Replaying a recorded RF capture inevitably embeds stale GNSS ephemeris timestamps while rogue base stations may inject skewed NITZ time. Comparing GNSS, NITZ/OS, and monotonic-compensated SNTP immediately pinpoints whether the time anomaly lies in GNSS RF or cellular signaling."
            },
            AMBER_BG.withAlpha(110), AMBER
        )

        drawPageFooter(c, 13, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 14: Security Physics IV — TA vs BTS, Empirical RSRP & FSPL (Fig. 6)
    // =========================================================================
    private fun drawPage14SecurityPhysicsTaAndFspl(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(14, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 6.4 • FYZIKA TIMING ADVANCE, RSRP & FSPL STROPU (#16–#17)" else "CHAPTER 6.4 • TIMING ADVANCE, RSRP & FSPL CEILING PHYSICS (#16–#17)")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Rychlost světla (TA), model útlumu makrobuňky a zákon FSPL — Obr. 6" else "Speed-of-Light Timing Advance, Path-Loss Corridor & FSPL Law (Fig. 6)", CYAN)

        y = drawTaVsRsrpChart(c, y, isCs) + 7f

        y = drawLatexFormulaBox(
            c, y,
            if (isCs) "Přesné rovnice šíření elektromagnetické vlny použité v SecurityAnalyzer.kt"
            else "Exact Electromagnetic Propagation Equations Implemented in SecurityAnalyzer.kt",
            listOf(
                LatexEq(
                    "\\Delta t_{\\mathrm{TA}} = 16\\,T_{\\mathrm{s}} = 0.52083\\;\\mu\\mathrm{s} \\;\\Rightarrow\\; d_{\\mathrm{TA}} = \\mathrm{TA}\\cdot\\frac{c\\,\\Delta t_{\\mathrm{TA}}}{2} = \\mathrm{TA}\\cdot 78.12\\;\\mathrm{m}",
                    "22",
                    if (isCs) "156,24 m v režimu 2×" else "156.24 m in 2× mode"
                ),
                LatexEq(
                    "\\mathrm{RSRP}_{\\mathrm{emp}}(d,f) = -72 - 34\\,\\log_{10}\\!\\left(\\frac{\\max(d,\\,50)}{150}\\right) - 20\\,\\log_{10}\\!\\left(\\frac{\\mathrm{clamp}(f,\\,450,\\,6000)}{1800}\\right)",
                    "23"
                ),
                LatexEq(
                    "\\mathrm{FSPL} = 32.45 + 20\\,\\log_{10}\\!\\left(f_{\\mathrm{MHz}}\\right) + 20\\,\\log_{10}\\!\\left(d_{\\min,\\mathrm{km}}\\right), \\qquad \\mathrm{RSRP}_{\\max} = 40\\;\\mathrm{dBm} - \\mathrm{FSPL}",
                    "24",
                    if (isCs) "Překročení ≥ 5 s → CRIT 65" else "Breach ≥ 5s → CRIT 65"
                )
            ),
            CYAN,
            eqFontSize = 9.0f
        ) + 7f

        val taItems = if (isCs) listOf(
            "Check A (#16): Timing Advance vs. poloha BTS (sim*_ta_vs_bts • Skóre 25 / 35 / 65)" to
                "• Vysvětlení fyziky: Základnová stanice (eNodeB/gNodeB) nařizuje telefonu předstih vysílání (TA), aby jeho uplink rámec dorazil přesně do přiděleného slotu bez ohledu na vzdálenost (krok 78,12 m).\n" +
                "• Pokud telefon spočítá z TA vzdálenost např. 2,5 km, ale přesný RÚIAN/OSM stožár v DB leží 200 m daleko (|ΔTA| > 1 500 m × taMult WARN 35; > 3 500 m × taMult CRIT 65), buď vysílá falešná BTS na jiném místě, nebo je podvržená poloha GNSS!",
            "Check B (#17): Poměr RSRP vs. vzdálenost TA (sim*_power_vs_ta • Skóre 35 / 65)" to
                "• Falešná stanice / opakovač nedokáže snadno sfalšovat fyziku zpoždění ani zisk ve volném prostoru zároveň:\n" +
                "  – IMPOSSIBLE_STRONG_FAR_TA (CRIT 65): Naměřený RSRP překročí i teoretický bez-ztrátový FSPL strop (+10..16 dB dle profilu) pro dané velké TA po dobu ≥ 5 s.\n" +
                "  – OVERPOWER_NEAR_BTS (WARN 35): TA ≤ 1 a RSRP > −55 dBm bez sousedních buněk nebo se špatným SINR < 4 dB.\n" +
                "  – SEVERE_PATH_ATTENUATION (WARN 35): TA ≤ 2, ale signál RSRP < −114 dBm (hluboké stínění či útlum).\n" +
                "  – EMPIRICAL_HIGH_RSRP / FSPL_TRANSIENT (INFO): Informativní odchylka od městské křivky −72 dBm @ 150 m."
        ) else listOf(
            "Check A (#16): Timing Advance vs. Known BTS (sim*_ta_vs_bts • Impact 25 / 35 / 65)" to
                "• Timing Advance Physics: Cellular base stations command uplink advance (78.12 m per TA unit) to align TDMA/OFDMA frames against speed-of-light propagation delay.\n" +
                "• Comparing d_TA against Haversine distance d_BTS flags > 1,500 m × taMult (WARN 35) and > 3,500 m × taMult (CRIT 65) on exact masts (4,500 m margin on coarse DB centroids) — catching both rogue BTS and spoofed GNSS coordinates.",
            "Check B (#17): RSRP Power vs. TA Physics (sim*_power_vs_ta • Impact 35 / 65)" to
                "• IMPOSSIBLE_STRONG_FAR_TA (CRIT 65): Observed RSRP exceeds even the free-space FSPL ceiling (+profile margin) at the reported TA distance continuously for ≥ 5s.\n" +
                "• OVERPOWER_NEAR_BTS (WARN 35): Extreme near-field signal (TA ≤ 1, RSRP > −55 dBm) with zero neighbors or SINR < 4 dB.\n" +
                "• SEVERE_PATH_ATTENUATION (WARN 35): TA ≤ 2 yet RSRP < −114 dBm (heavy shielding or obstruction).\n" +
                "• EMPIRICAL_HIGH_RSRP / FSPL_TRANSIENT (INFO): Deviations vs. empirical Czech macro model awaiting 5s stability."
        )
        for ((k, v) in taItems) {
            y = drawKeyValueRowBox(c, y, k, v, LIGHT_BG, CYAN, 8.3f, 7.6f) + 6f
        }

        drawPageFooter(c, 14, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 15: Security Physics V — RF Jamming, IMSI Catcher, Learned Cells & Net
    // =========================================================================
    private fun drawPage15SecurityPhysicsCellularAndNet(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(15, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 6.5 • RUŠENÍ RF, IMSI CATCHER, GEOHASH & SÍŤ (#18–#31)" else "CHAPTER 6.5 • RF JAMMING, IMSI CATCHER, GEOHASH & NETWORK (#18–#31)")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Širokopásmové RF rušení, bodování IMSI Catcheru & síťová integrita" else "Wideband RF Jamming, Weighted IMSI Catcher Score & Network Stack", EMERALD)

        y = drawLatexFormulaBox(
            c, y,
            if (isCs) "Fyzika rozdílu RSSI − RSRP (podle N_RB) & 9bodové skóre IMSI Catcheru"
            else "Bandwidth-Aware RSSI − RSRP Noise Gap & Weighted IMSI Catcher Score",
            listOf(
                LatexEq(
                    "\\Delta_{\\mathrm{exp}} = 10\\,\\log_{10}\\!\\left(12\\,N_{\\mathrm{RB}}\\right) \\;\\; [\\mathrm{dB}], \\qquad \\left(\\mathrm{RSSI} - \\mathrm{RSRP}\\right) > \\Delta_{\\mathrm{exp}} + 9\\;\\mathrm{dB} \\;\\land\\; \\mathrm{SINR} < 0\\;\\mathrm{dB}",
                    "25",
                    if (isCs) "N_RB ∈ {6..100} → 18,6–30,8 dB (≥ 5 s)" else "N_RB ∈ {6..100} → 18.6–30.8 dB (≥ 5s)"
                ),
                LatexEq(
                    "S_{\\mathrm{IMSI}} = I_{\\mathrm{2G}} + 2\\,I_{\\mathrm{unseen}} + I_{\\mathrm{iso}} + I_{\\mathrm{TAC}} + I_{\\mathrm{DS}} + I_{\\mathrm{F1,new}} + 2\\,I_{\\mathrm{F1,conf}}",
                    "26",
                    if (isCs) "S ≥ 2 WARN | S ≥ 4 CRIT" else "S ≥ 2 WARN | S ≥ 4 CRIT"
                )
            ),
            EMERALD,
            eqFontSize = 9.0f,
            footerLegend = if (isCs) {
                "Indikátory I ∈ {0,1}: 2G downgrade (+1), neznámé CI v husté DB (+2), 0 sousedů při >−85 dBm (+1), nezn. TAC (+1), 2. SIM 4G/5G (+1), F1 nezn./konflikt (+1/+2)."
            } else {
                "Binary flags I ∈ {0,1}: 2G downgrade (+1), unseen CI in dense DB (+2), 0 neighbors at >−85 dBm (+1), unseen TAC (+1), 2nd SIM 4G/5G (+1), F1 new/conflict (+1/+2)."
            }
        ) + 7f

        val rfItems = if (isCs) listOf(
            "Check C: Rušení RF pásma (sim*_rf_jamming • Skóre 30 / 70)" to
                "Zatímco RSRP měří pouze užitečný referenční signál jednoho sub-nosného kmitočtu (15 kHz), RSSI sčítá celkový výkon přes všech 12·N_RB sub-nosných (u 20 MHz je 10·log10(1200) = 30,8 dB). Překročí-li mezera RSSI−RSRP o > 9 dB teoretickou hodnotu a SINR klesne pod 0 dB (≥ 5 s), jde o vnější širokopásmové rušení kanálu.",
            "Check D: IMSI Catcher / 2G Downgrade (sim*_imsi_catcher • Skóre 45 / 85)" to
                "Kombinuje 7 nezávislých příznaků do celkového skóre: 2G GSM nemá vzájemnou autentizaci sítě vůči telefonu, což umožňuje útočníkovi vynutit downgrade (skóre ≥ 4 ⇒ CRIT 85; ≥ 2 nebo rozpor PCI/TAC s DB BTS nebo ≥ 3 změny TAC za 2 min nebo 100% ztráta pingu při RSRP > −85 dBm ⇒ WARN 45).",
            "Check D2: Lokální naučená mapa buněk – F1 (sim*_unknown_cell • Skóre 40 / 75)" to
                "Kontrola v 6znakovém Geohash gridu + 8 sousedů (tabulka cell_observations): viděla-li aplikace již jiné buňky v okolí, ale objeví se nové CI → WARN (40); nese-li existující CI jiný PCI/TAC/ARFCN → CRITICAL (75).",
            "Check E & F: Strop FSPL, Testovací ID, CQI & Pokles TA v klidu (sim*_fspl_and_cqi, sim*_imu_ta_drop)" to
                "• Testovací ID (CRIT 75): Rezervované SDR kódy PLMN 00101 / 999xx, TAC 0/1/65534/65535 nebo eNB 0/1.\n" +
                "• Úzký LTE kanál 1,4/3 MHz (WARN 35) a slabé CQI 1..3 při silném RSRP > −85 dBm (WARN 35).\n" +
                "• Pokles TA v klidu (35/55): Telefon je dle IMU nehybný, přesto TA náhle spadne k ≤ 1 na izolované buňce (přiblížení mobilního Stingraye).",
            "Globální kontroly: Dual-SIM křížová kontrola (45) & Integrita sítě/DNS (35)" to
                "• dual_sim_cross_check: Cílený útok pouze na jednu SIM (skóre ≥ 2 vs 0), rozpor přesných BTS > 40 km nebo současné záporné SINR < −1 dB na obou SIM po ≥ 10 s.\n" +
                "• net_integrity: Privátní DNS v rámci mobilní PLMN bez internetu, Captive Portal, DATA_SUSPENDED, silný RF bez dat nebo VPN (INFO)."
        ) else listOf(
            "Check C: RF Band Jamming (sim*_rf_jamming • Impact 30 / 70)" to
                "RSRP isolates a single 15 kHz reference resource element while RSSI sums total power across all 12·N_RB subcarriers (30.8 dB at 20 MHz). A gap exceeding theoretical 10·log10(12·N_RB) + 9 dB paired with SINR < 0 dB for ≥ 5s indicates active RF jamming.",
            "Check D: IMSI Catcher & 2G Downgrade (sim*_imsi_catcher • Impact 45 / 85)" to
                "Aggregates 7 indicators into an 8-point weighted score (score ≥ 4 → CRIT 85; score ≥ 2, PCI/TAC DB mismatch, ≥ 3 TAC hops in 2 min, or 100% ping loss with RSRP > −85 dBm → WARN 45).",
            "Check D2: Learned Cell Map – F1 (sim*_unknown_cell • Impact 40 / 75)" to
                "Queries local cell_observations across the 9-cell Geohash neighborhood: unseen CI in explored region → WARN (40); known CI broadcasting altered PCI/TAC/ARFCN → CRITICAL (75).",
            "Check E & F: FSPL, Reserved SDR IDs, CQI & Stationary TA Drop (35/55/65/75)" to
                "• Reserved SDR IDs (CRIT 75): PLMN 00101 / 999xx, TAC 0/1/65534/65535, eNodeB 0/1.\n" +
                "• Narrow 1.4/3 MHz LTE BW (WARN 35) & poor CQI 1..3 under RSRP > −85 dBm (WARN 35).\n" +
                "• Stationary TA Drop (35/55): IMU stationary while Timing Advance suddenly drops toward ≤ 1 on an isolated cell.",
            "Global Checks: Dual-SIM Cross-Check (45) & Network Stack/DNS Integrity (35)" to
                "• dual_sim_cross_check: Asymmetric single-SIM catcher score, > 40 km inter-BTS divergence, or dual-SIM SINR < −1 dB for ≥ 10s.\n" +
                "• net_integrity: Private DNS inside cellular PLMN lacking internet, Captive Portal, DATA_SUSPENDED, strong RF blackhole, or VPN INFO."
        )
        for ((k, v) in rfItems) {
            y = drawKeyValueRowBox(c, y, k, v, LIGHT_BG, EMERALD, 8.1f, 7.35f) + 4.5f
        }

        drawPageFooter(c, 15, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 16: Master Reference Table — All 31 Security Checks
    // =========================================================================
    private fun drawPage16Master31ChecksTable(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(16, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 6.6 • SOUHRNNÁ TABULKA VŠECH 31 FORENZNÍCH KONTROL" else "CHAPTER 6.6 • MASTER REFERENCE TABLE: ALL 31 FORENSIC CHECKS")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Kompletní katalog 31 kontrol (SecurityCheckCatalog.ALL)" else "Complete Catalog of All 31 Security Checks (SecurityCheckCatalog.ALL)", DARK_NAVY)

        val headers = if (isCs) listOf("ID kontroly", "Kategorie", "Dopad W/C", "Klíčový spouštěcí práh / Vstupní HAL")
        else listOf("Check ID", "Category", "Impact W/C", "Core Trigger Threshold / Required HAL Input")

        val rows = if (isCs) listOf(
            listOf("gnss_mock", "GNSS_SPOOF", "— / 85", "Location.isMock == true (Location HAL)"),
            listOf("gnss_agc_jam", "GNSS_JAM", "35 / 80", "(B_EMA − AGC)·5 ≥ 35 % / ≥ 65 % (≥ 60 vzorků Raw AGC)"),
            listOf("gnss_cn0_profile", "GNSS_SPOOF", "35 / 70", "avg>43.5 & σ<2.3 (N≥6, El≥30°) | LowEl ≥ HighEl+5 & >38 dB-Hz"),
            listOf("gnss_doppler", "GNSS_SPOOF", "45 / —", "σ(pseudorangeRate) < 45 m/s (≥ 5 sat., unc < 10 m/s)"),
            listOf("gnss_dual_band", "GNSS_SPOOF", "40 / —", "L5/E5a bylo dříve, pak L5 = 0 po ≥ 10 s (≥ 8 L1 > 32 dB-Hz)"),
            listOf("gnss_imu_kinematics", "GNSS_SPOOF", "35 / 65", "IMU klid ≥ 10s & v > 20 km/h | ≥ 2 skoky > 65 m/s | Δh_baro > 40 m"),
            listOf("gnss_vs_bts_geo", "GNSS_SPOOF", "0* / 75", "Přesný CI/MOCN stožár > 45 km (*INFO 1 SIM; CRIT obě SIM)"),
            listOf("gnss_constellation_drop", "GNSS_SPOOF", "— / 65", "Po multi-GNSS zmizí ne-GPS po ≥ 10 s při ≥ 7 GPS (> 33 dB-Hz)"),
            listOf("gnss_nmea_vs_location", "GNSS_SPOOF", "— / 75", "|NMEA−Location| > max(35, 3·hAcc)·mult po ≥ 3 epochy (±150 ms)"),
            listOf("gnss_adr_doppler_freeze", "GNSS_SPOOF", "35–40 / 70", "Zamrzlé nebe ≥ 60s (<0.05°) | OppDop≥3 | Skok C/N0 | ADR=0% ≥ 15s"),
            listOf("gnss_gyro_heading", "GNSS_SPOOF", "25–35 / 65", "|ΔCourse−ΔYaw_gyro| > 28°/40° (>14 km/h) | |B| ∉ [18, 95] µT"),
            listOf("imu_step_speed", "GNSS_SPOOF", "35 / —", "Chůze & GNSS > 35 km/h | ≥ 8 kroků/6s & GNSS < 0.5 km/h"),
            listOf("gnss_external_ref", "GNSS_SPOOF", "40 / 85", "ΔPos BT GNSS > max(30, 3·hAcc) (≥ 3 ep.) | |ΔUTC| > 1 000 ms"),
            listOf("time_triple_sync", "TIME", "20 / 70", "|GNSS−NTP| > 2s/5s | |GNSS−OS| > 2.5s/6s | |OS−NTP| > 3.5s/8s"),
            listOf("gnss_hw_clock", "TIME", "25 / —", "In-fix GnssClock diskontinuita ≥ 2 | |drift| > 50 000 ns/s"),
            listOf("sim1_ta_vs_bts", "CELL_SPOOF", "25–35 / 65", "Přesná BTS: |TA−BTS| > 1.5/3.5 km·taMult (centroid 4.5 km)"),
            listOf("sim1_power_vs_ta", "CELL_SPOOF", "35 / 65", "RSRP > FSPL_max + margin (≥ 5 s) | Near-field TA≤1 & >−55 dBm"),
            listOf("sim1_rf_jamming", "CELL_JAM", "30 / 70", "(RSSI−RSRP) > 10log10(12·N_RB)+9 dB & SINR < 0 dB (≥ 5 s)"),
            listOf("sim1_imsi_catcher", "CELL_SPOOF", "45 / 85", "IMSI skóre ≥ 2 (45) / ≥ 4 (85) | DB nesoulad | TAC Δ≥3 | Ping ztráta"),
            listOf("sim1_unknown_cell", "CELL_SPOOF", "40 / 75", "F1 Geohash neznámé CI (40) nebo konflikt PCI/TAC/ARFCN (75)"),
            listOf("sim1_fspl_and_cqi", "CELL_SPOOF", "35 / 65–75", "Test PLMN/TAC/eNB (75) | FSPL přesný (65) | BW≤3 MHz / CQI≤3 (35)"),
            listOf("sim1_imu_ta_drop", "CELL_SPOOF", "35 / 55", "IMU klid & skok TA dolů → ≤ 1 na izolované buňce (55)"),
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
            listOf("gnss_imu_kinematics", "GNSS_SPOOF", "35 / 65", "IMU rest ≥ 10s & v > 20 km/h | ≥ 2 jumps > 65 m/s | Δh_baro > 40 m"),
            listOf("gnss_vs_bts_geo", "GNSS_SPOOF", "0* / 75", "Exact CI/MOCN tower > 45 km (*INFO single SIM; CRIT both SIMs)"),
            listOf("gnss_constellation_drop", "GNSS_SPOOF", "— / 65", "Multi-GNSS previously seen, non-GPS = 0 for ≥ 10s (≥ 7 GPS > 33)"),
            listOf("gnss_nmea_vs_location", "GNSS_SPOOF", "— / 75", "|NMEA−Location| > max(35, 3·hAcc)·mult for ≥ 3 epochs (±150 ms)"),
            listOf("gnss_adr_doppler_freeze", "GNSS_SPOOF", "35–40 / 70", "Sky Freeze ≥ 60s (<0.05°) | OppDop≥3 | C/N0 Step | ADR=0% ≥ 15s"),
            listOf("gnss_gyro_heading", "GNSS_SPOOF", "25–35 / 65", "|ΔCourse−ΔYaw_gyro| > 28°/40° (>14 km/h) | |B| ∉ [18, 95] µT"),
            listOf("imu_step_speed", "GNSS_SPOOF", "35 / —", "Walking & GNSS > 35 km/h | ≥ 8 steps/6s & GNSS < 0.5 km/h"),
            listOf("gnss_external_ref", "GNSS_SPOOF", "40 / 85", "ΔPos BT GNSS > max(30, 3·hAcc) (≥ 3 ep.) | |ΔUTC| > 1,000 ms"),
            listOf("time_triple_sync", "TIME", "20 / 70", "|GNSS−NTP| > 2s/5s | |GNSS−OS| > 2.5s/6s | |OS−NTP| > 3.5s/8s"),
            listOf("gnss_hw_clock", "TIME", "25 / —", "In-fix GnssClock discontinuity ≥ +2 | |drift| > 50,000 ns/s"),
            listOf("sim1_ta_vs_bts", "CELL_SPOOF", "25–35 / 65", "Exact BTS: |TA−BTS| > 1.5/3.5 km·taMult (coarse 4.5 km)"),
            listOf("sim1_power_vs_ta", "CELL_SPOOF", "35 / 65", "RSRP > FSPL_max + margin (≥ 5s) | Near-field TA≤1 & >−55 dBm"),
            listOf("sim1_rf_jamming", "CELL_JAM", "30 / 70", "(RSSI−RSRP) > 10log10(12·N_RB)+9 dB & SINR < 0 dB (≥ 5s)"),
            listOf("sim1_imsi_catcher", "CELL_SPOOF", "45 / 85", "IMSI score ≥ 2 (45) / ≥ 4 (85) | DB mismatch | TAC Δ≥3 | Ping loss"),
            listOf("sim1_unknown_cell", "CELL_SPOOF", "40 / 75", "F1 Geohash unseen CI (40) or PCI/TAC/ARFCN conflict (75)"),
            listOf("sim1_fspl_and_cqi", "CELL_SPOOF", "35 / 65–75", "Test PLMN/TAC/eNB (75) | Exact FSPL (65) | BW≤3 MHz / CQI≤3 (35)"),
            listOf("sim1_imu_ta_drop", "CELL_SPOOF", "35 / 55", "IMU rest & sudden TA collapse ≤ 1 on isolated cell (55)"),
            listOf("sim2_ta_vs_bts", "CELL_SPOOF", "25–35 / 65", "Independent TA vs. BTS distance verification for SIM slot 2"),
            listOf("sim2_power_vs_ta", "CELL_SPOOF", "35 / 65", "Independent RSRP vs. TA & FSPL ceiling check for SIM slot 2"),
            listOf("sim2_rf_jamming", "CELL_JAM", "30 / 70", "Independent wideband RSSI−RSRP & SINR jamming check for SIM 2"),
            listOf("sim2_imsi_catcher", "CELL_SPOOF", "45 / 85", "Independent IMSI Catcher scoring model for SIM slot 2"),
            listOf("sim2_unknown_cell", "CELL_SPOOF", "40 / 75", "Independent Geohash unseen/conflicting cell check for SIM 2"),
            listOf("sim2_fspl_and_cqi", "CELL_SPOOF", "35 / 65–75", "Independent FSPL ceiling, test ID & CQI audit for SIM slot 2"),
            listOf("sim2_imu_ta_drop", "CELL_SPOOF", "35 / 55", "Independent stationary TA drop anomaly check for SIM slot 2"),
            listOf("dual_sim_cross_check", "CELL_SPOOF", "45 / —", "Single-SIM targeted attack | ΔBTS > 40 km | Dual-SIM SINR < −1 dB (10s)"),
            listOf("net_integrity", "INTEGRITY", "35 / —", "Private DNS lacking internet | Captive | DATA_SUSPENDED | VPN (INFO)")
        )
        drawTable(c, y, headers, rows, listOf(0.24f, 0.14f, 0.11f, 0.51f), DARK_NAVY, fontSize = 6.55f, cellPadV = 1.65f)

        drawPageFooter(c, 16, totalPages, isCs)
        }
    }

    private fun drawPage17HistoryAnalyticsAndVerdicts(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(17, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 7 • ZÁLOŽKA 7: HISTORIE (ANALYTIKA, REPLAY & VERDIKTY)" else "CHAPTER 7 • TAB 7: HISTORY (ANALYTICS, REPLAY & VERDICTS)")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Správa relací, hloubková analytika (F8) a bodový inspektor" else "Session Browser, Deep Analytics Panel (F8) & Point Inspector", CYAN)

        val histCards = if (isCs) listOf(
            "1. Vyhledávání, přejmenování, mazání (5s Undo) & Import CSV (F15)" to
                "• Seznam relací podporuje fulltextové vyhledávání podle názvu, úpravu titulku tužkou, smazání s 5sekundovým tlačítkem Zpět (Undo) a přímý import cizí CSV trasy ze souborů Androidu.",
            "2. Filtrační čipy Waypointů (F12) & Bodový inspektor od #1" to
                "• Přehledné filtry [ Vše | Ruční | Výpadky | Kritické alarmy | Změny RAT ] vyberou klíčové události relace.\n" +
                "• Každý naměřený záznam je očíslován od #1 výše; klepnutí zobrazí kompletní technický detail (GNSS, SIM1/2, BTS, ΔTA, skóre rizika) a tlačítko „Zobrazit na Mapě“ zaměří bod přímo do Replay mapy.",
            "3. Panel hloubkové analytiky relace (F8) & Summary CSV" to
                "Po rozkliknutí karty relace spočítá SessionAnalytics: procentuální podíl technologií RAT (5G SA / 5G NSA / 4G / 3G / 2G), 10pásmové (5 dB) histogramy RSRP a SINR, souřadnice všech handoverů, nejdelší výpadek „No Service“ v sekundách, průměrnou přesnost GNSS i vybíjení baterie v %/h. Všechny relace lze hromadně vyexportovat do jedné tabulky Summary CSV.",
            "4. Zpětné přehodnocení relace pod jiným profilem (F2)" to
                "Tlačítko „Přehodnotit bezpečnost“ načte uložené forenzní snapshoty (securityInputsJson) každé vzorkované epochy a znovu je vyhodnotí enginem SecurityAnalyzer pod libovolným profilem (např. změna z MĚSTA na VLAK nebo DÁLNICI) či vypnutými kontrolami — ihned zobrazí rozdíl přidaných/odstraněných poplachů!",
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
            "4. Historical Security Snapshot Re-Evaluation (F2)" to
                "Tapping 'Re-evaluate Security' replays persisted securityInputsJson snapshots through SecurityAnalyzer under any Environment Profile (e.g., switching CITY → TRAIN) or disabled-check mask, reporting exact added/removed alarm deltas.",
            "5. Persistent Incident Verdicts (FP%) & 0.5×–10× Synced Replay (F3 / F10)" to
                "• Tag saved security_incidents as True Positive / False Positive / Uncertain to compute per-check FP% diagnostics inside Settings, and export CSV/GeoJSON.\n" +
                "• 'Play Replay' drives synchronized 0.5×–10× playback across both Map and Charts tabs."
        )
        for ((idx, pair) in histCards.withIndex()) {
            val col = listOf(CYAN, EMERALD, PURPLE, AMBER, CRIMSON)[idx]
            y = drawKeyValueRowBox(c, y, pair.first, pair.second, LIGHT_BG, col, 8.4f, 7.75f) + 6f
        }

        drawPageFooter(c, 17, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 18: Room v9 Persistence, Vault Encryption & All 7 Export Formats
    // =========================================================================
    private fun drawPage18PersistenceVaultAndExports(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(18, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 8 • DATABÁZE ROOM v9, ŠIFROVANÝ TREZOR & 7 EXPORTŮ" else "CHAPTER 8 • ROOM v9 PERSISTENCE, ENCRYPTED VAULT & 7 EXPORTS")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Lokální databáze Room v9, SQLCipher a šifrovaná záloha ZIP (F15/F18)" else "Room v9 Local Schema, SQLCipher Vault & AES-256 ZIP Backup (F15/F18)", PURPLE)

        y = drawTwoColumnCards(
            c, y,
            if (isCs) "6 tabulek Room v9 (MIGRATION_8_9)" else "6 Entities in Room v9 (MIGRATION_8_9)",
            if (isCs) {
                "• log_sessions: Hlavičky měřicích relací.\n" +
                "• telemetry_records: Vzorky polohy, RF SIM1/2, CA, TA, barometru, IMU, Ping, waypointy a securityInputsJson.\n" +
                "• bts_towers: Česká databáze BTS (s indexy PLMN/CI/PCI/TAC/eNB).\n" +
                "• cell_observations: F1 Geohash naučená mapa buněk.\n" +
                "• security_incidents: F3 Trvalý deník výstrah s verdikty.\n" +
                "• coverage_grid: F7 50m mediánová heatmapa pokrytí."
            } else {
                "• log_sessions: Drive-test session metadata.\n" +
                "• telemetry_records: GNSS, Dual-SIM RF, CA, TA, sensors, ping, waypoints & securityInputsJson.\n" +
                "• bts_towers: Czech BTS DB (indexed by PLMN/CI/PCI/TAC).\n" +
                "• cell_observations: F1 Geohash learned cell history.\n" +
                "• security_incidents: F3 Persistent alerts + verdicts.\n" +
                "• coverage_grid: F7 50 m median RSRP/SINR polygons."
            },
            PURPLE,
            if (isCs) "Šifrovaný trezor SQLCipher & Biometrie (F18)" else "SQLCipher Encryption & Biometric Lock (F18)",
            if (isCs) {
                "• SQLCipher: Volitelné šifrování lokální SQLite databáze 256bitovým klíčem uloženým v hardwarovém Android Keystore (AES-GCM).\n" +
                "• Biometrický zámek: Požaduje ověření otiskem/obličejem (BiometricPrompt) před otevřením naměřených dat.\n" +
                "• Záloha ZIP (F15): Zazipuje DB i nastavení s volitelným heslem AES-256 pro bezpečný přenos na jiný telefon."
            } else {
                "• SQLCipher: Optional full database encryption using a 256-bit passphrase wrapped in Android Keystore hardware AES-GCM.\n" +
                "• Biometric Lock: Gates startup access via system BiometricPrompt.\n" +
                "• AES-256 ZIP Backup/Restore (F15): Exports complete DB + settings with optional password encryption."
            },
            CRIMSON
        ) + 8f

        y = drawSectionHeading(c, y, if (isCs) "Všech 7 streamovaných exportních formátů (Download/GNSS_Net_Logger/)" else "All 7 Memory-Safe Streaming Export Formats", EMERALD)

        val exHeaders = if (isCs) listOf("Formát", "Přípona", "Obsah, standard & ochrana paměti") else listOf("Format", "Ext.", "Schema Contents, Standards & Streaming Safety")
        val exRows = if (isCs) listOf(
            listOf("1. Telemetrický CSV", ".csv", "Stránkovaný stream po 1 000 řádcích (bez OOM); GNSS, SIM1/2 RF/BTS/ΔTA/FSPL, CA, senzory, sec_* sloupce. Ochrana proti CSV injection ('=+-@)."),
            listOf("2. Souhrnný Summary CSV", ".csv", "Multi-relační tabulka pro srovnání drive-testů: délka, km, RAT podíly %, medián RSRP, handovery, výpadek s, vybíjení %/h."),
            listOf("3. Google Earth 3D KML", ".kml", "Barevně segmentovaná 3D trasa podle RSRP, extrudovaná nadmořská výška a špendlíky ručních i automatických waypointů."),
            listOf("4. Otevřený track GPX 1.1", ".gpx", "Standardní GPS Exchange (<trkpt> + <wpt>) s rozšířenými RF/GNSS tagy pro OsmAnd, BaseCamp a GPS nástroje."),
            listOf("5. GIS GeoJSON (3 typy)", ".geojson", "FeatureCollection pro QGIS/ArcGIS: a) bodové/liniové trasy, b) 50m mřížka pokrytí (jen buňky ≥ 3 vzorky), c) deník incidentů."),
            listOf("6. Surový GNSS log", "_gnss.txt", "Standardní Google GnssLogger formát (# Raw, Fix) se surovým Clock bias, Cn0, PseudorangeRate a ADR stavy."),
            listOf("7. RINEX 3.03 Observables", ".obs", "Vědecký geodetický formát RINEX 3.03 s hlavičkou APPROX POSITION XYZ a pozorováními L1C/L5X (C, L, D, S) pro RTKLIB.")
        ) else listOf(
            listOf("1. Telemetry CSV", ".csv", "1,000-row paged streaming (zero OOM); full GNSS, SIM1/2 RF/BTS/ΔTA/FSPL, CA, sensors, sec_* columns & formula-injection sanitization."),
            listOf("2. Multi-Session Summary CSV", ".csv", "Cross-session analytics table: duration, km, RAT %, median RSRP, handovers, longest outage, GNSS avg hAcc, battery %/h."),
            listOf("3. 3D Google Earth KML", ".kml", "Color-coded 3D path by signal tier, altitude extrusion, and annotated manual/auto waypoint placemarks."),
            listOf("4. GPX 1.1 Tracklog", ".gpx", "Universal GPS Exchange (<trkpt> + <wpt>) with RF/telemetry extensions for QGIS, OsmAnd & GIS toolchains."),
            listOf("5. GeoJSON (3 Schemas)", ".geojson", "RFC 7946 FeatureCollection for tracks, 50 m Coverage Grid polygons (filtered ≥ 3 samples/cell), and Security Incidents."),
            listOf("6. Raw GNSS Log", "_gnss.txt", "Google GnssLogger CSV (# Raw, Fix) recording full GnssClock counters, pseudorange rates, C/N0, and ADR."),
            listOf("7. RINEX 3.03 Observation", ".obs", "Geodetic RINEX 3.03 Observation Data with APPROX POSITION XYZ and dual-band observables (C, L, D, S) for RTKLIB PPK.")
        )
        y = drawTable(c, y, exHeaders, exRows, listOf(0.24f, 0.11f, 0.65f), EMERALD, fontSize = 7.15f, cellPadV = 3.0f) + 7f

        drawCalloutCard(
            c, y,
            if (isCs) "Ukládání přes MediaStore / Storage Access Framework (Android 10+)" else "Scoped Storage Compliance (MediaStore + SAF Share)",
            if (isCs) {
                "Všechny exporty se zapisují přímo přes MediaStore do složky Download/GNSS_Net_Logger/ nebo pomocí systémového okna Sdílet/Uložit (SAF FileProvider) bez nutnosti žádat o nebezpečné oprávnění ke všem souborům."
            } else {
                "All exports stream cleanly via MediaStore directly into Download/GNSS_Net_Logger/ or Android's Share/SAF picker without requesting broad external storage permissions."
            },
            CYAN_BG.withAlpha(110), CYAN
        )

        drawPageFooter(c, 18, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 19: Complete Settings Reference & 5 Interactive Demo Scenarios
    // =========================================================================
    private fun drawPage19SettingsAndDemoScenarios(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(19, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 9 • KOMPLETNÍ NASTAVENÍ & 5 DEMO ÚTOKŮ" else "CHAPTER 9 • COMPLETE SETTINGS REFERENCE & 5 DEMO SCENARIOS")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Referenční přehled všech voleb v dialogu Nastavení" else "Complete Settings Dialog Reference", SLATE)

        val sHeaders = if (isCs) listOf("Skupina v Nastavení", "Volby a přesné hodnoty / funkce")
        else listOf("Settings Section", "Parameters, Ranges & Exact Behavior")
        val sRows = if (isCs) listOf(
            listOf("Rychlé profily & Spoušť", "Pěší (Hybrid 5 s / 10 m + IMU klid) • Auto (Hybrid 10 s / 50 m + IMU klid) • Statické (Čas 10 s) • Posuvníky intervalu (1–60 s) & kroku (5–200 m)."),
            listOf("Jazyk & Přístupnost", "Jazyk (Auto / Čeština / English) • Vysoký kontrast • Velikost písma (100 / 125 / 150 %) • Režim Jízda • Nezhasínat displej • Tmavá/Světlá mapa."),
            listOf("Bezpečnostní profil (F4/F5)", "Profil prostředí (AUTO / MĚSTO / VENKOV / DÁLNICE / VLAK / BUDOVA) • Hystereze alarmu (0–30 s) • Režim (Zvuk / Vibrace / Tichý) • TTS hlasová hlášení • Vypínače 31 kontrol + FP% statistika."),
            listOf("Kalibrace RF & Barometru", "Krok TA (1× = 78,12 m / 2× = 156,24 m) + F13 Autokalibrace TA • Délka gNB ID pro 5G NR (22–32 bitů dle PLMN) • QNH barometru (výchozí 1013,25 hPa) • Ping interval & auto-doplňování BTS."),
            listOf("Externí GNSS, Raw & Offline", "Externí Bluetooth SPP NMEA přijímač (F6) • Paralelní Raw GNSS .txt + RINEX 3.03 .obs (F11) • Správce offline map OSM & režim Pouze offline mapa (F14)."),
            listOf("Záloha, Trezor & Demo", "Plná záloha/obnova ZIP (AES-256 heslo) • Šifrování lokální DB SQLCipher (F18) • Biometrický zámek • Vymazání naučených buněk • Simulační Demo režim.")
        ) else listOf(
            listOf("Presets & Trigger Criterion", "Walk (Hybrid 5s / 10m + IMU rest) • Drive (Hybrid 10s / 50m + IMU rest) • Static (Time 10s) • Time (1–60s) & Distance (5–200m) sliders."),
            listOf("Language & Accessibility", "App Language (Auto / CS / EN) • High Contrast • Font Scale (100% / 125% / 150%) • Driving Mode • Keep Screen On • Dark/Light OSM toggle."),
            listOf("Security Profile & Alerts", "Environment (AUTO / CITY / RURAL / HIGHWAY / TRAIN / INDOOR) • Hysteresis (0–30s) • Mode (Sound / Vibrate / Silent) • TTS Voice • 31 individual switches with FP% stats."),
            listOf("RF, TA & Barometer Calibration", "TA Step (1× = 78.12 m / 2× = 156.24 m) + F13 Auto-TA Calibration • Per-PLMN 5G NR gNB length (22–32 bits) • Barometer QNH (1013.25 hPa) • Ping interval & BTS geocoding."),
            listOf("External GNSS, Raw & Offline", "External BT SPP NMEA reference (F6) • Parallel Raw .txt + RINEX 3.03 .obs (F11) • Offline OSM Region manager & Offline-Only mode (F14)."),
            listOf("Backup, Vault & Demo Mode", "Full ZIP Backup/Restore (optional AES-256 password) • SQLCipher DB encryption & Biometric Lock (F18) • Clear Learned Cells • Demo Simulation toggle.")
        )
        y = drawTable(c, y, sHeaders, sRows, listOf(0.26f, 0.74f), SLATE, fontSize = 7.15f, cellPadV = 2.8f) + 8f

        y = drawSectionHeading(c, y, if (isCs) "Demo režim (Brno VUT FEKT) & 5 scénářů Simulátoru útoků" else "Demo Mode (Brno VUT FEKT) & 5 Interactive Attack Simulator Scenarios", AMBER)

        y = drawParagraph(c, y,
            if (isCs) {
                "Zapnutím volby „Simulační / Demo režim“ v Nastavení generuje DemoSimulationEngine realistickou jízdu kolem kampusu VUT FEKT (Technická 3082/12, 49.2266° N, 16.5750° E) a na záložce Podvody zpřístupní bezpečný simulátor pěti typů kyberneticko-fyzikálních útoků:"
            } else {
                "Enabling 'Simulation / Demo Mode' in Settings synthesizes a realistic drive around Brno VUT FEKT campus (49.2266° N, 16.5750° E) and unlocks a 5-scenario Attack Simulator on the Spoofing tab for training and verification:"
            }
        ) + 5f

        val demoScenarios = if (isCs) listOf(
            "1. GNSS Spoof" to "Vloží pouze 8 GPS L1 družic (bez L5/Galileo/GLONASS/ADR) s umělým C/N0 = 47,2 dB-Hz (σ = 0), kolapsem Dopplera (12,4 m/s), 2 skoky polohy, odchylkou NMEA 420 m, skokem +11,2 dB a konfliktem kurzu gyroskopu (52° vs 1,5°).",
            "2. GNSS Jamming" to "Srazí C/N0 všech družic k 16,5 dB-Hz, sníží AGC o −18 dB pod baseline a nastaví AGC skóre na 88 % (kritické zarušení L1/L5).",
            "3. 2G IMSI Catcher" to "Vynutí downgrade SIM 1 na 2G GSM (TAC 1, PCI 0, TA=0, −51 dBm, 0 sousedů, 100% ztráta pingu, privátní DNS 192.168.42.1 v neznámé buňce → kritické IMSI skóre + TA drop).",
            "4. TA + Výkon" to "Simuluje TA = 18 (~2,81 km), přitom extrémní RSRP = −45 dBm nad limitem FSPL po ≥ 5 s, úzký kanál 3 MHz, RSSI −5 dBm (Δ = 40 dB), SINR = −5,4 dB a CQI = 2.",
            "5. Časový útok" to "Vloží časový rozestup hodin GNSS (−6,82 s pod NTP) i posunutý OS/NITZ čas (+4,50 s nad NTP) → okamžitý kritický rozpor na trojúhelníku hodin."
        ) else listOf(
            "1. GNSS Spoof" to "Injects 8 GPS-L1-only SVs (zero L5/Galileo/ADR) at uniform 47.2 dB-Hz, collapsed Doppler spread (12.4 m/s), 2 jumps, 420 m NMEA divergence, +11.2 dB takeover jump & 52° vs 1.5° gyro turn conflict.",
            "2. GNSS Jamming" to "Crushes tracked C/N0 to 16.5 dB-Hz while dropping AGC −18 dB below baseline (88% interference score & critical jam alert).",
            "3. 2G IMSI Catcher" to "Forces SIM 1 downgrade to 2G GSM (TAC 1, TA=0, −51 dBm, 0 neighbors, 100% ping loss, private DNS 192.168.42.1 & unknown dense cell → critical IMSI Catcher + TA drop).",
            "4. TA + Power" to "Injects TA = 18 (~2.81 km) paired with physically impossible −45 dBm RSRP > FSPL for ≥ 5s, narrow 3 MHz LTE BW, RSSI −5 dBm (40 dB gap), SINR −5.4 dB & CQI 2.",
            "5. Time Drift" to "Skews GNSS UTC −6.82s behind SNTP while shifting OS/NITZ +4.50s ahead — triggering immediate critical 3-clock triangle faults."
        )
        for ((k, v) in demoScenarios) {
            y = drawKeyValueRowBox(c, y, k, v, AMBER_BG.withAlpha(105), AMBER, 8.0f, 7.35f) + 3.5f
        }

        drawPageFooter(c, 19, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 20: Consolidated Field Legends, Troubleshooting FAQ & Author Credits
    // =========================================================================
    private fun drawPage20LegendsFaqAndCredits(sink: UserManualPdfGenerator.ManualPageSink, isCs: Boolean, totalPages: Int) {
        sink.drawPage(20, PAGE_WIDTH, PAGE_HEIGHT) { c ->
        c.drawColor(Color.WHITE)
        drawRunningHeader(c, if (isCs) "KAPITOLA 10 • BAREVNÉ LEGENDY, FAQ & OCHRANA SOUKROMÍ" else "CHAPTER 10 • FIELD LEGENDS, TROUBLESHOOTING FAQ & CREDITS")

        var y = BODY_TOP_Y
        y = drawSectionHeading(c, y, if (isCs) "Kapesní tahák barevných škál, symbolů a stavů v1.10" else "Consolidated Field Legends (Map, SkyPlot, Security & BTS)", EMERALD)

        val lHeaders = if (isCs) listOf("Prvek UI", "Barevné prahy & vizuální symboly") else listOf("UI Component", "Color Tiers & Visual Symbols")
        val lRows = if (isCs) listOf(
            listOf("Mapa: RSRP & 50m mřížka", "Zelená ≥ −80 dBm  •  Limetková −80..−90  •  Oranžová −90..−105  •  Červená < −105 dBm."),
            listOf("Mapa: Rychlost / Satelity", "Rychlost: <10 modrá, 10–50 azur., 50–90 zel., >90 červ.  |  Satelity: <5 červ., 5–20 oranž., 21–30 žl./azur., 31–50 zel., >50 fial."),
            listOf("Mapa: PDOP / Přesnost", "PDOP: <0.7 zel., 0.7–1.5 žl., 1.5–2.5 oranž., 2.5–3.5 fial., >3.5 červ.  |  Přesnost: ≤2m, 2–5m, 5–12m, 12–25m, >25m."),
            listOf("Mapa: BTS & Δ S1−S2", "TM = fialová (23001), O2 = modrá (23002), VF = červená (23003), — čárkovaná RF linka.  |  Δ S1−S2: >+5dB zel., ±5dB azur., <−5dB růž."),
            listOf("SkyPlot Radar", "● plný kruh = ve fixu  •  ○ prstenec = mimo fix  •  ◎ zelený okraj = L5/E5a/B2a  •  C/N0: ≥35 zel., 25–34 azur., <25 žl."),
            listOf("Stavy bezpečnosti", "OK (zelená) • INFO (modrá) • WARNING (jantarová, dopad ≥ 25) • CRITICAL (červená, ≥ 65) • NOT_EVALUATED (šedá, 0 %).")
        ) else listOf(
            listOf("Map: RSRP & 50m Grid", "Green ≥ −80 dBm  •  Lime −80..−90  •  Amber −90..−105  •  Red < −105 dBm."),
            listOf("Map: Speed / Satellites", "Speed: <10 Blue, 10–50 Cyan, 50–90 Green, >90 Red  |  Sats: <5 Red, 5–20 Amber, 21–30 Cyan/Yel, 31–50 Green, >50 Violet."),
            listOf("Map: PDOP / Accuracy", "PDOP: <0.7 Grn, 0.7–1.5 Yel, 1.5–2.5 Org, 2.5–3.5 Purp, >3.5 Red  |  Acc: ≤2m, 2–5m, 5–12m, 12–25m, >25m."),
            listOf("Map: BTS & Δ S1−S2", "TM = Magenta (23001), O2 = Blue (23002), VF = Red (23003), - - - RF link.  |  Δ S1−S2: >+5dB Grn, ±5dB Cyan, <−5dB Pink."),
            listOf("SkyPlot Radar", "● Solid = Used in fix  •  ○ Ring = Visible  •  ◎ Green halo = L5/E5a/B2a  •  C/N0: ≥35 Grn, 25–34 Cyan, <25 Amber."),
            listOf("Security Severity", "OK (Green) • INFO (Blue) • WARNING (Amber, ≥ 25) • CRITICAL (Red, ≥ 65) • NOT_EVALUATED (Gray, 0% risk).")
        )
        y = drawTable(c, y, lHeaders, lRows, listOf(0.24f, 0.76f), EMERALD, fontSize = 7.1f, cellPadV = 2.6f) + 8f

        y = drawSectionHeading(c, y, if (isCs) "Časté otázky a řešení potíží v terénu (FAQ)" else "Field Troubleshooting FAQ", CYAN)

        val faqItems = if (isCs) listOf(
            "Proč je „AGC Jamming“ nebo „ADR fáze“ ve stavu NOT_EVALUATED?" to
                "Čip potřebuje 60 čistých vzorků pro učení AGC baseline (nebo starší telefon nepodporuje Raw GnssMeasurements). Pro nepřetržité ADR vypněte v Možnostech pro vývojáře Androidu GNSS duty cycling („Vynutit úplné měření GNSS“).",
            "Proč se u známé BTS objevuje jen „hrubý centroid“ nebo vysoké ΔTA?" to
                "OpenCelliD ukládá odhadované těžiště měření (±1–3 km), nikoli reálný stožár. Použijte tlačítko RÚIAN / OSM ve správci DB BTS, importujte CLF/NTM nebo vložte přesnou polohu DMS z mapy GSMweb (MANUAL priorita 100).",
            "Proč v autě či vlaku naskakují varování TA nebo IMU?" to
                "Zkontrolujte v Nastavení Profil prostředí (AUTO automaticky přepne na DÁLNICI nad 90 km/h; ve vlaku zvolte ručně VLAK). Pokud má váš modem krokování TA 156 m místo 78 m, zapněte Autokalibraci TA (2×) v Nastavení.",
            "Jak zajistit záznam na pozadí při zhasnuté obrazovce přes noc?" to
                "Na záložce Přehled klepněte na žlutou výzvu baterie a udělte aplikaci výjimku „Bez omezení / Neoptimalizovat“, aby systém Android po 15 minutách neuspal GPS a TelephonyCallback."
        ) else listOf(
            "Why do 'AGC Jamming' or 'Carrier ADR' show NOT_EVALUATED?" to
                "AGC baseline requires 60 clean sky warm-up samples (or Raw HAL support). To avoid Android GNSS duty cycling dropping carrier ADR every few seconds, enable 'Force full GNSS measurements' in Android Developer Options.",
            "Why does a serving BTS report 'coarse centroid' or moderate ΔTA?" to
                "Crowd-sourced OpenCelliD coordinates reflect cell center-of-mass (±1–3 km) rather than the physical mast. Run RÚIAN/OSM lookup in BTS Manager, import CLF/NTM, or paste exact DMS mast coordinates (MANUAL priority 100).",
            "How do I minimize false alarms on highways or high-speed trains?" to
                "Keep Environment Profile on AUTO (auto-switches > 90 km/h) or select TRAIN manually to widen TA/FSPL margins and suppress IMU rest alerts. Check F13 Auto-TA Calibration if your modem reports 2× TA steps (156.24 m).",
            "How do I prevent Android from killing overnight drive-test logs?" to
                "Tap the battery banner on the Overview tab (or OS App Info → Battery) and set 'Unrestricted' so Doze cannot throttle GPS or TelephonyManager callbacks."
        )
        for ((k, v) in faqItems) {
            y = drawKeyValueRowBox(c, y, k, v, LIGHT_BG, CYAN, 7.95f, 7.25f) + 4f
        }

        y += 4f
        drawCalloutCard(
            c, y,
            if (isCs) "Autor, ochrana soukromí a repozitář projektu" else "Author Attribution, Privacy Guarantee & Open Repository",
            if (isCs) {
                "• 100 % lokální zpracování (Room v9 + volitelný SQLCipher & biometrie) — žádný cloud, analytika ani API klíče.\n" +
                "• Autor: Ing. Jan Kufa, Ph.D. — Ústav radioelektroniky (ÚREL), FEKT, Vysoké učení technické v Brně.\n" +
                "• Kontakt & Web: kufa@vut.cz  •  https://www.vut.cz/lide/jan-kufa-125512\n" +
                "• Zdrojový kód, manuály PDF & APK: https://github.com/FreshSPK/GNSS-and-Net-Logger"
            } else {
                "• 100% On-Device Forensics (Room v9 + optional SQLCipher & Biometrics) — zero cloud, analytics, or API keys.\n" +
                "• Author: Ing. Jan Kufa, Ph.D. — Dept. of Radio Electronics (UREL), FEKT, Brno University of Technology.\n" +
                "• Contact: kufa@vut.cz  •  https://www.vut.cz/lide/jan-kufa-125512\n" +
                "• Source Code, PDF Handbooks & APK Releases: https://github.com/FreshSPK/GNSS-and-Net-Logger"
            },
            DARK_NAVY, VUT_RED, titleColor = Color.WHITE, bodyColor = Color.parseColor("#E2E8F0"),
            titleSize = 8.8f, bodySize = 7.7f
        )

        drawPageFooter(c, 20, totalPages, isCs)
        }
    }
}
