package com.example.export

import android.graphics.Color
import com.example.export.ManualPdfStyle.AMBER
import com.example.export.ManualPdfStyle.AMBER_BG
import com.example.export.ManualPdfStyle.BODY_TOP_Y
import com.example.export.ManualPdfStyle.CRIMSON
import com.example.export.ManualPdfStyle.CYAN
import com.example.export.ManualPdfStyle.CYAN_BG
import com.example.export.ManualPdfStyle.EMERALD
import com.example.export.ManualPdfStyle.LIGHT_BG
import com.example.export.ManualPdfStyle.LatexEq
import com.example.export.ManualPdfStyle.PAGE_HEIGHT
import com.example.export.ManualPdfStyle.PAGE_WIDTH
import com.example.export.ManualPdfStyle.PURPLE
import com.example.export.ManualPdfStyle.drawCalloutCard
import com.example.export.ManualPdfStyle.drawClockVerificationDiagram
import com.example.export.ManualPdfStyle.drawKeyValueRowBox
import com.example.export.ManualPdfStyle.drawLatexFormulaBox
import com.example.export.ManualPdfStyle.drawPageFooter
import com.example.export.ManualPdfStyle.drawRunningHeader
import com.example.export.ManualPdfStyle.drawSectionHeading
import com.example.export.ManualPdfStyle.drawSpoofingCn0DopplerChart
import com.example.export.ManualPdfStyle.drawTaVsRsrpChart
import com.example.export.ManualPdfStyle.drawTwoColumnCards
import com.example.export.ManualPdfStyle.withAlpha

internal object UserManualPdfPagesDetectors {

    fun drawPages12To18(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        drawPage12GnssFrontEndAndCn0(sink, isCs, totalPages)
        drawPage13DopplerDualBandAndConstellations(sink, isCs, totalPages)
        drawPage14SensorFusionAndBtsHorizon(sink, isCs, totalPages)
        drawPage15NmeaAdrFreezeAndBtRef(sink, isCs, totalPages)
        drawPage16ThreeClockUtcForensics(sink, isCs, totalPages)
        drawPage17TimingAdvanceAndFspl(sink, isCs, totalPages)
        drawPage18JammingImsiGeohashAndNet(sink, isCs, totalPages)
    }

    // =========================================================================
    // PAGE 12: 6.1 GNSS Front-End & Signal Spoofing (#1–#3) + Fig. 4 + Eq. (16)
    // =========================================================================
    private fun drawPage12GnssFrontEndAndCn0(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(12, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 6.1 • FYZIKA DETEKTORŮ GNSS: AGC & PROFIL C/N0 (#1–#3)"
                else "CHAPTER 6.1 • GNSS SIGNAL DETECTORS: AGC & C/N0 PROFILE (#1–#3)"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Jak funguje rušička vs. SDR spoofer a první tři detektory (Obr. 4)"
                else "Jamming vs. SDR Spoofing Intuition & Front-End Detectors #1–#3 (Fig. 4)",
                CRIMSON
            )

            y = drawCalloutCard(
                c, y,
                if (isCs) "Fyzikální základ pro nespecialisty: Proč je tak snadné GNSS rušit, ale těžké ho bezchybně napodobit?"
                else "Engineering Intuition: Why GNSS Is Easy to Jam Yet Hard to Spoof Cleanly",
                if (isCs) {
                    "Družicové signály přilétají z výšky ~20 200 km s výkonem ~ −130 dBm (slabší než vlastní tepelný šum přijímače). Rušička (Jammer) jen vysílá silnější šum a signál z vesmíru „přehluší“. Naproti tomu Spoofer vysílá z pozemní antény (SDR) falešné družicové signály s podvrženou polohou či časem — tím však poruší desítky fyzikálních vazeb najednou (směr, atmosféru, Doppler, hodiny i okolní senzory)."
                } else {
                    "GNSS signals arrive from 20,200 km altitude at ~ −130 dBm (weaker than thermal noise before code correlation). A Jammer simply floods the band with broadband energy so the receiver goes deaf. A Spoofer transmits synthetic satellite waveforms from a ground SDR antenna slightly louder than space signals — inevitably breaking multiple physical invariants (elevation attenuation, orbital Doppler, dual-band, clock & IMU)."
                },
                CYAN_BG.withAlpha(110), CYAN, titleSize = 8.4f, bodySize = 7.65f
            ) + 6f

            y = drawSpoofingCn0DopplerChart(c, y, isCs) + 6f

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "1. Mock Location / Fake GPS (gnss_mock • Skóre 85 CRIT)"
                else "1. OS Mock Location Injection (gnss_mock • Impact 85 CRIT)",
                if (isCs) {
                    "• Princip & blok: Ověřuje příznaky Android API (Location.isMock na API 31+ / isFromMockProvider()). Softwarové „Fake GPS“ aplikace obcházejí RF čip a vkládají souřadnice přímo do OS LocationManageru → okamžitý kritický poplach."
                } else {
                    "• Principle & Block: Inspects Location.isMock (API 31+) / isFromMockProvider(). Software spoofing apps inject coordinates directly into Android's framework without touching RF silicon → instant CRITICAL."
                },
                LIGHT_BG, CRIMSON, 8.1f, 7.45f
            ) + 5f

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "2. Detektor zarušení přes AGC smyčku (gnss_agc_jam • Skóre 35 WARN / 80 CRIT)"
                else "2. Receiver Front-End AGC Compression Jamming Detector (gnss_agc_jam • 35 / 80)",
                if (isCs) {
                    "• Co je blok AGC (Auto Gain Control): Rychlý automatický zesilovač před A/D převodníkem udržuje stálé napětí. Na čistém nebi zesiluje slabý šum naplno; přijde-li vnější RF rušení, celkový výkon stoupne a smyčka AGC okamžitě zmenší zisk (v dB), aby se čip nepřehltil.\n" +
                    "• Výpočetní bloky v SecurityAnalyzeru: (1) Učící blok ukládá klouzavý průměr B_t = 0,99·B_{t-1} + 0,01·AGC_t pouze při dobrém nebi (C/N0 ≥ 35 dB-Hz a ≥ 8 satelitů); (2) Teploměr zahřátí vyžaduje ≥ 60 čistých vzorků (brání falešnému alarmu hned po startu); (3) Kompresní blok počítá pokles S_AGC = clamp(5·(B_t − AGC_t), 0..100) ⇒ ≥ 35 % WARN, ≥ 65 % CRIT (pokles ~13 dB).\n" +
                    "• Proč nehlásí budovu či tunel: V tunelu družice zeslábnou, ale RF šum neroste — AGC proto neklesá."
                } else {
                    "• What AGC Does: Automatic Gain Control before the ADC holds constant signal swing. Under clear skies it runs near peak gain; if an external jammer injects RF noise power, AGC immediately attenuates front-end gain (dB) to avoid ADC clipping.\n" +
                    "• Pipeline Blocks: (1) Clean-Sky EMA Learner updates baseline B_t = 0.99·B_{t-1} + 0.01·AGC_t strictly when C/N0 ≥ 35 dB-Hz & ≥ 8 SVs; (2) Warm-up Gate requires ≥ 60 baseline samples; (3) Compression Scorer computes 5·(B_t − AGC_t) ⇒ ≥ 35% WARN, ≥ 65% CRIT (~13 dB drop).\n" +
                    "• Tunnel Immunity: Concrete attenuation blocks satellite signals without raising RF noise power, leaving AGC unperturbed."
                },
                LIGHT_BG, AMBER, 8.1f, 7.45f
            ) + 5f

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "3. Profil C/N0 podle elevace & inverze nad obzorem (gnss_cn0_profile • 35 / 70)"
                else "3. Elevation-Aware C/N0 Dispersion & Horizon Inversion (gnss_cn0_profile • 35 / 70)",
                if (isCs) {
                    "• Fyzikální princip: Skutečné družice nad hlavou (zenit ≥ 45°) jdou nejkratší cestou atmosférou do nejcitlivějšího směru antény. Družice nízko nad obzorem (5–20°) prochází násobně silnější atmosférou i překážkami a jsou výrazně slabší. Naopak jednoduchý pozemní SDR spoofer vysílá všechny virtuální satelity z jediné antény — všechny tak dorazí nepřirozeně vyrovnanou silou!\n" +
                    "• Výpočetní bloky: Filtruje viditelné satelity s elevací s rozpětím ΔEl ≥ 30° (N ≥ 6). Blok A (SDR Uniformita): průměr > 43,5 dB-Hz ∧ σ < 2,3 dB-Hz → CRIT (70). Blok B (Inverze): průměr u obzoru přehluší zenit o ≥ +5 dB (> 38 dB-Hz) → WARN (35)."
                } else {
                    "• Physical Principle: Real zenith spacecraft (El ≥ 45°) cross minimal atmosphere along peak patch-antenna boresight, while horizon SVs (5–20°) suffer long slant paths and obstructions. A ground single-antenna SDR spoofer radiates every synthetic SV through one common path, flattening dispersion!\n" +
                    "• Pipeline Blocks: Requires N ≥ 6 SVs spanning ΔEl ≥ 30°. Block A (SDR Overpower Uniformity): avg > 43.5 dB-Hz ∧ σ < 2.3 dB-Hz → CRIT (70). Block B (Horizon Inversion): low-elevation mean ≥ zenith mean + 5 dB (> 38 dB-Hz) → WARN (35)."
                },
                LIGHT_BG, CRIMSON, 8.1f, 7.45f
            ) + 5f

            drawLatexFormulaBox(
                c, y,
                if (isCs) "Rovnice disperze poměru nosná/šum C/N0 napříč oblohou"
                else "Carrier-to-Noise (C/N0) Sky Dispersion Criterion",
                listOf(
                    LatexEq(
                        "\\sigma_{C/N_0} = \\sqrt{\\frac{1}{N}\\sum_{i=1}^{N}\\left(C/N_{0,i} - \\overline{C/N_0}\\right)^{2}} < 2.3\\;\\mathrm{dB\\text{-}Hz} \\quad\\land\\quad \\overline{C/N_0} > 43.5\\;\\mathrm{dB\\text{-}Hz}",
                        "16",
                        if (isCs) "SDR spoofer (N ≥ 6, ΔEl ≥ 30°)" else "SDR spoofer (N ≥ 6, ΔEl ≥ 30°)"
                    )
                ),
                CRIMSON,
                eqFontSize = 9.0f
            )

            drawPageFooter(c, 12, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 13: 6.2 Orbital Doppler, Dual-Band L1+L5 & Multi-Constellation (#4, #5, #8)
    // =========================================================================
    private fun drawPage13DopplerDualBandAndConstellations(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(13, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 6.2 • ORBITÁLNÍ DOPPLER, L1+L5 & MULTI-KONSTELACE (#4, #5, #8)"
                else "CHAPTER 6.2 • ORBITAL DOPPLER, DUAL-BAND L1+L5 & MULTI-GNSS (#4, #5, #8)"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Kinematika družic na oběžné dráze & vícefrekvenční rozmanitost"
                else "Orbital Kinematics, Multi-Frequency Physics & Constellation Diversity",
                CYAN
            )

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "4. Detektor orbitálního Dopplerova rozptylu (gnss_doppler • Skóre 45 WARN)"
                else "4. Orbital Doppler Dispersion Detector (gnss_doppler • Impact 45 WARN)",
                if (isCs) {
                    "• Fyzikální princip (Nebeská mechanika): Družice GPS a Galilea neobíhají stacionárně — letí po drahách MEO (výška ~20 200 km) rychlostí ~3,9 km/s! Z pohledu stojícího telefonu na Zemi se vycházející družice přibližuje (záporná změna vzdálenosti, kladný Doppler až +4 kHz), kdežto družice nad hlavou má nulovou radiální rychlost a zapadající se vzdaluje (−4 kHz). Rozptyl radiálních rychlostí na obloze je proto přirozeně velký (σ ≈ 150–650 m/s).\n" +
                    "• Výpočetní bloky: (1) Vstupní filtr z GnssMeasurements přijme pouze družice s nejistotou rychlosti < 10 m/s (minimálně N ≥ 5 satelitů); (2) Statistický blok spočítá směrodatnou odchylku σ_ρ̇ = √[Σ(ρ̇_i − ρ̄)² / N]; (3) Pokud je σ_ρ̇ < 45 m/s, odhalí statický nebo naivní simulátor bez reálných Keplerovských drah.\n" +
                    "• Ochrana proti planému poplachu: V husté zástavbě s velkými odrazy stoupá nejistota měření nad 10 m/s — filtr pak vyhodnocení bezpečně přeskočí."
                } else {
                    "• Physical Principle (Celestial Mechanics): GPS and Galileo satellites are not geostationary — they orbit at 20,200 km moving ~3.9 km/s. Rising satellites approach the user (radial rate toward you, positive Doppler up to +4 kHz) while setting satellites recede (−4 kHz), creating a wide real-sky velocity spread σ ≈ 150–650 m/s even when your phone sits still.\n" +
                    "• Pipeline Blocks: (1) Precision Gate selects raw measurements with pseudorangeRateUncertainty < 10 m/s (requiring N ≥ 5 SVs); (2) Spread Engine computes σ(ρ̇); (3) Threshold Trigger fires WARN (45) if σ < 45 m/s.\n" +
                    "• False-Positive Guard: Poor noisy canyon epochs with rate uncertainty ≥ 10 m/s are excluded cleanly."
                },
                LIGHT_BG, CYAN, 8.3f, 7.65f
            ) + 8f

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "5. Konzistence dvoupásmového příjmu L1/E1 vs. L5/E5a (gnss_dual_band • Skóre 40 WARN)"
                else "5. Dual-Band L1/E1 vs. L5/E5a Consistency Detector (gnss_dual_band • Impact 40 WARN)",
                if (isCs) {
                    "• Fyzikální princip (Rozšíření spektra): Klasický signál GPS L1 / Galileo E1 (1575,42 MHz) vysílá na šířce pásma ~2 MHz a levný jednokonstelační SDR vysílač za pár tisíc korun jej dokáže snadno vygenerovat. Moderní signály L5 / E5a (1176,45 MHz) mají desetinásobnou čipovou frekvenci (20 MHz šířku), jinou modulaci a vyžadují fázově svázaný dvoukanálový SDR generátor.\n" +
                    "• Výpočetní bloky: (1) Paměťový blok si v průběhu relace zaznamená, že hardware telefonu L5/E5a spolehlivě podporuje (dualBandEverSeen = true); (2) Kontrola silného příjmu ověří, že na obloze je ≥ 8 silných L1 satelitů (> 32 dB-Hz — vylučuje hluboký stín v lese či budově); (3) Časovač výpadku spustí poplach, pokud pod čistým silným L1 nebem zmizí 100 % signálů L5/E5a po dobu ≥ 10 s."
                } else {
                    "• Physical Principle (Spread Spectrum Complexity): Legacy GPS L1 / Galileo E1 (1575.42 MHz) uses a narrow ~2 MHz bandwidth that inexpensive hobby SDRs synthesize easily. Modern L5 / E5a signals (1176.45 MHz) occupy 10× wider bandwidth (20 MHz) with modernized pilot/data modulation requiring phase-locked dual-channel RF hardware.\n" +
                    "• Pipeline Blocks: (1) Capability Latch marks dualBandEverSeen once real L5/E5a tracking is confirmed; (2) Clear-Sky Gate verifies ≥ 8 strong L1 satellites (> 32 dB-Hz) so indoor shadowing never false-triggers; (3) Persistence Timer fires WARN (40) after ≥ 10s of total L5 absence."
                },
                LIGHT_BG, PURPLE, 8.3f, 7.65f
            ) + 8f

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "8. Výpadek vícekonstelační rozmanitosti (gnss_constellation_drop • Skóre 65 CRIT)"
                else "8. Multi-Constellation Extinction Detector (gnss_constellation_drop • Impact 65 CRIT)",
                if (isCs) {
                    "• Fyzikální princip: V reálném světě vysílají nad Evropou nezávisle čtyři systémy: americký GPS (CDMA), evropské Galileo (BOC), ruský GLONASS (odlišné kmitočty FDMA pro každou družici!) a čínské BeiDou. Běžný spoofer falešného GPS vysílá silný signál jen v kódu GPS L1 a ostatní systémy buď vůbec negeneruje, nebo je svým výkonem přehluší.\n" +
                    "• Výpočetní bloky: (1) Baseline paměti vyžaduje, aby telefon dříve během relace viděl ≥ 3 ne-GPS družice (Galileo/GLONASS/BeiDou); (2) Při náhlém zmizení VŠECH ne-GPS satelitů, zatímco GPS hlásí ≥ 7 silných družic (> 33 dB-Hz) po ≥ 10 s, vyhlásí blok kritické podezření na jednokonstelační útok."
                } else {
                    "• Physical Principle: Real open skies simultaneously deliver four independent satellite architectures: US GPS (CDMA), EU Galileo (BOC), Russian GLONASS (per-SV FDMA frequencies!), and Chinese BeiDou. Most practical field spoofers synthesize only GPS L1 while drowning out authentic Galileo/GLONASS/BeiDou channels.\n" +
                    "• Pipeline Blocks: (1) History Gate confirms ≥ 3 non-GPS satellites were observed earlier; (2) Extinction Trigger fires CRITICAL (65) if non-GPS count drops to zero for ≥ 10s while ≥ 7 strong GPS SVs (> 33 dB-Hz) remain locked."
                },
                LIGHT_BG, EMERALD, 8.3f, 7.65f
            ) + 8f

            drawCalloutCard(
                c, y,
                if (isCs) "Kombinační síla těchto tří bloků v reálném provozu"
                else "Defense-in-Depth Synergy Across These Three RF Detectors",
                if (isCs) {
                    "Aby útočník prošel kolem detektorů #3, #4, #5 a #8 bez jediného varování, nestačí mu levný jednoanténní SDR přehrávač — musel by v reálném čase počítat 3D polohu uživatele, odděleně modulovat desítky družic napříč GPS+Galileo+GLONASS+BeiDou v pásmech L1 i L5 se správným atmosférickým útlumem a přesnou Keplerovskou dynamikou Dopplera."
                } else {
                    "To evade checks #3, #4, #5, and #8 simultaneously, an attacker cannot use a simple single-band SDR replay: they must synthesize phase-coherent GPS+Galileo+GLONASS+BeiDou ephemerides across both L1 and L5 bands with per-satellite elevation attenuation and true orbital Doppler trajectories."
                },
                AMBER_BG.withAlpha(110), AMBER, titleSize = 8.4f, bodySize = 7.65f
            )

            drawPageFooter(c, 13, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 14: 6.3 Sensor Fusion: IMU Kinematics, Barometer, Gyro & BTS (#6, #7, #11, #12)
    // =========================================================================
    private fun drawPage14SensorFusionAndBtsHorizon(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(14, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 6.3 • FÚZE SENZORŮ: IMU, BAROMETR, GYROSKOP & BTS (#6, #7, #11, #12)"
                else "CHAPTER 6.3 • SENSOR FUSION: IMU, BAROMETER, GYRO & BTS HORIZON (#6, #7, #11, #12)"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Fyzikální fúze nezávislých inerciálních a tlakových senzorů s rádiem GNSS"
                else "Cross-Domain Fusion: Coupling Immune On-Device Sensors Against Spoofed RF",
                PURPLE
            )

            y = drawLatexFormulaBox(
                c, y,
                if (isCs) "Hypsometrická rovnice barometrické výšky & projekce rotace gyroskopu na tíhový vektor"
                else "Barometric Altitude Equation & Gravity-Projected Inertial Yaw Integration",
                listOf(
                    LatexEq(
                        "h_{\\mathrm{baro}} = 44\\,330\\left[1 - \\left(\\frac{p}{p_0}\\right)^{0.1903}\\right] \\;\\; [\\mathrm{m}], \\qquad \\left|\\Delta h_{\\mathrm{GNSS}} - \\Delta h_{\\mathrm{baro}}\\right| > 40\\;\\mathrm{m}",
                        "17",
                        if (isCs) "5s okno rozdílu výšek" else "5s altitude delta gate"
                    ),
                    LatexEq(
                        "\\omega_{\\mathrm{vert}} = -\\frac{\\mathbf{g} \\cdot \\boldsymbol{\\omega}}{\\left\\|\\mathbf{g}\\right\\|}, \\qquad \\Delta\\psi_{4\\mathrm{s}} = \\sum_{k} \\omega_{\\mathrm{vert},k}\\,\\Delta t_k",
                        "18",
                        if (isCs) "Vs. ΔCourse GNSS (v > 14 km/h)" else "Vs. GNSS turn (v > 14 km/h)"
                    )
                ),
                PURPLE,
                eqFontSize = 9.0f
            ) + 6f

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "6. Fúze GNSS vs. IMU kinematika & barometr (gnss_imu_kinematics • 35 WARN / 65 CRIT)"
                else "6. GNSS vs. IMU Kinematics & Barometer Fusion (gnss_imu_kinematics • 35 / 65)",
                if (isCs) {
                    "• Fyzikální podstata: Akcelerometr, krokoměr a tlakový výškoměr snímají lokální fyzikální síly uvnitř telefonu — žádný RF vysílač zvenčí je nemůže ovlivnit!\n" +
                    "• Blok 1 — Detektor klidu (ImuStationaryTracker): Potvrzuje klid přes 5 kritérií najednou po ≥ 4 s: 0 kroků, odchylka zrychlení ||a|−9,81| < 0,75 m/s², rotace |ω| < 0,25 rad/s, stabilní magnetometr ΔB < 4 µT a stabilní azimut < 15°. Pokud GNSS přesto hlásí rychlost > 20 km/h (Δv > 2 m/s) po ≥ 10 s klidu → WARN (35) (potlačeno v profilu VLAK).\n" +
                    "• Blok 2 — Teleportace polohy: Záznam ≥ 2 skoků > 65 m/s během 120 s (typické při převzetí přijímače spooferem) → CRIT (65).\n" +
                    "• Blok 3 — Barometrická kotva výšky: Atmosférický tlak p se mění hladce ~1 hPa / 8,4 m. Uletí-li výška GNSS o > 40 m za 5 s bez odpovídající změny h_baro (17) → poplach falešné 3D výšky."
                } else {
                    "• Physical Principle: Accelerometer, step detector, and MEMS barometer sense local gravity, inertia, and air column pressure inside the phone — completely immune to external RF attacks.\n" +
                    "• Block 1 — 5-Sensor Rest Gate (ImuStationaryTracker): Requires ≥ 4s stationary across 0 steps, | |a|−9.81 | < 0.75 m/s², |ω| < 0.25 rad/s, Δ|B| < 4 µT, ΔAz < 15°. Sustained GNSS speed > 20 km/h after ≥ 10s rest → WARN (35) (suppressed in TRAIN mode).\n" +
                    "• Block 2 — Coordinate Teleportation: ≥ 2 impossible velocity jumps > 65 m/s within 120s → CRIT (65).\n" +
                    "• Block 3 — Barometric Vertical Anchor: Pressure altitude h_baro (17) rejects > 40 m GNSS vertical jumps over 5s."
                },
                LIGHT_BG, CRIMSON, 8.2f, 7.45f
            ) + 6f

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "11. Fúze směru jízdy: Gyroskop na vektoru gravitace vs. GNSS (gnss_gyro_heading • 25/35/65)"
                else "11. Gravity-Projected Gyroscope Yaw vs. GNSS Course (gnss_gyro_heading • 25/35/65)",
                if (isCs) {
                    "• Proč nestačí obyčejná osa Z gyroskopu? Telefon v držáku v autě bývá nakloněný nebo otočený na bok — osa Z pak neměří zatáčení v horizontální rovině silnice.\n" +
                    "• Výpočetní bloky: Engine nejdříve z akcelerometru změří směr zemské tíže g, promítne na něj 3D vektor úhlové rychlosti ω podle rovnice (18) a spočítá čistou horizontální zatáčku Δψ za 4 s. Při jízdě (> 14 km/h) porovnává |ΔCourse_GNSS − Δψ_gyro|: odchylka > 28° → WARN (35), > 40° → CRIT (65) (např. auto odbočilo do ulice, ale spoofer drží rovnou trasu!). Současně hlídá normu geomagnetického pole |B| mimo pozemský rozsah 18–95 µT (WARN 25)."
                } else {
                    "• Why Raw Gyro-Z Fails: A phone mounted at any tilt or landscape angle in a vehicle does not align its Z axis with Earth vertical.\n" +
                    "• Pipeline Blocks: Projects 3D angular velocity ω onto measured gravity vector g (Eq. 18) to integrate true horizontal Earth-frame yaw Δψ over 4s. Above 14 km/h, divergence |ΔCourse_GNSS − Δψ_gyro| > 28° → WARN (35), > 40° → CRIT (65) — catching static-route spoofers during real turns! Also verifies Earth magnetic norm |B| ∈ [18, 95] µT (WARN 25)."
                },
                LIGHT_BG, PURPLE, 8.2f, 7.45f
            ) + 6f

            drawTwoColumnCards(
                c, y,
                if (isCs) "12. Krokoměr vs. rychlost (imu_step_speed • 35)" else "12. Step Cadence vs. Speed (imu_step_speed • 35)",
                if (isCs) {
                    "• Hardwarový STEP_DETECTOR sleduje klouzavé 6s okno lidských kroků.\n" +
                    "• Hlásí WARN (35), pokud chodec vykazuje kroky při GNSS rychlosti > 35 km/h (falešná rychlost jízdy), nebo naopak ≥ 8 kroků za 6 s při zamrzlém GNSS < 0,5 km/h (s přesným fixem hAcc < 8 m)."
                } else {
                    "• Hardware STEP_DETECTOR tracks a rolling 6s walking cadence window.\n" +
                    "• Flags WARN (35) if active footsteps co-occur with GNSS > 35 km/h, or ≥ 8 steps occur within 6s while GNSS freezes < 0.5 km/h (hAcc < 8 m)."
                },
                AMBER,
                if (isCs) "7. Prostorová shoda GNSS vs. BTS (gnss_vs_bts_geo • 75)" else "7. GNSS vs. Exact BTS Horizon (gnss_vs_bts_geo • 75)",
                if (isCs) {
                    "• Fyzika šíření: Pozemní BTS buňka má praktický dosah < 35 km (bezpečnostní hranice 45 km).\n" +
                    "• Bere POUZE přesné stožáry (RÚIAN/OSM/CLF/MANUAL). Vzdálenost > 45 km na OBOU SIM → CRIT (75) (spoofer posunul GNSS daleko mimo okres); jen na 1 SIM → INFO (chybná souřadnice v DB)."
                } else {
                    "• Propagation Horizon: Terrestrial cellular towers cannot serve past ~45 km.\n" +
                    "• Uses strictly exact mast records (RÚIAN/OSM/CLF/MANUAL). Both SIMs > 45 km → CRIT (75) (spoofed GNSS position); single SIM > 45 km → INFO (DB coordinate error)."
                },
                CYAN
            )

            drawPageFooter(c, 14, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 15: 6.4 Baseband NMEA, Carrier Phase ADR, Sky Freeze & BT Ref (#9, #10, #13)
    // =========================================================================
    private fun drawPage15NmeaAdrFreezeAndBtRef(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(15, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 6.4 • BASEBAND NMEA, FÁZE NOSNÉ ADR, SKY FREEZE & BT (#9, #10, #13)"
                else "CHAPTER 6.4 • BASEBAND NMEA, CARRIER ADR, SKY FREEZE & BT REF (#9, #10, #13)"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Kontrola vrstev Androidu, fyzika fáze nosné vlny a externí reference"
                else "Framework vs. Baseband Audit, Carrier-Phase Physics & External Reference",
                PURPLE
            )

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "9. Surové NMEA vs. Android Location API (gnss_nmea_vs_location • Skóre 75 CRIT)"
                else "9. Baseband NMEA vs. Android Location API (gnss_nmea_vs_location • Impact 75 CRIT)",
                if (isCs) {
                    "• Princip dvou vrstev OS: Rootové moduly či Xposed hooky často falšují polohu přímo v aplikační službě Android LocationManager, aniž by dokázaly přepsat nízkoúrovňový textový výstup modemu (věty NMEA \$GNGGA a \$GNRMC).\n" +
                    "• Výpočetní bloky: (1) NMEA Listener kontroluje 8bitový XOR součet *XX každé věty (vyloučí poškozené přenosy); (2) Párovací blok spáruje UTC čas věty NMEA s nejbližším Location fixem v úzkém okně ±150 ms; (3) Haversine práh Θ_NMEA (19) zohledňuje jak přesnost σ_hor, tak násobič profilu m_NMEA. Odchylka po ≥ 3 po sobě jdoucí epochy → CRITICAL (75)."
                } else {
                    "• Two-Layer OS Principle: Root/Xposed location spoofers frequently hook Android's Java LocationManager API while failing to intercept raw modem baseband NMEA sentences (\$GNGGA/\$GNRMC).\n" +
                    "• Pipeline Blocks: (1) Checksum Validator verifies XOR *XX integrity; (2) UTC Matcher aligns NMEA and Location timestamps within ±150 ms; (3) Distance Gate Θ_NMEA (19) scales with hAcc and profile multiplier. Divergence for ≥ 3 consecutive epochs → CRITICAL (75)."
                },
                LIGHT_BG, PURPLE, 8.2f, 7.45f
            ) + 6f

            y = drawLatexFormulaBox(
                c, y,
                if (isCs) "Adaptivní práh prostorové odchylky NMEA vs. Android Location API"
                else "Adaptive Spatial Divergence Threshold (NMEA Baseband vs. Location API)",
                listOf(
                    LatexEq(
                        "\\Theta_{\\mathrm{NMEA}} = \\max\\!\\left(35\\;\\mathrm{m},\\; 3.0\\,\\sigma_{\\mathrm{hor}}\\right) \\cdot m_{\\mathrm{NMEA}}",
                        "19",
                        if (isCs) "Párování UTC ±150 ms, ≥ 3 epochy" else "UTC ±150 ms pairing, ≥ 3 epochs"
                    )
                ),
                PURPLE,
                eqFontSize = 9.0f
            ) + 6f

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "10. Složený detektor fáze nosné, inverzního Dopplera a zamrzlé oblohy (gnss_adr_doppler_freeze • 35/40/70)"
                else "10. Composite Carrier ADR, Opposite Doppler & Sky-Freeze Engine (gnss_adr_doppler_freeze • 35/40/70)",
                if (isCs) {
                    "Sdružuje 4 nezávislé fyzikální bloky nad surovou telemetrií GnssMeasurements:\n" +
                    "• Blok A — Zamrzlé nebe / Sky Freeze (CRIT 70): Reálná družice se přesouvá rychlostí ~0,5°/min. Sleduje po sobě jdoucí 60s okna — jestliže celkový pohyb azimutu i elevace všech družic klesne pod 0,05°, přijímač přehrává zamrzlou nebo zacyklenou statickou nahrávku.\n" +
                    "• Blok B — Opačný Doppler / Opposite Doppler (WARN 40): Z geometrie platí, že když družice na nebi stoupá (roste elevace), zkracuje se vzdálenost k ní — radiální rychlost musí mít záporné znaménko. Pokud ≥ 3 družice v 60s okně stoupají, ale Doppler tvrdí, že se vzdalují (nebo naopak), odhalí to nekonzistentní výpočet v SDR simulátoru.\n" +
                    "• Blok C — Skok výkonu při převzetí / Takeover Step (WARN 40): Když telefon leží v klidu a průměrné C/N0 skokově poskočí nahoru o ≥ +9 až +12 dB (dle profilu), signalizuje to zapnutí silnějšího pozemního vysílače přes reálný signál.\n" +
                    "• Blok D — Fáze nosné ADR (WARN 35): Zajištění koherentní fáze nosné vlny (λ = 19 cm) je pro levný SDR nejtěžší. Nulový podíl platného ADR po ≥ 15 s při ≥ 6 silných družicích (> 38 dB-Hz) varuje před nekoherentním signálem (nebo zapnutým duty-cyclingem)."
                } else {
                    "Combines four physical sub-detectors over raw GnssMeasurements telemetry:\n" +
                    "• Block A — Sky Freeze (CRIT 70): Real MEO satellites visibly sweep across the sky (~0.5°/min). Tracks 60s azimuth/elevation windows; total angular motion < 0.05° exposes looped or static RF playback.\n" +
                    "• Block B — Opposite Doppler Sign (WARN 40): Rising satellites physically decrease range toward the user (negative pseudorangeRate). Observing ≥ 3 satellites over 60s whose elevation trend contradicts their Doppler velocity sign unmasks faulty simulator trajectory math.\n" +
                    "• Block C — Stationary Takeover Step (WARN 40): Sudden uniform C/N0 surge (+9..+12 dB per profile) while stationary captures the moment an overpowering spoofer locks onto the receiver.\n" +
                    "• Block D — Missing Carrier Phase ADR (WARN 35): Generating phase-coherent 19 cm carrier waves without cycle slips is technically demanding. Seeing 0% valid ADR for ≥ 15s despite ≥ 6 strong SVs (> 38 dB-Hz) warns of incoherent spoofing or duty cycling."
                },
                LIGHT_BG, CYAN, 8.2f, 7.35f
            ) + 6f

            drawKeyValueRowBox(
                c, y,
                if (isCs) "13. Externí hardwarová reference Bluetooth SPP GNSS (gnss_external_ref • 40 WARN / 85 CRIT)"
                else "13. External Hardware Reference Receiver via BT SPP (gnss_external_ref • 40 WARN / 85 CRIT)",
                if (isCs) {
                    "• Architektura: Páruje nezávislý externí přijímač (např. u-blox F9P se střešní anténou přes sériový profil Bluetooth RFCOMM), čímž vzniká druhá fyzikálně oddělená měřicí větev mimo interní modem telefonu.\n" +
                    "• Bloky porovnání: Parsuje živé \$GPGGA/\$GNGGA/\$GPRMC a porovnává polohu proti internímu GPS: ΔPos > max(30 m, 3·hAcc) po ≥ 3 epochy → CRIT (85); nesoulad UTC času |ΔUTC| > 1 000 ms → WARN (40)."
                } else {
                    "• Architecture: Connects a physically separate Bluetooth SPP NMEA receiver (e.g., roof-mounted u-blox F9P) creating an independent ground-truth reference outside the phone's baseband.\n" +
                    "• Comparison Blocks: Parses live \$GGA/\$RMC sentences; spatial divergence > max(30 m, 3·hAcc) for ≥ 3 epochs → CRIT (85); clock discrepancy |ΔUTC| > 1,000 ms → WARN (40)."
                },
                LIGHT_BG, EMERALD, 8.2f, 7.45f
            )

            drawPageFooter(c, 15, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 16: 6.5 Three-Clock UTC Forensics & GnssClock (#14–#15) + Fig. 5
    // =========================================================================
    private fun drawPage16ThreeClockUtcForensics(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(16, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 6.5 • FORENZNÍ AUDIT 3 HODIN UTC & KRYSTAL GNSSSCLOCK (#14–#15)"
                else "CHAPTER 6.5 • 3-CLOCK UTC FORENSICS & QUARTZ TCXO OSCILLATOR (#14–#15)"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Odhalení časového útoku, replay (Meaconing) a nestability hodin — Obr. 5"
                else "Detecting Meaconing Replay & Carrier NITZ Skew via Three Clocks (Fig. 5)",
                AMBER
            )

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
                eqFontSize = 9.0f,
                footerLegend = if (isCs) {
                    "Kritické prahy: |GNSS − NTP| > 5,0 s (CRIT 70), |GNSS − OS| > 6,0 s, |OS − NTP| > 8,0 s při AutoTime=ON; varování od 2,0 / 2,5 / 3,5 s (20)."
                } else {
                    "Critical thresholds: |GNSS − NTP| > 5.0 s (Impact 70), |GNSS − OS| > 6.0 s, |OS − NTP| > 8.0 s (AutoTime=ON); warnings at 2.0 / 2.5 / 3.5 s (20)."
                }
            ) + 6f

            y = drawTwoColumnCards(
                c, y,
                if (isCs) "3 nezávislé zdroje času & RFC 4330 SNTP blok" else "3 Independent Clocks & SNTP Pool Block",
                if (isCs) {
                    "1. GNSS UTC: Z hardwarových čítačů GnssClock (FullBiasNanos, přesnost ~ns), záložně z fixTimestampMs (přísně se stářím fixu ≤ 3 s a přičtením uplynulého času monotonic podle (21)).\n" +
                    "2. OS / Mobilní NITZ: Čas systému Android (v GSM/LTE/5G síti synchronizovaný zprávou operátora NITZ).\n" +
                    "3. Internet SNTP (UDP:123): Každých 60 s změří 4 časové značky (T1..T4) vůči serverům CESNET/Cloudflare/pool.ntp.org a vybere medián z nejnižších RTT bez asymetrie sítě."
                } else {
                    "1. GNSS UTC: Derived preferentially from GnssClock hardware counters (FullBiasNanos) or fixTimestampMs gated by ≤ 3 s fix age and monotonic elapsed correction (21).\n" +
                    "2. Android OS / Carrier NITZ: System time disciplined by cellular NITZ signaling.\n" +
                    "3. Internet SNTP (UDP:123): Refreshed every 60s against tik.cesnet.cz, tak.cesnet.cz, cloudflare & pool.ntp.org taking the lowest-RTT median."
                },
                CYAN,
                if (isCs) "Kontrola #15: Stabilita křemenného oscilátoru TCXO (25)" else "Check #15: Quartz TCXO Stability Audit (Impact 25)",
                if (isCs) {
                    "• Každou GNSS čipovou sadu řídí místní teplotně kompenzovaný krystal (TCXO) s stabilitou řádově jednotek ppm. Kontrola sleduje během 3D fixu (≥ 4 sat.) dva hardwarové stavy:\n" +
                    "1. In-fix skoky čítače hardwareClockDiscontinuityCount ≥ +2 od získání fixu (náhlé přepnutí hodinové domény při převzetí útočníkem).\n" +
                    "2. Odchylka frekvence |clockDriftNanosPerSec| > 50 000 ns/s (±50 ppm — mimo fyzikální meze reálného krystalu v telefonu)."
                } else {
                    "• Inside the GNSS receiver sits a temperature-compensated crystal oscillator (TCXO) normally stable to a few ppm. After a ≥ 4-SV fix locks, two raw metrics are audited:\n" +
                    "1. In-fix jumps of hardwareClockDiscontinuityCount ≥ +2 relative to lock time (clock-domain takeover discontinuity).\n" +
                    "2. Drift rate |clockDriftNanosPerSec| > 50,000 ns/s (±50 ppm, far beyond physical mobile TCXO tolerance)."
                },
                AMBER
            ) + 6f

            drawCalloutCard(
                c, y,
                if (isCs) "Jak trojúhelník hodin izoluje typ útoku (GNSS Replay vs. Falešná BTS)"
                else "How the Three-Clock Triangle Pinpoints Attack Origin (Meaconing vs. Rogue BTS)",
                if (isCs) {
                    "Při tzv. Meaconing útoku útočník nahraje reálný signál GNSS a později jej znovu odvysílá — přijímač tak ukáže včerejší čas GNSS, přitom OS i NTP ukazují dnešek (GNSS ≠ NTP ∧ OS ≈ NTP). Naopak falešná základnová stanice (IMSI Catcher) může podvrhnout síťový čas NITZ, takže se vychýlí hodiny OS vůči GNSS i NTP (OS ≠ NTP ∧ GNSS ≈ NTP). Útočník nemůže zmanipulovat nezávislé atomové NTP servery."
                } else {
                    "During a GNSS Replay (Meaconing) attack, re-broadcasting a saved RF capture embeds past ephemeris time while OS and NTP remain accurate (GNSS ≠ NTP ∧ OS ≈ NTP). Conversely, a rogue cellular base station pushing malformed NITZ shifts OS time away from both GNSS and NTP (OS ≠ NTP ∧ GNSS ≈ NTP) — making clock forensics decisive."
                },
                AMBER_BG.withAlpha(110), AMBER, titleSize = 8.4f, bodySize = 7.65f
            )

            drawPageFooter(c, 16, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 17: 6.6 Cellular Timing Advance (ΔTA) & FSPL Ceiling (#16–#17) + Fig. 6
    // =========================================================================
    private fun drawPage17TimingAdvanceAndFspl(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(17, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 6.6 • FYZIKA TIMING ADVANCE (ΔTA) & STROPU FSPL (#16–#17)"
                else "CHAPTER 6.6 • TIMING ADVANCE (ΔTA) & FSPL CEILING PHYSICS (#16–#17)"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Rychlost světla (TA), model útlumu makrobuňky a zákon FSPL — Obr. 6"
                else "Speed-of-Light Timing Advance, Path-Loss Corridor & FSPL Law (Fig. 6)",
                CYAN
            )

            y = drawTaVsRsrpChart(c, y, isCs) + 6f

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
                eqFontSize = 8.9f
            ) + 6f

            y = drawKeyValueRowBox(
                c, y,
                if (isCs) "Check A (#16): Fyzika Timing Advance vs. mapa stožárů (sim*_ta_vs_bts • 25 / 35 / 65)"
                else "Check A (#16): Speed-of-Light Timing Advance vs. Known BTS (sim*_ta_vs_bts • 25 / 35 / 65)",
                if (isCs) {
                    "• Intuitivní princip pro nespecialisty: Aby se signály stovek telefonů vysílajících na stejném kmitočtu nesrazily na přijímači základnové stanice, nařizuje BTS každému telefonu, o kolik mikrosekund dříve (Timing Advance = TA) musí vyslat svůj datový rámec. Protože radiové vlny letí rychlostí světla tam i zpět, odpovídá 1 jednotka LTE TA přesně kruhové okružnici o poloměru 78,12 m (příp. 156,24 m v 2× krokování modemu).\n" +
                    "• Výpočetní bloky: Engine porovná poloměr z TA (d_TA) proti geodetické Haversine vzdálenosti d_BTS ke známému stožáru v databázi. Pokud jde o přesný záznam (RÚIAN/OSM/CLF/MANUAL), rozdíl > 1 500 m × taMult vyvolá WARN (35) a > 3 500 m × taMult CRIT (65); u hrubého centroidu OpenCelliD toleruje 4 500 m. Zachycuje jak falešnou BTS na jiném místě, tak podvrženou polohu GNSS!"
                } else {
                    "• Intuition for Non-RF Engineers: To prevent uplink frames from distant phones colliding at the base-station receiver, the tower commands a transmission timing advance (TA). Since radio waves travel at the speed of light round-trip, 1 LTE TA unit (0.52083 µs) places the phone on a distance ring of 78.12 m (or 156.24 m on 2× chipsets) around the antenna.\n" +
                    "• Pipeline Blocks: Compares TA ring d_TA against geodesic distance d_BTS to matched BTS records. On exact masts (RÚIAN/OSM/CLF/MANUAL), mismatch > 1,500 m × taMult → WARN (35) and > 3,500 m × taMult → CRIT (65) (4,500 m margin on coarse DB centroids) — detecting both rogue towers and spoofed GNSS."
                },
                LIGHT_BG, CYAN, 8.2f, 7.35f
            ) + 5f

            drawKeyValueRowBox(
                c, y,
                if (isCs) "Check B (#17): Empirický koridor RSRP & neprolomitelny strop FSPL (sim*_power_vs_ta • 35 / 65)"
                else "Check B (#17): RSRP Corridor & Physical Vacuum FSPL Ceiling (sim*_power_vs_ta • 35 / 65)",
                if (isCs) {
                    "• Proč je FSPL zákon nepřekročitelný: Free-Space Path Loss (24) udává minimální ztrátu energie kulovým rozptylem vlny v naprostém prázdnu bez jediného stromu, zdi či terénu. Žádná běžná BTS (strop 40 dBm/RE) nemůže na vzdálenosti určené TA dodat vyšší RSRP než (40 dBm − FSPL + rezerva).\n" +
                    "• Pět stavů vyhodnocení: IMPOSSIBLE_STRONG_FAR_TA (CRIT 65 — překročení FSPL stropu nepřetržitě ≥ 5 s prozrazuje opakovač nebo zfalšované TA); OVERPOWER_NEAR_BTS (WARN 35 — TA ≤ 1, RSRP > −55 dBm, 0 sousedů nebo SINR < 4 dB); SEVERE_PATH_ATTENUATION (WARN 35 — TA ≤ 2, ale RSRP < −114 dBm); EMPIRICAL_HIGH_RSRP / FSPL_TRANSIENT (INFO — odchylka od městské křivky (23) či krátký zákmit < 5 s)."
                } else {
                    "• Why FSPL Is an Unbreakable Upper Bound: Free-Space Path Loss (24) computes spherical spreading attenuation in empty vacuum with zero buildings, trees, or fading. No normal macro sector (40 dBm/RE ceiling) can deliver stronger RSRP at large TA distances than (40 dBm − FSPL + profile margin).\n" +
                    "• Five Verdict States: IMPOSSIBLE_STRONG_FAR_TA (CRIT 65 after ≥ 5s sustained FSPL breach — illegal repeater or forged TA); OVERPOWER_NEAR_BTS (WARN 35 — TA ≤ 1, RSRP > −55 dBm, zero neighbors or SINR < 4 dB); SEVERE_PATH_ATTENUATION (WARN 35 — TA ≤ 2 yet < −114 dBm); EMPIRICAL_HIGH_RSRP / FSPL_TRANSIENT (INFO)."
                },
                LIGHT_BG, CRIMSON, 8.2f, 7.35f
            )

            drawPageFooter(c, 17, totalPages, isCs)
        }
    }

    // =========================================================================
    // PAGE 18: 6.7 RF Jamming, IMSI Catcher, Geohash F1, Check E/F & Global (#18–#31)
    // =========================================================================
    private fun drawPage18JammingImsiGeohashAndNet(
        sink: UserManualPdfGenerator.ManualPageSink,
        isCs: Boolean,
        totalPages: Int
    ) {
        sink.drawPage(18, PAGE_WIDTH, PAGE_HEIGHT) { c ->
            c.drawColor(Color.WHITE)
            drawRunningHeader(
                c,
                if (isCs) "KAPITOLA 6.7 • RUŠENÍ RF, IMSI CATCHER, GEOHASH & SÍŤ (#18–#31)"
                else "CHAPTER 6.7 • RF JAMMING, IMSI CATCHER, GEOHASH & NETWORK (#18–#31)"
            )

            var y = BODY_TOP_Y
            y = drawSectionHeading(
                c, y,
                if (isCs) "Širokopásmové RF rušení, bodování IMSI Catcheru & síťová integrita"
                else "Wideband RF Jamming Physics, Weighted IMSI Catcher & Network Stack",
                EMERALD
            )

            y = drawLatexFormulaBox(
                c, y,
                if (isCs) "Fyzika rozdílu RSSI − RSRP (podle šířky N_RB) & vážené skóre IMSI Catcheru"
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
                    "Binární příznaky I ∈ {0,1}: 2G downgrade (+1), neznámé CI v husté DB (+2), 0 sousedů při >−85 dBm (+1), neznámé TAC (+1), 2. SIM 4G/5G (+1), F1 nové/konflikt (+1/+2)."
                } else {
                    "Binary flags I ∈ {0,1}: 2G downgrade (+1), unseen CI in dense DB (+2), 0 neighbors at >−85 dBm (+1), unseen TAC (+1), 2nd SIM 4G/5G (+1), F1 new/conflict (+1/+2)."
                }
            ) + 6f

            val rfItems = if (isCs) listOf(
                "Check C: Detektor širokopásmového RF rušení (sim*_rf_jamming • Skóre 30 WARN / 70 CRIT)" to
                    "• Intuitivní fyzika (RSRP vs. RSSI): RSRP měří čistý výkon jediného tenkého referenčního sub-nosného kmitočtu (15 kHz). Naproti tomu RSSI sečte VEŠKEROU energii napříč všemi 12·N_RB sub-nosnými v celém LTE kanálu (u 20 MHz je 100 bloků = 1 200 sub-nosných ⇒ teoretický rozdíl je 10·log10(1200) = 30,8 dB).\n" +
                    "• Výpočetní blok: Pokud měřený rozdíl RSSI − RSRP překročí tento teoretický strop dané šířky pásma o více než +9 dB a současně klesne kvalita SINR pod 0 dB po dobu ≥ 5 s, v pásmu vysílá cizí širokopásmové rušení (jammer).",
                "Check D: IMSI Catcher / Falešná 2G základnová stanice (sim*_imsi_catcher • 45 WARN / 85 CRIT)" to
                    "• Proč útočníci shazují telefon na 2G? Sítě 4G/5G používají vzájemné ověření telefonu i sítě (AKA), kdežto staré 2G GSM nevyžaduje ověření sítě — útočník (Stingray) tak může předstírat, že je věž operátora, jakmile 4G/5G zaruší.\n" +
                    "• 7blokové vážené skóre (26): Sčítá 2G downgrade (+1), neznámé CI v husté oblasti DB (+2), nulový počet sousedů při silném signálu > −85 dBm (+1), neznámé TAC (+1), druhá SIM normálně v 4G/5G (+1) a paměť Geohash F1 (+1/+2). Dále hlídá nesoulad PCI/TAC s DB, rychlé přeskakování ≥ 3 TAC za 2 min i 100% ztrátu Ping přes mobilní síť při silném signálu.",
                "Check D2: Lokální naučená mapa buněk – Geohash F1 (sim*_unknown_cell • 40 WARN / 75 CRIT)" to
                    "• Princip: Bezpečnější alternativa veřejných DB — telefon si v tabulce cell_observations pamatuje všechny dříve viděné (CI, PCI, TAC, ARFCN) v 6znakové mřížce Geohash (~1,2 × 0,6 km) + 8 okolních čtvercích. Pokud oblast již zná ≥ 5 buněk a náhle se objeví neznámé CI → WARN (40); vysílá-li známé CI změněné PCI/TAC/ARFCN → CRITICAL (75).",
                "Check E & F: Rezervované SDR ID, úzké LTE/CQI & Pokles TA v klidu (35/55/65/75)" to
                    "• Rezervovaná ID SDR laboratoří (CRIT 75): PLMN 00101 / 999xx, TAC 0/1/65534/65535 nebo eNB 0/1.\n" +
                    "• Úzké pásmo 1,4/3 MHz & nízké CQI 1..3 při silném RSRP > −85 dBm (WARN 35) + krátkodobé FSPL.\n" +
                    "• Pokles TA v klidu (35/55): Telefon dle IMU nehybně stojí, přesto TA náhle klesne k ≤ 1 na izolované buňce (mobilní IMSI Catcher v jedoucím voze se přiblížil).",
                "Globální bloky: Dual-SIM křížová kontrola (45) & Integrita sítě/DNS (35)" to
                    "• dual_sim_cross_check: Cílený útok jen na jednu SIM (skóre ≥ 2 vs 0), rozpor přesných BTS > 40 km nebo obě SIM současně se SINR < −1 dB po ≥ 10 s.\n" +
                    "• net_integrity: Privátní IP DNS (10.x / 192.168.x) na mobilních datech bez přístupu k internetu, Captive Portal, DATA_SUSPENDED, silný RF signál bez dat nebo aktivní VPN (INFO)."
            ) else listOf(
                "Check C: Wideband RF Jamming Detector (sim*_rf_jamming • Impact 30 WARN / 70 CRIT)" to
                    "• Intuition (RSRP vs. RSSI): RSRP measures a single narrow 15 kHz reference subcarrier, whereas RSSI integrates ALL RF power across all 12·N_RB subcarriers of the channel (e.g., 100 RBs at 20 MHz = 1,200 subcarriers → natural offset 10·log10(1200) = 30.8 dB).\n" +
                    "• Detection Block: Whenever (RSSI − RSRP) exceeds this bandwidth-aware ceiling by > +9 dB AND SINR drops below 0 dB continuously for ≥ 5s, uncoordinated broadband interference (jammer) is present.",
                "Check D: IMSI Catcher / 2G Downgrade Scorer (sim*_imsi_catcher • 45 WARN / 85 CRIT)" to
                    "• Why Downgrades Work: 4G/5G enforce mutual authentication (AKA), whereas 2G GSM lets a rogue Stingray impersonate a legitimate tower once 4G/5G is jammed away.\n" +
                    "• 7-Flag Weighted Score (26): Sums 2G downgrade (+1), unseen CI in dense DB (+2), zero neighbors at > −85 dBm (+1), unseen TAC (+1), 2nd SIM still on 4G/5G (+1), and Geohash F1 (+1/+2) — plus PCI/TAC DB mismatches, ≥ 3 TAC hops in 2 min, and 100% cellular ping blackhole under strong RSRP.",
                "Check D2: On-Device Learned Geohash Cell Map – F1 (sim*_unknown_cell • 40 / 75)" to
                    "• Principle: Evaluates local cell_observations across a 6-char Geohash grid (~1.2 × 0.6 km) plus 8 neighboring cells. Once ≥ 5 trusted local cells exist, an unseen CI triggers WARN (40); a known CI broadcasting altered PCI/TAC/ARFCN triggers CRITICAL (75).",
                "Check E & F: Reserved SDR Test IDs, CQI & Stationary TA Drop (35/55/65/75)" to
                    "• Test/Lab IDs (CRIT 75): PLMN 00101 / 999xx, TAC 0/1/65534/65535, or eNodeB 0/1.\n" +
                    "• Narrow 1.4/3 MHz LTE BW (WARN 35) & low CQI 1..3 despite strong RSRP > −85 dBm (WARN 35).\n" +
                    "• Stationary TA Drop (35/55): IMU confirms physical rest while Timing Advance suddenly drops toward ≤ 1 on an isolated cell (approaching mobile Stingray vehicle).",
                "Global Checks: Dual-SIM Cross-Check (45) & Network Stack/DNS Integrity (35)" to
                    "• dual_sim_cross_check: Asymmetric single-SIM catcher score (≥ 2 vs 0), > 40 km inter-BTS split, or dual-SIM SINR < −1 dB for ≥ 10s.\n" +
                    "• net_integrity: Private DNS inside mobile PLMN lacking internet, Captive Portal hijack, DATA_SUSPENDED, strong-RF data blackhole, or VPN INFO."
            )
            for ((k, v) in rfItems) {
                y = drawKeyValueRowBox(c, y, k, v, LIGHT_BG, EMERALD, 8.0f, 7.25f) + 4.5f
            }

            drawPageFooter(c, 18, totalPages, isCs)
        }
    }
}
