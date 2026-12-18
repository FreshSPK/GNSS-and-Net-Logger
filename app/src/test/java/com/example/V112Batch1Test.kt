package com.example

import com.example.bts.BtsGeoUtils
import com.example.model.*
import com.example.security.SecurityAnalyzer
import com.example.security.SecurityContextSnapshot
import com.example.telemetry.GnssTelemetryEngine
import com.example.util.BandMapper
import org.junit.Assert.*
import org.junit.Test

class V112Batch1Test {

    private fun cleanGnss(
        agcWarmedUp: Boolean = false,
        agcSamplesCount: Int = 0,
        avgAgcDb: Double? = null,
        agcBaselineDb: Double? = null,
        avgAgcL5Db: Double? = null,
        agcL5BaselineDb: Double? = null,
        agcInterferenceScore: Float = 0f,
        jammingAlert: Boolean = false
    ): GnssState {
        val sats = listOf(
            SatelliteInfo(1, 1, "GPS", 41f, 70f, 30f, true, 1575420000f, "L1 (1575.42 MHz)", true),
            SatelliteInfo(2, 1, "GPS", 39f, 55f, 120f, true, 1176450000f, "L5 (1176.45 MHz)", true),
            SatelliteInfo(3, 6, "Galileo", 35f, 48f, 210f, true, 1176450000f, "E5a (1176.45 MHz)", true),
            SatelliteInfo(4, 6, "Galileo", 25f, 12f, 300f, true, 1575420000f, "E1 (1575.42 MHz)", true),
            SatelliteInfo(5, 3, "GLONASS", 27f, 15f, 60f, true, 1602000000f, "G1 (~1602 MHz)", true),
            SatelliteInfo(6, 5, "BeiDou", 37f, 60f, 170f, true, 1176450000f, "B2a (1176.45 MHz)", true)
        )
        return GnssState(
            hasFix = true,
            latitude = 49.2266,
            longitude = 16.5746,
            altitudeMsl = 285.0,
            satellitesInView = sats.size,
            satellitesUsedInFix = sats.size,
            satellites = sats,
            l1Count = 3,
            l5Count = 3,
            l5InViewCount = 3,
            hasEverSeenDualFreq = true,
            hasEverSeenMultiConstellation = true,
            dopplerSpreadMps = 320f,
            agcWarmedUp = agcWarmedUp,
            agcSamplesCount = agcSamplesCount,
            avgAgcDb = avgAgcDb,
            agcBaselineDb = agcBaselineDb,
            avgAgcL5Db = avgAgcL5Db,
            agcL5BaselineDb = agcL5BaselineDb,
            agcInterferenceScore = agcInterferenceScore,
            jammingAlert = jammingAlert
        )
    }

    // B1: GSM cell with RSSI -60 dBm 500 m from exact mast -> Check E must NOT be CRITICAL, Check B is NOT_EVALUATED
    @Test
    fun b1_gsmRssiMinus60At500mFromExactMastIsNotCritical() {
        val fspl900At500m = BtsGeoUtils.calculateFsplDb(935.0, 500.0)!!
        val gsmSim = SimCellInfo(
            slotIndex = 0,
            operatorAlpha = "T-Mobile CZ",
            networkGen = "2G GSM",
            isServing = true,
            isDataActive = true,
            plmn = "23001",
            tac = "24656",
            ci = "12345",
            earfcnOrArfcn = 60,
            band = "GSM 900",
            dlFreqMhz = 947.0,
            rsrp = null,
            rssi = -60,
            timingAdvance = 1,
            estimatedDistanceM = BandMapper.calculateGsmDistanceMeters(1),
            neighbors = listOf(CellNeighbor("GSM", 10, 60, "GSM 900", -82, 22)),
            btsMatch = BtsMatchInfo(
                operatorPlmn = "23001",
                operatorName = "T-Mobile CZ",
                cellId = 12345L,
                enodebId = 0L,
                sectorId = 0,
                dbPci = 0,
                dbTac = 24656,
                dbBand = "900",
                coordSource = "RUIAN",
                distanceMeters = 500.0,
                fsplDb = fspl900At500m,
                matchType = "CI"
            )
        )
        val res = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(),
            cellularInput = CellularState(sim1 = gsmSim),
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot()
        )
        val checkE = res.checks.first { it.id == "sim1_fspl_and_cqi" }
        assertNotEquals(ThreatSeverity.CRITICAL, checkE.severity)
        val checkB = res.checks.first { it.id == "sim1_power_vs_ta" }
        assertEquals(ThreatSeverity.NOT_EVALUATED, checkB.severity)
        // GSM Check A (ΔTA) should be evaluated (553.5 m vs 500 m -> OK)
        val checkA = res.checks.first { it.id == "sim1_ta_vs_bts" }
        assertEquals(ThreatSeverity.OK, checkA.severity)
        // Isolated threshold for 2G is RSSI > -70 dBm, so -75 dBm without neighbors must NOT trigger isIsolated
        val weakGsm = gsmSim.copy(rssi = -75, neighbors = emptyList())
        val resWeak = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(),
            cellularInput = CellularState(sim1 = weakGsm),
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot()
        )
        assertFalse(resWeak.sim1RfMetrics.isIsolatedNoNeighbors)
    }

    // B2: GSM ARFCN band & DL frequency mapping + TA step (553.5 m)
    @Test
    fun b2_gsmArfcnBandFreqAndTaDistance() {
        assertEquals("GSM 900", BandMapper.gsmArfcnToBand(60))
        assertEquals("GSM 900", BandMapper.gsmArfcnToBand(1000))
        assertEquals("DCS 1800", BandMapper.gsmArfcnToBand(700))

        assertEquals(947.0, BandMapper.gsmArfcnToDlFreqMhz(60)!!, 0.001)
        assertEquals(935.0 + 0.2 * (1000 - 1024), BandMapper.gsmArfcnToDlFreqMhz(1000)!!, 0.001)
        assertEquals(1842.8, BandMapper.gsmArfcnToDlFreqMhz(700)!!, 0.001)

        assertEquals(0.0, BandMapper.calculateGsmDistanceMeters(0)!!, 0.001)
        assertEquals(553.5 * 4, BandMapper.calculateGsmDistanceMeters(4)!!, 0.001)
        assertNull(BandMapper.calculateGsmDistanceMeters(64))
        assertNull(BandMapper.calculateGsmDistanceMeters(-1))
    }

    // B3: 3G in CZ adds +2 IMSI score and UMTS UARFCN maps B1/B8
    @Test
    fun b3_3gInCzAddsImsiScoreAndUmtsBandMapping() {
        assertEquals("B1 (2100 MHz)", BandMapper.umtsUarfcnToBand(10700))
        assertEquals("B8 (900 MHz)", BandMapper.umtsUarfcnToBand(3000))

        val umtsCz = SimCellInfo(
            slotIndex = 0,
            operatorAlpha = "T-Mobile CZ",
            networkGen = "3G UMTS",
            isServing = true,
            plmn = "23001",
            tac = "1234",
            ci = "98765",
            rsrp = null,
            rscp = -88,
            neighbors = listOf(CellNeighbor("UMTS", 10, 10700, "B1", -95, 7))
        )
        val czRes = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(),
            cellularInput = CellularState(sim1 = umtsCz),
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot(),
            no3gPlmnPrefixes = setOf("230")
        )
        assertEquals(2, czRes.sim1RfMetrics.imsiCatcherScore)
        val imsiCheck = czRes.checks.first { it.id == "sim1_imsi_catcher" }
        assertEquals(ThreatSeverity.WARNING, imsiCheck.severity)
        assertTrue(imsiCheck.summaryCs.contains("3G v ČR není provozována"))

        // Foreign PLMN (26201) should not be penalized when only "230" is configured
        val foreignRes = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(),
            cellularInput = CellularState(sim1 = umtsCz.copy(plmn = "26201")),
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot(),
            no3gPlmnPrefixes = setOf("230")
        )
        assertEquals(0, foreignRes.sim1RfMetrics.imsiCatcherScore)
    }

    // B4: 10 AGC samples with -15 dB drop -> NOT_EVALUATED; after 60 clean samples -> median baseline & CRITICAL on -15 dB drop
    @Test
    fun b4_agcWarmupMedianAndSlowRampGuard() {
        val warmupBuf = mutableListOf<Double>()
        var baseline: Double? = null

        // First 10 samples with -15 dB drop during warm-up -> not warmed up -> NOT_EVALUATED
        repeat(10) {
            val upd = GnssTelemetryEngine.updateBandAgcBaseline(
                liveDb = -25.0,
                currentBaseDb = baseline,
                warmupBuffer = warmupBuf,
                cleanSky = true
            )
            baseline = upd.baselineDb
        }
        assertNull(baseline)
        val warmState = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(
                agcWarmedUp = false,
                agcSamplesCount = warmupBuf.size,
                avgAgcDb = -25.0,
                agcBaselineDb = null,
                agcInterferenceScore = 75f,
                jammingAlert = false
            ),
            cellularInput = CellularState(),
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot()
        )
        assertEquals(ThreatSeverity.NOT_EVALUATED, warmState.checks.first { it.id == "gnss_agc_jam" }.severity)

        // Reset and feed 60 clean samples centered around -10.0 (with outliers to test median robustness)
        warmupBuf.clear()
        baseline = null
        for (i in 0 until 60) {
            val sample = if (i == 0) -30.0 else if (i == 1) 10.0 else -10.0
            val upd = GnssTelemetryEngine.updateBandAgcBaseline(
                liveDb = sample,
                currentBaseDb = baseline,
                warmupBuffer = warmupBuf,
                cleanSky = true
            )
            baseline = upd.baselineDb
        }
        assertNotNull(baseline)
        assertEquals(-10.0, baseline!!, 0.001)

        // Slow-ramping jammer: -14.0 dB (diff = 4.0 >= 3.0 dB) must NOT shift baseline
        val afterJammerSample = GnssTelemetryEngine.updateBandAgcBaseline(
            liveDb = -14.0,
            currentBaseDb = baseline,
            warmupBuffer = warmupBuf,
            cleanSky = true
        )
        assertEquals(-10.0, afterJammerSample.baselineDb!!, 0.001)

        // After warm-up, -15 dB drop -> CRITICAL and measuredValue includes L1 Δ / L5 Δ
        val critState = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(
                agcWarmedUp = true,
                agcSamplesCount = 60,
                avgAgcDb = -25.0,
                agcBaselineDb = -10.0,
                avgAgcL5Db = -20.0,
                agcL5BaselineDb = -12.0,
                agcInterferenceScore = 75f,
                jammingAlert = true
            ),
            cellularInput = CellularState(),
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot()
        )
        val agcCheck = critState.checks.first { it.id == "gnss_agc_jam" }
        assertEquals(ThreatSeverity.CRITICAL, agcCheck.severity)
        assertTrue(agcCheck.measuredValue.contains("L1 Δ"))
        assertTrue(agcCheck.measuredValue.contains("L5 Δ"))
    }
}
