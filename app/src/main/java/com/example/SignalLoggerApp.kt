package com.example

import android.app.Application
import android.content.Context
import com.example.analytics.SessionAnalytics
import com.example.bts.BtsGeoUtils
import com.example.bts.BtsRepository
import com.example.bts.TaMultilateration
import com.example.data.db.AppDatabase
import com.example.export.RawGnssLogger
import com.example.model.AlertSoundMode
import com.example.model.AnomalySeverity
import com.example.model.AnomalyType
import com.example.model.BtsCoverage
import com.example.model.CellularAnomaly
import com.example.model.ChartPoint
import com.example.model.EnvironmentProfile
import com.example.model.GnssState
import com.example.model.LoggedFieldsSelection
import com.example.model.LogTriggerMode
import com.example.model.LoggingSettings
import com.example.model.MapTrailPoint
import com.example.model.SimCellInfo
import com.example.model.WaypointType
import com.example.security.BtsDensityResult
import com.example.security.GeohashUtils
import com.example.security.LearnedCellCheckResult
import com.example.security.LearnedCellEvaluator
import com.example.security.SecurityAlertNotifier
import com.example.security.SecurityMonitorEngine
import com.example.security.SkyGeometryValidator
import com.example.service.TelemetryLoggingService
import com.example.telemetry.CellularTelemetryEngine
import com.example.telemetry.DemoSimulationEngine
import com.example.telemetry.EnvironmentSensorEngine
import com.example.telemetry.ExternalGnssEngine
import com.example.telemetry.GnssTelemetryEngine
import com.example.telemetry.ThroughputEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class SignalLoggerApp : Application() {
    companion object {
        fun resolveIsCs(language: String): Boolean {
            return if (language == "SYSTEM") {
                Locale.getDefault().language.equals("cs", ignoreCase = true)
            } else {
                language != "EN"
            }
        }

        @Suppress("DEPRECATION")
        fun getAppVersionName(context: Context): String {
            return try {
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                info.versionName?.takeIf { it.isNotBlank() } ?: "1.12"
            } catch (_: Exception) {
                "1.12"
            }
        }
    }

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase
        get() = AppDatabase.getInstance(this)
    val btsRepository by lazy { BtsRepository(this, database.btsDao(), database) }
    val cellularEngine by lazy { CellularTelemetryEngine(this, applicationScope) }
    val gnssEngine by lazy { GnssTelemetryEngine(this, applicationScope) }
    val environmentEngine by lazy { EnvironmentSensorEngine(this) }
    val securityEngine by lazy { SecurityMonitorEngine(this, applicationScope) }
    val externalGnssEngine by lazy { ExternalGnssEngine(this, applicationScope) }
    val securityAlertNotifier by lazy { SecurityAlertNotifier(this) }
    val rawGnssLogger by lazy { RawGnssLogger(this) }
    val demoEngine by lazy { DemoSimulationEngine() }
    val throughputEngine by lazy { ThroughputEngine(this, applicationScope) }
    val taMultilateration by lazy { TaMultilateration(database.learnedBtsPositionDao()) }

    private val _settings = MutableStateFlow(LoggingSettings())
    val settings: StateFlow<LoggingSettings> = _settings.asStateFlow()

    private val deepScanActive = AtomicBoolean(false)
    private val btsDensityCache = ConcurrentHashMap<String, BtsDensityResult>()
    private val pendingDensityKeys = ConcurrentHashMap.newKeySet<String>()
    private val btsCoverageCache = ConcurrentHashMap<String, BtsCoverage>()
    private val pendingCoverageKeys = ConcurrentHashMap.newKeySet<String>()
    private val learnedCellCache = ConcurrentHashMap<String, LearnedCellCheckResult>()
    private val pendingLearnedKeys = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var isUiInForeground: Boolean = false
    private var wasDemoMode: Boolean = false
    private var wasLiveTelemetryRunning: Boolean = false

    private var demoLoopJob: Job? = null
    private var chartFeedJob: Job? = null

    val appVersionName: String by lazy { getAppVersionName(this) }

    override fun onCreate() {
        super.onCreate()

        // Configure osmdroid user agent & disk cache paths
        Configuration.getInstance().userAgentValue = "$packageName/$appVersionName"
        val osmDir = File(cacheDir, "osmdroid")
        if (!osmDir.exists()) osmDir.mkdirs()
        Configuration.getInstance().osmdroidBasePath = osmDir
        Configuration.getInstance().osmdroidTileCache = File(osmDir, "tiles")

        // Load preferences (including full field selections, TA mode, darkMapMode, audio alerts, v1.9 controls)
        val sp = getSharedPreferences("signal_logger_prefs", Context.MODE_PRIVATE)
        val isDemo = sp.getBoolean("is_demo_mode", false)
        val lang = sp.getString("language", "SYSTEM") ?: "SYSTEM"
        val triggerName = sp.getString("trigger_mode", "TIME") ?: "TIME"
        val triggerMode = runCatching { LogTriggerMode.valueOf(triggerName) }.getOrDefault(LogTriggerMode.TIME)
        val interval = sp.getInt("time_interval", 1)
        val dist = sp.getFloat("dist_threshold", 5f)
        val qnh = sp.getFloat("qnh_hpa", 1013.25f)
        // S5: One-time migration to default taMultiplierMode = 1
        val taMode = if (!sp.contains("ta_mode_migrated_v19")) {
            sp.edit()
                .putInt("ta_multiplier_mode", 1)
                .putBoolean("ta_mode_migrated_v19", true)
                .apply()
            1
        } else {
            sp.getInt("ta_multiplier_mode", 1)
        }
        val darkMap = sp.getBoolean("dark_map_mode", true)
        val audioAlerts = sp.getBoolean("audio_anomaly_alerts", false)
        val autoGeocode = sp.getBoolean("auto_geocode_bts", false) // S20: privacy-first default false
        val smartStationary = sp.getBoolean("smart_stationary_filter", true)
        val pingIntervalMs = sp.getLong("ping_interval_ms", 10_000L).coerceIn(2500L, 60_000L)
        val nrGnbMap = parseNrGnbMap(sp.getString("nr_gnb_id_len_map", "").orEmpty())
        val drivingMode = sp.getBoolean("driving_mode", false)
        val highContrastMode = sp.getBoolean("high_contrast_mode", false)
        val fontScaleMultiplier = sp.getFloat("font_scale_multiplier", 1.0f).coerceIn(1.0f, 1.5f)
        val keepScreenOn = sp.getBoolean("keep_screen_on", false)

        val fields = LoggedFieldsSelection(
            logGnss = sp.getBoolean("field_gnss", true),
            logCellularRf = sp.getBoolean("field_cellular_rf", true),
            logSensors = sp.getBoolean("field_sensors", true),
            logPing = sp.getBoolean("field_ping", true),
            logNeighbors = sp.getBoolean("field_neighbors", true),
            logBattery = sp.getBoolean("field_battery", true),
            logNmea = sp.getBoolean("field_nmea", false),
            logSpoofing = sp.getBoolean("field_spoofing", true),
            logRawGnssFile = sp.getBoolean("field_raw_gnss", false)
        )

        val envProfile = runCatching {
            EnvironmentProfile.valueOf(sp.getString("environment_profile", "AUTO") ?: "AUTO")
        }.getOrDefault(EnvironmentProfile.AUTO)
        val disabledChecks = sp.getStringSet("disabled_security_checks", emptySet())?.toSet() ?: emptySet()
        val alertHystSec = sp.getInt("alert_hysteresis_seconds", 5).coerceIn(0, 60)
        val alertSound = runCatching {
            AlertSoundMode.valueOf(sp.getString("alert_sound_mode", "VIBRATE") ?: "VIBRATE")
        }.getOrDefault(AlertSoundMode.VIBRATE)
        val extGnssEnabled = sp.getBoolean("external_gnss_enabled", false)
        val extGnssAddr = sp.getString("external_gnss_addr", "") ?: ""
        val extGnssName = sp.getString("external_gnss_name", "") ?: ""
        val offlineMapOnly = sp.getBoolean("offline_map_only", false)
        val voiceAlertsEnabled = sp.getBoolean("voice_alerts_enabled", false)
        val rawGnssRinex = sp.getBoolean("raw_gnss_rinex_enabled", false)
        val localEnc = sp.getBoolean("local_encryption_enabled", false)
        val bioLock = sp.getBoolean("biometric_lock_enabled", false)
        val offlineCacheMb = sp.getInt("offline_tile_cache_max_mb", 500).let {
            if (it in setOf(200, 500, 1000)) it else 500
        }
        val mbtilesPath = sp.getString("imported_mbtiles_path", "") ?: ""
        val mbtilesName = sp.getString("imported_mbtiles_name", "") ?: ""
        val lockTimeoutSec = sp.getInt("lock_timeout_seconds", 0).let {
            if (it in setOf(0, 60, 300)) it else 0
        }
        val hideRecents = sp.getBoolean("hide_in_recents", false)
        val pingEnabled = sp.getBoolean("ping_enabled", true)
        val pingHost = sp.getString("ping_host", "8.8.8.8")?.takeIf { it.isNotBlank() } ?: "8.8.8.8"
        val sntpEnabled = sp.getBoolean("sntp_enabled", true)
        val no3gRaw = sp.getString("no_3g_plmn_prefixes", "230") ?: "230"
        val no3gPrefixes = no3gRaw.split(",").map { it.filter { ch -> ch.isDigit() } }.filter { it.isNotEmpty() }.toSet()
        val gnssFullTrackingMode = sp.getString("gnss_full_tracking_mode", "ON_LOGGING") ?: "ON_LOGGING"
        val almanacCheckEnabled = sp.getBoolean("almanac_check_enabled", true)
        val btsCoverageMode = sp.getString("bts_coverage_mode", "AUTO") ?: "AUTO"
        val taLearningEnabled = sp.getBoolean("ta_learning_enabled", false)
        val audioCellChangeBeep = sp.getBoolean("audio_cell_change_beep", false)
        val tputServerUrl = sp.getString("throughput_server_url", ThroughputEngine.DEFAULT_SERVER)?.takeIf { it.isNotBlank() } ?: ThroughputEngine.DEFAULT_SERVER
        val tputBackupUrl = sp.getString("throughput_backup_url", "") ?: ""
        val tputTargetKbps = sp.getInt("throughput_target_kbps", 1000).coerceIn(64, 50_000)
        val tputDataLimitMb = sp.getInt("throughput_data_limit_mb", 500).coerceIn(10, 10_000)
        val tputConfirmRoaming = sp.getBoolean("throughput_confirm_roaming", true)
        val iperfHost = sp.getString("iperf_server_host", "") ?: ""
        val iperfPort = sp.getInt("iperf_server_port", 5201).coerceIn(1, 65535)
        val iperfUdp = sp.getBoolean("iperf_use_udp", false)

        applyTileCacheLimits(offlineCacheMb)

        val loaded = LoggingSettings(
            triggerMode = triggerMode,
            timeIntervalSeconds = interval,
            distanceThresholdMeters = dist,
            taMultiplierMode = taMode,
            isDemoMode = isDemo,
            language = lang,
            qnhHpa = qnh,
            darkMapMode = darkMap,
            audioAnomalyAlerts = audioAlerts,
            autoGeocodeBts = autoGeocode,
            smartStationaryFilter = smartStationary,
            pingIntervalMs = pingIntervalMs,
            nrGnbIdLenByPlmn = nrGnbMap,
            drivingMode = drivingMode,
            highContrastMode = highContrastMode,
            fontScaleMultiplier = fontScaleMultiplier,
            keepScreenOn = keepScreenOn,
            fieldsSelection = fields,
            environmentProfile = envProfile,
            disabledSecurityChecks = disabledChecks,
            alertHysteresisSeconds = alertHystSec,
            alertSoundMode = alertSound,
            externalGnssEnabled = extGnssEnabled,
            externalGnssDeviceAddress = extGnssAddr,
            externalGnssDeviceName = extGnssName,
            offlineMapOnly = offlineMapOnly,
            voiceAlertsEnabled = voiceAlertsEnabled,
            rawGnssRinexEnabled = rawGnssRinex,
            localEncryptionEnabled = localEnc,
            biometricLockEnabled = bioLock,
            offlineTileCacheMaxMb = offlineCacheMb,
            importedMbtilesPath = mbtilesPath,
            importedMbtilesName = mbtilesName,
            lockTimeoutSeconds = lockTimeoutSec,
            hideInRecents = hideRecents,
            pingEnabled = pingEnabled,
            pingHost = pingHost,
            sntpEnabled = sntpEnabled,
            no3gPlmnPrefixes = no3gPrefixes,
            gnssFullTrackingMode = gnssFullTrackingMode,
            almanacCheckEnabled = almanacCheckEnabled,
            btsCoverageMode = btsCoverageMode,
            taLearningEnabled = taLearningEnabled,
            audioCellChangeBeep = audioCellChangeBeep,
            throughputServerUrl = tputServerUrl,
            throughputBackupUrl = tputBackupUrl,
            throughputTargetKbps = tputTargetKbps,
            throughputDataLimitMb = tputDataLimitMb,
            throughputConfirmRoaming = tputConfirmRoaming,
            iperfServerHost = iperfHost,
            iperfServerPort = iperfPort,
            iperfUseUdp = iperfUdp
        )
        _settings.value = loaded
        wasDemoMode = loaded.isDemoMode

        // Initialize DB first so DbOpenState is known before background writes
        val initialDb = database
        if (AppDatabase.dbOpenState.value != AppDatabase.DbOpenState.KEY_UNAVAILABLE) {
            // T2: Close any orphan open sessions left after process death / crash
            applicationScope.launch(Dispatchers.IO) {
                try {
                    val dao = initialDb.telemetryDao()
                    val openSessions = dao.getOpenSessions()
                    for (session in openSessions) {
                        val lastTs = dao.getLastRecordTimestampForSession(session.id)
                        val cnt = dao.getRecordCountForSession(session.id)
                        dao.updateSession(
                            session.copy(
                                endTimeMs = lastTs ?: session.startTimeMs,
                                pointCount = cnt
                            )
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }

            applicationScope.launch {
                btsRepository.seedBundledSampleIfNeeded()
            }
        }

        // S1: Provide cached async BTS density/TAC lookup to SecurityMonitorEngine
        securityEngine.setBtsDensityLookup { plmn, tac, ci, hasMatch, lat, lon ->
            val latBucket = (lat * 200.0).toInt()
            val lonBucket = (lon * 200.0).toInt()
            val key = "$plmn|$tac|$ci|$hasMatch|$latBucket|$lonBucket"
            btsDensityCache[key]?.let { return@setBtsDensityLookup it }

            if (pendingDensityKeys.add(key)) {
                applicationScope.launch(Dispatchers.IO) {
                    try {
                        val res = btsRepository.getDenseCellAndTacStatus(
                            plmnRaw = plmn,
                            tacRaw = tac,
                            ciRaw = ci,
                            hasMatch = hasMatch,
                            lat = lat,
                            lon = lon
                        )
                        if (btsDensityCache.size > 200) {
                            btsDensityCache.clear()
                        }
                        btsDensityCache[key] = res
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    } finally {
                        pendingDensityKeys.remove(key)
                    }
                }
            }
            BtsDensityResult()
        }

        // F1: Provide cached async learned-cell lookup to SecurityMonitorEngine
        securityEngine.setLearnedCellLookup { sim, lat, lon ->
            val plmn = BtsGeoUtils.normalizeCzechOperatorPlmn(sim.plmn)
                ?: BtsGeoUtils.normalizeCzechOperatorPlmn(sim.operatorAlpha)
                ?: sim.plmn.filter { it.isDigit() }.takeIf { it.length >= 5 }
                ?: return@setLearnedCellLookup LearnedCellCheckResult()
            val geohash6 = GeohashUtils.encode(lat, lon, 6)
            val key = "$plmn|${sim.ci}|${sim.pci}|${sim.tac}|${sim.earfcnOrArfcn}|$geohash6"
            learnedCellCache[key]?.let { return@setLearnedCellLookup it }

            if (pendingLearnedKeys.add(key)) {
                applicationScope.launch(Dispatchers.IO) {
                    try {
                        val obsDao = database.cellObservationDao()
                        val grids = GeohashUtils.selfAndNeighbors(lat, lon, 6)
                        val areaObs = obsDao.findByPlmnInGrids(plmn, grids)
                        val ciLong = sim.ci.toLongOrNull()
                        val sameCiObs = if (ciLong != null && ciLong > 0L) {
                            obsDao.findByPlmnAndCi(plmn, ciLong)
                        } else emptyList()
                        val evaluated = LearnedCellEvaluator.evaluate(
                            plmn = plmn,
                            ciLong = ciLong,
                            pci = sim.pci,
                            tac = sim.tac.toIntOrNull() ?: 0,
                            arfcn = sim.earfcnOrArfcn,
                            areaObs = areaObs,
                            sameCiObs = sameCiObs
                        )
                        if (learnedCellCache.size > 400) {
                            learnedCellCache.clear()
                        }
                        learnedCellCache[key] = evaluated
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    } finally {
                        pendingLearnedKeys.remove(key)
                    }
                }
            }
            LearnedCellCheckResult()
        }

        // F3, F4, F5, F6, F13, F17 wiring into SecurityMonitorEngine
        securityEngine.setAlertNotifier(securityAlertNotifier)
        securityEngine.attachIncidentDao(database.securityIncidentDao())
        securityEngine.setActiveSessionIdProvider { TelemetryLoggingService.activeSessionId.value }
        securityEngine.setTaCalibrationCallback { sim, gnss ->
            SessionAnalytics.recordTaCalibrationSampleIfEligible(
                this@SignalLoggerApp,
                sim,
                gnss.hasFix,
                gnss.horizontalAccuracyM
            )
        }
        securityEngine.configureSettings(
            profile = loaded.environmentProfile,
            disabledChecks = loaded.disabledSecurityChecks,
            hysteresisSeconds = loaded.alertHysteresisSeconds,
            soundMode = loaded.alertSoundMode,
            isCs = resolveIsCs(loaded.language)
        )
        securityEngine.configureNetworkOptions(
            pingEnabled = loaded.pingEnabled && loaded.fieldsSelection.logPing,
            sntpEnabled = loaded.sntpEnabled
        )
        securityEngine.configureNo3gPlmnPrefixes(loaded.no3gPlmnPrefixes)
        securityEngine.setBtsCoverageMode(loaded.btsCoverageMode)
        securityEngine.setAlmanacCheckEnabled(loaded.almanacCheckEnabled)
        securityEngine.setBtsCoverageLookup { plmn, lat, lon ->
            val key = "$plmn|${(lat * 100.0).toInt()}|${(lon * 100.0).toInt()}"
            btsCoverageCache[key]?.let { return@setBtsCoverageLookup it }
            if (pendingCoverageKeys.add(key)) {
                applicationScope.launch(Dispatchers.IO) {
                    try {
                        val cov = btsRepository.coverageAt(plmn, lat, lon)
                        if (btsCoverageCache.size > 100) btsCoverageCache.clear()
                        btsCoverageCache[key] = cov
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    } finally {
                        pendingCoverageKeys.remove(key)
                    }
                }
            }
            BtsCoverage.NONE
        }
        throughputEngine.setOnActiveStateChanged { active ->
            cellularEngine.setThroughputTestActive(active)
            securityEngine.setThroughputTestActive(active)
        }
        throughputEngine.setOnSpeedtestWaypoint { summary ->
            if (TelemetryLoggingService.isLogging.value) {
                val i = android.content.Intent(this, TelemetryLoggingService::class.java).apply {
                    action = TelemetryLoggingService.ACTION_ADD_WAYPOINT
                    putExtra(TelemetryLoggingService.EXTRA_WAYPOINT_NOTE, summary)
                    putExtra(TelemetryLoggingService.EXTRA_WAYPOINT_TYPE, WaypointType.SPEEDTEST.code)
                }
                runCatching { startService(i) }
            }
        }
        gnssEngine.setEnvironmentProfile(loaded.environmentProfile)
        gnssEngine.setFullTrackingMode(loaded.gnssFullTrackingMode)
        gnssEngine.setLoggingActive(TelemetryLoggingService.isLogging.value)
        com.example.bts.BtsGeocoder.setAppVersion(getAppVersionName(this))
        if (!loaded.isDemoMode && loaded.almanacCheckEnabled) {
            applicationScope.launch(Dispatchers.IO) {
                try {
                    SkyGeometryValidator.refreshAlmanacIfDue(this@SignalLoggerApp)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }
        }
        applicationScope.launch {
            externalGnssEngine.state.collect { extState ->
                securityEngine.setExternalGnssState(extState)
            }
        }

        cellularEngine.setBtsEnricher { sim ->
            enrichSimCell(sim, gnssEngine.gnssState.value, _settings.value.isDemoMode)
        }

        environmentEngine.setQnh(loaded.qnhHpa)
        cellularEngine.setTaMultiplierMode(loaded.taMultiplierMode)
        cellularEngine.setPingIntervalMs(loaded.pingIntervalMs)
        cellularEngine.setPingHost(loaded.pingHost)
        cellularEngine.setNrGnbIdLenByPlmn(loaded.nrGnbIdLenByPlmn)
        reconcileEngines()
    }

    fun clearBtsDensityCache() {
        btsDensityCache.clear()
        pendingDensityKeys.clear()
        btsCoverageCache.clear()
        pendingCoverageKeys.clear()
        learnedCellCache.clear()
        pendingLearnedKeys.clear()
        btsRepository.invalidateCoverageCache()
    }

    private suspend fun enrichSimCell(
        sim: SimCellInfo,
        gnss: GnssState,
        isDemo: Boolean
    ): SimCellInfo {
        val currentSettings = _settings.value
        val match = btsRepository.matchSimCell(
            sim = sim,
            ueLat = gnss.latitude,
            ueLon = gnss.longitude,
            hasGnssFix = gnss.hasFix,
            isDemoMode = isDemo,
            nrGnbIdLenByPlmn = currentSettings.nrGnbIdLenByPlmn
        )
        if (match == null) {
            if (currentSettings.autoGeocodeBts && !isDemo && sim.isServing) {
                applicationScope.launch {
                    btsRepository.resolveUnknownCellViaBeaconDb(sim, currentSettings.nrGnbIdLenByPlmn)
                }
            }
            return sim
        }

        if (currentSettings.autoGeocodeBts && !isDemo && match.latitude == null && (match.locationName.isNotBlank() || match.cellId > 0L)) {
            applicationScope.launch {
                btsRepository.geocodeSiteIfNotAttempted(
                    plmn = match.operatorPlmn,
                    cellId = match.cellId,
                    enodebId = match.enodebId,
                    locationName = match.locationName,
                    tac = match.dbTac,
                    band = match.dbBand
                )
            }
        }

        val updatedAnomalies = if (match.pciMismatch || match.tacMismatch) {
            val isCs = resolveIsCs(currentSettings.language)
            val details = buildList {
                if (match.pciMismatch) add("PCI ${sim.pci} ≠ DB ${match.dbPci}")
                if (match.tacMismatch) add("TAC ${sim.tac} ≠ DB ${match.dbTac}")
            }.joinToString(", ")
            val extra = CellularAnomaly(
                type = AnomalyType.BTS_DB_MISMATCH,
                severity = AnomalySeverity.WARNING,
                title = if (isCs) "Nesoulad s databází BTS ($details)" else "BTS Database Mismatch ($details)",
                description = if (isCs) {
                    "Identifikátor buňky (${match.cellId}) souhlasí se známou BTS (${match.locationName}), ale PCI/TAC neodpovídá záznamu."
                } else {
                    "Cell ID (${match.cellId}) matches known site (${match.locationName}), but live PCI/TAC differs from database."
                }
            )
            if (sim.anomalies.any { it.type == AnomalyType.BTS_DB_MISMATCH }) sim.anomalies else sim.anomalies + extra
        } else {
            sim.anomalies
        }

        return sim.copy(btsMatch = match, anomalies = updatedAnomalies)
    }

    fun setUiInForeground(inForeground: Boolean) {
        isUiInForeground = inForeground
        reconcileEngines()
    }

    @Synchronized
    fun reconcileEngines() {
        val current = _settings.value
        if (wasDemoMode != current.isDemoMode) {
            wasDemoMode = current.isDemoMode
            gnssEngine.resetState()
            cellularEngine.resetState()
            environmentEngine.resetToLiveDefaults()
            securityEngine.resetSessionBaselines()
            TelemetryLoggingService.clearLiveMapTrail()
            TelemetryLoggingService.clearRecentChartPoints()
        }

        val loggingActive = TelemetryLoggingService.isLogging.value
        val needsTelemetry = isUiInForeground || loggingActive
        val isLiveNow = needsTelemetry && !current.isDemoMode

        cellularEngine.setActivityContext(isUiInForeground, loggingActive)
        cellularEngine.setPingIntervalMs(current.pingIntervalMs)
        cellularEngine.setPingHost(current.pingHost)
        cellularEngine.setNrGnbIdLenByPlmn(current.nrGnbIdLenByPlmn)
        securityEngine.configureNetworkOptions(
            pingEnabled = current.pingEnabled && current.fieldsSelection.logPing,
            sntpEnabled = current.sntpEnabled
        )
        environmentEngine.setLowPowerMode(!isUiInForeground)

        if (isLiveNow) {
            if (!wasLiveTelemetryRunning) {
                securityEngine.resetSessionBaselines(preserveNtp = true)
            }
            cellularEngine.setTaMultiplierMode(current.taMultiplierMode)
            cellularEngine.setPingEnabled(current.pingEnabled && current.fieldsSelection.logPing)
            cellularEngine.start()
            gnssEngine.start()
            environmentEngine.start()
            throughputEngine.startPassiveMonitor()
            externalGnssEngine.configure(
                enabled = current.externalGnssEnabled,
                address = current.externalGnssDeviceAddress,
                deviceName = current.externalGnssDeviceName
            )
        } else {
            cellularEngine.stop()
            gnssEngine.stop()
            environmentEngine.stop()
            throughputEngine.stopPassiveMonitor()
            externalGnssEngine.stop()
        }
        wasLiveTelemetryRunning = isLiveNow

        if (needsTelemetry && current.isDemoMode) {
            startDemoLoop()
        } else {
            demoLoopJob?.cancel()
            demoLoopJob = null
        }

        if (needsTelemetry) {
            startChartFeedLoop()
        } else {
            chartFeedJob?.cancel()
            chartFeedJob = null
        }
    }

    private fun startDemoLoop() {
        if (demoLoopJob?.isActive == true) return
        demoLoopJob = applicationScope.launch {
            while (isActive && _settings.value.isDemoMode && (isUiInForeground || TelemetryLoggingService.isLogging.value)) {
                val step = demoEngine.nextSimulationStep(_settings.value.taMultiplierMode)
                val demoGnss = step.first
                val enrichedSim1 = enrichSimCell(step.second.sim1, demoGnss, isDemo = true)
                val enrichedSim2 = enrichSimCell(step.second.sim2, demoGnss, isDemo = true)
                gnssEngine.updateDemoState(demoGnss)
                cellularEngine.updateDemoData(enrichedSim1, enrichedSim2, step.second.pingRttMs)
                environmentEngine.updateDemoPressure(step.third.pressureHpa ?: 1013.25f, step.third.baseQnhHpa)
                val m = step.third.motion
                environmentEngine.updateDemoMotion(m.accelX, m.accelY, m.accelZ, m.gyroX, m.gyroY, m.gyroZ, m.compassAzimuthDeg)
                delay(1000)
            }
        }
    }

    private fun startChartFeedLoop() {
        if (chartFeedJob?.isActive == true) return
        chartFeedJob = applicationScope.launch {
            while (isActive && (isUiInForeground || TelemetryLoggingService.isLogging.value)) {
                if (!_settings.value.isDemoMode) {
                    gnssEngine.checkFixTimeout()
                }
                val c = cellularEngine.cellularState.value
                val g = gnssEngine.gnssState.value
                val e = environmentEngine.envState.value
                val now = System.currentTimeMillis()

                securityEngine.evaluateNow(
                    gnss = g,
                    cellular = c,
                    env = e,
                    isDemoMode = _settings.value.isDemoMode
                )

                // T16: Only feed live map trail & chart points here when service is NOT logging
                if (!TelemetryLoggingService.isLogging.value) {
                    if (g.hasFix && (g.latitude != 0.0 || g.longitude != 0.0)) {
                        val suppressStationaryTrail = !_settings.value.isDemoMode &&
                            _settings.value.smartStationaryFilter &&
                            e.motion.isStationary
                        val lastTrail = TelemetryLoggingService.liveMapTrail.value.lastOrNull()
                        val shouldAddTrail = if (!suppressStationaryTrail || lastTrail == null) {
                            true
                        } else {
                            val distM = com.example.bts.BtsGeoUtils.haversineDistanceMeters(
                                lastTrail.latitude,
                                lastTrail.longitude,
                                g.latitude,
                                g.longitude
                            )
                            distM >= maxOf(6.0, g.horizontalAccuracyM * 1.8)
                        }
                        val tp = throughputEngine.state.value
                        if (shouldAddTrail) {
                            TelemetryLoggingService.addMapTrailPoint(
                                MapTrailPoint(
                                    latitude = g.latitude,
                                    longitude = g.longitude,
                                    sim1Rsrp = c.sim1.rsrp,
                                    sim2Rsrp = c.sim2.rsrp,
                                    speedKmh = g.speedKmh,
                                    satellitesUsed = g.satellitesUsedInFix,
                                    satellitesInView = g.satellitesInView,
                                    pdop = g.pdop,
                                    timestampMs = now,
                                    horizontalAccuracyM = g.horizontalAccuracyM,
                                    tputDlKbps = tp.dlKbps,
                                    tputTargetKbps = if (tp.isRunning) tp.targetKbps.toFloat() else null,
                                    tputStallMs = tp.stallMs.takeIf { it > 0L }
                                )
                            )
                        }
                    }

                    val tp = throughputEngine.state.value
                    TelemetryLoggingService.addChartPoint(
                        ChartPoint(
                            timestampMs = now,
                            rsrp = c.sim1.rsrp?.toFloat(),
                            rsrpSim2 = c.sim2.rsrp?.toFloat(),
                            sinrSim1 = c.sim1.sinr,
                            sinrSim2 = c.sim2.sinr,
                            speedKmh = if (g.hasFix) g.speedKmh else 0f,
                            satCount = g.satellitesUsedInFix,
                            satInViewCount = g.satellitesInView,
                            pdop = if (g.hasFix && g.satellitesUsedInFix >= 4 && g.pdop > 0f && g.pdop < 9.0f) g.pdop else null,
                            agcScore = g.agcInterferenceScore,
                            pingMs = c.pingRttMs?.toFloat(),
                            accelMagnitude = e.motion.accelMagnitude,
                            gyroZ = e.motion.gyroZ,
                            compassAzimuth = e.motion.compassAzimuthDeg,
                            batteryTempC = e.battery.temperatureC,
                            sim1Operator = c.sim1.displayName.ifBlank { "SIM 1" },
                            sim2Operator = c.sim2.displayName.ifBlank { "SIM 2" },
                            tputDlKbps = tp.dlKbps,
                            tputUlKbps = tp.ulKbps,
                            tputTargetKbps = if (tp.isRunning) tp.targetKbps.toFloat() else null,
                            mobileRxKbps = tp.mobileRxKbps,
                            mobileTxKbps = tp.mobileTxKbps
                        )
                    )
                }
                delay(1000)
            }
        }
    }

    fun runDeepSecurityScan() {
        if (!deepScanActive.compareAndSet(false, true)) return
        applicationScope.launch {
            securityEngine.setDeepScanActive(true)
            try {
                if (!_settings.value.isDemoMode) {
                    cellularEngine.requestImmediateRefresh()
                    securityEngine.syncNtpNow(force = true)
                    delay(950)
                } else {
                    delay(450)
                }
                securityEngine.evaluateNow(
                    gnss = gnssEngine.gnssState.value,
                    cellular = cellularEngine.cellularState.value,
                    env = environmentEngine.envState.value,
                    isDemoMode = _settings.value.isDemoMode
                )
            } finally {
                securityEngine.setDeepScanActive(false, completedEpochMs = System.currentTimeMillis())
                deepScanActive.set(false)
            }
        }
    }

    fun updateSettings(newSettings: LoggingSettings) {
        _settings.value = newSettings
        val sp = getSharedPreferences("signal_logger_prefs", Context.MODE_PRIVATE)
        sp.edit()
            .putBoolean("is_demo_mode", newSettings.isDemoMode)
            .putString("language", newSettings.language)
            .putString("trigger_mode", newSettings.triggerMode.name)
            .putInt("time_interval", newSettings.timeIntervalSeconds)
            .putFloat("dist_threshold", newSettings.distanceThresholdMeters)
            .putFloat("qnh_hpa", newSettings.qnhHpa)
            .putInt("ta_multiplier_mode", newSettings.taMultiplierMode)
            .putBoolean("ta_mode_migrated_v19", true)
            .putBoolean("dark_map_mode", newSettings.darkMapMode)
            .putBoolean("audio_anomaly_alerts", newSettings.audioAnomalyAlerts)
            .putBoolean("auto_geocode_bts", newSettings.autoGeocodeBts)
            .putBoolean("smart_stationary_filter", newSettings.smartStationaryFilter)
            .putLong("ping_interval_ms", newSettings.pingIntervalMs)
            .putString("nr_gnb_id_len_map", serializeNrGnbMap(newSettings.nrGnbIdLenByPlmn))
            .putBoolean("driving_mode", newSettings.drivingMode)
            .putBoolean("high_contrast_mode", newSettings.highContrastMode)
            .putFloat("font_scale_multiplier", newSettings.fontScaleMultiplier)
            .putBoolean("keep_screen_on", newSettings.keepScreenOn)
            .putBoolean("field_gnss", newSettings.fieldsSelection.logGnss)
            .putBoolean("field_cellular_rf", newSettings.fieldsSelection.logCellularRf)
            .putBoolean("field_neighbors", newSettings.fieldsSelection.logNeighbors)
            .putBoolean("field_sensors", newSettings.fieldsSelection.logSensors)
            .putBoolean("field_battery", newSettings.fieldsSelection.logBattery)
            .putBoolean("field_ping", newSettings.fieldsSelection.logPing)
            .putBoolean("field_nmea", newSettings.fieldsSelection.logNmea)
            .putBoolean("field_spoofing", newSettings.fieldsSelection.logSpoofing)
            .putBoolean("field_raw_gnss", newSettings.fieldsSelection.logRawGnssFile)
            .putString("environment_profile", newSettings.environmentProfile.name)
            .putStringSet("disabled_security_checks", newSettings.disabledSecurityChecks)
            .putInt("alert_hysteresis_seconds", newSettings.alertHysteresisSeconds)
            .putString("alert_sound_mode", newSettings.alertSoundMode.name)
            .putBoolean("external_gnss_enabled", newSettings.externalGnssEnabled)
            .putString("external_gnss_addr", newSettings.externalGnssDeviceAddress)
            .putString("external_gnss_name", newSettings.externalGnssDeviceName)
            .putBoolean("offline_map_only", newSettings.offlineMapOnly)
            .putBoolean("voice_alerts_enabled", newSettings.voiceAlertsEnabled)
            .putBoolean("raw_gnss_rinex_enabled", newSettings.rawGnssRinexEnabled)
            .putBoolean("local_encryption_enabled", newSettings.localEncryptionEnabled)
            .putBoolean("biometric_lock_enabled", newSettings.biometricLockEnabled)
            .putInt("offline_tile_cache_max_mb", newSettings.offlineTileCacheMaxMb)
            .putString("imported_mbtiles_path", newSettings.importedMbtilesPath)
            .putString("imported_mbtiles_name", newSettings.importedMbtilesName)
            .putInt("lock_timeout_seconds", newSettings.lockTimeoutSeconds)
            .putBoolean("hide_in_recents", newSettings.hideInRecents)
            .putBoolean("ping_enabled", newSettings.pingEnabled)
            .putString("ping_host", newSettings.pingHost)
            .putBoolean("sntp_enabled", newSettings.sntpEnabled)
            .putString("no_3g_plmn_prefixes", newSettings.no3gPlmnPrefixes.joinToString(","))
            .putString("gnss_full_tracking_mode", newSettings.gnssFullTrackingMode)
            .putBoolean("almanac_check_enabled", newSettings.almanacCheckEnabled)
            .putString("bts_coverage_mode", newSettings.btsCoverageMode)
            .putBoolean("ta_learning_enabled", newSettings.taLearningEnabled)
            .putBoolean("audio_cell_change_beep", newSettings.audioCellChangeBeep)
            .putString("throughput_server_url", newSettings.throughputServerUrl)
            .putString("throughput_backup_url", newSettings.throughputBackupUrl)
            .putInt("throughput_target_kbps", newSettings.throughputTargetKbps)
            .putInt("throughput_data_limit_mb", newSettings.throughputDataLimitMb)
            .putBoolean("throughput_confirm_roaming", newSettings.throughputConfirmRoaming)
            .putString("iperf_server_host", newSettings.iperfServerHost)
            .putInt("iperf_server_port", newSettings.iperfServerPort)
            .putBoolean("iperf_use_udp", newSettings.iperfUseUdp)
            .apply()

        applyTileCacheLimits(newSettings.offlineTileCacheMaxMb)
        environmentEngine.setQnh(newSettings.qnhHpa)
        cellularEngine.setTaMultiplierMode(newSettings.taMultiplierMode)
        cellularEngine.setPingIntervalMs(newSettings.pingIntervalMs)
        cellularEngine.setPingHost(newSettings.pingHost)
        cellularEngine.setNrGnbIdLenByPlmn(newSettings.nrGnbIdLenByPlmn)
        securityEngine.configureSettings(
            profile = newSettings.environmentProfile,
            disabledChecks = newSettings.disabledSecurityChecks,
            hysteresisSeconds = newSettings.alertHysteresisSeconds,
            soundMode = newSettings.alertSoundMode,
            isCs = resolveIsCs(newSettings.language)
        )
        securityEngine.configureNetworkOptions(
            pingEnabled = newSettings.pingEnabled && newSettings.fieldsSelection.logPing,
            sntpEnabled = newSettings.sntpEnabled
        )
        securityEngine.configureNo3gPlmnPrefixes(newSettings.no3gPlmnPrefixes)
        securityEngine.setBtsCoverageMode(newSettings.btsCoverageMode)
        securityEngine.setAlmanacCheckEnabled(newSettings.almanacCheckEnabled)
        gnssEngine.setEnvironmentProfile(newSettings.environmentProfile)
        gnssEngine.setFullTrackingMode(newSettings.gnssFullTrackingMode)
        if (!newSettings.isDemoMode && newSettings.almanacCheckEnabled && !SkyGeometryValidator.hasAlmanacLoaded()) {
            applicationScope.launch(Dispatchers.IO) {
                try {
                    SkyGeometryValidator.refreshAlmanacIfDue(this@SignalLoggerApp)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }
        }
        reconcileEngines()
    }

    private fun applyTileCacheLimits(maxMb: Int) {
        val clampedMb = maxMb.coerceIn(50, 2000).toLong()
        val maxBytes = clampedMb * 1024L * 1024L
        Configuration.getInstance().tileFileSystemCacheMaxBytes = maxBytes
        Configuration.getInstance().tileFileSystemCacheTrimBytes = (maxBytes * 80L) / 100L
    }

    @Synchronized
    fun shutdownApp() {
        isUiInForeground = false
        wasLiveTelemetryRunning = false
        demoLoopJob?.cancel()
        chartFeedJob?.cancel()
        cellularEngine.stop()
        gnssEngine.stop()
        environmentEngine.stop()
        throughputEngine.stop("shutdown")
        throughputEngine.stopPassiveMonitor()
        externalGnssEngine.stop()
        rawGnssLogger.stopSession()
        securityAlertNotifier.shutdown()
        gnssEngine.resetState()
        cellularEngine.resetState()
        environmentEngine.resetToLiveDefaults()
        securityEngine.resetSessionBaselines(preserveNtp = false)
        securityEngine.clearIncidents()
    }

    private fun parseNrGnbMap(raw: String): Map<String, Int> {
        if (raw.isBlank()) return emptyMap()
        val map = mutableMapOf<String, Int>()
        raw.split(";").forEach { entry ->
            val parts = entry.split("=")
            if (parts.size == 2) {
                val plmn = parts[0].trim()
                val len = parts[1].trim().toIntOrNull()?.coerceIn(22, 32)
                if (plmn.isNotBlank() && len != null) {
                    map[plmn] = len
                }
            }
        }
        return map
    }

    private fun serializeNrGnbMap(map: Map<String, Int>): String =
        map.entries.joinToString(";") { "${it.key}=${it.value.coerceIn(22, 32)}" }
}
