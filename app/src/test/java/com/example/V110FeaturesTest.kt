package com.example

import android.content.Context
import android.location.Location
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.analytics.SessionAnalytics
import com.example.backup.AppBackupManager
import com.example.data.db.AppDatabase
import com.example.data.db.CellObservationEntity
import com.example.data.db.CoverageGridEntity
import com.example.data.db.LogSession
import com.example.data.db.SecurityIncidentEntity
import com.example.data.db.TelemetryRecord
import com.example.export.Exporter
import com.example.export.RawGnssLogger
import com.example.map.OfflineMapManager
import com.example.model.*
import com.example.security.*
import com.example.telemetry.ExternalGnssEngine
import com.example.ui.tabs.SettingsDialog
import com.example.ui.theme.SignalLoggerTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
class V110FeaturesTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun baseRecord(
        id: Long = 1L,
        ts: Long = 1_700_000_000_000L,
        lat: Double = 49.2266,
        lon: Double = 16.5750,
        rsrp1: Int? = -82,
        gen1: String = "4G LTE",
        ci1: String = "1001",
        pci1: Int = 10
    ) = TelemetryRecord(
        id = id,
        sessionId = 1L,
        timestampMs = ts,
        latitude = lat,
        longitude = lon,
        altitudeMsl = 250.0,
        altitudeWgs84 = 294.0,
        speedKmh = 35f,
        speedMs = 9.72f,
        bearingDeg = 90f,
        horizontalAccuracyM = 3.5f,
        verticalAccuracyM = 5.0f,
        satellitesInView = 18,
        satellitesUsedInFix = 12,
        pdop = 1.1f,
        hdop = 0.8f,
        vdop = 0.9f,
        dualFrequencyRatioPct = 40f,
        agcInterferenceScore = 4f,
        constellationBreakdown = "GPS:6,GAL:6",
        sim1Operator = "T-Mobile CZ",
        sim1Plmn = "23001",
        sim1NetworkGen = gen1,
        sim1TacLac = "31001",
        sim1CellId = ci1,
        sim1EnbOrGnb = "100",
        sim1SectorId = "1",
        sim1Pci = pci1,
        sim1Arfcn = 1300,
        sim1Band = "B3",
        sim1Rsrp = rsrp1,
        sim1Rsrq = null,
        sim1Rssi = null,
        sim1Sinr = 14.5f,
        sim1SsRsrp = null,
        sim1SsRsrq = null,
        sim1SsSinr = null,
        sim1CsiRsrp = null,
        sim1CsiRsrq = null,
        sim1CsiSinr = null,
        sim1TimingAdvance = null,
        sim1EstimatedDistanceM = null,
        sim2Operator = "No SIM",
        sim2NetworkGen = "Searching",
        sim2Band = "",
        sim2Rsrp = null,
        sim2Sinr = null,
        bestNeighborRsrp = null,
        neighborServingDeltaDb = null,
        pressureHpa = null,
        baroRelativeAltM = null,
        pingRttMs = null,
        pingPacketLoss = false
    )

    // F1: Geohash ring & LearnedCellEvaluator
    @Test
    fun testF1LearnedCellGeohashAndConflictDetection() {
        val ring = GeohashUtils.selfAndNeighbors(49.2266, 16.5750, precision = 6)
        assertEquals(9, ring.size)
        assertTrue(ring.contains(GeohashUtils.encode(49.2266, 16.5750, 6)))

        val baseMs = 1_700_000_000_000L
        val dayMs = 86_400_000L
        val areaHistory = (0 until 6).map { idx ->
            val ts = baseMs + idx * dayMs
            CellObservationEntity(
                plmn = "23001",
                rat = "LTE",
                ci = 5000L + idx,
                pci = 100 + idx,
                tac = 31001,
                arfcn = 1300,
                gridId = ring[0],
                firstSeenMs = baseMs,
                lastSeenMs = ts,
                seenCount = 4,
                maxRsrp = -78,
                seenDays = 3,
                lastSeenDay = ts / dayMs
            )
        }
        val evalNowMs = baseMs + 6 * dayMs
        // Unseen cell in explored grid (>= 5 distinct calendar days) -> unknown = true
        val evalUnknown = LearnedCellEvaluator.evaluate(
            plmn = "23001",
            ciLong = 999999L,
            pci = 333,
            tac = 31001,
            arfcn = 1300,
            areaObs = areaHistory,
            sameCiObs = emptyList(),
            nowMs = evalNowMs
        )
        assertTrue(evalUnknown.unknown)
        assertFalse(evalUnknown.conflict)

        // Same CI with conflicting PCI/TAC within 180 days & seenDays >= 2 -> conflict = true
        val evalConflict = LearnedCellEvaluator.evaluate(
            plmn = "23001",
            ciLong = 5000L,
            pci = 499,
            tac = 99999,
            arfcn = 1300,
            areaObs = areaHistory,
            sameCiObs = listOf(areaHistory.first()),
            nowMs = evalNowMs
        )
        assertTrue(evalConflict.conflict)
    }

    // F2 & F4: SecurityInputSerializer round-trip + profile sensitivity re-evaluation
    @Test
    fun testF2F4SerializerAndReEvaluateProfileDiff() {
        val gnss = GnssState(
            hasFix = true,
            latitude = 49.2266,
            longitude = 16.5750,
            satellitesUsedInFix = 10,
            satellitesInView = 16,
            nmeaVsLocationDistM = 40.0
        )
        val cellular = CellularState(
            sim1 = SimCellInfo(
                isServing = true,
                operatorAlpha = "O2 CZ",
                plmn = "23002",
                networkGen = "4G LTE",
                ci = "2001",
                pci = 20,
                rsrp = -85,
                sinr = 12f
            )
        )
        val ctxCity = SecurityContextSnapshot(
            nmeaMismatchConsecutiveEpochs = 3,
            isImuStationaryNow = true,
            imuStationarySeconds = 11,
            gnssSpeedDeltaWindowMps = 4.0f
        )
        val stateCity = SecurityAnalyzer.evaluate(
            gnssInput = gnss,
            cellularInput = cellular,
            timeDiagInput = TimeSyncDiagnostics(),
            ctx = ctxCity,
            environmentProfile = EnvironmentProfile.CITY
        )
        val json = SecurityInputSerializer.serialize(gnss, cellular, TimeSyncDiagnostics(), ctxCity, stateCity)
        assertTrue(json.contains("\"sev\""))

        val recordWithJson = baseRecord().copy(
            securityInputsJson = json,
            securityRiskScore = stateCity.overallRiskScore,
            securityStatus = stateCity.overallStatus.name
        )

        // Re-evaluate under TRAIN profile (disables IMU kinematics & doubles NMEA threshold)
        val summary = SecurityInputSerializer.reEvaluateSession(
            records = listOf(recordWithJson),
            profile = EnvironmentProfile.TRAIN,
            disabledCheckIds = emptySet()
        )
        assertEquals(1, summary.evaluatedRecords)
        assertTrue(summary.removedAlarmsCount > 0)
    }

    // F3: Security incidents export (CSV with injection escape + GeoJSON)
    @Test
    fun testF3IncidentsCsvAndGeoJsonExport() {
        val inc = SecurityIncidentEntity(
            id = 42L,
            timestampMs = 1_700_000_000_000L,
            sessionId = 7L,
            checkId = "gnss_mock",
            category = ThreatCategory.INTEGRITY.name,
            severity = ThreatSeverity.CRITICAL.name,
            titleCs = "Mock GPS",
            titleEn = "Mock GPS",
            detailCs = "Mock provider",
            detailEn = "Mock provider",
            latitude = 49.2266,
            longitude = 16.5750,
            inputsJson = "{}",
            userVerdict = IncidentVerdict.FALSE_POSITIVE.code,
            userNote = "=CMD|'/C calc'!A0"
        )
        val csvStream = ByteArrayOutputStream()
        Exporter.writeIncidentsCsvToStream(listOf(inc), csvStream)
        val csv = csvStream.toString("UTF-8")
        assertTrue(csv.contains("FALSE_POSITIVE"))
        assertTrue(csv.contains("'=CMD")) // CSV formula-injection neutralized

        val geoStream = ByteArrayOutputStream()
        Exporter.writeIncidentsGeoJsonToStream(listOf(inc), geoStream)
        val geo = geoStream.toString("UTF-8")
        assertTrue(geo.contains("\"FeatureCollection\""))
        assertTrue(geo.contains("[16.575, 49.2266]"))
    }

    // F6: ExternalGnssEngine NMEA GGA & RMC parser
    @Test
    fun testF6ExternalGnssNmeaParsing() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val eng = ExternalGnssEngine(ctx, CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        val ggaRaw = "\$GPGGA,123519,4913.5960,N,01634.5000,E,1,08,0.9,250.0,M,44.0,M,,*44"
        // Compute exact NMEA XOR checksum for test vector
        val body = ggaRaw.substringAfter('$').substringBefore('*')
        val cs = body.fold(0) { acc, ch -> acc xor ch.code }
        val validGga = "\$$body*" + String.format("%02X", cs)

        eng.processNmeaLine(validGga)
        val st = eng.state.value
        assertNotNull(st.latitude)
        assertNotNull(st.longitude)
        assertEquals(49.2266, st.latitude!!, 0.001)
        assertEquals(16.5750, st.longitude!!, 0.001)
        assertEquals(8, st.satellitesUsed)
    }

    // F7: 50m Coverage Grid aggregation & >= 3 sample filter in GeoJSON
    @Test
    fun testF7CoverageGridAndGeoJsonFilter() {
        val r1 = baseRecord(id = 1L, rsrp1 = -80)
        val r2 = baseRecord(id = 2L, rsrp1 = -84)
        val r3 = baseRecord(id = 3L, rsrp1 = -90)
        val sparse = baseRecord(id = 4L, lat = 49.3000, lon = 16.6000, rsrp1 = -75)

        val cells = SessionAnalytics.buildCoverageGridEntities(listOf(r1, r2, r3, sparse))
        assertEquals(2, cells.size)
        val denseCell = cells.first { it.sampleCount == 3 }
        assertEquals(-84f, denseCell.medianRsrp, 0.01f)

        val out = ByteArrayOutputStream()
        Exporter.writeCoverageGeoJsonToStream(cells, out)
        val json = out.toString("UTF-8")
        // Only >= 3 sampleCount polygons should be emitted (so medianRsrp -75.0 must NOT be included)
        assertTrue(json.contains("-84.0"))
        assertFalse(json.contains("-75.0"))
    }

    // F8: Session analytics (RAT share, RSRP histogram, handovers, outage, battery %/h) + CSV export
    @Test
    fun testF8SessionAnalyticsAndSummaryCsv() {
        val baseTs = 1_700_000_000_000L
        val recs = listOf(
            baseRecord(id = 1L, ts = baseTs, rsrp1 = -82, gen1 = "5G SA", ci1 = "1001", pci1 = 10).copy(batteryLevelPct = 90),
            baseRecord(id = 2L, ts = baseTs + 5_000L, rsrp1 = -88, gen1 = "4G LTE", ci1 = "1002", pci1 = 20).copy(batteryLevelPct = 89),
            baseRecord(id = 3L, ts = baseTs + 15_000L, rsrp1 = null, gen1 = "No Service", ci1 = "1002", pci1 = 20).copy(batteryLevelPct = 89),
            baseRecord(id = 4L, ts = baseTs + 75_000L, rsrp1 = -95, gen1 = "4G LTE", ci1 = "1002", pci1 = 20).copy(batteryLevelPct = 88)
        )
        val sess = LogSession(
            id = 1L,
            title = "Brno Loop",
            startTimeMs = baseTs,
            endTimeMs = baseTs + 75_000L,
            pointCount = recs.size,
            distanceMeters = 500.0
        )
        val summary = SessionAnalytics.computeSessionAnalytics(sess, recs)
        assertEquals(1, summary.sim1Handovers)
        assertEquals(1, summary.handoverPoints.size)
        assertTrue(summary.sim1TechShares.any { it.tech == "5G SA" })
        assertTrue(summary.sim1TechShares.any { it.tech == "4G" })
        assertTrue(summary.longestNoServiceSim1Sec >= 10.0)
        assertNotNull(summary.batteryDrainPctPerHour)
        assertEquals(10, summary.rsrpHistogramSim1.size)

        val csvOut = ByteArrayOutputStream()
        Exporter.writeSessionSummariesCsvToStream(listOf(summary), csvOut)
        val csv = csvOut.toString("UTF-8")
        assertTrue(csv.contains("Brno Loop"))
        assertTrue(csv.contains("Sim1Handovers"))
    }

    // F11: Raw GNSS Fix line & RINEX 3.03 header formatting
    @Test
    fun testF11RawGnssFormatting() {
        val loc = Location("gps").apply {
            latitude = 49.2266
            longitude = 16.5750
            altitude = 295.0
            speed = 10.5f
            accuracy = 3.2f
            time = 1_700_000_000_000L
        }
        val fixLine = RawGnssLogger.formatGnssLoggerFixLine(loc)
        assertTrue(fixLine.startsWith("Fix,gps,49.22660000,16.57500000"))

        val header = RawGnssLogger.formatRinexHeader(49.2266, 16.5750, 295.0, 1_384_035_200_000_000_000.0)
        assertTrue(header.contains("3.03           OBSERVATION DATA"))
        assertTrue(header.contains("END OF HEADER"))
    }

    // F13: Auto TA Calibration suggests 2x when median ~ 2.0 across >= 3 cells & >= 20 samples
    @Test
    fun testF13TaCalibrationStats() {
        val samples2x = (0 until 24).map { idx ->
            SessionAnalytics.TaCalSample("23001|${100 + (idx % 4)}", 1.98 + (idx % 3) * 0.02)
        }
        val stats = SessionAnalytics.computeTaCalibrationStats(samples2x)
        assertEquals(24, stats.sampleCount)
        assertEquals(4, stats.distinctCellCount)
        assertTrue(stats.suggestMode2)

        val samples1x = (0 until 24).map { idx ->
            SessionAnalytics.TaCalSample("23001|${100 + (idx % 4)}", 1.02)
        }
        assertFalse(SessionAnalytics.computeTaCalibrationStats(samples1x).suggestMode2)
    }

    // F14: Offline map tile count estimator enforces MAX_TILES_PER_REGION
    @Test
    fun testF14OfflineMapTileEstimator() {
        val small = OfflineMapManager.estimateTileCount(49.22, 49.23, 16.57, 16.58)
        assertFalse(small.exceedsLimit)
        assertTrue(small.tileCount > 0)

        val huge = OfflineMapManager.estimateTileCount(48.5, 51.0, 12.0, 18.8)
        assertTrue(huge.exceedsLimit)
        assertTrue(huge.tileCount > OfflineMapManager.MAX_TILES_PER_REGION)
    }

    // F15 & F18: Encrypted ZIP archive round-trip & CSV import round-trip
    @Test
    fun testF15F18EncryptedArchiveAndCsvImport() = runBlocking {
        val plain = "Hello Backup v1.10".toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        CryptoVaultManager.writeArchiveAuto(plain, "Secret123!", out)
        val encBytes = out.toByteArray()
        assertTrue(CryptoVaultManager.isEncryptedBackupStream(encBytes))

        var missingPwdCaught = false
        try {
            CryptoVaultManager.readArchiveBytes(ByteArrayInputStream(encBytes), null)
        } catch (se: SecurityException) {
            missingPwdCaught = (se.message == "ENCRYPTED_BACKUP_NEEDS_PASSWORD")
        }
        assertTrue(missingPwdCaught)

        val decrypted = CryptoVaultManager.readArchiveBytes(ByteArrayInputStream(encBytes), "Secret123!")
        assertArrayEquals(plain, decrypted)

        // CSV Export -> AppBackupManager.importSessionFromCsv round-trip in Room
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        try {
            val session = LogSession(
                id = 1L,
                title = "Field Test",
                startTimeMs = 1_700_000_000_000L,
                endTimeMs = 1_700_000_010_000L,
                pointCount = 1,
                distanceMeters = 50.0
            )
            val rec = baseRecord(id = 1L).copy(waypointNote = "Tunel", waypointType = WaypointType.MANUAL.code)
            val csvText = Exporter.exportToCsv(session, listOf(rec))
            val res = AppBackupManager.importSessionFromCsv(
                inputStream = ByteArrayInputStream(csvText.toByteArray(Charsets.UTF_8)),
                defaultTitle = "Fallback",
                telemetryDao = db.telemetryDao()
            )
            assertTrue(res.isSuccess)
            val newSessionId = res.getOrThrow()
            val imported = db.telemetryDao().getRecordsListForSession(newSessionId)
            assertEquals(1, imported.size)
            assertEquals(WaypointType.MANUAL.code, imported[0].waypointType)
            assertEquals("Tunel", imported[0].waypointNote)
        } finally {
            db.close()
        }
    }

    // SettingsDialog UI smoke test for new v1.10 controls
    @Test
    fun testV110SettingsDialogControlsDisplayed() {
        composeTestRule.setContent {
            SignalLoggerTheme(darkTheme = true) {
                SettingsDialog(
                    settings = LoggingSettings(),
                    lang = "CS",
                    onDismiss = {},
                    onSaveSettings = {}
                )
            }
        }
        composeTestRule.onNodeWithTag("settings_profile_auto").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_hysteresis_slider").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_voice_alerts_switch").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_external_gnss_switch").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_rinex_switch").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("clear_learned_cells_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_offline_map_only_switch").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_backup_zip_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_db_encryption_switch").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_biometric_lock_switch").performScrollTo().assertIsDisplayed()
    }

    // Regression test: MainActivity extends FragmentActivity and launches ActivityResultContracts permissionLauncher
    @Test
    fun testMainActivityStartupPermissionLauncherDoesNotCrash() {
        val controller = org.robolectric.Robolectric.buildActivity(MainActivity::class.java)
        val activity = controller.setup().get()
        assertNotNull(activity)
        controller.pause().stop().destroy()
    }

    // Verify 27-page User & Technical Manual rendering (CS & EN) across all pages onto real Canvas
    @Test
    fun testUserManualPdfGenerator20Pages() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("GNSS_Net_Logger_v1.11_Manual_CS.pdf", com.example.export.UserManualPdfGenerator.manualFilename(true))
        assertEquals("GNSS_Net_Logger_v1.11_Manual_EN.pdf", com.example.export.UserManualPdfGenerator.manualFilename(false))
        assertEquals(27, com.example.export.UserManualPdfGenerator.TOTAL_PAGES)

        for (isCs in listOf(true, false)) {
            val renderedPages = mutableListOf<Int>()
            com.example.export.UserManualPdfGenerator.renderPagesToSink(
                ctx,
                isCs,
                object : com.example.export.UserManualPdfGenerator.ManualPageSink {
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
                        val canvas = android.graphics.Canvas(bmp)
                        block(canvas)
                        renderedPages.add(pageNumber)
                        bmp.recycle()
                    }
                }
            )
            assertEquals((1..27).toList(), renderedPages)
        }
    }
}
