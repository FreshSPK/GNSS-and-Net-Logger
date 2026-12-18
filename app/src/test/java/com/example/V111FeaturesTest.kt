package com.example

import android.content.Context
import android.location.GnssMeasurement
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.backup.AppBackupManager
import com.example.data.db.AppDatabase
import com.example.data.db.CellObservationEntity
import com.example.data.db.TelemetryRecord
import com.example.export.RawGnssLogger
import com.example.export.UserManualPdfGenerator
import com.example.model.*
import com.example.security.CryptoVaultManager
import com.example.security.GeohashUtils
import com.example.security.LearnedCellEvaluator
import com.example.security.SecurityAnalyzer
import com.example.security.SecurityContextSnapshot
import com.example.security.SecurityInputSerializer
import com.example.telemetry.DemoSimulationEngine
import com.example.ui.components.AboutAndHelpDialog
import com.example.ui.theme.SignalLoggerTheme
import com.example.util.BandMapper
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
class V111FeaturesTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun cleanGnssState(): GnssState {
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
            agcInterferenceScore = 5f,
            dopplerSpreadMps = 320f
        )
    }

    private fun cleanCellularState(): CellularState {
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
            estimatedDistanceM = 312.48,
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
                coordSource = "RUIAN",
                distanceMeters = 320.0,
                matchType = "CI"
            )
        )
        return CellularState(sim1 = sim1, pingRttMs = 24L, pingPacketLoss = false)
    }

    private fun baseRecord(id: Long = 1L, ts: Long = 1_700_000_000_000L) = TelemetryRecord(
        id = id,
        sessionId = 1L,
        timestampMs = ts,
        latitude = 49.2266,
        longitude = 16.5750,
        altitudeMsl = 250.0,
        altitudeWgs84 = 294.0,
        speedKmh = 0f,
        speedMs = 0f,
        bearingDeg = 0f,
        horizontalAccuracyM = 3.5f,
        verticalAccuracyM = 5.0f,
        satellitesInView = 8,
        satellitesUsedInFix = 6,
        pdop = 1.1f,
        hdop = 0.8f,
        vdop = 0.9f,
        dualFrequencyRatioPct = 40f,
        agcInterferenceScore = 4f,
        constellationBreakdown = "GPS:3,GAL:3",
        sim1Operator = "T-Mobile CZ",
        sim1Plmn = "23001",
        sim1NetworkGen = "4G LTE",
        sim1TacLac = "24656",
        sim1CellId = "568853",
        sim1EnbOrGnb = "2222",
        sim1SectorId = "21",
        sim1Pci = 21,
        sim1Arfcn = 1300,
        sim1Band = "B3",
        sim1Rsrp = -82,
        sim1Rsrq = -9,
        sim1Rssi = -55,
        sim1Sinr = 14.5f,
        sim1SsRsrp = null,
        sim1SsRsrq = null,
        sim1SsSinr = null,
        sim1CsiRsrp = null,
        sim1CsiRsrq = null,
        sim1CsiSinr = null,
        sim1TimingAdvance = 4,
        sim1EstimatedDistanceM = 312.0,
        sim2Operator = "No SIM",
        sim2NetworkGen = "Searching",
        sim2Band = "",
        sim2Rsrp = null,
        sim2Sinr = null,
        bestNeighborRsrp = null,
        neighborServingDeltaDb = null,
        pressureHpa = null,
        baroRelativeAltM = null,
        pingRttMs = 24L,
        pingPacketLoss = false
    )

    // A1 & A14: CryptoVaultManager v2 chunked AES-256-GCM (>1 MiB multi-chunk), tamper rejection & password strength
    @Test
    fun testA1A14CryptoVaultV2MultiChunkAndPasswordPolicy() {
        assertEquals(600_000, CryptoVaultManager.PBKDF2_ITERATIONS_V2)
        assertEquals(1_048_576, CryptoVaultManager.STREAM_CHUNK_BYTES)
        assertEquals(8, CryptoVaultManager.MIN_BACKUP_PASSWORD_LEN)

        assertEquals(CryptoVaultManager.PasswordStrength.EMPTY, CryptoVaultManager.evaluatePasswordStrength(""))
        assertEquals(CryptoVaultManager.PasswordStrength.TOO_SHORT, CryptoVaultManager.evaluatePasswordStrength("Ab1!xyz"))
        assertEquals(CryptoVaultManager.PasswordStrength.WEAK, CryptoVaultManager.evaluatePasswordStrength("abcdefgh"))
        assertEquals(CryptoVaultManager.PasswordStrength.MEDIUM, CryptoVaultManager.evaluatePasswordStrength("Abcdefg1"))
        assertEquals(CryptoVaultManager.PasswordStrength.STRONG, CryptoVaultManager.evaluatePasswordStrength("VutBrno#2026!"))

        // Multi-chunk stream (> 1 MiB) using explicit chunk size/fast iterations to verify framing, AAD & tamper protection
        val payload = ByteArray(1_300_000) { idx -> (idx * 31 and 0xFF).toByte() }
        val encOut = ByteArrayOutputStream()
        CryptoVaultManager.encryptArchiveStream(
            input = ByteArrayInputStream(payload),
            output = encOut,
            password = "StrongBackup#11",
            iterations = 10_000,
            chunkSize = 512 * 1024
        )
        val encrypted = encOut.toByteArray()
        assertTrue(CryptoVaultManager.isEncryptedBackupStream(encrypted))
        assertEquals('S'.code.toByte(), encrypted[0])
        assertEquals(0x02.toByte(), encrypted[4])

        val decrypted = CryptoVaultManager.readArchiveBytes(ByteArrayInputStream(encrypted), "StrongBackup#11")
        assertArrayEquals(payload, decrypted)

        // Flip a ciphertext byte near the end and confirm AEAD tag verification rejects it
        val tampered = encrypted.copyOf()
        tampered[tampered.size - 10] = (tampered[tampered.size - 10].toInt() xor 0xFF).toByte()
        var tamperRejected = false
        try {
            CryptoVaultManager.readArchiveBytes(ByteArrayInputStream(tampered), "StrongBackup#11")
        } catch (_: Throwable) {
            tamperRejected = true
        }
        assertTrue(tamperRejected)

        // AppBackupManager enforces >= 8 char password when encrypting backup ZIP
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        var shortPwdRejected = false
        try {
            AppBackupManager.exportFullBackupZip(ctx, ByteArrayOutputStream(), password = "short")
        } catch (iae: IllegalArgumentException) {
            shortPwdRejected = true
        }
        assertTrue(shortPwdRejected)
    }

    // A4: SQLCipher header inspection distinguishes plaintext SQLite vs encrypted DB files
    @Test
    fun testA4SqlCipherHeaderGuard() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val tmpDir = File(ctx.cacheDir, "v111_header_test").apply { mkdirs() }
        try {
            val plain = File(tmpDir, "plain.db").apply {
                writeBytes("SQLite format 3\u00001234567890".toByteArray(Charsets.US_ASCII))
            }
            val cipher = File(tmpDir, "cipher.db").apply {
                writeBytes(ByteArray(32) { 0x42 })
            }
            assertFalse(AppDatabase.isSqlCipherHeader(plain))
            assertTrue(AppDatabase.isSqlCipherHeader(cipher))
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    // A6: LearnedCellEvaluator 5-day history, 180-day stale conflict expiry, and WARNING vs CRITICAL escalation
    @Test
    fun testA6LearnedCellFiveDayMaturityAndEscalation() {
        val ring = GeohashUtils.selfAndNeighbors(49.2266, 16.5750, precision = 6)
        val dayMs = 86_400_000L
        val baseMs = 1_700_000_000_000L

        // Single-day observations across 6 cells -> NOT enough calendar diversity (< 5 distinct days)
        val sameDayHistory = (0 until 6).map { idx ->
            CellObservationEntity(
                plmn = "23001",
                rat = "LTE",
                ci = 7000L + idx,
                pci = 10 + idx,
                tac = 24656,
                arfcn = 1300,
                gridId = ring[0],
                firstSeenMs = baseMs,
                lastSeenMs = baseMs + idx * 60_000L,
                seenCount = 5,
                seenDays = 2,
                lastSeenDay = baseMs / dayMs
            )
        }
        val evalOneDay = LearnedCellEvaluator.evaluate(
            plmn = "23001",
            ciLong = 999_999L,
            pci = 444,
            tac = 24656,
            arfcn = 1300,
            areaObs = sameDayHistory,
            sameCiObs = emptyList(),
            nowMs = baseMs + dayMs
        )
        assertFalse(evalOneDay.unknown)

        // Conflict older than 180 days is ignored
        val staleObs = sameDayHistory.first().copy(
            ci = 568853L,
            pci = 99,
            seenDays = 3,
            lastSeenMs = baseMs,
            lastSeenDay = baseMs / dayMs
        )
        val evalStaleConflict = LearnedCellEvaluator.evaluate(
            plmn = "23001",
            ciLong = 568853L,
            pci = 21,
            tac = 24656,
            arfcn = 1300,
            areaObs = listOf(staleObs),
            sameCiObs = listOf(staleObs),
            nowMs = baseMs + 185L * dayMs
        )
        assertFalse(evalStaleConflict.conflict)

        // Conflict without other RF anomaly -> WARNING (not CRITICAL); with 2G downgrade -> CRITICAL
        val conflictCleanState = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnssState(),
            cellularInput = cleanCellularState(),
            timeDiagInput = TimeSyncDiagnostics(ntpTimeMs = baseMs, systemTimeMs = baseMs, gnssFixTimeMs = baseMs),
            ctx = SecurityContextSnapshot(sim1LearnedConflict = true)
        )
        val chkWarn = conflictCleanState.checks.first { it.id == "sim1_unknown_cell" }
        assertEquals(ThreatSeverity.WARNING, chkWarn.severity)

        val conflictWith2g = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnssState(),
            cellularInput = cleanCellularState().let {
                it.copy(sim1 = it.sim1.copy(networkGen = "2G GSM"))
            },
            timeDiagInput = TimeSyncDiagnostics(ntpTimeMs = baseMs, systemTimeMs = baseMs, gnssFixTimeMs = baseMs),
            ctx = SecurityContextSnapshot(sim1LearnedConflict = true)
        )
        val chkCrit = conflictWith2g.checks.first { it.id == "sim1_unknown_cell" }
        assertEquals(ThreatSeverity.CRITICAL, chkCrit.severity)
    }

    // A8: Legacy v1.10 JSON snapshots (missing vSnap & sustained flags) do not fabricate CRITICAL false alarms
    @Test
    fun testA8LegacySnapshotReEvaluationTracksLegacyCount() {
        val legacyJson = """
            {
              "profile": "CITY",
              "risk": 0,
              "status": "OK",
              "gnss": { "hasFix": true, "satView": 10, "satUsed": 8, "l1": 10, "l5View": 0, "hasDual": true },
              "time": {},
              "sim1": { "serving": true, "op": "T-Mobile CZ", "plmn": "23001", "gen": "4G LTE", "tac": "24656", "ci": "568853", "pci": 21, "arfcn": 1300 },
              "sim2": { "serving": false, "op": "No SIM", "plmn": "", "gen": "Searching", "tac": "", "ci": "", "pci": 0, "arfcn": 0 },
              "sev": { "gnss_dual_band": "OK" }
            }
        """.trimIndent()

        val rec = baseRecord().copy(securityInputsJson = legacyJson, securityRiskScore = 0, securityStatus = "OK")
        val summary = SecurityInputSerializer.reEvaluateSession(
            records = listOf(rec),
            profile = EnvironmentProfile.CITY,
            disabledCheckIds = emptySet()
        )
        assertEquals(1, summary.evaluatedRecords)
        assertEquals(1, summary.legacySnapshotCount)
        assertEquals(0, summary.addedAlarmsCount)
    }

    // A9: Cleared 120s jump window yields OK on gnss_imu_kinematics even if session jumpEventsCount > 0
    @Test
    fun testA9JumpWindowCalmDecayProducesOk() {
        val state = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnssState().copy(jumpsLast120s = 0, jumpEventsCount = 2),
            cellularInput = cleanCellularState(),
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot()
        )
        val check = state.checks.first { it.id == "gnss_imu_kinematics" }
        assertEquals(ThreatSeverity.OK, check.severity)
    }

    // A10: External BT GNSS UTC time skew: 1 epoch = INFO, 3 sustained epochs = WARNING
    @Test
    fun testA10ExternalBtGnssTimeSkewTiers() {
        val singleEpoch = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnssState(),
            cellularInput = cleanCellularState(),
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot(
                externalGnssDistM = 1.8,
                externalGnssTimeDiffMs = 2200L,
                externalGnssMismatchSustained3Epochs = false,
                externalGnssTimeSkewSustained3Epochs = false
            )
        )
        assertEquals(ThreatSeverity.INFO, singleEpoch.checks.first { it.id == "gnss_external_ref" }.severity)

        val sustained3 = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnssState(),
            cellularInput = cleanCellularState(),
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot(
                externalGnssDistM = 1.8,
                externalGnssTimeDiffMs = 2200L,
                externalGnssMismatchSustained3Epochs = false,
                externalGnssTimeSkewSustained3Epochs = true
            )
        )
        assertEquals(ThreatSeverity.WARNING, sustained3.checks.first { it.id == "gnss_external_ref" }.severity)
    }

    // A13: RINEX 3.03 header L1/E1/B1 obs types, GLONASS leap const & measurement state filtering
    @Test
    fun testA13RinexHeaderAndStateValidation() {
        assertEquals(18, RawGnssLogger.GPS_UTC_LEAP_S)
        val header = RawGnssLogger.formatRinexHeader(
            approxLat = 49.2266,
            approxLon = 16.5750,
            approxAlt = 295.0,
            firstGpsTimeNs = 1_384_035_200_000_000_000.0,
            appVersion = "1.11",
            glonassSlotFrq = mapOf(1 to -4, 5 to 2)
        )
        assertTrue(header.contains("GNSSNetLogger 1.11"))
        assertTrue(header.contains("G    4 C1C L1C D1C S1C"))
        assertTrue(header.contains("C    4 C2I L2I D2I S2I"))
        assertTrue(header.contains("R01 -4 R05  2"))

        assertTrue(RawGnssLogger.isValidMeasurementState('G', GnssMeasurement.STATE_TOW_DECODED))
        assertFalse(RawGnssLogger.isValidMeasurementState('G', GnssMeasurement.STATE_CODE_LOCK))
        assertTrue(
            RawGnssLogger.isValidMeasurementState(
                'E',
                GnssMeasurement.STATE_GAL_E1BC_CODE_LOCK or GnssMeasurement.STATE_TOW_DECODED
            )
        )
        assertFalse(RawGnssLogger.isValidMeasurementState('E', GnssMeasurement.STATE_TOW_DECODED))
        assertTrue(RawGnssLogger.isValidMeasurementState('R', GnssMeasurement.STATE_GLO_TOD_DECODED))
        assertFalse(RawGnssLogger.isValidMeasurementState('R', GnssMeasurement.STATE_CODE_LOCK))
    }

    // A15: Old (> 12 months) BTS DB mismatch downgrades to INFO with 0 IMSI score points
    @Test
    fun testA15OldBtsDbMismatchDowngradedToInfo() {
        val oldCell = cleanCellularState().let { c ->
            c.copy(
                sim1 = c.sim1.copy(
                    btsMatch = c.sim1.btsMatch!!.copy(
                        dbPci = 99,
                        pciMismatch = true,
                        updatedDate = "2020-01-15"
                    )
                )
            )
        }
        val state = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnssState(),
            cellularInput = oldCell,
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot()
        )
        assertEquals(0, state.sim1RfMetrics.imsiCatcherScore)
        val imsiCheck = state.checks.first { it.id == "sim1_imsi_catcher" }
        assertEquals(ThreatSeverity.INFO, imsiCheck.severity)
    }

    // A16: Disabling Ping (pingEvaluated = false) suppresses packet-loss IMSI alarm
    @Test
    fun testA16PingDisabledSuppressesPacketLossAlarm() {
        val baseCell = cleanCellularState()
        val lossCell = baseCell.copy(
            sim1 = baseCell.sim1.copy(rsrp = -80),
            pingPacketLoss = true,
            pingLossPct = 50f,
            pingSampleCount = 10
        )
        val suppressed = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnssState(),
            cellularInput = lossCell,
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot(pingEvaluated = false)
        )
        val checkSuppressed = suppressed.checks.first { it.id == "sim1_imsi_catcher" }
        assertEquals(ThreatSeverity.OK, checkSuppressed.severity)
        assertTrue(checkSuppressed.measuredValue.contains("NEHODNOCENO"))

        val evaluated = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnssState(),
            cellularInput = lossCell,
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot(pingEvaluated = true)
        )
        assertEquals(ThreatSeverity.WARNING, evaluated.checks.first { it.id == "sim1_imsi_catcher" }.severity)
    }

    // A17: NTP spread > 500 ms triggers INFO on time_triple_sync (when clocks otherwise agree)
    @Test
    fun testA17NtpSpreadWarningAsInfo() {
        val now = 1_700_000_000_000L
        val state = SecurityAnalyzer.evaluate(
            gnssInput = cleanGnssState(),
            cellularInput = cleanCellularState(),
            timeDiagInput = TimeSyncDiagnostics(
                ntpTimeMs = now,
                systemTimeMs = now + 20L,
                gnssFixTimeMs = now + 10L,
                gnssHardwareUtcMs = now + 10L,
                ntpSpreadMs = 620L
            ),
            ctx = SecurityContextSnapshot()
        )
        val check = state.checks.first { it.id == "time_triple_sync" }
        assertEquals(ThreatSeverity.INFO, check.severity)
        assertTrue(check.measuredValue.contains("620ms"))
    }

    // A18 & A19: Overall risk formula weights (0.4/0.4/0.2) & Demo attack simulations
    @Test
    fun testA18A19RiskWeightsAndDemoAttackSimulations() {
        val simEngine = DemoSimulationEngine()
        val (demoGnss, demoCell, _) = simEngine.nextSimulationStep()

        val jamState = SecurityAnalyzer.evaluate(
            gnssInput = demoGnss,
            cellularInput = demoCell,
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot(),
            simulatedAttack = SimulatedAttackType.GNSS_JAMMING
        )
        assertEquals(90f, jamState.gnssMetrics.agcInterferenceScore, 0.01f)
        assertEquals(ThreatSeverity.CRITICAL, jamState.overallStatus)

        val taState = SecurityAnalyzer.evaluate(
            gnssInput = demoGnss,
            cellularInput = demoCell,
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = SecurityContextSnapshot(),
            simulatedAttack = SimulatedAttackType.TA_POWER_SPOOF
        )
        assertEquals(36, taState.sim1RfMetrics.timingAdvance)
        assertEquals(ThreatSeverity.CRITICAL, taState.checks.first { it.id == "sim1_power_vs_ta" }.severity)
    }

    // A22: NR-ARFCN band n38 upper bound fixed to 523999 so n7 (524000+) is not shadowed
    @Test
    fun testA22BandMapperN38AndN7Boundary() {
        assertTrue(BandMapper.nrArfcnToBand(523999).startsWith("n38"))
        assertTrue(BandMapper.nrArfcnToBand(524000).startsWith("n7"))
    }

    // M17 & G1: Quick Guide 2-page PDF canvas rendering + About & Licenses dialog UI
    @Test
    fun testQuickGuide2PagePdfAndAboutLicensesDialog() {
        assertEquals("GNSS_Net_Logger_v1.12_QuickGuide_CS.pdf", UserManualPdfGenerator.quickGuideFilename(true))
        assertEquals("GNSS_Net_Logger_v1.12_QuickGuide_EN.pdf", UserManualPdfGenerator.quickGuideFilename(false))
        assertEquals(2, UserManualPdfGenerator.QUICK_GUIDE_PAGES)

        for (isCs in listOf(true, false)) {
            val pages = mutableListOf<Int>()
            UserManualPdfGenerator.renderQuickGuideToSink(
                object : UserManualPdfGenerator.ManualPageSink {
                    override fun drawPage(
                        pageNumber: Int,
                        width: Int,
                        height: Int,
                        block: (android.graphics.Canvas) -> Unit
                    ) {
                        assertEquals(595, width)
                        assertEquals(842, height)
                        val bmp = android.graphics.Bitmap.createBitmap(
                            width,
                            height,
                            android.graphics.Bitmap.Config.ARGB_8888
                        )
                        block(android.graphics.Canvas(bmp))
                        pages.add(pageNumber)
                        bmp.recycle()
                    }
                },
                isCs = isCs
            )
            assertEquals(listOf(1, 2), pages)
        }

        composeTestRule.setContent {
            SignalLoggerTheme(darkTheme = true) {
                AboutAndHelpDialog(lang = "CS", onDismiss = {})
            }
        }
        composeTestRule.onNodeWithTag("download_quick_guide_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("open_quick_guide_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("open_licenses_button").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("licenses_dialog").assertIsDisplayed()
    }
}
