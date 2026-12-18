package com.example.security

import com.example.bts.BtsGeoUtils
import com.example.model.*
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

data class SecurityContextSnapshot(
    val imuStationarySeconds: Int = 0,
    val isImuStationaryNow: Boolean = false,
    val baroAltDelta5sM: Float? = null,
    val gnssAltDelta5sM: Float? = null,
    val sim1TacChanges2Min: Int = 0,
    val sim2TacChanges2Min: Int = 0,
    val sustainedPingLossCount: Int = 0,
    val devOptionsEnabled: Boolean = false,
    val adbEnabled: Boolean = false,
    val hasVpnActive: Boolean = false,
    val hasValidatedInternet: Boolean = true,
    val initialClockDiscontinuity: Int? = null,
    val inFixClockDiscontinuityJumps: Int? = null,
    // v1.7 extended sensor-fusion, GNSS & cellular/network context
    val gnssBearingDelta4sDeg: Float? = null,
    val gyroYawDelta4sDeg: Float? = null,
    val gyroTurnMismatchDetected: Boolean = false,
    val magneticFieldUt: Float? = null,
    val stepsLast6s: Int = 0,
    val isWalkingDetected: Boolean = false,
    val stationaryTaDropDetectedSim1: Boolean = false,
    val stationaryTaDropDetectedSim2: Boolean = false,
    val stationaryTaDropDetailSim1: String? = null,
    val stationaryTaDropDetailSim2: String? = null,
    val frozenConstellationDetected: Boolean = false,
    val dopplerElevationMismatchCount: Int = 0,
    val cn0TakeoverJumpDb: Float? = null,
    val frozenAccuracyWithHighHdop: Boolean = false,
    val dnsServers: List<String> = emptyList(),
    val hasPrivateCellularDns: Boolean = false,
    val hasCaptivePortal: Boolean = false,
    val isCellularDataSuspended: Boolean = false,
    // v1.9 additions
    val gnssSpeedDeltaWindowMps: Float? = null,
    val isAutoTimeEnabled: Boolean = true,
    val nmeaMismatchConsecutiveEpochs: Int? = null,
    val l1OnlySustained10s: Boolean = true,
    val constellationDropSustained10s: Boolean = true,
    val adrMissingSustained15s: Boolean = true,
    val sim1PowerVsTaFsplSustained5s: Boolean = false,
    val sim2PowerVsTaFsplSustained5s: Boolean = false,
    val sim1RfJamCriticalSustained5s: Boolean = true,
    val sim2RfJamCriticalSustained5s: Boolean = true,
    val dualSimJamSustained10s: Boolean = true,
    val sim1UnknownInDenseDb: Boolean = false,
    val sim2UnknownInDenseDb: Boolean = false,
    val sim1TacNotInDbNear5km: Boolean = false,
    val sim2TacNotInDbNear5km: Boolean = false,
    val dnsChangedWithinPlmn: Boolean = false,
    // v1.10 additions (F1, F4, F6)
    val externalGnssDistM: Double? = null,
    val externalGnssTimeDiffMs: Long? = null,
    val externalGnssMismatchSustained3Epochs: Boolean = true,
    val sim1LearnedUnknown: Boolean = false,
    val sim1LearnedConflict: Boolean = false,
    val sim2LearnedUnknown: Boolean = false,
    val sim2LearnedConflict: Boolean = false,
    val btsSitesWithin2km: Int = 0,
    // v1.11 additions (A8, A10, A16)
    val externalGnssTimeSkewSustained3Epochs: Boolean = false,
    val pingEvaluated: Boolean = true,
    // v1.12 additions (B5, B6, B9, B11, N2)
    val agcCn0SpoofSustained5s: Boolean = false,
    val skyGeometryResult: SkyGeometryValidator.SkyCheckResult? = null,
    val throughputTestActive: Boolean = false,
    val neighborCountOverride1: Int? = null,
    val neighborCountOverride2: Int? = null,
    val sim1BtsCoverage: BtsCoverage = BtsCoverage.OK,
    val sim2BtsCoverage: BtsCoverage = BtsCoverage.OK
)

private data class ProfileThresholds(
    val taThreshMult: Double,
    val cn0JumpDelta: Float,
    val nmeaThreshMult: Double,
    val imuStatSecMin: Int,
    val fsplMarginDb: Double,
    val disableImuKinematics: Boolean
)

private data class SimulatedScenarioInput(
    val gnss: GnssState,
    val cellular: CellularState,
    val timeDiag: TimeSyncDiagnostics,
    val ctx: SecurityContextSnapshot
)

object SecurityAnalyzer {

    /**
     * Urban/suburban macrocell empirical reference RSRP (dBm) for a given TA distance and carrier frequency.
     * Calibrated for Czech LTE/5G networks (~ -72 dBm @ 150m on 1800 MHz, ~34 dB/decade path-loss exponent).
     */
    fun estimateExpectedRsrpFromTa(distanceMeters: Double, freqMhz: Double?): Int {
        val d = distanceMeters.coerceAtLeast(50.0)
        val f = (freqMhz ?: 1800.0).coerceIn(450.0, 6000.0)
        val freqPenaltyDb = 20.0 * log10(f / 1800.0)
        val pathLossOffset = 34.0 * log10(d / 150.0)
        return (-72.0 - pathLossOffset - freqPenaltyDb).toInt().coerceIn(-140, -45)
    }

    fun resolveProfile(
        configured: EnvironmentProfile,
        speedKmh: Float,
        uniqueSatCount: Int,
        btsSitesWithin2km: Int
    ): EnvironmentProfile {
        if (configured != EnvironmentProfile.AUTO) return configured
        return when {
            speedKmh > 90f -> EnvironmentProfile.HIGHWAY
            speedKmh >= 7f -> if (btsSitesWithin2km in 1..4) EnvironmentProfile.RURAL else EnvironmentProfile.CITY
            else -> if (uniqueSatCount in 1 until 8) EnvironmentProfile.INDOOR else EnvironmentProfile.CITY
        }
    }

    private fun thresholdsFor(profile: EnvironmentProfile): ProfileThresholds = when (profile) {
        EnvironmentProfile.CITY, EnvironmentProfile.AUTO -> ProfileThresholds(
            taThreshMult = 1.0,
            cn0JumpDelta = 9.0f,
            nmeaThreshMult = 1.0,
            imuStatSecMin = 10,
            fsplMarginDb = 10.0,
            disableImuKinematics = false
        )
        EnvironmentProfile.RURAL -> ProfileThresholds(
            taThreshMult = 1.4,
            cn0JumpDelta = 9.0f,
            nmeaThreshMult = 1.1,
            imuStatSecMin = 10,
            fsplMarginDb = 12.0,
            disableImuKinematics = false
        )
        EnvironmentProfile.HIGHWAY -> ProfileThresholds(
            taThreshMult = 1.6,
            cn0JumpDelta = 11.0f,
            nmeaThreshMult = 1.5,
            imuStatSecMin = 12,
            fsplMarginDb = 14.0,
            disableImuKinematics = false
        )
        EnvironmentProfile.TRAIN -> ProfileThresholds(
            taThreshMult = 1.8,
            cn0JumpDelta = 12.0f,
            nmeaThreshMult = 1.8,
            imuStatSecMin = 999,
            fsplMarginDb = 16.0,
            disableImuKinematics = true
        )
        EnvironmentProfile.INDOOR -> ProfileThresholds(
            taThreshMult = 1.2,
            cn0JumpDelta = 10.0f,
            nmeaThreshMult = 1.6,
            imuStatSecMin = 10,
            fsplMarginDb = 10.0,
            disableImuKinematics = false
        )
    }

    fun evaluate(
        gnssInput: GnssState,
        cellularInput: CellularState,
        timeDiagInput: TimeSyncDiagnostics,
        ctx: SecurityContextSnapshot,
        simulatedAttack: SimulatedAttackType = SimulatedAttackType.NONE,
        environmentProfile: EnvironmentProfile = EnvironmentProfile.AUTO,
        disabledCheckIds: Set<String> = emptySet(),
        no3gPlmnPrefixes: Set<String> = setOf("230")
    ): SecurityAnalysisState {
        // Apply optional Demo Attack Simulator transformations on copies
        val (gnss, cellular, timeDiag, ctx) = applySimulatedAttackIfActive(
            gnssInput, cellularInput, timeDiagInput, ctx, simulatedAttack
        )

        val checks = mutableListOf<SecurityCheckResult>()

        // =====================================================================
        // 1. GNSS ANTI-SPOOFING & JAMMING ANALYSIS
        // =====================================================================
        val uniqueSats = com.example.telemetry.GnssTelemetryEngine.deduplicateSatellites(gnss.satellites)
        val resolvedProfile = resolveProfile(
            configured = environmentProfile,
            speedKmh = gnss.speedKmh,
            uniqueSatCount = uniqueSats.size,
            btsSitesWithin2km = ctx.btsSitesWithin2km
        )
        val profThresh = thresholdsFor(resolvedProfile)
        val satCn0s = uniqueSats.map { it.cn0DbHz }.filter { it > 0f }
        val avgCn0 = if (satCn0s.isNotEmpty()) satCn0s.average().toFloat() else null
        val cn0StdDev = if (satCn0s.size >= 4) {
            val mean = satCn0s.average()
            sqrt(satCn0s.sumOf { (it - mean) * (it - mean) } / satCn0s.size).toFloat()
        } else null

        val elevs = uniqueSats.filter { it.cn0DbHz > 0f }.map { it.elevationDegrees }
        val elevSpreadDeg = if (elevs.size >= 2) (elevs.max() - elevs.min()) else 0f

        val highElevSats = uniqueSats.filter { it.elevationDegrees >= 45f && it.cn0DbHz > 0f }
        val lowElevSats = uniqueSats.filter { it.elevationDegrees in 5f..20f && it.cn0DbHz > 0f }
        val highElevAvg = if (highElevSats.size >= 2) highElevSats.map { it.cn0DbHz }.average().toFloat() else null
        val lowElevAvg = if (lowElevSats.size >= 2) lowElevSats.map { it.cn0DbHz }.average().toFloat() else null
        val elevInversion = highElevAvg != null && lowElevAvg != null &&
            lowElevAvg >= highElevAvg + 5.0f && lowElevAvg > 38f

        val agcDropDb = if (gnss.agcBaselineDb != null && gnss.avgAgcDb != null) {
            gnss.agcBaselineDb - gnss.avgAgcDb
        } else null
        val agcL5DropDb = if (gnss.agcL5BaselineDb != null && gnss.avgAgcL5Db != null) {
            gnss.agcL5BaselineDb - gnss.avgAgcL5Db
        } else null

        // 1A. Software Mock Location check
        val mockSeverity = when {
            !gnss.hasFix -> ThreatSeverity.NOT_EVALUATED
            gnss.isMockLocation -> ThreatSeverity.CRITICAL
            else -> ThreatSeverity.OK
        }
        checks.add(
            SecurityCheckResult(
                id = "gnss_mock",
                category = ThreatCategory.GNSS_SPOOFING,
                severity = mockSeverity,
                titleCs = "Softwarový Mock Location / Fake GPS",
                titleEn = "Software Mock Location / Fake GPS",
                summaryCs = when (mockSeverity) {
                    ThreatSeverity.CRITICAL -> "Android hlásí příznak isMock=true! Externí aplikace podvrhává GPS souřadnice systému."
                    ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — čekání na platný GNSS fix."
                    else -> "Fix pochází z hardwarového GNSS přijímače (bez příznaku Mock Location)."
                },
                summaryEn = when (mockSeverity) {
                    ThreatSeverity.CRITICAL -> "Android reports isMock=true! A mock location app is injecting synthetic coordinates."
                    ThreatSeverity.NOT_EVALUATED -> "Not evaluated — awaiting valid GNSS fix."
                    else -> "Fix originates from genuine GNSS hardware (no Mock Location flag)."
                },
                measuredValue = when {
                    !gnss.hasFix -> "—"
                    gnss.isMockLocation -> "MOCK = TRUE"
                    else -> "Hardware GPS"
                },
                expectedRange = "Hardware GPS",
                scoreImpact = if (mockSeverity == ThreatSeverity.CRITICAL) 85 else 0
            )
        )

        // 1B. AGC Jamming & Interference (B4: requires 60-sample warm-up)
        val agcAvailable = gnss.agcWarmedUp &&
            (gnss.avgAgcDb != null || gnss.avgAgcL5Db != null || gnss.agcInterferenceScore > 0f || gnss.jammingAlert)
        val jammingSeverity = when {
            !agcAvailable -> ThreatSeverity.NOT_EVALUATED
            gnss.jammingAlert || gnss.agcInterferenceScore >= 65f -> ThreatSeverity.CRITICAL
            gnss.agcInterferenceScore >= 35f -> ThreatSeverity.WARNING
            else -> ThreatSeverity.OK
        }
        val agcDeltaText = when {
            agcDropDb != null && agcL5DropDb != null ->
                "L1 Δ${String.format(Locale.US, "%+.1f", -agcDropDb)} / L5 Δ${String.format(Locale.US, "%+.1f", -agcL5DropDb)} dB"
            agcDropDb != null ->
                "L1 Δ${String.format(Locale.US, "%+.1f", -agcDropDb)} dB"
            agcL5DropDb != null ->
                "L5 Δ${String.format(Locale.US, "%+.1f", -agcL5DropDb)} dB"
            else -> null
        }
        checks.add(
            SecurityCheckResult(
                id = "gnss_agc_jam",
                category = ThreatCategory.GNSS_JAMMING,
                severity = jammingSeverity,
                titleCs = "GNSS AGC Zarušení pásma (Jamming)",
                titleEn = "GNSS AGC Band Jamming",
                summaryCs = when (jammingSeverity) {
                    ThreatSeverity.CRITICAL -> "Kritický pokles zisku AGC (${String.format(Locale.US, "%.0f", gnss.agcInterferenceScore)}%) – silná rušička v pásmu L1/L5!"
                    ThreatSeverity.WARNING -> "Zvýšený šum na vstupu přijímače (AGC index ${String.format(Locale.US, "%.0f", gnss.agcInterferenceScore)}%)."
                    ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — chybí data AGC nebo probíhá ustálení baseline (${gnss.agcSamplesCount}/60 vzorků)."
                    else -> "Úroveň zisku AGC stabilní a bez známek širokopásmového rušení."
                },
                summaryEn = when (jammingSeverity) {
                    ThreatSeverity.CRITICAL -> "Critical AGC compression (${String.format(Locale.US, "%.0f", gnss.agcInterferenceScore)}%) – strong L1/L5 RF jammer nearby!"
                    ThreatSeverity.WARNING -> "Elevated RF noise floor (AGC index ${String.format(Locale.US, "%.0f", gnss.agcInterferenceScore)}%)."
                    ThreatSeverity.NOT_EVALUATED -> "Not evaluated — AGC hardware unavailable or warming up baseline (${gnss.agcSamplesCount}/60 samples)."
                    else -> "AGC baseline nominal with clean GNSS RF spectrum."
                },
                measuredValue = if (jammingSeverity == ThreatSeverity.NOT_EVALUATED) "—" else {
                    agcDeltaText?.let {
                        "$it • Index ${String.format(Locale.US, "%.0f%%", gnss.agcInterferenceScore)}"
                    } ?: "Index ${String.format(Locale.US, "%.0f%%", gnss.agcInterferenceScore)}"
                },
                expectedRange = "< 35% (ΔAGC < 6 dB)",
                scoreImpact = when (jammingSeverity) {
                    ThreatSeverity.CRITICAL -> 80
                    ThreatSeverity.WARNING -> 35
                    else -> 0
                }
            )
        )

        // 1B2. B5: Spoofing vs. Jamming from combined AGC + C/N0 behavior
        val cn0Baseline = gnss.cn0BaselineDbHz
        val cn0VsBase = if (avgCn0 != null && cn0Baseline != null) avgCn0 - cn0Baseline else null
        val maxAgcDrop = listOfNotNull(agcDropDb, agcL5DropDb).maxOrNull()
        val comboSpoofNow = agcAvailable && maxAgcDrop != null && cn0VsBase != null &&
            maxAgcDrop >= 3.0 && cn0VsBase >= 3.0f
        val comboJamNow = agcAvailable && maxAgcDrop != null && cn0VsBase != null &&
            maxAgcDrop >= 6.0 && cn0VsBase <= -6.0f
        val agcCn0ComboState = when {
            !agcAvailable || cn0Baseline == null || maxAgcDrop == null || cn0VsBase == null -> null
            comboSpoofNow && ctx.agcCn0SpoofSustained5s -> "SPOOF"
            comboJamNow -> "JAM"
            else -> "OK"
        }
        val agcCn0ComboSeverity = when (agcCn0ComboState) {
            "SPOOF" -> ThreatSeverity.WARNING
            "JAM" -> ThreatSeverity.WARNING
            null -> ThreatSeverity.NOT_EVALUATED
            else -> ThreatSeverity.OK
        }
        checks.add(
            SecurityCheckResult(
                id = "gnss_agc_cn0_combo",
                category = ThreatCategory.GNSS_SPOOFING,
                severity = agcCn0ComboSeverity,
                titleCs = "Kombinace AGC + C/N0 (Spoofer vs. Jammer)",
                titleEn = "AGC + C/N0 Combo (Spoofer vs. Jammer)",
                summaryCs = when (agcCn0ComboState) {
                    "SPOOF" -> "Výkon v pásmu stoupl (AGC Δ${String.format(Locale.US, "%+.1f", -maxAgcDrop!!)} dB) a současně C/N0 vzrostlo (+${String.format(Locale.US, "%.1f", cn0VsBase!!)} dB) po ≥ 5 s = podezření na spoofer!"
                    "JAM" -> "AGC kleslo (Δ${String.format(Locale.US, "%+.1f", -maxAgcDrop!!)} dB) a C/N0 kleslo (${String.format(Locale.US, "%.1f", cn0VsBase!!)} dB) — podpis širokopásmové rušičky (jamming)."
                    null -> "Nelze vyhodnotit — čekání na ustálenou AGC a 5min C/N0 baseline."
                    else -> "Kombinace AGC a C/N0 nevykazuje podpis spooferu ani rušičky."
                },
                summaryEn = when (agcCn0ComboState) {
                    "SPOOF" -> "In-band power rose (AGC Δ${String.format(Locale.US, "%+.1f", -maxAgcDrop!!)} dB) while C/N0 climbed (+${String.format(Locale.US, "%.1f", cn0VsBase!!)} dB) for ≥ 5s — spoofing signature!"
                    "JAM" -> "AGC dropped (Δ${String.format(Locale.US, "%+.1f", -maxAgcDrop!!)} dB) together with C/N0 (${String.format(Locale.US, "%.1f", cn0VsBase!!)} dB) — jamming signature."
                    null -> "Not evaluated — awaiting warmed-up AGC and 5-minute C/N0 baseline."
                    else -> "AGC and C/N0 dynamics show neither spoofing nor jamming."
                },
                measuredValue = if (agcCn0ComboSeverity == ThreatSeverity.NOT_EVALUATED) "—" else {
                    "AGC Δ${String.format(Locale.US, "%+.1f", -(maxAgcDrop ?: 0.0))} dB • C/N0 Δ${String.format(Locale.US, "%+.1f", cn0VsBase ?: 0f)} dB"
                },
                expectedRange = "Spoof: ΔAGC ≤ -3 & ΔC/N0 ≥ +3 dB (≥5 s)",
                scoreImpact = when (agcCn0ComboState) {
                    "SPOOF" -> 45
                    "JAM" -> 30
                    else -> 0
                }
            )
        )

        // 1B3. B6: Sky Geometry validation against daily GPS YUMA & Galileo almanac
        val skyRes = ctx.skyGeometryResult
        val skySeverity = when {
            skyRes == null || !skyRes.evaluated || skyRes.comparedCount == 0 -> ThreatSeverity.NOT_EVALUATED
            skyRes.mismatchRatio >= 0.5 -> ThreatSeverity.CRITICAL
            skyRes.elevMismatchCount >= 3 || skyRes.belowHorizonUsedCount >= 1 -> ThreatSeverity.WARNING
            else -> ThreatSeverity.OK
        }
        checks.add(
            SecurityCheckResult(
                id = "gnss_sky_geometry",
                category = ThreatCategory.GNSS_SPOOFING,
                severity = skySeverity,
                titleCs = "Geometrie oblohy proti almanachu (Meaconing)",
                titleEn = "Sky Geometry vs. Almanac (Meaconing / Replay)",
                summaryCs = when (skySeverity) {
                    ThreatSeverity.CRITICAL -> "KRITICKÉ: ${(skyRes!!.mismatchRatio * 100).toInt()} % družic ve fixu neodpovídá poloze z almanachu (max Δelev ${String.format(Locale.US, "%.1f", skyRes.maxElevDiffDeg)}°, pod obzorem: ${skyRes.belowHorizonUsedCount})!"
                    ThreatSeverity.WARNING -> "Odchylka elevace oproti almanachu: ${skyRes!!.elevMismatchCount} družic s |Δelev| > 10° (pod obzorem: ${skyRes.belowHorizonUsedCount})."
                    ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — chybí stažený almanach GPS/Galileo nebo platný fix."
                    else -> "Elevace družic použitých ve fixu odpovídá orbitálnímu almanachu (max Δ ${String.format(Locale.US, "%.1f", skyRes?.maxElevDiffDeg ?: 0.0)}°)."
                },
                summaryEn = when (skySeverity) {
                    ThreatSeverity.CRITICAL -> "CRITICAL: ${(skyRes!!.mismatchRatio * 100).toInt()}% of used satellites disagree with almanac geometry (max Δel ${String.format(Locale.US, "%.1f", skyRes.maxElevDiffDeg)}°, below horizon: ${skyRes.belowHorizonUsedCount})!"
                    ThreatSeverity.WARNING -> "Almanac elevation mismatch: ${skyRes!!.elevMismatchCount} sats with |Δel| > 10° (below horizon: ${skyRes.belowHorizonUsedCount})."
                    ThreatSeverity.NOT_EVALUATED -> "Not evaluated — GPS/Galileo almanac not loaded or missing GNSS fix."
                    else -> "Satellite elevations match orbital almanac (max Δ ${String.format(Locale.US, "%.1f", skyRes?.maxElevDiffDeg ?: 0.0)}°)."
                },
                measuredValue = if (skySeverity == ThreatSeverity.NOT_EVALUATED) "—" else {
                    "Δ>10°: ${skyRes!!.elevMismatchCount}/${skyRes.comparedCount} • < -5°: ${skyRes.belowHorizonUsedCount}"
                },
                expectedRange = "|Δelev| ≤ 10°, elev ≥ -5°",
                scoreImpact = when (skySeverity) {
                    ThreatSeverity.CRITICAL -> 75
                    ThreatSeverity.WARNING -> 40
                    else -> 0
                }
            )
        )

        // 1C. Overpower / Uniform C/N0 + Elevation Inversion (RF Spoofer signature)
        val uniformOverpower = avgCn0 != null && cn0StdDev != null &&
            satCn0s.size >= 6 && elevSpreadDeg >= 30f &&
            avgCn0 > 43.5f && cn0StdDev < 2.3f
        val cn0AnomalySeverity = when {
            satCn0s.size < 4 -> ThreatSeverity.NOT_EVALUATED
            uniformOverpower -> ThreatSeverity.CRITICAL
            elevInversion -> ThreatSeverity.WARNING
            else -> ThreatSeverity.OK
        }
        checks.add(
            SecurityCheckResult(
                id = "gnss_cn0_profile",
                category = ThreatCategory.GNSS_SPOOFING,
                severity = cn0AnomalySeverity,
                titleCs = "Profil C/N0 & Inverze elevace satelitů",
                titleEn = "C/N0 Distribution & Elevation Inversion",
                summaryCs = when {
                    cn0AnomalySeverity == ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — méně než 4 družice (${satCn0s.size})."
                    uniformOverpower -> "Všechny satelity mají podezřele vysoký a jednotný výkon (${String.format(Locale.US, "%.1f", avgCn0)} dB-Hz, σ=${String.format(Locale.US, "%.2f", cn0StdDev)}). Typický podpis pozemního RF spooferu!"
                    elevInversion -> "Satelity nízko nad obzorem (${String.format(Locale.US, "%.1f", lowElevAvg)} dB-Hz) jsou silnější než v zenitu (${String.format(Locale.US, "%.1f", highElevAvg)} dB-Hz) – podezření na pozemní vysílač."
                    avgCn0 != null -> "Přirozený rozptyl výkonu C/N0 podle elevace družic."
                    else -> "Čekání na dostatečný počet družic pro analýzu profilu C/N0."
                },
                summaryEn = when {
                    cn0AnomalySeverity == ThreatSeverity.NOT_EVALUATED -> "Not evaluated — fewer than 4 satellites (${satCn0s.size})."
                    uniformOverpower -> "All satellites exhibit abnormally strong & uniform C/N0 (${String.format(Locale.US, "%.1f", avgCn0)} dB-Hz, σ=${String.format(Locale.US, "%.2f", cn0StdDev)}). Typical RF spoofer signature!"
                    elevInversion -> "Low-elevation satellites (${String.format(Locale.US, "%.1f", lowElevAvg)} dB-Hz) exceed zenith satellites (${String.format(Locale.US, "%.1f", highElevAvg)} dB-Hz)."
                    avgCn0 != null -> "Natural satellite C/N0 dispersion across elevation angles."
                    else -> "Waiting for sufficient satellites to analyze C/N0 profile."
                },
                measuredValue = if (avgCn0 != null && cn0StdDev != null) {
                    "Ø ${String.format(Locale.US, "%.1f", avgCn0)} dB-Hz • σ=${String.format(Locale.US, "%.2f", cn0StdDev)}"
                } else "—",
                expectedRange = "σ ≥ 2.5 dB-Hz, HighEl > LowEl",
                scoreImpact = when (cn0AnomalySeverity) {
                    ThreatSeverity.CRITICAL -> 70
                    ThreatSeverity.WARNING -> 35
                    else -> 0
                }
            )
        )

        // 1D. Orbital Doppler Spread Check
        val dopplerSpread = gnss.dopplerSpreadMps
        val dopplerSeverity = when {
            dopplerSpread == null -> ThreatSeverity.NOT_EVALUATED
            uniqueSats.size >= 5 && dopplerSpread < 45f -> ThreatSeverity.WARNING
            else -> ThreatSeverity.OK
        }
        checks.add(
            SecurityCheckResult(
                id = "gnss_doppler",
                category = ThreatCategory.GNSS_SPOOFING,
                severity = dopplerSeverity,
                titleCs = "Orbitální Dopplerův rozptyl pseudovzdáleností",
                titleEn = "Orbital Doppler Pseudorange Spread",
                summaryCs = when {
                    dopplerSeverity == ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — chybí surový Doppler z GnssMeasurements (nebo < 5 družic s nejistotou < 10 m/s)."
                    dopplerSeverity == ThreatSeverity.WARNING -> "Rozptyl Dopplerova posuvu je podezřele nízký (${String.format(Locale.US, "%.1f", dopplerSpread)} m/s) – statický či naivní SDR spoofer!"
                    else -> "Družice vykazují realistickou orbitální radiální dynamiku (±Doppler)."
                },
                summaryEn = when {
                    dopplerSeverity == ThreatSeverity.NOT_EVALUATED -> "Not evaluated — raw GnssMeasurements Doppler unavailable (or < 5 sats with unc < 10 m/s)."
                    dopplerSeverity == ThreatSeverity.WARNING -> "Doppler velocity spread collapsed (${String.format(Locale.US, "%.1f", dopplerSpread)} m/s) – naive static SDR spoofer indicator!"
                    else -> "Satellites exhibit realistic orbital radial velocity spread."
                },
                measuredValue = dopplerSpread?.let { "σ = ${String.format(Locale.US, "%.1f", it)} m/s" } ?: "—",
                expectedRange = "σ = 150–650 m/s",
                scoreImpact = if (dopplerSeverity == ThreatSeverity.WARNING) 45 else 0
            )
        )

        // 1E. Dual-Frequency L1 vs L5/E5a Consistency
        val l1OnlyRaw = gnss.hasEverSeenDualFreq &&
            uniqueSats.size >= 8 &&
            (avgCn0 ?: 0f) > 32f &&
            gnss.l5InViewCount == 0
        val l1OnlySuspicion = l1OnlyRaw && ctx.l1OnlySustained10s
        val dualBandSeverity = when {
            uniqueSats.size < 4 -> ThreatSeverity.NOT_EVALUATED
            l1OnlySuspicion -> ThreatSeverity.WARNING
            else -> ThreatSeverity.OK
        }
        checks.add(
            SecurityCheckResult(
                id = "gnss_dual_band",
                category = ThreatCategory.GNSS_SPOOFING,
                severity = dualBandSeverity,
                titleCs = "Konzistence pásem L1/E1 vs. L5/E5a",
                titleEn = "Dual-Band L1/E1 vs. L5/E5a Consistency",
                summaryCs = when {
                    dualBandSeverity == ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — méně než 4 družice (${uniqueSats.size})."
                    l1OnlySuspicion -> "Telefon podporuje L5/E5a, ale při silném příjmu L1 (${uniqueSats.size} sat.) po ≥ 10 s zcela zmizely signály L5/E5a – typický znak jednokanálového L1 spooferu!"
                    gnss.l5InViewCount > 0 -> "Současný příjem pásem L1/E1 (${gnss.l1Count}) i L5/E5a/B2a (${gnss.l5InViewCount}) zvyšuje odolnost proti spoofingu."
                    else -> "Zařízení zatím v této relaci nezachytilo L5/E5a pásmo (nebo HW podporuje jen L1)."
                },
                summaryEn = when {
                    dualBandSeverity == ThreatSeverity.NOT_EVALUATED -> "Not evaluated — fewer than 4 satellites (${uniqueSats.size})."
                    l1OnlySuspicion -> "Device supports L5/E5a, yet all L5/E5a signals vanished for ≥ 10s despite strong L1 (${uniqueSats.size} sats) – classic single-band L1 spoofer!"
                    gnss.l5InViewCount > 0 -> "Simultaneous L1/E1 and L5/E5a/B2a tracking verifies multi-frequency integrity."
                    else -> "No L5/E5a capability observed yet in this session."
                },
                measuredValue = if (dualBandSeverity == ThreatSeverity.NOT_EVALUATED) "—" else "L1: ${gnss.l1Count} • L5/E5a: ${gnss.l5InViewCount}",
                expectedRange = if (gnss.hasEverSeenDualFreq) "L5/E5a ≥ 1" else "HW závislé",
                scoreImpact = if (l1OnlySuspicion) 40 else 0
            )
        )

        // 1F. IMU Kinematics & Barometer vs GNSS
        val gnssVsImuMismatch = !profThresh.disableImuKinematics &&
            ctx.isImuStationaryNow &&
            ctx.imuStationarySeconds >= profThresh.imuStatSecMin &&
            gnss.hasFix &&
            gnss.speedKmh > 20f &&
            (ctx.gnssSpeedDeltaWindowMps ?: 0f) > 2f
        val baroJump = if (ctx.baroAltDelta5sM != null && ctx.gnssAltDelta5sM != null) {
            abs(ctx.gnssAltDelta5sM - ctx.baroAltDelta5sM)
        } else null
        val preliminaryOtherGnssAnomaly = gnss.isMockLocation ||
            jammingSeverity == ThreatSeverity.CRITICAL ||
            cn0AnomalySeverity != ThreatSeverity.OK ||
            dopplerSeverity != ThreatSeverity.OK ||
            l1OnlySuspicion
        val kinematicSeverity = when {
            profThresh.disableImuKinematics -> ThreatSeverity.NOT_EVALUATED
            !gnss.hasFix -> ThreatSeverity.NOT_EVALUATED
            (gnssVsImuMismatch && (preliminaryOtherGnssAnomaly || gnss.jumpsLast120s >= 2)) ||
                gnss.jumpsLast120s >= 2 -> ThreatSeverity.CRITICAL
            gnssVsImuMismatch || gnss.jumpsLast120s >= 1 || (baroJump != null && baroJump > 40f) -> ThreatSeverity.WARNING
            else -> ThreatSeverity.OK
        }
        checks.add(
            SecurityCheckResult(
                id = "gnss_imu_kinematics",
                category = ThreatCategory.GNSS_SPOOFING,
                severity = kinematicSeverity,
                titleCs = "Fúze senzorů: GNSS vs. IMU & Barometr",
                titleEn = "Sensor Fusion: GNSS vs. IMU & Barometer",
                summaryCs = when {
                    profThresh.disableImuKinematics -> "Profil VLAK: IMU kinematika potlačena kvůli hladké jízdě po kolejích."
                    kinematicSeverity == ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — čekání na platný GNSS fix."
                    gnssVsImuMismatch -> "GNSS hlásí rychlost ${String.format(Locale.US, "%.1f", gnss.speedKmh)} km/h (Δv=${String.format(Locale.US, "%.1f", ctx.gnssSpeedDeltaWindowMps ?: 0f)} m/s), ale IMU potvrzuje klid (${ctx.imuStationarySeconds} s)!"
                    gnss.jumpsLast120s >= 2 -> "Detekovány ${gnss.jumpsLast120s} skoky polohy za posledních 120 s (> 65 m/s) – silný multipath nebo spoofer."
                    gnss.jumpsLast120s >= 1 -> "Detekován skok polohy za posledních 120 s (${gnss.jumpsLast120s}×, celkem v relaci ${gnss.jumpEventsCount}×, > 65 m/s)."
                    baroJump != null && baroJump > 40f -> "Skoková změna výšky GNSS o ${String.format(Locale.US, "%.0f", baroJump)} m bez odpovídající změny barometrického tlaku."
                    else -> "Kinematika GNSS odpovídá datům z akcelerometru, gyroskopu i barometru."
                },
                summaryEn = when {
                    profThresh.disableImuKinematics -> "TRAIN profile: IMU kinematics suppressed for rail transit."
                    kinematicSeverity == ThreatSeverity.NOT_EVALUATED -> "Not evaluated — awaiting valid GNSS fix."
                    gnssVsImuMismatch -> "GNSS reports ${String.format(Locale.US, "%.1f", gnss.speedKmh)} km/h (Δv=${String.format(Locale.US, "%.1f", ctx.gnssSpeedDeltaWindowMps ?: 0f)} m/s) while IMU confirms stationary (${ctx.imuStationarySeconds}s)!"
                    gnss.jumpsLast120s >= 2 -> "Detected ${gnss.jumpsLast120s} abrupt coordinate jumps within 120s (> 65 m/s)."
                    gnss.jumpsLast120s >= 1 -> "Detected ${gnss.jumpsLast120s} abrupt coordinate jump within 120s (session total: ${gnss.jumpEventsCount}, > 65 m/s)."
                    baroJump != null && baroJump > 40f -> "GNSS altitude shifted by ${String.format(Locale.US, "%.0f", baroJump)} m with no corresponding barometric pressure change."
                    else -> "GNSS motion aligns consistently with IMU and barometer sensors."
                },
                measuredValue = if (kinematicSeverity == ThreatSeverity.NOT_EVALUATED) "—" else {
                    "GNSS ${String.format(Locale.US, "%.1f", gnss.speedKmh)} km/h • Skoky 120s: ${gnss.jumpsLast120s} (celkem ${gnss.jumpEventsCount})"
                },
                expectedRange = "Shoda s IMU (Δh < 40 m)",
                scoreImpact = when (kinematicSeverity) {
                    ThreatSeverity.CRITICAL -> 65
                    ThreatSeverity.WARNING -> 35
                    else -> 0
                }
            )
        )

        // 1G. GNSS Position vs Known Serving BTS Distance Sanity (S13: exact CI/MOCN pins only)
        fun exactBtsDistOrNull(match: BtsMatchInfo?): Double? {
            if (match == null) return null
            val okType = match.matchType in setOf("CI", "MOCN")
            val exactPin = match.coordSource.isNotBlank() && BtsGeoUtils.isExactMastCoordSource(match.coordSource)
            return if (okType && exactPin) match.distanceMeters else null
        }
        val btsDist1 = exactBtsDistOrNull(cellular.sim1.btsMatch)
        val btsDist2 = exactBtsDistOrNull(cellular.sim2.btsMatch)
        val exactDists = listOfNotNull(btsDist1, btsDist2)
        val maxBtsDist = exactDists.maxOrNull()
        val minBtsDist = exactDists.minOrNull()
        val gnssVsBtsBothFar = gnss.hasFix && exactDists.size >= 2 && (minBtsDist ?: 0.0) > 45_000.0
        val gnssVsBtsSingleFar = gnss.hasFix && maxBtsDist != null && maxBtsDist > 45_000.0 && !gnssVsBtsBothFar
        val gnssVsBtsMismatch = gnssVsBtsBothFar
        val gnssVsBtsSeverity = when {
            !gnss.hasFix || exactDists.isEmpty() -> ThreatSeverity.NOT_EVALUATED
            gnssVsBtsBothFar -> ThreatSeverity.CRITICAL
            gnssVsBtsSingleFar -> ThreatSeverity.INFO
            else -> ThreatSeverity.OK
        }
        checks.add(
            SecurityCheckResult(
                id = "gnss_vs_bts_geo",
                category = ThreatCategory.GNSS_SPOOFING,
                severity = gnssVsBtsSeverity,
                titleCs = "Prostorová křížová kontrola: GNSS vs. BTS",
                titleEn = "Spatial Cross-Check: GNSS vs. Known BTS",
                summaryCs = when (gnssVsBtsSeverity) {
                    ThreatSeverity.CRITICAL -> "Nahlášená poloha GNSS je > 45 km od obou přesných BTS (${String.format(Locale.US, "%.1f", (minBtsDist ?: 0.0) / 1000.0)} km)! Pravděpodobný GNSS spoofing."
                    ThreatSeverity.INFO -> "Jedna BTS má odchylku > 45 km (${String.format(Locale.US, "%.1f", (maxBtsDist ?: 0.0) / 1000.0)} km) — pravděpodobně nepřesnost v DB."
                    ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — chybí GNSS fix nebo přesný CI/MOCN záznam BTS v DB."
                    else -> "GNSS souřadnice leží v reálném dosahu obsluhující základnové stanice (${String.format(Locale.US, "%.2f", (maxBtsDist ?: 0.0) / 1000.0)} km)."
                },
                summaryEn = when (gnssVsBtsSeverity) {
                    ThreatSeverity.CRITICAL -> "Reported GNSS position is > 45 km from both exact serving BTS sites (${String.format(Locale.US, "%.1f", (minBtsDist ?: 0.0) / 1000.0)} km)! Likely GNSS spoofing."
                    ThreatSeverity.INFO -> "Single serving BTS exceeds 45 km (${String.format(Locale.US, "%.1f", (maxBtsDist ?: 0.0) / 1000.0)} km) — likely DB coordinate error."
                    ThreatSeverity.NOT_EVALUATED -> "Not evaluated — missing GNSS fix or exact CI/MOCN BTS match in DB."
                    else -> "GNSS position falls within realistic serving BTS coverage (${String.format(Locale.US, "%.2f", (maxBtsDist ?: 0.0) / 1000.0)} km)."
                },
                measuredValue = maxBtsDist?.let {
                    if (it >= 1000.0) String.format(Locale.US, "%.2f km", it / 1000.0) else String.format(Locale.US, "%.0f m", it)
                } ?: "—",
                expectedRange = "< 45 km (přesný stožár)",
                scoreImpact = if (gnssVsBtsBothFar) 75 else 0
            )
        )

        // 1H. Constellation Drop (Non-GPS constellations vanish while strong GPS persists)
        val gpsSatCount = uniqueSats.count { it.constellationType == 1 }
        val nonGpsSatCount = uniqueSats.count { it.constellationType != 1 }
        val constellationDropRaw = gnss.hasEverSeenMultiConstellation &&
            gpsSatCount >= 7 &&
            (avgCn0 ?: 0f) > 33f &&
            nonGpsSatCount == 0
        val constellationDrop = constellationDropRaw && ctx.constellationDropSustained10s
        val constellationSeverity = when {
            uniqueSats.size < 4 -> ThreatSeverity.NOT_EVALUATED
            constellationDrop -> ThreatSeverity.CRITICAL
            else -> ThreatSeverity.OK
        }
        checks.add(
            SecurityCheckResult(
                id = "gnss_constellation_drop",
                category = ThreatCategory.GNSS_SPOOFING,
                severity = constellationSeverity,
                titleCs = "Výpadek vícekonstelačního příjmu (GPS-only)",
                titleEn = "Multi-Constellation Drop (GPS-Only Spoofer)",
                summaryCs = when {
                    constellationSeverity == ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — méně než 4 družice (${uniqueSats.size})."
                    constellationDrop -> "Galileo/GLONASS/BeiDou zcela zmizely po ≥ 10 s při silném příjmu GPS ($gpsSatCount sat.) – typický podpis jednokonstelačního GPS L1 spooferu!"
                    nonGpsSatCount > 0 -> "Souběžný příjem GPS ($gpsSatCount) i ostatních konstelací ($nonGpsSatCount) potvrzuje autentické nebe."
                    else -> "Sledování konstelací aktivní (čeká na multi-GNSS základnu)."
                },
                summaryEn = when {
                    constellationSeverity == ThreatSeverity.NOT_EVALUATED -> "Not evaluated — fewer than 4 satellites (${uniqueSats.size})."
                    constellationDrop -> "All Galileo/GLONASS/BeiDou satellites vanished for ≥ 10s while strong GPS persists ($gpsSatCount sats) – classic single-constellation GPS spoofer!"
                    nonGpsSatCount > 0 -> "Concurrent GPS ($gpsSatCount) and Galileo/GLONASS/BeiDou ($nonGpsSatCount) tracking verified."
                    else -> "Monitoring constellation diversity."
                },
                measuredValue = if (constellationSeverity == ThreatSeverity.NOT_EVALUATED) "—" else "GPS: $gpsSatCount • Gal/GLO/BDS: $nonGpsSatCount",
                expectedRange = if (gnss.hasEverSeenMultiConstellation) "Gal/GLO/BDS ≥ 1" else "Multi-GNSS",
                scoreImpact = if (constellationDrop) 65 else 0
            )
        )

        // 1I. Raw NMEA vs Android Location Coordinate Consistency (S8)
        val nmeaDistM = gnss.nmeaVsLocationDistM
        val nmeaThreshM = max(35.0, 3.0 * gnss.horizontalAccuracyM.toDouble()) * profThresh.nmeaThreshMult
        val nmeaOverLimit = gnss.hasFix && nmeaDistM != null && nmeaDistM > nmeaThreshM
        val nmeaMismatch = nmeaOverLimit && (ctx.nmeaMismatchConsecutiveEpochs ?: 3) >= 3
        val nmeaSeverity = when {
            !gnss.hasFix || nmeaDistM == null -> ThreatSeverity.NOT_EVALUATED
            nmeaMismatch -> ThreatSeverity.CRITICAL
            nmeaOverLimit -> ThreatSeverity.INFO
            else -> ThreatSeverity.OK
        }
        checks.add(
            SecurityCheckResult(
                id = "gnss_nmea_vs_location",
                category = ThreatCategory.GNSS_SPOOFING,
                severity = nmeaSeverity,
                titleCs = "Konzistence surových vět NMEA vs. Location API",
                titleEn = "Raw NMEA vs. Android Location Consistency",
                summaryCs = when (nmeaSeverity) {
                    ThreatSeverity.CRITICAL -> "Poloha ze surové věty NMEA se po ≥ 3 epochy liší o ${String.format(Locale.US, "%.1f", nmeaDistM)} m (> ${nmeaThreshM.toInt()} m) od Location API!"
                    ThreatSeverity.INFO -> "Jednorázová odchylka NMEA (${String.format(Locale.US, "%.1f", nmeaDistM)} m) — sleduji další epochy."
                    ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — čekání na spárovanou NMEA větu (±150 ms) a platný fix."
                    else -> "Surová NMEA souřadnice přesně souhlasí s Location API (Δ = ${String.format(Locale.US, "%.1f", nmeaDistM)} m)."
                },
                summaryEn = when (nmeaSeverity) {
                    ThreatSeverity.CRITICAL -> "Raw NMEA coordinates diverge from Android Location for ≥ 3 epochs by ${String.format(Locale.US, "%.1f", nmeaDistM)} m (> ${nmeaThreshM.toInt()} m)!"
                    ThreatSeverity.INFO -> "Single-epoch NMEA divergence (${String.format(Locale.US, "%.1f", nmeaDistM)} m) — awaiting confirmation."
                    ThreatSeverity.NOT_EVALUATED -> "Not evaluated — awaiting paired NMEA sentence (±150 ms) and valid fix."
                    else -> "Raw NMEA coordinates match Android Location API (Δ = ${String.format(Locale.US, "%.1f", nmeaDistM)} m)."
                },
                measuredValue = nmeaDistM?.let { "ΔNMEA = ${String.format(Locale.US, "%.1f m", it)}" } ?: "—",
                expectedRange = "ΔNMEA ≤ ${nmeaThreshM.toInt()} m",
                scoreImpact = if (nmeaMismatch) 75 else 0
            )
        )

        // 1J. ADR Carrier Phase, Frozen Sky, Opposite Doppler, C/N0 Takeover Step & Frozen Accuracy
        val adrRatioPct = if (gnss.satellitesUsedInFix > 0 && gnss.hasEverSeenValidAdr) {
            ((gnss.adrValidCount.toFloat() / gnss.satellitesUsedInFix.toFloat()) * 100f).coerceIn(0f, 100f)
        } else null
        val adrEvaluated = gnss.fullTrackingEnabled && gnss.hasEverSeenValidAdr
        val adrMissing = gnss.fullTrackingEnabled &&
            gnss.hasEverSeenValidAdr &&
            gnss.satellitesUsedInFix >= 6 &&
            (avgCn0 ?: 0f) > 38f &&
            gnss.adrValidCount == 0 &&
            ctx.adrMissingSustained15s
        val oppDoppler = ctx.dopplerElevationMismatchCount >= 3
        val takeoverJump = ctx.cn0TakeoverJumpDb != null && ctx.cn0TakeoverJumpDb >= profThresh.cn0JumpDelta
        val frozenSky = ctx.frozenConstellationDetected
        val frozenAcc = ctx.frozenAccuracyWithHighHdop
        val hasNonAdrSignal = oppDoppler || frozenSky || frozenAcc || takeoverJump
        val rawAdrDopplerAvailable = (gnss.fullTrackingEnabled && (gnss.hasGnssClockData || adrEvaluated)) || hasNonAdrSignal
        val adrDopplerFreezeSeverity = when {
            !rawAdrDopplerAvailable -> ThreatSeverity.NOT_EVALUATED
            frozenSky -> ThreatSeverity.CRITICAL
            oppDoppler || adrMissing || takeoverJump || frozenAcc -> ThreatSeverity.WARNING
            else -> ThreatSeverity.OK
        }
        checks.add(
            SecurityCheckResult(
                id = "gnss_adr_doppler_freeze",
                category = ThreatCategory.GNSS_SPOOFING,
                severity = adrDopplerFreezeSeverity,
                titleCs = "Fáze nosné ADR, opačný Doppler & zamrzlé nebe",
                titleEn = "Carrier ADR, Opposite Doppler & Sky Freeze",
                summaryCs = when {
                    frozenSky -> "KRITICKÉ: Polohy satelitů na obloze jsou po dobu ≥ 60 s zcela zamrzlé (statický/opakovaný GNSS záznam)!"
                    oppDoppler -> "Fyzikální rozpor: ${ctx.dopplerElevationMismatchCount} družic má opačné znaménko Dopplera vůči změně své elevace!"
                    takeoverJump -> "Prudký skok průměrného C/N0 o +${String.format(Locale.US, "%.1f", ctx.cn0TakeoverJumpDb)} dB v klidu – možný přechod na silnější podvržený signál!"
                    adrMissing -> "Nosná fáze ADR je po ≥ 15 s na 0 % při silném signálu (${String.format(Locale.US, "%.1f", avgCn0)} dB-Hz) — možný spoofer nebo Android GNSS duty cycling."
                    frozenAcc -> "Zamrzlá hodnota přesnosti (${String.format(Locale.US, "%.2f", gnss.horizontalAccuracyM)} m) i při vysokém HDOP (${String.format(Locale.US, "%.1f", gnss.hdop)})."
                    !gnss.fullTrackingEnabled -> "Nelze vyhodnotit — plné sledování GNSS (Full Tracking) je vypnuto v nastavení."
                    adrDopplerFreezeSeverity == ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — chybí surová GNSS měření (raw GNSS)."
                    else -> "Nosná fáze ADR, pohyb družic po obloze i znaménka Dopplera odpovídají realitě."
                },
                summaryEn = when {
                    frozenSky -> "CRITICAL: Satellite sky positions stayed frozen for ≥ 60s (static/looped GNSS replay)!"
                    oppDoppler -> "Orbital physics conflict: ${ctx.dopplerElevationMismatchCount} satellites show Doppler sign contradicting elevation trend!"
                    takeoverJump -> "Sudden stationary C/N0 step (+${String.format(Locale.US, "%.1f", ctx.cn0TakeoverJumpDb)} dB) – possible spoofer takeover!"
                    adrMissing -> "ADR carrier phase remained 0% for ≥ 15s despite strong C/N0 (${String.format(Locale.US, "%.1f", avgCn0)} dB-Hz) — possible spoofing or Android GNSS duty cycling."
                    frozenAcc -> "Horizontal accuracy (${String.format(Locale.US, "%.2f", gnss.horizontalAccuracyM)} m) frozen despite high HDOP (${String.format(Locale.US, "%.1f", gnss.hdop)})."
                    !gnss.fullTrackingEnabled -> "Not evaluated — GNSS Full Tracking is disabled in settings."
                    adrDopplerFreezeSeverity == ThreatSeverity.NOT_EVALUATED -> "Not evaluated — raw GNSS measurements unavailable."
                    else -> "Carrier phase ADR, orbital motion, and Doppler slopes are consistent."
                },
                measuredValue = if (adrDopplerFreezeSeverity == ThreatSeverity.NOT_EVALUATED) "—" else buildString {
                    append("ADR: ${adrRatioPct?.let { "${it.toInt()}%" } ?: "—"}")
                    append(" • OppDop: ${ctx.dopplerElevationMismatchCount}")
                    if (ctx.cn0TakeoverJumpDb != null) append(" • ΔCN0:+${String.format(Locale.US, "%.1f", ctx.cn0TakeoverJumpDb)}dB")
                    if (frozenSky) append(" • FROZEN")
                },
                expectedRange = "Pohyb >0.05°, ADR>0%, OppDop<3",
                scoreImpact = when {
                    adrDopplerFreezeSeverity == ThreatSeverity.NOT_EVALUATED -> 0
                    frozenSky -> 70
                    oppDoppler || takeoverJump -> 40
                    adrMissing || frozenAcc -> 35
                    else -> 0
                }
            )
        )

        // 1K. Gyroscope Turn Delta vs GNSS Bearing + Magnetometer Magnitude (S9)
        val canEvalTurn = gnss.hasFix && gnss.horizontalAccuracyM <= 15f && gnss.speedKmh > 14f
        val turnDiffDeg = if (canEvalTurn && ctx.gnssBearingDelta4sDeg != null && ctx.gyroYawDelta4sDeg != null) {
            abs(((ctx.gnssBearingDelta4sDeg - ctx.gyroYawDelta4sDeg + 540f) % 360f) - 180f)
        } else null
        val turnMismatch = canEvalTurn && (
            ctx.gyroTurnMismatchDetected ||
                (turnDiffDeg != null && turnDiffDeg > 28f &&
                    maxOf(abs(ctx.gnssBearingDelta4sDeg ?: 0f), abs(ctx.gyroYawDelta4sDeg ?: 0f)) > 25f)
            )
        val magUt = ctx.magneticFieldUt
        val magAnomaly = magUt != null && (magUt < 18f || magUt > 95f)
        val gyroHeadingSeverity = when {
            turnMismatch && (turnDiffDeg ?: 0f) > 40f -> ThreatSeverity.CRITICAL
            turnMismatch || magAnomaly -> ThreatSeverity.WARNING
            !canEvalTurn && magUt == null -> ThreatSeverity.NOT_EVALUATED
            else -> ThreatSeverity.OK
        }
        checks.add(
            SecurityCheckResult(
                id = "gnss_gyro_heading",
                category = ThreatCategory.GNSS_SPOOFING,
                severity = gyroHeadingSeverity,
                titleCs = "Fúze směru: Gyroskop vs. kurz GNSS & Magnetometr",
                titleEn = "Heading Fusion: Gyro Yaw vs. GNSS Bearing & Mag",
                summaryCs = when {
                    gyroHeadingSeverity == ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — chybí pohyb > 14 km/h (hAcc ≤ 15 m) i data magnetometru."
                    turnMismatch -> "Zatáčení podle GNSS (${String.format(Locale.US, "%.0f", ctx.gnssBearingDelta4sDeg ?: 0f)}°) nesouhlasí s gyroskopem (${String.format(Locale.US, "%.0f", ctx.gyroYawDelta4sDeg ?: 0f)}°)!"
                    magAnomaly -> "Magnetické pole (${String.format(Locale.US, "%.1f", magUt)} µT) je mimo běžný rozsah zemského pole (~20–90 µT)."
                    else -> "Změna směru GNSS souhlasí s rotací gyroskopu a geomagnetické pole je normální."
                },
                summaryEn = when {
                    gyroHeadingSeverity == ThreatSeverity.NOT_EVALUATED -> "Not evaluated — speed ≤ 14 km/h (or hAcc > 15 m) and no magnetometer data."
                    turnMismatch -> "GNSS heading turn (${String.format(Locale.US, "%.0f", ctx.gnssBearingDelta4sDeg ?: 0f)}°) contradicts gyroscope yaw (${String.format(Locale.US, "%.0f", ctx.gyroYawDelta4sDeg ?: 0f)}°)!"
                    magAnomaly -> "Ambient magnetic flux (${String.format(Locale.US, "%.1f", magUt)} µT) outside normal Earth range (~20–90 µT)."
                    else -> "GNSS bearing deltas match gyroscope yaw and magnetic field is nominal."
                },
                measuredValue = buildString {
                    append("ΔGNSS:${if (canEvalTurn && ctx.gnssBearingDelta4sDeg != null) "${ctx.gnssBearingDelta4sDeg.toInt()}°" else "—"}")
                    append(" / ΔGyro:${if (canEvalTurn && ctx.gyroYawDelta4sDeg != null) "${ctx.gyroYawDelta4sDeg.toInt()}°" else "—"}")
                    append(" • |B|:${magUt?.let { "${it.toInt()}µT" } ?: "—"}")
                },
                expectedRange = "|ΔYaw| ≤ 28°, |B| 18–95 µT",
                scoreImpact = when {
                    gyroHeadingSeverity == ThreatSeverity.CRITICAL -> 65
                    turnMismatch -> 35
                    magAnomaly -> 25
                    else -> 0
                }
            )
        )

        // 1L. Walking Step Cadence vs GNSS Speed
        val walkingHighSpeed = !profThresh.disableImuKinematics && ctx.isWalkingDetected && gnss.hasFix && gnss.speedKmh > 35f
        val walkingZeroSpeed = !profThresh.disableImuKinematics && ctx.isWalkingDetected && ctx.stepsLast6s >= 8 && gnss.hasFix && gnss.speedKmh < 0.5f && gnss.horizontalAccuracyM < 8f
        val walkingMismatch = walkingHighSpeed || walkingZeroSpeed
        val walkingSeverity = when {
            profThresh.disableImuKinematics -> ThreatSeverity.NOT_EVALUATED
            walkingMismatch -> ThreatSeverity.WARNING
            else -> ThreatSeverity.OK
        }
        checks.add(
            SecurityCheckResult(
                id = "imu_step_speed",
                category = ThreatCategory.GNSS_SPOOFING,
                severity = walkingSeverity,
                titleCs = "Fúze kroků (Krokoměr) vs. rychlost GNSS",
                titleEn = "Walking Cadence vs. GNSS Speed Fusion",
                summaryCs = when {
                    profThresh.disableImuKinematics -> "Profil VLAK: Detekce kroků potlačena při železničním cestování."
                    walkingHighSpeed -> "Akcelerometr detekuje chůzi (${ctx.stepsLast6s} kroků/6 s), ale GNSS hlásí rychlost ${String.format(Locale.US, "%.1f", gnss.speedKmh)} km/h!"
                    walkingZeroSpeed -> "Senzory detekují chůzi (${ctx.stepsLast6s} kroků/6 s), ale poloha GNSS je zmrazená na ${String.format(Locale.US, "%.1f", gnss.speedKmh)} km/h."
                    ctx.isWalkingDetected -> "Detekovaná chůze (${ctx.stepsLast6s} kroků/6 s) odpovídá rychlosti GNSS (${String.format(Locale.US, "%.1f", gnss.speedKmh)} km/h)."
                    else -> "Kadence chůze v normě (bez rozporu s rychlostí GNSS)."
                },
                summaryEn = when {
                    profThresh.disableImuKinematics -> "TRAIN profile: Step cadence check suppressed during train transit."
                    walkingHighSpeed -> "Pedometer detects walking (${ctx.stepsLast6s} steps/6s), yet GNSS reports ${String.format(Locale.US, "%.1f", gnss.speedKmh)} km/h!"
                    walkingZeroSpeed -> "Walking detected (${ctx.stepsLast6s} steps/6s), yet GNSS coordinates stay frozen at ${String.format(Locale.US, "%.1f", gnss.speedKmh)} km/h."
                    ctx.isWalkingDetected -> "Detected walking (${ctx.stepsLast6s} steps/6s) matches GNSS speed (${String.format(Locale.US, "%.1f", gnss.speedKmh)} km/h)."
                    else -> "Step cadence consistent with GNSS velocity."
                },
                measuredValue = if (profThresh.disableImuKinematics) "—" else "Kroky/6s: ${ctx.stepsLast6s} • GNSS: ${String.format(Locale.US, "%.1f km/h", gnss.speedKmh)}",
                expectedRange = "Chůze ↔ 1–12 km/h",
                scoreImpact = if (walkingMismatch) 35 else 0
            )
        )

        // 1M. External Bluetooth SPP GNSS Receiver Cross-Check (F6 / A10)
        val extDist = ctx.externalGnssDistM
        val extTimeDiff = ctx.externalGnssTimeDiffMs
        val extDistThresh = max(30.0, 3.0 * gnss.horizontalAccuracyM.toDouble())
        val extPosExceeds = gnss.hasFix && extDist != null && extDist > extDistThresh
        val extTimeSkew = extTimeDiff != null && abs(extTimeDiff) > 1500L
        val extSeverity = when {
            extDist == null && extTimeDiff == null -> ThreatSeverity.NOT_EVALUATED
            extPosExceeds && ctx.externalGnssMismatchSustained3Epochs -> ThreatSeverity.CRITICAL
            extTimeSkew && ctx.externalGnssTimeSkewSustained3Epochs -> ThreatSeverity.WARNING
            extPosExceeds || extTimeSkew -> ThreatSeverity.INFO
            else -> ThreatSeverity.OK
        }
        checks.add(
            SecurityCheckResult(
                id = "gnss_external_ref",
                category = ThreatCategory.GNSS_SPOOFING,
                severity = extSeverity,
                titleCs = "Externí BT GNSS reference (Nezávislý přijímač)",
                titleEn = "External BT GNSS Reference (Independent Receiver)",
                summaryCs = when (extSeverity) {
                    ThreatSeverity.CRITICAL -> "KRITICKÉ: Poloha telefonu se po ≥ 3 epochy liší od externího BT GNSS o ${String.format(Locale.US, "%.1f", extDist)} m (> ${extDistThresh.toInt()} m)!"
                    ThreatSeverity.WARNING -> "Čas UTC externího GNSS se po ≥ 3 epochy liší od telefonu o ${extTimeDiff} ms (> 1 500 ms)."
                    ThreatSeverity.INFO -> if (extTimeSkew && !extPosExceeds) {
                        "Jednorázová odchylka UTC času vůči externímu BT GNSS (${extTimeDiff} ms)."
                    } else {
                        "Jednorázová odchylka vůči externímu BT GNSS (${String.format(Locale.US, "%.1f", extDist)} m)."
                    }
                    ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — nepřipojen externí Bluetooth GNSS přijímač."
                    else -> "Poloha i UTC čas telefonu přesně souhlasí s nezávislým externím GNSS (${extDist?.let { String.format(Locale.US, "%.1f m", it) } ?: "—"})."
                },
                summaryEn = when (extSeverity) {
                    ThreatSeverity.CRITICAL -> "CRITICAL: Phone GNSS position diverges from external BT GNSS by ${String.format(Locale.US, "%.1f", extDist)} m (> ${extDistThresh.toInt()} m) for ≥ 3 epochs!"
                    ThreatSeverity.WARNING -> "External BT GNSS UTC timestamp differs from phone by ${extTimeDiff} ms (> 1,500 ms) for ≥ 3 epochs."
                    ThreatSeverity.INFO -> if (extTimeSkew && !extPosExceeds) {
                        "Single-epoch UTC divergence vs. external BT GNSS (${extTimeDiff} ms)."
                    } else {
                        "Single-epoch divergence vs. external BT GNSS (${String.format(Locale.US, "%.1f", extDist)} m)."
                    }
                    ThreatSeverity.NOT_EVALUATED -> "Not evaluated — no external Bluetooth GNSS receiver connected."
                    else -> "Phone position and UTC match independent external BT GNSS (${extDist?.let { String.format(Locale.US, "%.1f m", it) } ?: "—"})."
                },
                measuredValue = if (extSeverity == ThreatSeverity.NOT_EVALUATED) "—" else buildString {
                    append("ΔPos: ${extDist?.let { String.format(Locale.US, "%.1f m", it) } ?: "—"}")
                    append(" • ΔUTC: ${extTimeDiff?.let { "${it} ms" } ?: "—"}")
                },
                expectedRange = "ΔPos ≤ ${extDistThresh.toInt()} m, |ΔUTC| ≤ 1 500 ms",
                scoreImpact = when (extSeverity) {
                    ThreatSeverity.CRITICAL -> 85
                    ThreatSeverity.WARNING -> 40
                    else -> 0
                }
            )
        )

        // =====================================================================
        // 2. MULTI-CLOCK TIME FORENSICS (GNSS vs MOBILE NITZ vs INTERNET NTP)
        // =====================================================================
        val bestGnssTimeMs = timeDiag.gnssHardwareUtcMs ?: timeDiag.gnssFixTimeMs
        val gnssMinusNtp = if (bestGnssTimeMs != null && timeDiag.ntpTimeMs != null) {
            bestGnssTimeMs - timeDiag.ntpTimeMs
        } else null
        val sysMinusNtp = if (timeDiag.ntpTimeMs != null) {
            timeDiag.systemTimeMs - timeDiag.ntpTimeMs
        } else null
        val gnssMinusSys = if (bestGnssTimeMs != null) {
            bestGnssTimeMs - timeDiag.systemTimeMs
        } else null

        val updatedTimeDiag = timeDiag.copy(
            gnssMinusNtpMs = gnssMinusNtp,
            systemMinusNtpMs = sysMinusNtp,
            gnssMinusSystemMs = gnssMinusSys,
            clockDiscontinuityCount = gnss.clockDiscontinuityCount,
            clockDriftNanosPerSec = gnss.clockDriftNanosPerSec,
            clockBiasUncertaintyNanos = gnss.clockBiasUncertaintyNanos
        )

        val absGnssNtp = gnssMinusNtp?.let { abs(it) }
        val absSysNtp = sysMinusNtp?.let { abs(it) }
        val absGnssSys = gnssMinusSys?.let { abs(it) }

        val ntpSpreadExceeded = (timeDiag.ntpSpreadMs ?: 0L) > 500L
        val timeDriftSeverity = when {
            bestGnssTimeMs == null && timeDiag.ntpTimeMs == null -> ThreatSeverity.NOT_EVALUATED
            absGnssNtp != null && absGnssNtp > 5000L -> ThreatSeverity.CRITICAL
            absGnssSys != null && absGnssSys > 6000L -> ThreatSeverity.CRITICAL
            absSysNtp != null && absSysNtp > 8000L -> if (ctx.isAutoTimeEnabled) ThreatSeverity.CRITICAL else ThreatSeverity.WARNING
            absGnssNtp != null && absGnssNtp > 2000L -> ThreatSeverity.WARNING
            absGnssSys != null && absGnssSys > 2500L -> ThreatSeverity.WARNING
            absSysNtp != null && absSysNtp > 3500L -> ThreatSeverity.WARNING
            ntpSpreadExceeded -> ThreatSeverity.INFO
            else -> ThreatSeverity.OK
        }
        checks.add(
            SecurityCheckResult(
                id = "time_triple_sync",
                category = ThreatCategory.TIME_ANOMALY,
                severity = timeDriftSeverity,
                titleCs = "Rozdíl času: GNSS vs. OS/NITZ vs. NTP",
                titleEn = "Clock Skew: GNSS vs. OS/NITZ vs. NTP",
                summaryCs = when (timeDriftSeverity) {
                    ThreatSeverity.CRITICAL -> "Kritická odchylka hodin! Přehrávání záznamu GNSS (meaconing) nebo manipulace se síťovým časem OS/NITZ."
                    ThreatSeverity.WARNING -> if (!ctx.isAutoTimeEnabled && (absSysNtp ?: 0L) > 8000L) {
                        "Odchylka OS času (> 8 s) při vypnutém automatickém čase (ruční hodiny)."
                    } else {
                        "Měřitelný časový posun mezi GNSS, časem OS/NITZ a internetovým NTP serverem."
                    }
                    ThreatSeverity.INFO -> "Servery NTP nesouhlasí (rozptyl ${timeDiag.ntpSpreadMs} ms > 500 ms), možná manipulace sítě (SNTP není autentizované)."
                    ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — chybí čerstvý GNSS čas (stáří > 3 s) i NTP synchronizace."
                    else -> "Všechny dostupné časové zdroje (GNSS / OS/NITZ / NTP) jsou vzájemně synchronizované."
                },
                summaryEn = when (timeDriftSeverity) {
                    ThreatSeverity.CRITICAL -> "Critical clock divergence! Indicates GNSS replay/meaconing attack or OS/NITZ network time spoofing."
                    ThreatSeverity.WARNING -> if (!ctx.isAutoTimeEnabled && (absSysNtp ?: 0L) > 8000L) {
                        "System clock offset (> 8s) with automatic network time disabled (manual clock)."
                    } else {
                        "Noticeable time drift detected between GNSS, OS/NITZ time, and NTP UTC."
                    }
                    ThreatSeverity.INFO -> "NTP servers disagree (spread ${timeDiag.ntpSpreadMs} ms > 500 ms) — possible network manipulation (SNTP is unauthenticated)."
                    ThreatSeverity.NOT_EVALUATED -> "Not evaluated — missing fresh GNSS timestamp (age ≤ 3s) and NTP sync."
                    else -> "Available time references (GNSS / OS/NITZ / NTP) are tightly synchronized."
                },
                measuredValue = buildString {
                    append("GNSS-NTP: ${gnssMinusNtp?.let { "${it}ms" } ?: "—"}")
                    append(" | OS/NITZ-NTP: ${sysMinusNtp?.let { "${it}ms" } ?: "—"}")
                    append(" | GNSS-OS/NITZ: ${gnssMinusSys?.let { "${it}ms" } ?: "—"}")
                    timeDiag.ntpSpreadMs?.let { append(" | NTP rozptyl: ${it}ms") }
                },
                expectedRange = "|Δt| ≤ 2 000 ms",
                scoreImpact = when (timeDriftSeverity) {
                    ThreatSeverity.CRITICAL -> 70
                    ThreatSeverity.WARNING -> 20
                    else -> 0
                }
            )
        )

        val discDelta = ctx.inFixClockDiscontinuityJumps ?: if (
            ctx.initialClockDiscontinuity != null &&
            gnss.hasGnssClockData &&
            gnss.hasFix &&
            gnss.satellitesUsedInFix >= 4
        ) {
            (gnss.clockDiscontinuityCount - ctx.initialClockDiscontinuity).coerceAtLeast(0)
        } else 0
        val clockDriftAnomaly = gnss.clockDriftNanosPerSec != null && abs(gnss.clockDriftNanosPerSec) > 50_000.0
        val hwClockSeverity = when {
            !gnss.hasGnssClockData && gnss.clockDriftNanosPerSec == null -> ThreatSeverity.NOT_EVALUATED
            discDelta >= 2 || clockDriftAnomaly -> ThreatSeverity.WARNING
            else -> ThreatSeverity.OK
        }
        checks.add(
            SecurityCheckResult(
                id = "gnss_hw_clock",
                category = ThreatCategory.TIME_ANOMALY,
                severity = hwClockSeverity,
                titleCs = "Stabilita interních hodin GNSS (GnssClock)",
                titleEn = "GNSS Hardware Clock Stability",
                summaryCs = when {
                    hwClockSeverity == ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — chybí data GnssClock (raw GNSS)."
                    discDelta >= 2 -> "Zaznamenány $discDelta skokové diskontinuity hardwarových hodin GNSS během aktivního fixu."
                    clockDriftAnomaly -> "Neobvykle vysoký drift oscilátoru (${String.format(Locale.US, "%.0f", gnss.clockDriftNanosPerSec)} ns/s)."
                    else -> "Lokální oscilátor TCXO a časová základna GNSS běží plynule bez skoků."
                },
                summaryEn = when {
                    hwClockSeverity == ThreatSeverity.NOT_EVALUATED -> "Not evaluated — missing GnssClock raw measurements."
                    discDelta >= 2 -> "Observed $discDelta GNSS hardware clock discontinuities during active 3D fix."
                    clockDriftAnomaly -> "Abnormally high GNSS oscillator drift (${String.format(Locale.US, "%.0f", gnss.clockDriftNanosPerSec)} ns/s)."
                    else -> "GNSS TCXO oscillator drift and clock bias remain stable."
                },
                measuredValue = if (hwClockSeverity == ThreatSeverity.NOT_EVALUATED) "—" else "Skoky: +$discDelta • Drift: ${gnss.clockDriftNanosPerSec?.let { String.format(Locale.US, "%.1f ns/s", it) } ?: "—"}",
                expectedRange = "< 2 skoky (fix), |drift| < 50k ns/s",
                scoreImpact = if (hwClockSeverity == ThreatSeverity.WARNING) 25 else 0
            )
        )

        // =====================================================================
        // 3. CELLULAR RF ANTI-SPOOFING, TA-POWER PHYSICS & JAMMING (SIM 1 & SIM 2)
        // =====================================================================
        val effectivePingEval = ctx.pingEvaluated && !ctx.throughputTestActive
        val sim1Metrics = analyzeSimRfSecurity(
            sim = cellular.sim1,
            otherSim = cellular.sim2,
            tacChanges2Min = ctx.sim1TacChanges2Min,
            pingLossOnData = effectivePingEval && cellular.pingPacketLoss,
            pingEvaluated = effectivePingEval,
            stationaryTaDrop = ctx.stationaryTaDropDetectedSim1,
            stationaryTaDropDetail = ctx.stationaryTaDropDetailSim1,
            fsplOverTaSustained5s = ctx.sim1PowerVsTaFsplSustained5s,
            rfJamCritSustained5s = ctx.sim1RfJamCriticalSustained5s,
            unknownInDenseDb = ctx.sim1UnknownInDenseDb,
            tacNotInDbNear5km = ctx.sim1TacNotInDbNear5km,
            learnedUnknown = ctx.sim1LearnedUnknown,
            learnedConflict = ctx.sim1LearnedConflict,
            profThresh = profThresh,
            no3gPlmnPrefixes = no3gPlmnPrefixes,
            btsCoverage = ctx.sim1BtsCoverage,
            neighborCountOverride = ctx.neighborCountOverride1,
            outChecks = checks
        )
        val sim2Metrics = analyzeSimRfSecurity(
            sim = cellular.sim2,
            otherSim = cellular.sim1,
            tacChanges2Min = ctx.sim2TacChanges2Min,
            pingLossOnData = false,
            pingEvaluated = effectivePingEval,
            stationaryTaDrop = ctx.stationaryTaDropDetectedSim2,
            stationaryTaDropDetail = ctx.stationaryTaDropDetailSim2,
            fsplOverTaSustained5s = ctx.sim2PowerVsTaFsplSustained5s,
            rfJamCritSustained5s = ctx.sim2RfJamCriticalSustained5s,
            unknownInDenseDb = ctx.sim2UnknownInDenseDb,
            tacNotInDbNear5km = ctx.sim2TacNotInDbNear5km,
            learnedUnknown = ctx.sim2LearnedUnknown,
            learnedConflict = ctx.sim2LearnedConflict,
            profThresh = profThresh,
            no3gPlmnPrefixes = no3gPlmnPrefixes,
            btsCoverage = ctx.sim2BtsCoverage,
            neighborCountOverride = ctx.neighborCountOverride2,
            outChecks = checks
        )

        // 3B. Dual-SIM Cross-Correlation Check (when both SIMs are actively serving)
        if (cellular.sim1.isServing && cellular.sim2.isServing &&
            cellular.sim1.networkGen != "Searching" && cellular.sim2.networkGen != "Searching"
        ) {
            val targetedSingleSim = (sim1Metrics.imsiCatcherScore >= 2 && sim2Metrics.imsiCatcherScore == 0) ||
                (sim2Metrics.imsiCatcherScore >= 2 && sim1Metrics.imsiCatcherScore == 0)

            val m1 = cellular.sim1.btsMatch
            val m2 = cellular.sim2.btsMatch
            val m1Exact = m1 != null && m1.matchType in setOf("CI", "MOCN") &&
                m1.coordSource.isNotBlank() && BtsGeoUtils.isExactMastCoordSource(m1.coordSource) &&
                m1.latitude != null && m1.longitude != null
            val m2Exact = m2 != null && m2.matchType in setOf("CI", "MOCN") &&
                m2.coordSource.isNotBlank() && BtsGeoUtils.isExactMastCoordSource(m2.coordSource) &&
                m2.latitude != null && m2.longitude != null
            val interBtsDistKm = if (m1Exact && m2Exact) {
                BtsGeoUtils.haversineDistanceMeters(m1!!.latitude!!, m1.longitude!!, m2!!.latitude!!, m2.longitude!!) / 1000.0
            } else null
            val btsGeoDivergence = interBtsDistKm != null && interBtsDistKm > 40.0

            val dualSimJamRaw = (cellular.sim1.sinr ?: 10f) < -1f &&
                (cellular.sim2.sinr ?: 10f) < -1f &&
                (cellular.sim1.rsrp ?: -140) > -95 &&
                (cellular.sim2.rsrp ?: -140) > -95
            val dualSimJam = dualSimJamRaw && ctx.dualSimJamSustained10s

            val dualSeverity = when {
                targetedSingleSim || btsGeoDivergence || dualSimJam -> ThreatSeverity.WARNING
                else -> ThreatSeverity.OK
            }
            checks.add(
                SecurityCheckResult(
                    id = "dual_sim_cross_check",
                    category = ThreatCategory.CELLULAR_SPOOFING,
                    severity = dualSeverity,
                    titleCs = "Křížová korelace Dual-SIM (SIM 1 vs. SIM 2)",
                    titleEn = "Dual-SIM Cross-Correlation (SIM 1 vs. SIM 2)",
                    summaryCs = when {
                        targetedSingleSim -> "Cílený útok na jednu SIM: zatímco jedna SIM má zvýšené IMSI Catcher skóre (≥ 2 b.), druhá SIM hlásí normální síť!"
                        btsGeoDivergence -> "Přesné BTS obou SIM jsou od sebe ${String.format(Locale.US, "%.1f", interBtsDistKm)} km — možná anomálie Cell ID nebo záznamu v DB."
                        dualSimJam -> "Obě SIM současně hlásí ≥ 10 s silný signál se záporným SINR – širokopásmové rušení!"
                        else -> "Obě SIM karty hlásí konzistentní 4G/5G síť v téže lokalitě."
                    },
                    summaryEn = when {
                        targetedSingleSim -> "Targeted single-SIM anomaly: one SIM reached elevated IMSI Catcher score (≥ 2 pts) while the other remains clean!"
                        btsGeoDivergence -> "Exact BTS sites for SIM 1 and SIM 2 are ${String.format(Locale.US, "%.1f", interBtsDistKm)} km apart!"
                        dualSimJam -> "Both SIMs exhibit negative SINR with strong RSRP for ≥ 10s – multi-band cellular jamming!"
                        else -> "Both SIM slots report consistent 4G/5G cells in the same geographic area."
                    },
                    measuredValue = buildString {
                        append("S1:${cellular.sim1.networkGen}(${sim1Metrics.imsiCatcherScore}) / S2:${cellular.sim2.networkGen}(${sim2Metrics.imsiCatcherScore})")
                        if (interBtsDistKm != null) append(" • ΔBTS:${String.format(Locale.US, "%.1f km", interBtsDistKm)}")
                    },
                    expectedRange = "Konzistentní 4G/5G, ΔBTS < 40 km",
                    scoreImpact = if (dualSeverity == ThreatSeverity.WARNING) 45 else 0
                )
            )
        }

        // =====================================================================
        // 4. NETWORK & DEVICE INTEGRITY CHECKS (S2)
        // =====================================================================
        val strongDataSim = (cellular.sim1.isDataActive || cellular.sim2.isDataActive) &&
            ((cellular.sim1.rsrp ?: -140) > -95 || (cellular.sim2.rsrp ?: -140) > -95)
        val suspiciousPrivateDns = ctx.hasPrivateCellularDns &&
            (ctx.dnsChangedWithinPlmn || !ctx.hasValidatedInternet || ctx.hasCaptivePortal)
        val netSeverity = when {
            suspiciousPrivateDns || (!ctx.hasValidatedInternet && strongDataSim) ||
                ctx.hasCaptivePortal || ctx.isCellularDataSuspended -> ThreatSeverity.WARNING
            ctx.hasPrivateCellularDns || ctx.hasVpnActive -> ThreatSeverity.INFO
            else -> ThreatSeverity.OK
        }
        checks.add(
            SecurityCheckResult(
                id = "net_integrity",
                category = ThreatCategory.INTEGRITY,
                severity = netSeverity,
                titleCs = "Integrita datového tunelu, DNS, VPN & sítě",
                titleEn = "Network Tunnel, Cellular DNS, VPN & Stack",
                summaryCs = when {
                    suspiciousPrivateDns -> "VAROVÁNÍ: Privátní DNS na mobilní síti (${ctx.dnsServers.joinToString()}) se změnilo v rámci PLMN nebo chybí ověřený internet."
                    ctx.hasCaptivePortal -> "Mobilní datové rozhraní vyžaduje Captive Portal přesměrování – neobvyklé pro standardní mobilní síť."
                    ctx.isCellularDataSuspended -> "Mobilní datový stav je DATA_SUSPENDED při aktivním rádiovém spojení."
                    netSeverity == ThreatSeverity.WARNING -> "Silný mobilní signál, ale síť nemá ověřený přístup k internetu (možný pasivní IMSI Catcher nebo blokace dat)."
                    ctx.hasPrivateCellularDns -> "Mobilní síť používá privátní DNS (${ctx.dnsServers.joinToString()}) se validovaným internetem (běžné u některých operátorů/IMS)."
                    netSeverity == ThreatSeverity.INFO -> "Aktivní VPN tunel – internetový Ping a NTP procházejí přes šifrovaný tunel (vyšší RTT)."
                    else -> "Konektivita i DNS konfigurace ověřeny, bez podezřelé odchylky síťového stacku."
                },
                summaryEn = when {
                    suspiciousPrivateDns -> "WARNING: Private cellular DNS (${ctx.dnsServers.joinToString()}) changed within PLMN or lacks validated internet."
                    ctx.hasCaptivePortal -> "Cellular interface flagged NET_CAPABILITY_CAPTIVE_PORTAL – anomalous for carrier data."
                    ctx.isCellularDataSuspended -> "Telephony reports DATA_SUSPENDED despite active radio bearer."
                    netSeverity == ThreatSeverity.WARNING -> "Strong cellular signal but unvalidated internet access (possible passive IMSI Catcher or data blackhole)."
                    ctx.hasPrivateCellularDns -> "Cellular interface assigned private DNS (${ctx.dnsServers.joinToString()}) with validated internet."
                    netSeverity == ThreatSeverity.INFO -> "Active VPN tunnel – Ping and NTP traffic are routed through VPN (elevated RTT)."
                    else -> "Network connectivity and DNS routing validated cleanly."
                },
                measuredValue = buildString {
                    append(if (ctx.hasValidatedInternet) "Internet OK" else "Bez konektivity")
                    if (ctx.dnsServers.isNotEmpty()) append(" • DNS:${ctx.dnsServers.first()}")
                    if (ctx.hasPrivateCellularDns) append(" (PRIV)")
                    if (ctx.dnsChangedWithinPlmn) append(" • ΔDNS")
                    if (ctx.hasCaptivePortal) append(" • Captive")
                    if (ctx.isCellularDataSuspended) append(" • DataSusp")
                    if (ctx.hasVpnActive) append(" • VPN")
                    if (ctx.devOptionsEnabled) append(" • DevOpts")
                },
                expectedRange = "Internet OK, konzistentní DNS",
                scoreImpact = if (netSeverity == ThreatSeverity.WARNING) 35 else 0
            )
        )

        // F5: Apply user-disabled checks -> NOT_EVALUATED & zero risk contribution
        val finalChecks = if (disabledCheckIds.isEmpty()) {
            checks
        } else {
            checks.map { c ->
                if (c.id in disabledCheckIds) {
                    c.copy(
                        severity = ThreatSeverity.NOT_EVALUATED,
                        scoreImpact = 0,
                        summaryCs = "Kontrola vypnuta uživatelem v nastavení.",
                        summaryEn = "Check disabled by user in settings."
                    )
                } else {
                    c
                }
            }
        }

        // Compute Category Risk Scores (capped 0..100, excluding NOT_EVALUATED)
        val evaluatedChecks = finalChecks.filter { it.severity != ThreatSeverity.NOT_EVALUATED }
        val gnssRisk = evaluatedChecks
            .filter { it.category == ThreatCategory.GNSS_SPOOFING || it.category == ThreatCategory.GNSS_JAMMING }
            .sumOf { it.scoreImpact }
            .coerceIn(0, 100)
        val timeRisk = evaluatedChecks
            .filter { it.category == ThreatCategory.TIME_ANOMALY }
            .sumOf { it.scoreImpact }
            .coerceIn(0, 100)
        val rfRisk = evaluatedChecks
            .filter { it.category == ThreatCategory.CELLULAR_SPOOFING || it.category == ThreatCategory.CELLULAR_JAMMING }
            .sumOf { it.scoreImpact }
            .coerceIn(0, 100)

        val maxSingle = evaluatedChecks.maxOfOrNull { it.scoreImpact } ?: 0
        val overallRisk = max(maxSingle, ((gnssRisk * 0.4) + (rfRisk * 0.4) + (timeRisk * 0.2)).toInt()).coerceIn(0, 100)

        val overallStatus = when {
            evaluatedChecks.any { it.severity == ThreatSeverity.CRITICAL } || overallRisk >= 65 -> ThreatSeverity.CRITICAL
            evaluatedChecks.any { it.severity == ThreatSeverity.WARNING } || overallRisk >= 25 -> ThreatSeverity.WARNING
            evaluatedChecks.any { it.severity == ThreatSeverity.INFO } -> ThreatSeverity.INFO
            else -> ThreatSeverity.OK
        }

        val gnssMetrics = GnssSecurityMetrics(
            isMockLocation = gnss.isMockLocation,
            devOptionsEnabled = ctx.devOptionsEnabled,
            adbEnabled = ctx.adbEnabled,
            avgCn0DbHz = avgCn0,
            cn0StdDev = cn0StdDev,
            highElevAvgCn0 = highElevAvg,
            lowElevAvgCn0 = lowElevAvg,
            elevationCn0Inversion = elevInversion,
            dopplerSpreadMps = dopplerSpread,
            multipathCount = gnss.multipathCount,
            avgAgcDb = gnss.avgAgcDb,
            agcBaselineDb = gnss.agcBaselineDb,
            agcDropDb = agcDropDb,
            agcInterferenceScore = gnss.agcInterferenceScore,
            l1OnlySuspicion = l1OnlySuspicion,
            gnssVsImuMismatch = gnssVsImuMismatch,
            imuStationarySeconds = ctx.imuStationarySeconds,
            gnssVsBaroAltJumpM = baroJump,
            gnssVsBtsDistanceM = maxBtsDist,
            gnssVsBtsMismatch = gnssVsBtsMismatch,
            jumpEventsCount = gnss.jumpEventsCount,
            jumpsLast120s = gnss.jumpsLast120s,
            nonGpsSatCount = nonGpsSatCount,
            constellationDrop = constellationDrop,
            nmeaVsLocationDistM = nmeaDistM,
            adrValidRatioPct = adrRatioPct,
            frozenConstellation = frozenSky,
            dopplerElevMismatchCount = ctx.dopplerElevationMismatchCount,
            cn0TakeoverJumpDb = ctx.cn0TakeoverJumpDb,
            gnssBearingDeltaDeg = ctx.gnssBearingDelta4sDeg,
            gyroYawDeltaDeg = ctx.gyroYawDelta4sDeg,
            gyroTurnMismatch = turnMismatch,
            magneticFieldUt = ctx.magneticFieldUt,
            stepsLast6s = ctx.stepsLast6s,
            walkingVsGnssMismatch = walkingMismatch,
            agcWarmedUp = gnss.agcWarmedUp,
            agcSamplesCount = gnss.agcSamplesCount,
            avgAgcL5Db = gnss.avgAgcL5Db,
            agcL5BaselineDb = gnss.agcL5BaselineDb,
            agcL5DropDb = agcL5DropDb,
            cn0BaselineDbHz = cn0Baseline,
            agcCn0ComboState = agcCn0ComboState.orEmpty(),
            skyElevMismatchCount = skyRes?.elevMismatchCount ?: 0,
            skyBelowHorizonUsedCount = skyRes?.belowHorizonUsedCount ?: 0
        )

        return SecurityAnalysisState(
            overallRiskScore = overallRisk,
            overallStatus = overallStatus,
            gnssRiskScore = gnssRisk,
            rfRiskScore = rfRisk,
            timeRiskScore = timeRisk,
            checks = finalChecks,
            timeDiagnostics = updatedTimeDiag,
            gnssMetrics = gnssMetrics,
            sim1RfMetrics = sim1Metrics,
            sim2RfMetrics = sim2Metrics,
            hasVpnActive = ctx.hasVpnActive,
            hasValidatedInternet = ctx.hasValidatedInternet,
            activeSimulatedAttack = simulatedAttack,
            lastEvaluatedMs = System.currentTimeMillis(),
            configuredProfile = environmentProfile,
            resolvedProfile = resolvedProfile,
            sim1BtsCoverage = ctx.sim1BtsCoverage,
            sim2BtsCoverage = ctx.sim2BtsCoverage,
            evaluatedChecksCount = evaluatedChecks.size,
            totalChecksCount = finalChecks.size
        )
    }

    private fun analyzeSimRfSecurity(
        sim: SimCellInfo,
        otherSim: SimCellInfo?,
        tacChanges2Min: Int,
        pingLossOnData: Boolean,
        pingEvaluated: Boolean,
        stationaryTaDrop: Boolean,
        stationaryTaDropDetail: String?,
        fsplOverTaSustained5s: Boolean,
        rfJamCritSustained5s: Boolean,
        unknownInDenseDb: Boolean,
        tacNotInDbNear5km: Boolean,
        learnedUnknown: Boolean,
        learnedConflict: Boolean,
        profThresh: ProfileThresholds,
        no3gPlmnPrefixes: Set<String> = setOf("230"),
        btsCoverage: BtsCoverage = BtsCoverage.OK,
        neighborCountOverride: Int? = null,
        outChecks: MutableList<SecurityCheckResult>
    ): SimRfSecurityMetrics {
        val simTag = "sim${sim.slotIndex + 1}"
        val simTitlePrefix = "SIM ${sim.slotIndex + 1} (${sim.operatorAlpha.ifBlank { "Cellular" }})"

        if (!sim.isServing || sim.networkGen == "Searching") {
            return SimRfSecurityMetrics(slotIndex = sim.slotIndex, operatorName = sim.operatorAlpha)
        }

        val is2g = sim.networkGen.contains("2G", ignoreCase = true) ||
            sim.networkGen.contains("GSM", ignoreCase = true) ||
            sim.networkGen.contains("GPRS", ignoreCase = true) ||
            sim.networkGen.contains("EDGE", ignoreCase = true)
        val is3g = sim.networkGen.contains("3G", ignoreCase = true) ||
            sim.networkGen.contains("UMTS", ignoreCase = true) ||
            sim.networkGen.contains("WCDMA", ignoreCase = true) ||
            sim.networkGen.contains("HSPA", ignoreCase = true)
        val gsmSignalDbm = sim.rssi ?: sim.rsrp
        val umtsSignalDbm = sim.rscp ?: sim.rsrp

        val taDist = sim.estimatedDistanceM
        val btsDist = sim.btsMatch?.distanceMeters
        val coordSource = sim.btsMatch?.coordSource.orEmpty()
        val matchType = sim.btsMatch?.matchType.orEmpty()
        val isExactBtsPin = coordSource.isNotBlank() && BtsGeoUtils.isExactMastCoordSource(coordSource)
        val taVsBtsDelta = if (taDist != null && btsDist != null) taDist - btsDist else null
        val isTaLearned = coordSource.equals("TA_LEARNED", ignoreCase = true)
        val baseTaWarnThreshold = if (isExactBtsPin) 1500.0 * profThresh.taThreshMult else 4500.0
        val taWarnThreshold = if (is2g) max(553.5, baseTaWarnThreshold) else baseTaWarnThreshold
        val taAnomaly = taVsBtsDelta != null && btsDist != null && btsDist < 30_000.0 && abs(taVsBtsDelta) > taWarnThreshold

        val freqMhz = sim.dlFreqMhz ?: sim.btsMatch?.let { BtsGeoUtils.bandToApproxFreqMhz(it.dbBand) }
        val expectedRsrp = taDist?.let { estimateExpectedRsrpFromTa(it, freqMhz) }
        val residualDb = if (sim.rsrp != null && expectedRsrp != null) sim.rsrp - expectedRsrp else null

        // S3: Physical FSPL ceiling from minimum TA distance and lowest attenuation freq (fallback 700 MHz)
        val taStepM = if ((sim.timingAdvance ?: 0) > 0 && (taDist ?: 0.0) > 0.0) {
            taDist!! / sim.timingAdvance!!
        } else 78.12
        val dMinTa = sim.timingAdvance?.let { max(50.0, (it - 1).coerceAtLeast(0) * taStepM) }
        val fMinAtten = (freqMhz ?: 700.0).coerceIn(450.0, 6000.0)
        val taFsplMaxDbm = dMinTa?.let { d -> BtsGeoUtils.calculateFsplDb(fMinAtten, d)?.let { 40.0 - it } }
        val exceedsTaFspl = sim.rsrp != null && taFsplMaxDbm != null && sim.rsrp > taFsplMaxDbm + profThresh.fsplMarginDb

        val effectiveNeighborCount = neighborCountOverride ?: sim.neighbors.size
        val hasKnownNeighbors = effectiveNeighborCount > 0

        val powerVsTaAnomalyType: String? = when {
            exceedsTaFspl && fsplOverTaSustained5s -> "IMPOSSIBLE_STRONG_FAR_TA"
            sim.timingAdvance != null && sim.timingAdvance <= 1 && (sim.rsrp ?: -140) > -55 &&
                (!hasKnownNeighbors || (sim.sinr ?: 10f) < 4f) -> "OVERPOWER_NEAR_BTS"
            sim.timingAdvance != null && sim.timingAdvance <= 2 && (sim.rsrp ?: 0) < -114 -> "SEVERE_PATH_ATTENUATION"
            exceedsTaFspl -> "FSPL_TRANSIENT_EXCESS"
            residualDb != null && residualDb > 36 -> "EMPIRICAL_HIGH_RSRP"
            else -> null
        }

        // S14: Bandwidth-dependent expected RSSI - RSRP gap
        val nRb = when (sim.channelBandwidthKhz) {
            1400 -> 6
            3000 -> 15
            5000 -> 25
            10000 -> 50
            15000 -> 75
            20000 -> 100
            else -> 100
        }
        val expGapDb = 10.0 * log10(12.0 * nRb.toDouble())
        val rssiGapDb = if (sim.rssi != null && sim.rsrp != null) sim.rssi - sim.rsrp else null
        val widebandJamming = rssiGapDb != null && rssiGapDb > expGapDb + 9.0 && (sim.sinr ?: 10f) < 0f && rfJamCritSustained5s

        val isIsolated = when {
            neighborCountOverride != null && neighborCountOverride < 0 -> false
            is2g -> (gsmSignalDbm ?: -140) > -70 && !hasKnownNeighbors
            is3g -> (umtsSignalDbm ?: -140) > -85 && !hasKnownNeighbors
            else -> (sim.rsrp ?: -140) > -85 && !hasKnownNeighbors
        }
        val dbMismatchRaw = sim.btsMatch?.let { it.pciMismatch || it.tacMismatch } == true
        val dbMismatch = if (btsCoverage == BtsCoverage.NONE) false else dbMismatchRaw
        val effUnknownInDenseDb = btsCoverage == BtsCoverage.OK && unknownInDenseDb
        val effTacNotInDbNear5km = btsCoverage == BtsCoverage.OK && tacNotInDbNear5km
        val strongRfDbm = when {
            is2g -> gsmSignalDbm
            is3g -> umtsSignalDbm
            else -> sim.rsrp
        }
        val pingLossWithStrongRf = pingEvaluated && sim.isDataActive && pingLossOnData && (strongRfDbm ?: -140) > -85
        val btsAgeMs = resolveBtsRecordAgeMs(sim.btsMatch)
        val isRecentExactBts = isExactBtsPin && btsAgeMs != null && btsAgeMs < 365L * 86_400_000L

        val normalizedPlmnDigits = sim.plmn.filter { it.isDigit() }
        val is3gInCzOrNo3g = is3g && normalizedPlmnDigits.isNotEmpty() &&
            no3gPlmnPrefixes.any { prefix ->
                val p = prefix.filter { it.isDigit() }
                p.isNotEmpty() && normalizedPlmnDigits.startsWith(p)
            }

        // S1 + F1 + A15 + B3 + N2: IMSI Catcher scoring (DB terms gated by BtsCoverage)
        val otherSameOp4g5g = otherSim != null && otherSim.isServing &&
            otherSim.plmn.isNotBlank() && sim.plmn.isNotBlank() &&
            otherSim.plmn == sim.plmn &&
            (otherSim.networkGen.contains("4G") || otherSim.networkGen.contains("5G"))
        val imsiScore = (if (is2g) 1 else 0) +
            (if (is3gInCzOrNo3g) 2 else 0) +
            (if (sim.btsMatch == null && effUnknownInDenseDb) 2 else 0) +
            (if (isIsolated) 1 else 0) +
            (if (effTacNotInDbNear5km) 1 else 0) +
            (if (is2g && otherSameOp4g5g) 1 else 0) +
            (if (learnedUnknown) 1 else 0) +
            (if (learnedConflict) 2 else 0) +
            (if (dbMismatch && isRecentExactBts) 1 else 0)

        // Check A: TA vs BTS Distance (ΔTA) — N2: NOT_EVALUATED when no BTS DB entry / coverage NONE
        val taSeverity = when {
            taDist == null || btsDist == null || (btsCoverage == BtsCoverage.NONE && !isTaLearned) -> ThreatSeverity.NOT_EVALUATED
            !isTaLearned && isExactBtsPin && taVsBtsDelta != null && abs(taVsBtsDelta) > (3500.0 * profThresh.taThreshMult) && btsDist < 30_000.0 -> ThreatSeverity.CRITICAL
            taAnomaly -> ThreatSeverity.WARNING
            else -> ThreatSeverity.OK
        }
        val srcNoteCs = if (isExactBtsPin) "přesný stožár ($coordSource)" else "hrubý centroid (${coordSource.ifBlank { "DB" }})"
        val srcNoteEn = if (isExactBtsPin) "exact mast ($coordSource)" else "coarse centroid (${coordSource.ifBlank { "DB" }})"
        outChecks.add(
            SecurityCheckResult(
                id = "${simTag}_ta_vs_bts",
                category = ThreatCategory.CELLULAR_SPOOFING,
                severity = taSeverity,
                titleCs = "$simTitlePrefix: Timing Advance vs. poloha BTS",
                titleEn = "$simTitlePrefix: Timing Advance vs. BTS Location",
                summaryCs = when (taSeverity) {
                    ThreatSeverity.CRITICAL ->
                        "Rozdíl mezi TA (${taDist?.toInt()} m) a přesnou polohou vysílače (${btsDist?.toInt()} m, $coordSource) činí ${taVsBtsDelta?.toInt()} m! Podezření na podvrženou BTS nebo posun GNSS."
                    ThreatSeverity.WARNING ->
                        if (isExactBtsPin) {
                            "Rozdíl mezi odhadem z TA (${taDist?.toInt()} m) a polohou vysílače (${btsDist?.toInt()} m) činí ${taVsBtsDelta?.toInt()} m! Podezření na opakovač, podvrženou BTS nebo nepřesné GPS v DB."
                        } else {
                            "Velký rozdíl TA (${taDist?.toInt()} m) vs. poloha BTS (${btsDist?.toInt()} m, Δ ${taVsBtsDelta?.toInt()} m) i přes rezervu pro $srcNoteCs. Zpřesněte souřadnice stožáru v DB BTS."
                        }
                    ThreatSeverity.NOT_EVALUATED ->
                        "Nelze vyhodnotit — chybí TA modemu nebo poloha BTS v DB."
                    else ->
                        if (isExactBtsPin) {
                            "Časové předstižení TA souhlasí se vzdáleností k přesnému stožáru ($coordSource)."
                        } else {
                            "TA je v toleranci pro $srcNoteCs (přesnější ověření vyžaduje RÚIAN / OSM / ruční GPS stožáru)."
                        }
                },
                summaryEn = when (taSeverity) {
                    ThreatSeverity.CRITICAL ->
                        "TA range (${taDist?.toInt()} m) differs from exact BTS distance (${btsDist?.toInt()} m, $coordSource) by ${taVsBtsDelta?.toInt()} m! Possible rogue BTS or GNSS offset."
                    ThreatSeverity.WARNING ->
                        "TA range (${taDist?.toInt()} m) differs from BTS (${btsDist?.toInt()} m, $srcNoteEn) by ${taVsBtsDelta?.toInt()} m. Verify BTS coordinates in DB."
                    ThreatSeverity.NOT_EVALUATED ->
                        "Not evaluated — missing modem TA or BTS GPS coordinates in DB."
                    else ->
                        "Timing Advance distance aligns with $srcNoteEn."
                },
                measuredValue = "TA: ${taDist?.let { "${it.toInt()} m" } ?: "—"} • BTS: ${btsDist?.let { "${it.toInt()} m" } ?: "—"} (${coordSource.ifBlank { "—" }})",
                expectedRange = if (isExactBtsPin) "|ΔTA| ≤ 1500 m ($coordSource)" else "|ΔTA| ≤ 4500 m (centroid)",
                scoreImpact = when (taSeverity) {
                    ThreatSeverity.CRITICAL -> 65
                    ThreatSeverity.WARNING -> if (isExactBtsPin) 35 else 25
                    else -> 0
                }
            )
        )

        // Check B: RSRP vs TA Power-Distance Physics (S3; not applicable to 2G RSSI / 3G RSCP)
        val pwrSeverity = when {
            is2g || is3g || sim.rsrp == null || taDist == null -> ThreatSeverity.NOT_EVALUATED
            powerVsTaAnomalyType == "IMPOSSIBLE_STRONG_FAR_TA" -> ThreatSeverity.CRITICAL
            powerVsTaAnomalyType == "OVERPOWER_NEAR_BTS" ||
                powerVsTaAnomalyType == "SEVERE_PATH_ATTENUATION" -> ThreatSeverity.WARNING
            powerVsTaAnomalyType == "EMPIRICAL_HIGH_RSRP" ||
                powerVsTaAnomalyType == "FSPL_TRANSIENT_EXCESS" -> ThreatSeverity.INFO
            else -> ThreatSeverity.OK
        }
        outChecks.add(
            SecurityCheckResult(
                id = "${simTag}_power_vs_ta",
                category = ThreatCategory.CELLULAR_SPOOFING,
                severity = pwrSeverity,
                titleCs = "$simTitlePrefix: Poměr výkonu RSRP a vzdálenosti TA",
                titleEn = "$simTitlePrefix: RSRP Power vs. TA Distance Physics",
                summaryCs = when (powerVsTaAnomalyType) {
                    "IMPOSSIBLE_STRONG_FAR_TA" -> "Fyzikálně nemožný výkon (${sim.rsrp} dBm > strop ${taFsplMaxDbm?.toInt()} + 10 dB po ≥ 5 s) při TA=${sim.timingAdvance}!"
                    "OVERPOWER_NEAR_BTS" -> "Extrémně silný blízký signál (${sim.rsrp} dBm při TA=${sim.timingAdvance}) bez sousedů / se špatným SINR."
                    "SEVERE_PATH_ATTENUATION" -> "Navzdory malému TA=${sim.timingAdvance} (~${taDist?.toInt()} m) je výkon velmi slabý (${sim.rsrp} dBm) – silné stínění nebo rušení."
                    "FSPL_TRANSIENT_EXCESS" -> "Krátkodobé překročení stropu FSPL pro TA (${sim.rsrp} dBm vs. max ${taFsplMaxDbm?.toInt()} dBm) — sleduji stabilitu."
                    "EMPIRICAL_HIGH_RSRP" -> "RSRP (${sim.rsrp} dBm) je vyšší než městský empirický model (${expectedRsrp} dBm), ale v mezích fyzikálního FSPL stropu (${taFsplMaxDbm?.toInt()} dBm)."
                    else -> if (pwrSeverity == ThreatSeverity.NOT_EVALUATED) {
                        "Nelze vyhodnotit — chybí TA nebo RSRP modemu."
                    } else {
                        "Naměřený RSRP (${sim.rsrp} dBm) odpovídá fyzikálním limitům pro TA=${sim.timingAdvance} (FSPL max ${taFsplMaxDbm?.toInt() ?: "—"} dBm)."
                    }
                },
                summaryEn = when (powerVsTaAnomalyType) {
                    "IMPOSSIBLE_STRONG_FAR_TA" -> "Physically impossible RSRP (${sim.rsrp} dBm > ${taFsplMaxDbm?.toInt()} + 10 dB sustained ≥ 5s) at TA=${sim.timingAdvance}!"
                    "OVERPOWER_NEAR_BTS" -> "Overpowering near-field signal (${sim.rsrp} dBm at TA=${sim.timingAdvance}) with missing neighbors / low SINR."
                    "SEVERE_PATH_ATTENUATION" -> "Severely attenuated RSRP (${sim.rsrp} dBm) despite small TA=${sim.timingAdvance} (~${taDist?.toInt()} m)."
                    "FSPL_TRANSIENT_EXCESS" -> "Transient FSPL TA ceiling overshoot (${sim.rsrp} dBm vs. ${taFsplMaxDbm?.toInt()} dBm) — awaiting stability."
                    "EMPIRICAL_HIGH_RSRP" -> "RSRP (${sim.rsrp} dBm) exceeds empirical macro model (${expectedRsrp} dBm) but remains within physical FSPL limit (${taFsplMaxDbm?.toInt()} dBm)."
                    else -> if (pwrSeverity == ThreatSeverity.NOT_EVALUATED) {
                        "Not evaluated — missing modem TA or RSRP."
                    } else {
                        "Measured RSRP (${sim.rsrp} dBm) matches physical FSPL bounds for TA=${sim.timingAdvance} (max ${taFsplMaxDbm?.toInt() ?: "—"} dBm)."
                    }
                },
                measuredValue = if (pwrSeverity == ThreatSeverity.NOT_EVALUATED) "—" else "${sim.rsrp} dBm (FSPL max ${taFsplMaxDbm?.toInt() ?: "—"} dBm, Δemp=${residualDb?.let { "${if (it >= 0) "+" else ""}$it" } ?: "—"} dB)",
                expectedRange = "RSRP ≤ FSPL_max + 10 dB",
                scoreImpact = when (pwrSeverity) {
                    ThreatSeverity.CRITICAL -> 65
                    ThreatSeverity.WARNING -> 35
                    else -> 0
                }
            )
        )

        // Check C: RF Wideband Jamming (Bandwidth-aware RSSI - RSRP Gap & SINR, S14)
        val lowSinrOnly = (sim.rsrp ?: -140) > -90 && (sim.sinr ?: 10f) < -3f
        val rfJamSeverity = when {
            rssiGapDb == null && sim.sinr == null -> ThreatSeverity.NOT_EVALUATED
            widebandJamming -> ThreatSeverity.CRITICAL
            (rssiGapDb != null && rssiGapDb > expGapDb + 6.0) || lowSinrOnly -> ThreatSeverity.WARNING
            else -> ThreatSeverity.OK
        }
        outChecks.add(
            SecurityCheckResult(
                id = "${simTag}_rf_jamming",
                category = ThreatCategory.CELLULAR_JAMMING,
                severity = rfJamSeverity,
                titleCs = "$simTitlePrefix: Rušení RF pásma (RSSI−RSRP & SINR)",
                titleEn = "$simTitlePrefix: RF Band Jamming (RSSI−RSRP & SINR)",
                summaryCs = when (rfJamSeverity) {
                    ThreatSeverity.CRITICAL -> "Detekováno silné rušení po ≥ 5 s! RSSI−RSRP=${rssiGapDb ?: "—"} dB (> ${String.format(Locale.US, "%.1f", expGapDb + 9)} dB), SINR=${sim.sinr?.let { String.format(Locale.US, "%.1f", it) } ?: "—"} dB."
                    ThreatSeverity.WARNING -> "Zvýšený šum/rušení v kanálu (RSSI−RSRP=${rssiGapDb ?: "—"} dB vs. oček. ${String.format(Locale.US, "%.1f", expGapDb)} dB, SINR=${sim.sinr?.let { String.format(Locale.US, "%.1f", it) } ?: "—"} dB)."
                    ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — modem neposkytl RSSI ani SINR."
                    else -> "Odstup šumu SINR i širokopásmový výkon RSSI jsou v normě pro danou šířku pásma."
                },
                summaryEn = when (rfJamSeverity) {
                    ThreatSeverity.CRITICAL -> "Severe wideband RF jamming sustained ≥ 5s! RSSI−RSRP=${rssiGapDb ?: "—"} dB, SINR=${sim.sinr?.let { String.format(Locale.US, "%.1f", it) } ?: "—"} dB."
                    ThreatSeverity.WARNING -> "Elevated channel noise/interference (RSSI−RSRP=${rssiGapDb ?: "—"} dB vs exp. ${String.format(Locale.US, "%.1f", expGapDb)} dB, SINR=${sim.sinr?.let { String.format(Locale.US, "%.1f", it) } ?: "—"} dB)."
                    ThreatSeverity.NOT_EVALUATED -> "Not evaluated — modem did not report RSSI or SINR."
                    else -> "Channel SINR and wideband RSSI noise floor are nominal."
                },
                measuredValue = if (rfJamSeverity == ThreatSeverity.NOT_EVALUATED) "—" else buildString {
                    append("SINR: ${sim.sinr?.let { String.format(Locale.US, "%.1f dB", it) } ?: "—"}")
                    if (rssiGapDb != null) append(" • Δ(RSSI-RSRP): ${rssiGapDb} dB (exp ${String.format(Locale.US, "%.1f", expGapDb)} dB)")
                },
                expectedRange = "SINR ≥ -3 dB, Δ ≤ ${String.format(Locale.US, "%.0f", expGapDb + 6)} dB",
                scoreImpact = when (rfJamSeverity) {
                    ThreatSeverity.CRITICAL -> 70
                    ThreatSeverity.WARNING -> 30
                    else -> 0
                }
            )
        )

        // Check D: IMSI Catcher Score-based Evaluation (S1, A15, A16)
        val catcherSeverity = when {
            imsiScore >= 4 -> ThreatSeverity.CRITICAL
            imsiScore >= 2 || tacChanges2Min >= 3 || pingLossWithStrongRf -> ThreatSeverity.WARNING
            imsiScore == 1 || isIsolated || dbMismatch -> ThreatSeverity.INFO
            else -> ThreatSeverity.OK
        }
        outChecks.add(
            SecurityCheckResult(
                id = "${simTag}_imsi_catcher",
                category = ThreatCategory.CELLULAR_SPOOFING,
                severity = catcherSeverity,
                titleCs = "$simTitlePrefix: IMSI Catcher, 2G Downgrade & DB shoda",
                titleEn = "$simTitlePrefix: IMSI Catcher, 2G Downgrade & DB Match",
                summaryCs = when (catcherSeverity) {
                    ThreatSeverity.CRITICAL -> "KRITICKÉ (skóre $imsiScore b.): ${if (is2g) "2G GSM + " else ""}${if (is3gInCzOrNo3g) "3G v ČR není provozována + " else ""}${if (sim.btsMatch == null && unknownInDenseDb) "neznámé CI v husté DB + " else ""}${if (isIsolated) "0 sousedů + " else ""}${if (tacNotInDbNear5km) "neznámý TAC + " else ""}vysoké riziko aktivního IMSI Catcheru!"
                    ThreatSeverity.WARNING -> when {
                        tacChanges2Min >= 3 -> "Rychlé přepínání směrovací oblasti TAC (${tacChanges2Min}× za 2 min) – vynucování IMSI registrace."
                        pingLossWithStrongRf -> "Silný RF signál (${strongRfDbm ?: "—"} dBm), ale 100% ztráta paketů – možný pasivní IMSI Catcher!"
                        else -> "Podezření na falešnou BTS (IMSI Catcher skóre $imsiScore b.: ${if (is2g) "2G, " else ""}${if (is3gInCzOrNo3g) "3G v ČR není provozována, " else ""}${if (sim.btsMatch == null && unknownInDenseDb) "neznámé CI v husté DB, " else ""}${if (isIsolated) "0 sousedů, " else ""}${if (dbMismatch) "nesoulad DB" else ""})."
                    }
                    ThreatSeverity.INFO -> when {
                        is2g -> "Připojení k 2G GSM známé buňky (skóre $imsiScore b.) — sleduji další příznaky."
                        dbMismatch -> "Nesoulad živé buňky (PCI ${sim.pci}, TAC ${sim.tac}) se starší/komunitní DB BTS — pravděpodobně neaktuální databáze."
                        else -> "Obslužná buňka bez sousedů (skóre $imsiScore b.) — pravděpodobně cache modemu nebo okraj pokrytí."
                    }
                    else -> "Autentická LTE/5G síť se sousedními buňkami a konzistentním TAC/PCI."
                },
                summaryEn = when (catcherSeverity) {
                    ThreatSeverity.CRITICAL -> "CRITICAL (score $imsiScore): high IMSI Catcher probability (${if (is2g) "2G GSM, " else ""}${if (is3gInCzOrNo3g) "3G is shut down in CZ, " else ""}${if (sim.btsMatch == null && unknownInDenseDb) "unknown CI in dense DB, " else ""}${if (isIsolated) "0 neighbors" else ""})!"
                    ThreatSeverity.WARNING -> when {
                        tacChanges2Min >= 3 -> "Rapid TAC oscillation (${tacChanges2Min}× in 2 min) – typical IMSI probing signature."
                        pingLossWithStrongRf -> "Strong RF (${strongRfDbm ?: "—"} dBm) with 100% packet loss – possible passive Stingray!"
                        else -> "Elevated IMSI Catcher score ($imsiScore pts${if (is3gInCzOrNo3g) ": 3G is shut down in CZ" else ""})."
                    }
                    ThreatSeverity.INFO -> when {
                        is2g -> "2G GSM on known DB cell (score $imsiScore) — monitoring additional indicators."
                        dbMismatch -> "Live cell PCI (${sim.pci}) or TAC (${sim.tac}) differs from community BTS DB (likely outdated DB record)."
                        else -> "Serving cell reports zero neighbors (score $imsiScore) — likely modem cache or edge coverage."
                    }
                    else -> "Authentic LTE/5G cell with valid neighbors and consistent PCI/TAC."
                },
                measuredValue = buildString {
                    append("${sim.networkGen} • Skóre:$imsiScore • Sousedé:$effectiveNeighborCount • TAC Δ:$tacChanges2Min")
                    if (!pingEvaluated) append(" • Ping: vypnut (NEHODNOCENO)")
                },
                expectedRange = "Skóre 0–1, 4G/5G, Shoda DB",
                    scoreImpact = when (catcherSeverity) {
                        ThreatSeverity.CRITICAL -> 85
                        ThreatSeverity.WARNING -> 45
                        else -> 0
                    }
                )
            )

        // Check D2: Self-Learned Cell Map Anomaly (F1 / A6)
        val hasValidCellIdentity = sim.ci.isNotBlank() && sim.ci != "N/A"
        val hasOtherCellAnomaly = is2g || tacChanges2Min >= 3 || taAnomaly ||
            pwrSeverity.rank() >= ThreatSeverity.WARNING.rank() ||
            taSeverity.rank() >= ThreatSeverity.WARNING.rank() ||
            (sim.btsMatch == null && unknownInDenseDb) ||
            tacNotInDbNear5km ||
            stationaryTaDrop ||
            pingLossWithStrongRf
        val learnedCellSeverity = when {
            !sim.isServing || !hasValidCellIdentity -> ThreatSeverity.NOT_EVALUATED
            learnedConflict && hasOtherCellAnomaly -> ThreatSeverity.CRITICAL
            learnedConflict || learnedUnknown -> ThreatSeverity.WARNING
            else -> ThreatSeverity.OK
        }
        outChecks.add(
            SecurityCheckResult(
                id = "${simTag}_unknown_cell",
                category = ThreatCategory.CELLULAR_SPOOFING,
                severity = learnedCellSeverity,
                titleCs = "$simTitlePrefix: Naučená mapa buněk (Lokální historie)",
                titleEn = "$simTitlePrefix: Learned Cell Map (Local History)",
                summaryCs = when (learnedCellSeverity) {
                    ThreatSeverity.CRITICAL -> "KRITICKÉ: Cell ID ${sim.ci} bylo v naučené mapě pozorováno s odlišným PCI/TAC/ARFCN a vykazuje další RF anomálii!"
                    ThreatSeverity.WARNING -> if (learnedConflict) {
                        "Cell ID ${sim.ci} bylo dříve pozorováno s odlišným PCI/TAC/ARFCN — může jít o přeplánování sítě operátorem."
                    } else {
                        "Buňka (CI ${sim.ci}, PCI ${sim.pci}, ARFCN ${sim.earfcnOrArfcn}) nebyla v tomto geohash gridu ani 8 sousedních nikdy pozorována (při dostatečné historii oblasti)."
                    }
                    ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — chybí platná identita buňky."
                    else -> "Buňka odpovídá historicky naučené mapě této lokality."
                },
                summaryEn = when (learnedCellSeverity) {
                    ThreatSeverity.CRITICAL -> "CRITICAL: Cell ID ${sim.ci} conflicts with learned PCI/TAC/ARFCN alongside another cellular anomaly!"
                    ThreatSeverity.WARNING -> if (learnedConflict) {
                        "Cell ID ${sim.ci} was previously observed with a different PCI/TAC/ARFCN (possible carrier retuning)."
                    } else {
                        "Cell (CI ${sim.ci}, PCI ${sim.pci}, ARFCN ${sim.earfcnOrArfcn}) never observed in this geohash or its 8 neighbors despite historical area coverage."
                    }
                    ThreatSeverity.NOT_EVALUATED -> "Not evaluated — missing cell identity."
                    else -> "Cell matches learned regional history."
                },
                measuredValue = if (!hasValidCellIdentity) "—" else "CI:${sim.ci} PCI:${sim.pci} TAC:${sim.tac}",
                expectedRange = "Shoda s naučenou mapou",
                scoreImpact = when (learnedCellSeverity) {
                    ThreatSeverity.CRITICAL -> 75
                    ThreatSeverity.WARNING -> 40
                    else -> 0
                }
            )
        )

        // Check E: FSPL Free-Space Ceiling (S4: CRITICAL only for exact LTE/NR pins; B1: 2G uses 60-FSPL for RSSI and max INFO)
        val fsplDb = sim.btsMatch?.fsplDb
        val fsplMaxExpectedDbm = fsplDb?.let {
            if (is2g) (60.0 - it).toInt().coerceIn(-125, -20)
            else (40.0 - it).toInt().coerceIn(-125, -40)
        }
        val fsplMeasuredDbm = when {
            is2g -> gsmSignalDbm
            is3g -> umtsSignalDbm
            else -> sim.rsrp
        }
        val fsplExcessDb = if (fsplMeasuredDbm != null && fsplMaxExpectedDbm != null) fsplMeasuredDbm - fsplMaxExpectedDbm else null
        val fsplViolation = fsplExcessDb != null && fsplExcessDb > 12
        val isExactFsplMatch = isExactBtsPin && matchType in setOf("CI", "MOCN", "PCI+TAC")
        val criticalFsplViolation = !is2g && !is3g && fsplViolation && isExactFsplMatch
        val infoFsplViolation = fsplViolation && (!isExactFsplMatch || is2g || is3g)

        val normalizedPlmn = sim.plmn.filter { it.isDigit() }
        val testPlmn = normalizedPlmn == "00101" || normalizedPlmn == "001001" || normalizedPlmn.startsWith("999")
        val testTac = sim.tac in setOf("0", "1", "65534", "65535")
        val testEnb = sim.enbOrGnbId in setOf("0", "1")
        val isLte = sim.networkGen.contains("4G", ignoreCase = true) || sim.networkGen.contains("LTE", ignoreCase = true)
        val narrowBw = isLte && (sim.channelBandwidthKhz == 1400 || sim.channelBandwidthKhz == 3000)
        val cqiPoorStrongRf = sim.cqi != null && sim.cqi in 1..3 && (sim.rsrp ?: -140) > -85 &&
            ((sim.rsrq ?: 0) < -15 || pingLossOnData)

        val suspiciousIssue: String? = when {
            testPlmn -> "TEST_PLMN(${sim.plmn})"
            testTac -> "TEST_TAC(${sim.tac})"
            testEnb -> "TEST_ENB(${sim.enbOrGnbId})"
            narrowBw -> "NARROW_BW(${sim.channelBandwidthKhz}kHz)"
            else -> null
        }

        val fsplCqiSeverity = when {
            testPlmn || testTac || testEnb || criticalFsplViolation -> ThreatSeverity.CRITICAL
            narrowBw || cqiPoorStrongRf -> ThreatSeverity.WARNING
            infoFsplViolation -> ThreatSeverity.INFO
            else -> ThreatSeverity.OK
        }
        outChecks.add(
            SecurityCheckResult(
                id = "${simTag}_fspl_and_cqi",
                category = ThreatCategory.CELLULAR_SPOOFING,
                severity = fsplCqiSeverity,
                titleCs = "$simTitlePrefix: Limit FSPL, CQI & Testovací ID",
                titleEn = "$simTitlePrefix: FSPL Ceiling, CQI & Test IDs",
                summaryCs = when {
                    testPlmn || testTac || testEnb -> "KRITICKÉ: Síť vysílá testovací/rezervovaný identifikátor ($suspiciousIssue) – typické pro SDR / laboratorní IMSI Catcher!"
                    criticalFsplViolation -> "Přijatý výkon RSRP (${fsplMeasuredDbm} dBm) převyšuje FSPL limit přesného stožáru (${fsplMaxExpectedDbm} dBm o +${fsplExcessDb} dB)!"
                    narrowBw -> "Neobvykle úzký LTE kanál (${sim.channelBandwidthKhz?.div(1000.0)} MHz) – typické pro levné SDR IMSI Catchery!"
                    cqiPoorStrongRf -> "Silný RSRP (${sim.rsrp} dBm), ale kriticky nízké CQI=${sim.cqi} a vysoká ztrátovost – rušení nebo falešná buňka bez datového uplinku."
                    infoFsplViolation -> "Překročení FSPL (${fsplMeasuredDbm} dBm vs ${fsplMaxExpectedDbm} dBm) u ${if (is2g) "2G RSSI" else if (is3g) "3G RSCP" else "hrubého záznamu DB ($coordSource/$matchType)"} — vyžaduje přesnější polohu stožáru."
                    else -> "Výkon v mezích FSPL, platné síťové ID (PLMN/TAC/eNB), standardní šířka kanálu i CQI."
                },
                summaryEn = when {
                    testPlmn || testTac || testEnb -> "CRITICAL: Serving cell broadcasts reserved/test identifier ($suspiciousIssue) – SDR Stingray indicator!"
                    criticalFsplViolation -> "Measured RSRP (${fsplMeasuredDbm} dBm) exceeds exact-mast FSPL ceiling (${fsplMaxExpectedDbm} dBm by +${fsplExcessDb} dB)!"
                    narrowBw -> "Abnormally narrow LTE channel (${sim.channelBandwidthKhz?.div(1000.0)} MHz) – common signature of low-cost SDR catchers!"
                    cqiPoorStrongRf -> "Strong RSRP (${sim.rsrp} dBm) paired with poor CQI=${sim.cqi} and link loss – co-channel interference or fake base station."
                    infoFsplViolation -> "FSPL excess (${fsplMeasuredDbm} dBm vs ${fsplMaxExpectedDbm} dBm) on ${if (is2g) "2G RSSI" else if (is3g) "3G RSCP" else "coarse DB match ($coordSource/$matchType)"} — needs exact mast pin."
                    else -> "Within FSPL limit, valid PLMN/TAC/eNB IDs, standard channel bandwidth, and nominal CQI."
                },
                measuredValue = buildString {
                    append(fsplMaxExpectedDbm?.let { "FSPLmax:${it}dBm(Δ${fsplExcessDb?.let { d -> "${if (d >= 0) "+" else ""}$d" } ?: "—"})" } ?: "FSPL:—")
                    append(" • BW:${sim.channelBandwidthKhz?.let { "${it / 1000.0}M" } ?: "—"}")
                    append(" • CQI:${sim.cqi ?: "—"}")
                    if (suspiciousIssue != null) append(" • $suspiciousIssue")
                },
                expectedRange = "ΔFSPL ≤ +12 dB, valid ID/BW",
                scoreImpact = when {
                    testPlmn || testTac || testEnb -> 75
                    criticalFsplViolation -> 65
                    narrowBw || cqiPoorStrongRf -> 35
                    else -> 0
                }
            )
        )

        // Check F: Stationary IMU vs Sudden Timing Advance Drop
        val taDropSeverity = when {
            sim.timingAdvance == null && !stationaryTaDrop -> ThreatSeverity.NOT_EVALUATED
            stationaryTaDrop && (sim.timingAdvance ?: 99) <= 1 && isIsolated -> ThreatSeverity.CRITICAL
            stationaryTaDrop -> ThreatSeverity.WARNING
            else -> ThreatSeverity.OK
        }
        outChecks.add(
            SecurityCheckResult(
                id = "${simTag}_imu_ta_drop",
                category = ThreatCategory.CELLULAR_SPOOFING,
                severity = taDropSeverity,
                titleCs = "$simTitlePrefix: Skokový pokles TA v klidu (IMU)",
                titleEn = "$simTitlePrefix: Stationary IMU TA Drop",
                summaryCs = when (taDropSeverity) {
                    ThreatSeverity.CRITICAL -> "KRITICKÉ: Telefon leží v klidu (IMU), přesto TA náhle spadlo k nule na izolované buňce (${stationaryTaDropDetail ?: "TA=${sim.timingAdvance}"}) – přiblížení IMSI Catcheru!"
                    ThreatSeverity.WARNING -> "Zařízení je dle IMU nehybné, přesto došlo ke skokovému poklesu Timing Advance (${stationaryTaDropDetail ?: "TA=${sim.timingAdvance}"})."
                    ThreatSeverity.NOT_EVALUATED -> "Nelze vyhodnotit — modem nehlásí hodnotu TA."
                    else -> "Timing Advance je během klidového stavu stabilní bez podezřelých poklesů."
                },
                summaryEn = when (taDropSeverity) {
                    ThreatSeverity.CRITICAL -> "CRITICAL: Device is IMU-stationary yet TA abruptly collapsed toward zero on an isolated cell (${stationaryTaDropDetail ?: "TA=${sim.timingAdvance}"})!"
                    ThreatSeverity.WARNING -> "Abrupt Timing Advance drop while IMU reports stationary device (${stationaryTaDropDetail ?: "TA=${sim.timingAdvance}"})."
                    ThreatSeverity.NOT_EVALUATED -> "Not evaluated — modem did not report Timing Advance."
                    else -> "Timing Advance remains stable while stationary."
                },
                measuredValue = stationaryTaDropDetail ?: if (taDropSeverity == ThreatSeverity.NOT_EVALUATED) "—" else "TA = ${sim.timingAdvance ?: "—"} (stabilní)",
                expectedRange = "Bez skoku TA v klidu",
                scoreImpact = when (taDropSeverity) {
                    ThreatSeverity.CRITICAL -> 55
                    ThreatSeverity.WARNING -> 35
                    else -> 0
                }
            )
        )

        return SimRfSecurityMetrics(
            slotIndex = sim.slotIndex,
            operatorName = sim.operatorAlpha,
            isServing = sim.isServing,
            networkGen = sim.networkGen,
            timingAdvance = sim.timingAdvance,
            taDistanceM = taDist,
            btsDistanceM = btsDist,
            taVsBtsDeltaM = taVsBtsDelta,
            taAnomaly = taAnomaly,
            measuredRsrpDbm = sim.rsrp,
            expectedRsrpFromTaDbm = expectedRsrp,
            rsrpVsTaResidualDb = residualDb,
            powerVsTaAnomalyType = powerVsTaAnomalyType,
            rssiDbm = sim.rssi,
            rssiMinusRsrpGapDb = rssiGapDb,
            widebandJammingDetected = widebandJamming,
            sinrDb = sim.sinr,
            tacChangesCount = tacChanges2Min,
            is2gDowngrade = is2g,
            isIsolatedNoNeighbors = isIsolated,
            dbMismatch = dbMismatch,
            pingLossWithStrongRf = pingLossWithStrongRf,
            fsplMaxExpectedDbm = fsplMaxExpectedDbm,
            fsplExcessDb = fsplExcessDb,
            suspiciousCellOrBwIssue = suspiciousIssue,
            cqiPoorWithStrongRf = cqiPoorStrongRf,
            stationaryTaDrop = stationaryTaDrop,
            imsiCatcherScore = imsiScore,
            isExactBtsPin = isExactBtsPin,
            btsMatchType = matchType,
            unknownCellInDenseDb = sim.btsMatch == null && unknownInDenseDb,
            tacNotInDbNear5km = tacNotInDbNear5km
        )
    }

    private fun applySimulatedAttackIfActive(
        gnss: GnssState,
        cellular: CellularState,
        timeDiag: TimeSyncDiagnostics,
        ctx: SecurityContextSnapshot,
        attack: SimulatedAttackType
    ): SimulatedScenarioInput {
        return when (attack) {
            SimulatedAttackType.NONE -> SimulatedScenarioInput(gnss, cellular, timeDiag, ctx)
            SimulatedAttackType.GNSS_SPOOFING -> {
                val gpsSats = (1..8).map { idx ->
                    SatelliteInfo(
                        svid = idx,
                        constellationType = 1,
                        constellationName = "GPS",
                        cn0DbHz = 47.2f,
                        elevationDegrees = (15f + idx * 7f).coerceAtMost(80f),
                        azimuthDegrees = (idx * 42f) % 360f,
                        hasCarrierFrequency = true,
                        carrierFrequencyHz = 1575420000f,
                        bandLabel = "L1 (1575.42 MHz)",
                        usedInFix = true
                    )
                }
                val spoofGnss = gnss.copy(
                    hasFix = true,
                    satellites = gpsSats,
                    satellitesInView = gpsSats.size,
                    satellitesUsedInFix = gpsSats.size,
                    l1Count = gpsSats.size,
                    l5InViewCount = 0,
                    l5Count = 0,
                    adrValidCount = 0,
                    hasEverSeenDualFreq = true,
                    hasEverSeenMultiConstellation = true,
                    hasEverSeenValidAdr = true,
                    hasGnssClockData = true,
                    dopplerSpreadMps = 12.4f,
                    speedKmh = 64.0f,
                    jumpEventsCount = 2,
                    jumpsLast120s = 2,
                    nmeaVsLocationDistM = 420.0
                )
                val spoofCtx = ctx.copy(
                    cn0TakeoverJumpDb = 11.2f,
                    gyroTurnMismatchDetected = true,
                    gnssBearingDelta4sDeg = 52f,
                    gyroYawDelta4sDeg = 1.5f,
                    nmeaMismatchConsecutiveEpochs = 3,
                    l1OnlySustained10s = true,
                    constellationDropSustained10s = true,
                    adrMissingSustained15s = true
                )
                SimulatedScenarioInput(spoofGnss, cellular, timeDiag, spoofCtx)
            }
            SimulatedAttackType.GNSS_JAMMING -> {
                val jammedSats = gnss.satellites.map { it.copy(cn0DbHz = 16.5f) }
                val jamGnss = gnss.copy(
                    satellites = jammedSats,
                    agcInterferenceScore = 90f,
                    jammingAlert = true,
                    agcWarmedUp = true,
                    agcSamplesCount = 60,
                    avgAgcDb = (gnss.agcBaselineDb ?: -10.0) - 18.0,
                    agcBaselineDb = gnss.agcBaselineDb ?: -10.0
                )
                SimulatedScenarioInput(jamGnss, cellular, timeDiag, ctx)
            }
            SimulatedAttackType.IMSI_CATCHER_2G -> {
                val rogueSim1 = cellular.sim1.copy(
                    networkGen = "2G GSM",
                    band = "GSM 900",
                    tac = "1",
                    rsrp = null,
                    rssi = -51,
                    sinr = 2.0f,
                    cqi = 1,
                    neighbors = emptyList(),
                    timingAdvance = 0,
                    estimatedDistanceM = 0.0,
                    btsMatch = null
                )
                val rogueCtx = ctx.copy(
                    stationaryTaDropDetectedSim1 = true,
                    stationaryTaDropDetailSim1 = "TA 8 → 0 (PCI ${cellular.sim1.pci}→0)",
                    dnsServers = listOf("192.168.42.1"),
                    hasPrivateCellularDns = true,
                    dnsChangedWithinPlmn = true,
                    sim1UnknownInDenseDb = true,
                    sim1TacNotInDbNear5km = true
                )
                SimulatedScenarioInput(gnss, cellular.copy(sim1 = rogueSim1, pingPacketLoss = true), timeDiag, rogueCtx)
            }
            SimulatedAttackType.TA_POWER_SPOOF -> {
                val existingBts = cellular.sim1.btsMatch ?: BtsMatchInfo(
                    operatorPlmn = "23001",
                    operatorName = cellular.sim1.operatorAlpha,
                    cellId = 568853L,
                    enodebId = 2222L,
                    sectorId = 21,
                    dbPci = cellular.sim1.pci,
                    dbTac = 24656,
                    dbBand = "2600",
                    distanceMeters = 1500.0,
                    fsplDb = 104.0,
                    coordSource = "MANUAL",
                    matchType = "CI"
                )
                val spoofSim1 = cellular.sim1.copy(
                    timingAdvance = 36,
                    estimatedDistanceM = 2812.0,
                    rsrp = -45,
                    rsrq = -17,
                    rssi = -5,
                    sinr = -5.4f,
                    cqi = 2,
                    channelBandwidthKhz = 3000,
                    btsMatch = existingBts.copy(
                        fsplDb = existingBts.fsplDb ?: 104.0,
                        coordSource = existingBts.coordSource.ifBlank { "MANUAL" },
                        matchType = existingBts.matchType.ifBlank { "CI" }
                    )
                )
                val spoofTaCtx = ctx.copy(
                    sim1PowerVsTaFsplSustained5s = true,
                    sim1RfJamCriticalSustained5s = true
                )
                SimulatedScenarioInput(gnss, cellular.copy(sim1 = spoofSim1), timeDiag, spoofTaCtx)
            }
            SimulatedAttackType.TIME_DRIFT_ATTACK -> {
                val now = System.currentTimeMillis()
                val driftedTime = timeDiag.copy(
                    ntpTimeMs = now,
                    ntpServer = "demo.ntp.local",
                    ntpRttMs = 14L,
                    ntpStratum = 2,
                    gnssFixTimeMs = now - 6820L,
                    gnssHardwareUtcMs = now - 6820L,
                    systemTimeMs = now + 4500L
                )
                SimulatedScenarioInput(gnss, cellular, driftedTime, ctx)
            }
        }
    }

    internal fun resolveBtsRecordAgeMs(match: BtsMatchInfo?, nowMs: Long = System.currentTimeMillis()): Long? {
        if (match == null) return null
        val raw = match.updatedDate.trim()
        if (raw.isNotEmpty()) {
            val patterns = listOf("yyyy-MM-dd", "dd.MM.yyyy", "yyyy-MM", "yyyy/MM/dd")
            for (pattern in patterns) {
                try {
                    val sdf = java.text.SimpleDateFormat(pattern, Locale.US).apply {
                        isLenient = false
                        timeZone = java.util.TimeZone.getTimeZone("UTC")
                    }
                    val parsed = sdf.parse(raw)
                    if (parsed != null) {
                        return (nowMs - parsed.time).coerceAtLeast(0L)
                    }
                } catch (_: Exception) {
                }
            }
        }
        return match.importedAtMs.takeIf { it > 0L }?.let { (nowMs - it).coerceAtLeast(0L) }
    }
}
