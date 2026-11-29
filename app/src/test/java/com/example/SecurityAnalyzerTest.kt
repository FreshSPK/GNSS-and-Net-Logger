package com.example

import com.example.model.*
import com.example.security.SecurityAnalyzer
import com.example.security.SecurityContextSnapshot
import com.example.security.SntpTimeClient
import org.junit.Assert.*
import org.junit.Test

class SecurityAnalyzerTest {

    private fun cleanGnss(): GnssState {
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
            speedKmh = 0.0f,
            satellitesInView = 6,
            satellitesUsedInFix = 6,
            satellites = sats,
            l1Count = 3,
            l5Count = 3,
            l5InViewCount = 3,
            hasEverSeenDualFreq = true,
            agcInterferenceScore = 5f,
            dopplerSpreadMps = 320f,
            fixTimestampMs = 1700000000000L,
            gnssHardwareUtcMs = 1700000000010L
        )
    }

    private fun cleanCellular(): CellularState {
        val sim1 = SimCellInfo(
            slotIndex = 0,
            operatorAlpha = "T-Mobile CZ",
            networkGen = "4G LTE",
            isServing = true,
            isDataActive = true,
            plmn = "23001",
            tac = "24656",
            ci = "568853",
            pci = 21,
            dlFreqMhz = 1845.0,
            rsrp = -88,
            rsrq = -9,
            rssi = -60,
            sinr = 14f,
            timingAdvance = 4,
            estimatedDistanceM = 625.0,
            neighbors = listOf(CellNeighbor("LTE", 428, 1650, "B3", -95, 7)),
            btsMatch = BtsMatchInfo(
                operatorPlmn = "23001",
                operatorName = "T-Mobile CZ",
                cellId = 568853L,
                enodebId = 2222L,
                sectorId = 21,
                dbPci = 21,
                dbTac = 24656,
                dbBand = "1800",
                distanceMeters = 580.0
            )
        )
        return CellularState(sim1 = sim1, pingRttMs = 24L, pingPacketLoss = false)
    }

    @Test
    fun cleanEnvironmentProducesZeroCriticalOrWarning() {
        val now = 1700000000000L
        val timeDiag = TimeSyncDiagnostics(
            ntpTimeMs = now,
            systemTimeMs = now + 20L,
            gnssFixTimeMs = now,
            gnssHardwareUtcMs = now + 10L
        )
        val result = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(),
            cellularInput = cleanCellular(),
            timeDiagInput = timeDiag,
            ctx = SecurityContextSnapshot()
        )
        assertEquals(ThreatSeverity.OK, result.overallStatus)
        assertTrue(result.overallRiskScore < 20)
    }

    @Test
    fun detectsGnssVsNtpClockSkewReplayAttack() {
        val now = 1700000000000L
        val timeDiag = TimeSyncDiagnostics(
            ntpTimeMs = now,
            systemTimeMs = now + 15L,
            gnssFixTimeMs = now - 5200L,
            gnssHardwareUtcMs = now - 5200L
        )
        val result = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss().copy(fixTimestampMs = now - 5200L, gnssHardwareUtcMs = now - 5200L),
            cellularInput = cleanCellular(),
            timeDiagInput = timeDiag,
            ctx = SecurityContextSnapshot()
        )
        val timeCheck = result.checks.first { it.id == "time_triple_sync" }
        assertEquals(ThreatSeverity.CRITICAL, timeCheck.severity)
        assertTrue(result.timeRiskScore >= 70)
    }

    @Test
    fun detectsTaVsPowerAndWidebandJamming() {
        val spoofedCell = cleanCellular().let { c ->
            c.copy(
                sim1 = c.sim1.copy(
                    timingAdvance = 16, // ~1250m (1x) or 2500m (2x)
                    estimatedDistanceM = 2500.0,
                    rsrp = -50, // exceeds FSPL ceiling + 10 dB
                    rssi = -5, // gap = 45 dB (> expGap 30.8 + 9 dB wideband jamming)
                    sinr = -5.5f
                )
            )
        }
        val now = 1700000000000L
        val result = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(),
            cellularInput = spoofedCell,
            timeDiagInput = TimeSyncDiagnostics(ntpTimeMs = now, systemTimeMs = now),
            ctx = SecurityContextSnapshot(
                sim1PowerVsTaFsplSustained5s = true,
                sim1RfJamCriticalSustained5s = true
            )
        )
        assertEquals("IMPOSSIBLE_STRONG_FAR_TA", result.sim1RfMetrics.powerVsTaAnomalyType)
        assertTrue(result.sim1RfMetrics.widebandJammingDetected)
        assertEquals(ThreatSeverity.CRITICAL, result.overallStatus)
    }

    @Test
    fun detectsImuStationaryKinematicSpoofAndElevationInversion() {
        val invertedSats = listOf(
            SatelliteInfo(1, 1, "GPS", 30f, 65f, 10f, true, 1575420000f, "L1", true),
            SatelliteInfo(2, 1, "GPS", 29f, 55f, 90f, true, 1575420000f, "L1", true),
            SatelliteInfo(3, 6, "Galileo", 41f, 10f, 180f, true, 1575420000f, "E1", true),
            SatelliteInfo(4, 6, "Galileo", 42f, 14f, 270f, true, 1575420000f, "E1", true),
            SatelliteInfo(5, 3, "GLONASS", 39f, 12f, 45f, true, 1602000000f, "G1", true),
            SatelliteInfo(6, 5, "BeiDou", 38f, 16f, 220f, true, 1575420000f, "B1C", true)
        )
        val spoofedGnss = cleanGnss().copy(
            satellites = invertedSats,
            speedKmh = 48.0f,
            dopplerSpreadMps = 20.0f
        )
        val result = SecurityAnalyzer.evaluate(
            gnssInput = spoofedGnss,
            cellularInput = cleanCellular(),
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot(
                imuStationarySeconds = 12,
                isImuStationaryNow = true,
                gnssSpeedDeltaWindowMps = 6.0f
            )
        )
        assertTrue(result.gnssMetrics.elevationCn0Inversion)
        assertTrue(result.gnssMetrics.gnssVsImuMismatch)
        assertEquals(ThreatSeverity.CRITICAL, result.overallStatus)
    }

    @Test
    fun sntpTimestampParsingMatchesUnixEpoch() {
        // 2023-11-14 22:13:20.500 UTC -> unix sec = 1700000000, ntp sec = 1700000000 + 2208988800 = 3908988800
        val ntpSec = 1700000000L + 2208988800L
        val buf = ByteArray(48)
        buf[0] = ((ntpSec ushr 24) and 0xFF).toByte()
        buf[1] = ((ntpSec ushr 16) and 0xFF).toByte()
        buf[2] = ((ntpSec ushr 8) and 0xFF).toByte()
        buf[3] = (ntpSec and 0xFF).toByte()
        // 0.5 sec = 0x80000000
        buf[4] = 0x80.toByte()

        val parsed = SntpTimeClient.readTimestampMs(buf, 0)
        assertEquals(1700000000500L, parsed)
    }

    @Test
    fun detectsConstellationDropAndNmeaMismatch() {
        val gpsOnlySats = (1..8).map { id ->
            SatelliteInfo(id, 1, "GPS", 38f, 35f + id * 3f, (id * 40f) % 360f, true, 1575420000f, "L1", true)
        }
        val gnssSpoof = cleanGnss().copy(
            satellites = gpsOnlySats,
            satellitesInView = 8,
            satellitesUsedInFix = 8,
            hasEverSeenMultiConstellation = true,
            nmeaVsLocationDistM = 142.5
        )
        val res = SecurityAnalyzer.evaluate(
            gnssInput = gnssSpoof,
            cellularInput = cleanCellular(),
            timeDiagInput = TimeSyncDiagnostics(ntpTimeMs = 1700000000000L, systemTimeMs = 1700000000000L),
            ctx = SecurityContextSnapshot(
                constellationDropSustained10s = true,
                nmeaMismatchConsecutiveEpochs = 3
            )
        )
        assertEquals(ThreatSeverity.CRITICAL, res.checks.first { it.id == "gnss_constellation_drop" }.severity)
        assertTrue(res.gnssMetrics.constellationDrop)
        assertEquals(ThreatSeverity.CRITICAL, res.checks.first { it.id == "gnss_nmea_vs_location" }.severity)
    }

    @Test
    fun detectsAdrDropOppositeDopplerCn0StepAndFrozenSky() {
        val now = 1700000000000L
        val timeDiag = TimeSyncDiagnostics(ntpTimeMs = now, systemTimeMs = now)

        val adrAndDopplerRes = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss().copy(
                adrValidCount = 0,
                hasEverSeenValidAdr = true,
                satellitesUsedInFix = 6
            ),
            cellularInput = cleanCellular(),
            timeDiagInput = timeDiag,
            ctx = SecurityContextSnapshot(
                dopplerElevationMismatchCount = 4,
                cn0TakeoverJumpDb = 11.4f
            )
        )
        val adrWarn = adrAndDopplerRes.checks.first { it.id == "gnss_adr_doppler_freeze" }
        assertEquals(ThreatSeverity.WARNING, adrWarn.severity)
        assertEquals(4, adrAndDopplerRes.gnssMetrics.dopplerElevMismatchCount)

        val frozenRes = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(),
            cellularInput = cleanCellular(),
            timeDiagInput = timeDiag,
            ctx = SecurityContextSnapshot(frozenConstellationDetected = true)
        )
        assertEquals(ThreatSeverity.CRITICAL, frozenRes.checks.first { it.id == "gnss_adr_doppler_freeze" }.severity)
        assertTrue(frozenRes.gnssMetrics.frozenConstellation)
    }

    @Test
    fun detectsGyroHeadingMismatchMagnetometerAnomalyAndWalkingSpeedConflict() {
        val now = 1700000000000L
        val timeDiag = TimeSyncDiagnostics(ntpTimeMs = now, systemTimeMs = now)

        val res = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss().copy(speedKmh = 48.0f, horizontalAccuracyM = 3.0f),
            cellularInput = cleanCellular(),
            timeDiagInput = timeDiag,
            ctx = SecurityContextSnapshot(
                gnssBearingDelta4sDeg = 60.0f,
                gyroYawDelta4sDeg = 2.0f,
                gyroTurnMismatchDetected = true,
                magneticFieldUt = 12.0f,
                stepsLast6s = 12,
                isWalkingDetected = true
            )
        )
        assertEquals(ThreatSeverity.CRITICAL, res.checks.first { it.id == "gnss_gyro_heading" }.severity)
        assertTrue(res.gnssMetrics.gyroTurnMismatch)
        assertEquals(ThreatSeverity.WARNING, res.checks.first { it.id == "imu_step_speed" }.severity)
        assertTrue(res.gnssMetrics.walkingVsGnssMismatch)

        // Walking while GNSS stays frozen near zero km/h
        val frozenWalkRes = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss().copy(speedKmh = 0.1f, horizontalAccuracyM = 3.0f),
            cellularInput = cleanCellular(),
            timeDiagInput = timeDiag,
            ctx = SecurityContextSnapshot(stepsLast6s = 10, isWalkingDetected = true)
        )
        assertEquals(ThreatSeverity.WARNING, frozenWalkRes.checks.first { it.id == "imu_step_speed" }.severity)
    }

    @Test
    fun detectsFsplExcessTestIdsCqiMismatchStationaryTaDropDualSimDivergenceAndPrivateDns() {
        val now = 1700000000000L
        val timeDiag = TimeSyncDiagnostics(ntpTimeMs = now, systemTimeMs = now)

        // 1. FSPL ceiling excess (exact mast) + test TAC + stationary IMU TA drop + private DNS changed in PLMN
        val clean = cleanCellular()
        val s1Test = clean.sim1.copy(
            plmn = "00101",
            tac = "1",
            rsrp = -50,
            timingAdvance = 0,
            estimatedDistanceM = 0.0,
            neighbors = emptyList(),
            btsMatch = clean.sim1.btsMatch!!.copy(
                fsplDb = 110.0,
                coordSource = "RUIAN",
                matchType = "CI"
            )
        )
        val res1 = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(),
            cellularInput = clean.copy(sim1 = s1Test),
            timeDiagInput = timeDiag,
            ctx = SecurityContextSnapshot(
                stationaryTaDropDetectedSim1 = true,
                stationaryTaDropDetailSim1 = "TA 10 -> 0 (PCI 21->21)",
                dnsServers = listOf("192.168.8.1"),
                hasPrivateCellularDns = true,
                dnsChangedWithinPlmn = true
            )
        )
        assertEquals(ThreatSeverity.CRITICAL, res1.checks.first { it.id == "sim1_fspl_and_cqi" }.severity)
        assertEquals(ThreatSeverity.CRITICAL, res1.checks.first { it.id == "sim1_imu_ta_drop" }.severity)
        assertEquals(ThreatSeverity.WARNING, res1.checks.first { it.id == "net_integrity" }.severity)

        // Private DNS alone with validated internet -> INFO (S2)
        val resPrivInfo = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(),
            cellularInput = clean,
            timeDiagInput = timeDiag,
            ctx = SecurityContextSnapshot(
                dnsServers = listOf("10.0.0.1"),
                hasPrivateCellularDns = true,
                hasValidatedInternet = true,
                dnsChangedWithinPlmn = false
            )
        )
        assertEquals(ThreatSeverity.INFO, resPrivInfo.checks.first { it.id == "net_integrity" }.severity)

        // 2. Narrow LTE bandwidth / poor CQI at strong RSRP
        val s1NarrowCqi = clean.sim1.copy(channelBandwidthKhz = 1400, cqi = 2, rsrp = -75, rsrq = -17)
        val resNarrow = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(),
            cellularInput = clean.copy(sim1 = s1NarrowCqi),
            timeDiagInput = timeDiag,
            ctx = SecurityContextSnapshot()
        )
        assertEquals(ThreatSeverity.WARNING, resNarrow.checks.first { it.id == "sim1_fspl_and_cqi" }.severity)
        assertTrue(resNarrow.sim1RfMetrics.cqiPoorWithStrongRf)

        // 3. Dual-SIM divergence: SIM1 forced to 2G + unknown dense DB while SIM2 healthy 4G LTE + >40km exact BTS divergence -> WARNING (S1/S13)
        val s1Rogue = clean.sim1.copy(
            networkGen = "2G GSM",
            timingAdvance = 0,
            rsrp = -72,
            neighbors = emptyList(),
            btsMatch = null
        )
        val s2Healthy = clean.sim1.copy(
            slotIndex = 1,
            operatorAlpha = "O2 - CZ",
            plmn = "23002",
            networkGen = "4G LTE",
            timingAdvance = 5,
            btsMatch = clean.sim1.btsMatch!!.copy(
                coordSource = "RUIAN",
                matchType = "CI",
                latitude = 50.0755,
                longitude = 14.4378
            )
        )
        val resDual = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(),
            cellularInput = CellularState(sim1 = s1Rogue, sim2 = s2Healthy),
            timeDiagInput = timeDiag,
            ctx = SecurityContextSnapshot(sim1UnknownInDenseDb = true)
        )
        assertEquals(ThreatSeverity.WARNING, resDual.checks.first { it.id == "dual_sim_cross_check" }.severity)
    }

    @Test
    fun s1_2gKnownCellIsInfoAndUnknownDenseDbZeroNeighborsIsCritical() {
        val now = 1700000000000L
        val timeDiag = TimeSyncDiagnostics(ntpTimeMs = now, systemTimeMs = now)
        val base = cleanCellular()

        // Known 2G cell in DB with neighbors -> INFO (score = 1)
        val known2g = base.sim1.copy(
            networkGen = "2G GSM",
            timingAdvance = 2,
            btsMatch = base.sim1.btsMatch!!.copy(coordSource = "RUIAN", matchType = "CI")
        )
        val knownRes = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(),
            cellularInput = base.copy(sim1 = known2g),
            timeDiagInput = timeDiag,
            ctx = SecurityContextSnapshot()
        )
        assertEquals(1, knownRes.sim1RfMetrics.imsiCatcherScore)
        assertEquals(ThreatSeverity.INFO, knownRes.checks.first { it.id == "sim1_imsi_catcher" }.severity)

        // Unknown 2G cell in dense DB + 0 neighbors + strong RSRP -> CRITICAL (score >= 4)
        val unknown2g = base.sim1.copy(
            networkGen = "2G GSM",
            rsrp = -70,
            timingAdvance = 0,
            neighbors = emptyList(),
            btsMatch = null
        )
        val critRes = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(),
            cellularInput = base.copy(sim1 = unknown2g),
            timeDiagInput = timeDiag,
            ctx = SecurityContextSnapshot(
                sim1UnknownInDenseDb = true,
                sim1TacNotInDbNear5km = true
            )
        )
        assertTrue(critRes.sim1RfMetrics.imsiCatcherScore >= 4)
        assertEquals(ThreatSeverity.CRITICAL, critRes.checks.first { it.id == "sim1_imsi_catcher" }.severity)
    }

    @Test
    fun s3_ta12RsrpMinus60Freq800IsPhysicallyValidOk() {
        val now = 1700000000000L
        val sim1 = cleanCellular().sim1.copy(
            timingAdvance = 12,
            estimatedDistanceM = 12 * 78.12,
            rsrp = -60,
            dlFreqMhz = 800.0,
            sinr = 16f
        )
        val res = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(),
            cellularInput = CellularState(sim1 = sim1),
            timeDiagInput = TimeSyncDiagnostics(ntpTimeMs = now, systemTimeMs = now),
            ctx = SecurityContextSnapshot()
        )
        val check = res.checks.first { it.id == "sim1_power_vs_ta" }
        assertTrue(
            "TA=12, RSRP=-60, 800MHz must not alarm (got ${check.severity})",
            check.severity == ThreatSeverity.OK || check.severity == ThreatSeverity.INFO
        )
        assertNotEquals("IMPOSSIBLE_STRONG_FAR_TA", res.sim1RfMetrics.powerVsTaAnomalyType)
    }

    @Test
    fun s4_coarseFsplExcessIsInfoWhileExactMastIsCritical() {
        val now = 1700000000000L
        val timeDiag = TimeSyncDiagnostics(ntpTimeMs = now, systemTimeMs = now)
        val base = cleanCellular().sim1.copy(rsrp = -50, timingAdvance = 5, estimatedDistanceM = 390.0)

        // Coarse CELLMAPPER with +20 dB excess -> max INFO (never CRITICAL)
        val coarseRes = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(),
            cellularInput = CellularState(
                sim1 = base.copy(
                    btsMatch = base.btsMatch!!.copy(fsplDb = 110.0, coordSource = "CELLMAPPER", matchType = "CI")
                )
            ),
            timeDiagInput = timeDiag,
            ctx = SecurityContextSnapshot()
        )
        assertEquals(ThreatSeverity.INFO, coarseRes.checks.first { it.id == "sim1_fspl_and_cqi" }.severity)

        // Exact RUIAN CI pin with +20 dB excess -> CRITICAL
        val exactRes = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss(),
            cellularInput = CellularState(
                sim1 = base.copy(
                    btsMatch = base.btsMatch!!.copy(fsplDb = 110.0, coordSource = "RUIAN", matchType = "CI")
                )
            ),
            timeDiagInput = timeDiag,
            ctx = SecurityContextSnapshot()
        )
        assertEquals(ThreatSeverity.CRITICAL, exactRes.checks.first { it.id == "sim1_fspl_and_cqi" }.severity)
    }

    @Test
    fun s7_missingOrExpiredGnssTimestampsProduceNoCritical() {
        val now = 1700000000000L
        val res = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnss().copy(fixTimestampMs = null, gnssHardwareUtcMs = null),
            cellularInput = cleanCellular(),
            timeDiagInput = TimeSyncDiagnostics(
                ntpTimeMs = now,
                systemTimeMs = now + 20L,
                gnssFixTimeMs = null,
                gnssHardwareUtcMs = null
            ),
            ctx = SecurityContextSnapshot()
        )
        val timeCheck = res.checks.first { it.id == "time_triple_sync" }
        assertEquals(ThreatSeverity.OK, timeCheck.severity)
        assertNotEquals(ThreatSeverity.CRITICAL, res.overallStatus)
    }

    @Test
    fun s9_gyroTurnSameDirectionIsOkAndOppositeSignIsCritical() {
        val now = 1700000000000L
        val timeDiag = TimeSyncDiagnostics(ntpTimeMs = now, systemTimeMs = now)
        val movingGnss = cleanGnss().copy(speedKmh = 45.0f, horizontalAccuracyM = 4.0f)

        // +40 deg GNSS vs +40 deg Gyro -> OK
        val sameRes = SecurityAnalyzer.evaluate(
            gnssInput = movingGnss,
            cellularInput = cleanCellular(),
            timeDiagInput = timeDiag,
            ctx = SecurityContextSnapshot(
                gnssBearingDelta4sDeg = 40.0f,
                gyroYawDelta4sDeg = 40.0f,
                magneticFieldUt = 48.0f
            )
        )
        assertFalse(sameRes.gnssMetrics.gyroTurnMismatch)
        assertEquals(ThreatSeverity.OK, sameRes.checks.first { it.id == "gnss_gyro_heading" }.severity)

        // +40 deg GNSS vs -40 deg Gyro -> mismatch (80 deg diff -> CRITICAL)
        val oppRes = SecurityAnalyzer.evaluate(
            gnssInput = movingGnss,
            cellularInput = cleanCellular(),
            timeDiagInput = timeDiag,
            ctx = SecurityContextSnapshot(
                gnssBearingDelta4sDeg = 40.0f,
                gyroYawDelta4sDeg = -40.0f,
                magneticFieldUt = 48.0f
            )
        )
        assertTrue(oppRes.gnssMetrics.gyroTurnMismatch)
        assertEquals(ThreatSeverity.CRITICAL, oppRes.checks.first { it.id == "gnss_gyro_heading" }.severity)
    }
}
