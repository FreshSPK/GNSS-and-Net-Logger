package com.example

import android.location.GnssStatus
import com.example.analytics.SessionAnalytics
import com.example.bts.BtsGeoUtils
import com.example.bts.TaMultilateration
import com.example.data.db.LogSession
import com.example.data.db.TelemetryRecord
import com.example.export.Exporter
import com.example.export.UserManualPdfGenerator
import com.example.model.BtsCoverage
import com.example.model.CellularState
import com.example.model.GnssState
import com.example.model.SatelliteInfo
import com.example.model.SimCellInfo
import com.example.model.ThreatSeverity
import com.example.model.TimeSyncDiagnostics
import com.example.security.SecurityAnalyzer
import com.example.security.SecurityContextSnapshot
import com.example.security.SecurityInputSerializer
import com.example.security.SkyGeometryValidator
import com.example.telemetry.CellularTelemetryEngine
import com.example.telemetry.Iperf3Client
import com.example.telemetry.ThroughputEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
class V112FullTest {

    private fun baseSats(count: Int = 8, elev: Float = 45f, cn0: Float = 38f): List<SatelliteInfo> =
        (1..count).map { idx ->
            SatelliteInfo(
                svid = idx,
                constellationType = if (idx <= 5) GnssStatus.CONSTELLATION_GPS else GnssStatus.CONSTELLATION_GALILEO,
                constellationName = if (idx <= 5) "GPS" else "Galileo",
                cn0DbHz = cn0,
                elevationDegrees = elev,
                azimuthDegrees = (idx * 40f) % 360f,
                hasCarrierFrequency = true,
                carrierFrequencyHz = 1575.42e6f,
                bandLabel = "L1/E1",
                usedInFix = true
            )
        }

    private fun baseGnss(
        fullTracking: Boolean = true,
        agcWarmed: Boolean = true,
        avgAgc: Double? = 30.0,
        agcBase: Double? = 30.0,
        cn0Base: Float? = 33f,
        sats: List<SatelliteInfo> = baseSats()
    ): GnssState = GnssState(
        hasFix = true,
        latitude = 49.1951,
        longitude = 16.6068,
        altitudeMsl = 240.0,
        horizontalAccuracyM = 3.0f,
        satellitesInView = sats.size,
        satellitesUsedInFix = sats.size,
        uniqueSatellitesInView = sats.size,
        uniqueSatellitesUsedInFix = sats.size,
        satellites = sats,
        gnssHardwareUtcMs = 1_760_000_000_000L,
        hasGnssClockData = true,
        agcWarmedUp = agcWarmed,
        agcSamplesCount = if (agcWarmed) 65 else 10,
        avgAgcDb = avgAgc,
        agcBaselineDb = agcBase,
        fullTrackingEnabled = fullTracking,
        cn0BaselineDbHz = cn0Base
    )

    private fun baseSim(rsrp: Int? = -85, gen: String = "4G LTE"): SimCellInfo = SimCellInfo(
        slotIndex = 0,
        operatorAlpha = "T-Mobile CZ",
        networkGen = gen,
        isServing = true,
        isDataActive = true,
        plmn = "23001",
        tac = "24656",
        ci = "568853",
        pci = 21,
        earfcnOrArfcn = 1300,
        band = "Band 3 (1800)",
        dlFreqMhz = 1845.0,
        rsrp = rsrp,
        rsrq = -9,
        rssi = -60,
        sinr = 14f,
        timingAdvance = 4,
        estimatedDistanceM = 4 * 78.12
    )

    // B5: AGC drop + C/N0 jump => spoofing WARNING on gnss_agc_cn0_combo
    @Test
    fun testB5AgcCn0ComboDetectsSpoofer() {
        val state = SecurityAnalyzer.evaluate(
            gnssInput = baseGnss(avgAgc = 25.0, agcBase = 30.0, cn0Base = 32f, sats = baseSats(cn0 = 38f)),
            cellularInput = CellularState(sim1 = baseSim()),
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot(agcCn0SpoofSustained5s = true)
        )
        val check = state.checks.first { it.id == "gnss_agc_cn0_combo" }
        assertEquals(ThreatSeverity.WARNING, check.severity)
        assertEquals("SPOOF", state.gnssMetrics.agcCn0ComboState)
    }

    // B6: YUMA parsing & SkyGeometryValidator mismatch detection
    @Test
    fun testB6YumaParsingAndSkyGeometry() {
        val yuma = """
            ******** Week 2300 almanac for PRN-01 ********
            ID:                         01
            Health:                     000
            Eccentricity:               0.0040000000
            Time of Applicability(s):   405504.0000
            Orbital Inclination(rad):   0.9599310886
            Rate of Right Ascen(r/s):  -8.000000000E-09
            SQRT(A)  (m 1/2):           5153.650000
            Right Ascen at Week(rad):   0.5000000000
            Argument of Perigee(rad):   0.250000000
            Mean Anom(rad):             0.1000000000
            week:                       2300
        """.trimIndent()
        val entries = SkyGeometryValidator.parseYumaText(yuma)
        assertEquals(1, entries.size)
        assertEquals(1, entries[0].svid)

        // Compare reported elevation against computed - shifted by +40°
        val utcMs = 1_700_000_000_000L
        val gpsSec = (utcMs / 1000.0) - 315964800.0 + 18.0
        val week = kotlin.math.floor(gpsSec / 604800.0).toInt()
        val tow = gpsSec - week * 604800.0
        val azEl = SkyGeometryValidator.computeAzElDeg(entries[0], week, tow, 49.1951, 16.6068, 240.0)
        assertNotNull(azEl)
        val badSat = SatelliteInfo(
            svid = 1,
            constellationType = GnssStatus.CONSTELLATION_GPS,
            constellationName = "GPS",
            cn0DbHz = 36f,
            elevationDegrees = (azEl!!.second + 40.0).toFloat(),
            azimuthDegrees = azEl.first.toFloat(),
            hasCarrierFrequency = true,
            carrierFrequencyHz = 1575.42e6f,
            bandLabel = "L1",
            usedInFix = true
        )
        val res = SkyGeometryValidator.evaluate(
            satellites = listOf(badSat),
            latDeg = 49.1951,
            lonDeg = 16.6068,
            altM = 240.0,
            utcTimeMs = utcMs,
            entries = entries
        )
        assertTrue(res.evaluated)
        assertEquals(1, res.elevMismatchCount)
    }

    // B7: Full tracking disabled => gnss_adr_doppler_freeze NOT_EVALUATED
    @Test
    fun testB7FullTrackingDisabledGatesAdr() {
        val state = SecurityAnalyzer.evaluate(
            gnssInput = baseGnss(fullTracking = false),
            cellularInput = CellularState(sim1 = baseSim()),
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot(adrMissingSustained15s = true)
        )
        val check = state.checks.first { it.id == "gnss_adr_doppler_freeze" }
        assertEquals(ThreatSeverity.NOT_EVALUATED, check.severity)
        assertTrue(check.summaryEn.contains("Full Tracking"))
    }

    // B9: Ping host[:port] parsing & 10-attempt window threshold
    @Test
    fun testB9ParseHostPortAndLossSuppressionDuringThroughput() {
        assertEquals("8.8.8.8" to 53, CellularTelemetryEngine.parseHostPort("8.8.8.8"))
        assertEquals("1.1.1.1" to 443, CellularTelemetryEngine.parseHostPort("1.1.1.1:443"))
        assertEquals("example.com" to 8080, CellularTelemetryEngine.parseHostPort("example.com:8080"))
        assertEquals("8.8.8.8" to 53, CellularTelemetryEngine.parseHostPort("  "))

        val lossCell = CellularState(
            sim1 = baseSim(rsrp = -78).copy(
                neighbors = listOf(
                    com.example.model.CellNeighbor(
                        tech = "4G LTE",
                        pci = 42,
                        earfcn = 1300,
                        band = "B3",
                        rsrp = -92,
                        deltaFromServingDb = -14
                    )
                )
            ),
            pingPacketLoss = true,
            pingLossPct = 50f,
            pingSampleCount = 10
        )
        val duringTput = SecurityAnalyzer.evaluate(
            gnssInput = baseGnss(),
            cellularInput = lossCell,
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot(pingEvaluated = true, throughputTestActive = true)
        )
        assertEquals(ThreatSeverity.OK, duringTput.checks.first { it.id == "sim1_imsi_catcher" }.severity)

        val outsideTput = SecurityAnalyzer.evaluate(
            gnssInput = baseGnss(),
            cellularInput = lossCell,
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot(pingEvaluated = true, throughputTestActive = false)
        )
        assertEquals(ThreatSeverity.WARNING, outsideTput.checks.first { it.id == "sim1_imsi_catcher" }.severity)
    }

    // B11: Re-evaluation keeps neighborCountOverride without fabricating fake synthNeighbors
    @Test
    fun testB11SerializerReEvaluationUsesNeighborCountWithoutSynth() {
        val sim = baseSim(rsrp = -72)
        val cell = CellularState(sim1 = sim)
        val gnss = baseGnss()
        val timeDiag = TimeSyncDiagnostics()
        val ctx = SecurityContextSnapshot()
        val state = SecurityAnalyzer.evaluate(
            gnssInput = gnss,
            cellularInput = cell,
            timeDiagInput = timeDiag,
            ctx = ctx
        )
        val json = SecurityInputSerializer.serialize(
            gnss = gnss,
            cellular = cell,
            timeDiag = timeDiag,
            ctx = ctx,
            result = state
        )
        val dummyRecord = TelemetryRecord(
            id = 1, sessionId = 1, timestampMs = System.currentTimeMillis(), latitude = 49.2, longitude = 16.6,
            altitudeMsl = 240.0, altitudeWgs84 = 285.0, speedKmh = 0f, speedMs = 0f, bearingDeg = 0f,
            horizontalAccuracyM = 3f, verticalAccuracyM = 5f, satellitesInView = 8, satellitesUsedInFix = 8,
            pdop = 1.2f, hdop = 0.8f, vdop = 0.9f, dualFrequencyRatioPct = 50f, agcInterferenceScore = 0f,
            constellationBreakdown = "GPS:8",
            sim1Operator = "T-Mobile CZ", sim1NetworkGen = "4G LTE", sim1TacLac = "24656",
            sim1CellId = "568853", sim1EnbOrGnb = "2222", sim1SectorId = "21", sim1Pci = 21,
            sim1Arfcn = 1300, sim1Band = "Band 3 (1800)", sim1Rsrp = -72, sim1Rsrq = -9, sim1Rssi = -60,
            sim1Sinr = 14f, sim1SsRsrp = null, sim1SsRsrq = null, sim1SsSinr = null,
            sim1CsiRsrp = null, sim1CsiRsrq = null, sim1CsiSinr = null,
            sim1TimingAdvance = 4, sim1EstimatedDistanceM = 312.0,
            sim2Operator = "", sim2NetworkGen = "", sim2Band = "", sim2Rsrp = null, sim2Sinr = null,
            bestNeighborRsrp = null, neighborServingDeltaDb = null,
            pressureHpa = null, baroRelativeAltM = null, pingRttMs = null, pingPacketLoss = false,
            securityInputsJson = json
        )
        val (_, reEvalState) = SecurityInputSerializer.reEvaluateRecord(
            record = dummyRecord,
            profile = com.example.model.EnvironmentProfile.AUTO,
            disabledCheckIds = emptySet()
        )
        assertTrue(reEvalState.checks.isNotEmpty())
        assertTrue(json.contains("\"neigh\":0"))
    }

    // T2: TokenBucket determinism — 1000 kbps * 10s = 1,250,000 bytes (±5%)
    @Test
    fun testT2TokenBucketRateAccuracy() {
        val rateBytesPerSec = (1000.0 * 1000.0) / 8.0 // 125,000 B/s
        val bucket = ThroughputEngine.TokenBucket(rateBytesPerSec)
        var total = 0L
        var t = 0L
        bucket.refill(t)
        while (t < 10_000L) {
            t += 50L
            total += bucket.consumeAvailable(65_536.0, t)
        }
        val expected = 1_250_000.0
        val relErr = abs(total - expected) / expected
        assertTrue("Expected ~$expected bytes, got $total (err=$relErr)", relErr <= 0.05)
    }

    // T6: SessionAnalytics throughput SLA (% >= 90% target) & outages > 2s + Exporter columns
    @Test
    fun testT6ThroughputAnalyticsAndExport() {
        val session = LogSession(id = 1L, title = "Tput", startTimeMs = 1000L)
        fun rec(id: Long, ts: Long, dl: Float, target: Float, stall: Long? = null) = TelemetryRecord(
            id = id, sessionId = 1, timestampMs = ts, latitude = 49.2, longitude = 16.6,
            altitudeMsl = 240.0, altitudeWgs84 = 285.0, speedKmh = 30f, speedMs = 8.3f, bearingDeg = 90f,
            horizontalAccuracyM = 3f, verticalAccuracyM = 5f, satellitesInView = 10, satellitesUsedInFix = 8,
            pdop = 1.2f, hdop = 0.8f, vdop = 0.9f, dualFrequencyRatioPct = 50f, agcInterferenceScore = 0f,
            constellationBreakdown = "GPS:8",
            sim1Operator = "T-Mobile CZ", sim1NetworkGen = "4G LTE", sim1TacLac = "24656",
            sim1CellId = "568853", sim1EnbOrGnb = "2222", sim1SectorId = "21", sim1Pci = 21,
            sim1Arfcn = 1300, sim1Band = "Band 3 (1800)", sim1Rsrp = -85, sim1Rsrq = -9, sim1Rssi = -60,
            sim1Sinr = 14f, sim1SsRsrp = null, sim1SsRsrq = null, sim1SsSinr = null,
            sim1CsiRsrp = null, sim1CsiRsrq = null, sim1CsiSinr = null,
            sim1TimingAdvance = 4, sim1EstimatedDistanceM = 312.0,
            sim2Operator = "", sim2NetworkGen = "", sim2Band = "", sim2Rsrp = null, sim2Sinr = null,
            bestNeighborRsrp = null, neighborServingDeltaDb = null,
            pressureHpa = null, baroRelativeAltM = null, pingRttMs = null, pingPacketLoss = false,
            tputDlKbps = dl, tputTargetKbps = target, tputStallMs = stall, tputMode = "CBR_DL"
        )
        val records = listOf(
            rec(1, 1000L, 950f, 1000f),
            rec(2, 2000L, 920f, 1000f),
            rec(3, 3000L, 50f, 1000f, stall = 2500L),
            rec(4, 4000L, 980f, 1000f)
        )
        val summary = SessionAnalytics.computeSessionAnalytics(session, records)
        assertEquals(4, summary.tputSamplesCount)
        assertEquals(1, summary.tputOutagesGt2s)
        assertTrue((summary.tputPctAtTarget90 ?: 0f) in 70f..80f)

        val csv = Exporter.exportToCsv(session, records)
        assertTrue(csv.contains("tput_dl_kbps,tput_ul_kbps,tput_target_kbps"))
        assertTrue(csv.contains("CBR_DL"))
        val gpx = Exporter.exportToGpx(session, records)
        assertTrue(gpx.contains("<tput_dl_kbps>950.0</tput_dl_kbps>"))
        val geo = Exporter.exportToGeoJson(session, records)
        assertTrue(geo.contains("\"tputDlKbps\": 950.0"))
    }

    // T7: Iperf3Client helpers (cookie, UDP header round-trip, RFC 3550 jitter, loss)
    @Test
    fun testT7Iperf3ProtocolHelpers() {
        val cookie = Iperf3Client.generateCookie()
        assertEquals(Iperf3Client.COOKIE_LENGTH, cookie.size)
        assertEquals(0.toByte(), cookie.last())

        val buf = ByteArray(12)
        Iperf3Client.encodeUdpHeader(buf, 1700000001, 500_000, 42)
        val decoded = Iperf3Client.decodeUdpHeader(buf)
        assertEquals(Triple(1700000001, 500_000, 42), decoded)

        val jit = Iperf3Client.Rfc3550Jitter()
        jit.update(0.0, 10.0)
        jit.update(20.0, 32.0) // transit delta 2 ms -> jitter = 2/16 = 0.125 ms
        assertEquals(0.125, jit.jitterMs, 0.001)

        assertEquals(10.0, Iperf3Client.computeLossPct(90, 100), 0.01)
    }

    // N2: No-BTS-DB mode marks DB-dependent checks NOT_EVALUATED & tracks X/Y coverage
    @Test
    fun testN2NoBtsDbCoverageGating() {
        val state = SecurityAnalyzer.evaluate(
            gnssInput = baseGnss(),
            cellularInput = CellularState(sim1 = baseSim()),
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot(sim1BtsCoverage = BtsCoverage.NONE)
        )
        assertEquals(ThreatSeverity.NOT_EVALUATED, state.checks.first { it.id == "sim1_ta_vs_bts" }.severity)
        assertTrue(state.evaluatedChecksCount < state.totalChecksCount)
        assertTrue(state.totalChecksCount > 0)
    }

    // N4: TaMultilateration synthetic convergence (< 50 m RMS) & rejects collinear samples
    @Test
    fun testN4TaMultilaterationConvergence() {
        val trueLat = 49.2000
        val trueLon = 16.6000
        val bearings = listOf(0.0, 60.0, 120.0, 180.0, 240.0, 300.0)
        val samples = bearings.mapIndexed { idx, deg ->
            val rad = Math.toRadians(deg)
            val distM = 800.0 + (idx % 2) * 150.0
            val lat = trueLat + (distM * kotlin.math.cos(rad)) / 111_132.92
            val lon = trueLon + (distM * kotlin.math.sin(rad)) / (111_412.84 * kotlin.math.cos(Math.toRadians(trueLat)))
            TaMultilateration.TaSample(lat, lon, distM, 1000L + idx * 1000L)
        }
        val solved = TaMultilateration.solve(samples)
        assertNotNull(solved)
        val errM = BtsGeoUtils.haversineDistanceMeters(trueLat, trueLon, solved!!.latitude, solved.longitude)
        assertTrue("Expected convergence <50m, got ${errM}m", errM < 50.0)
        assertTrue(solved.rmsErrorM < 50.0)

        // Collinear samples must be rejected by angular spread gate (< 60°)
        val collinear = (1..6).map { i ->
            TaMultilateration.TaSample(trueLat + i * 0.005, trueLon, i * 555.0, i * 1000L)
        }
        assertNull(TaMultilateration.solve(collinear))
    }

    // V4: PDF filenames updated to v1.12
    @Test
    fun testV4ManualFilenamesV112() {
        assertEquals("GNSS_Net_Logger_v1.12_Manual_CS.pdf", UserManualPdfGenerator.manualFilename(true))
        assertEquals("GNSS_Net_Logger_v1.12_Manual_EN.pdf", UserManualPdfGenerator.manualFilename(false))
        assertEquals("GNSS_Net_Logger_v1.12_QuickGuide_CS.pdf", UserManualPdfGenerator.quickGuideFilename(true))
        assertEquals("GNSS_Net_Logger_v1.12_QuickGuide_EN.pdf", UserManualPdfGenerator.quickGuideFilename(false))
        assertEquals(450.0, ThroughputEngine.estimateMbPerHour(1000), 0.1)
    }
}
