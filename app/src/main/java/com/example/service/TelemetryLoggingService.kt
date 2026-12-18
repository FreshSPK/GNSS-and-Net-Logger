package com.example.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.GnssMeasurementsEvent
import android.location.GnssStatus
import android.location.Location
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.SignalLoggerApp
import com.example.analytics.SessionAnalytics
import com.example.bts.BtsGeoUtils
import com.example.data.db.CellObservationEntity
import com.example.data.db.LogSession
import com.example.data.db.TelemetryDao
import com.example.data.db.TelemetryRecord
import com.example.model.AnomalySeverity
import com.example.model.ChartPoint
import com.example.model.LogTriggerMode
import com.example.model.LoggingSettings
import com.example.model.MapTrailPoint
import com.example.model.ThreatSeverity
import com.example.model.WaypointType
import com.example.security.GeohashUtils
import com.example.telemetry.GnssTelemetryEngine
import com.example.widget.TelemetryWidgetProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.*

data class LogTriggerDecision(
    val shouldLog: Boolean,
    val isStationaryHold: Boolean
)

class TelemetryLoggingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sessionMutex = Mutex()
    private val pendingRecords = mutableListOf<TelemetryRecord>()
    private var lastBufferFlushElapsedMs: Long = 0L

    private var wakeLock: PowerManager.WakeLock? = null
    private var logLoopJob: Job? = null
    private var toneGenerator: ToneGenerator? = null

    private var currentSessionId: Long? = null
    private var currentSession: LogSession? = null
    private var lastLoggedLocation: Location? = null
    private var lastLogTimestampMs: Long = 0
    private var loggedCount = 0
    private var totalDistanceM = 0.0
    private var maxSpeedKmh = 0.0
    private var rsrpSum = 0.0
    private var rsrpCount = 0
    private var lastSim1Pci: Int = -1
    private var lastSim1CellId: String = ""
    private var lastSim1Tac: String = ""
    private var lastSim1Band: String = ""
    private var lastSim1TechGroup: String = ""
    private var lastSim2Pci: Int = -1
    private var lastSim2CellId: String = ""
    private var lastSim2Tac: String = ""
    private var lastAnomalyAlertMs: Long = 0L
    private var lastCellBeepElapsedMs: Long = 0L
    private var lastWakeLockRenewElapsedMs: Long = 0L
    private var lastLearnedCellUpsertElapsedMs: Long = 0L

    // F12: Auto-waypoint trackers
    private var noServiceSinceElapsedMs: Long? = null
    private var noServiceWaypointFired: Boolean = false
    private var wasSim12g: Boolean = false
    private var hadGnssFixInSession: Boolean = false
    private var gnssLostSinceElapsedMs: Long? = null
    private var gnssLossWaypointFired: Boolean = false
    private var prevCriticalCheckIds: Set<String> = emptySet()

    companion object {
        const val ACTION_START = "ACTION_START_LOGGING"
        const val ACTION_PAUSE = "ACTION_PAUSE_LOGGING"
        const val ACTION_RESUME = "ACTION_RESUME_LOGGING"
        const val ACTION_STOP = "ACTION_STOP_LOGGING"
        const val ACTION_ADD_WAYPOINT = "ACTION_ADD_WAYPOINT"
        const val EXTRA_WAYPOINT_NOTE = "EXTRA_WAYPOINT_NOTE"
        const val EXTRA_WAYPOINT_TYPE = "EXTRA_WAYPOINT_TYPE"
        const val ACTION_SHUTDOWN = "ACTION_SHUTDOWN"

        const val NOTIFICATION_CHANNEL_ID = "channel_field_logger_service"
        const val NOTIFICATION_ID = 1001

        private val _isLogging = MutableStateFlow(false)
        val isLogging: StateFlow<Boolean> = _isLogging.asStateFlow()

        private val _isPaused = MutableStateFlow(false)
        val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

        private val _serviceError = MutableStateFlow<String?>(null)
        val serviceError: StateFlow<String?> = _serviceError.asStateFlow()

        fun clearServiceError() {
            _serviceError.value = null
        }

        private val _activeSessionId = MutableStateFlow<Long?>(null)
        val activeSessionId: StateFlow<Long?> = _activeSessionId.asStateFlow()

        private val _loggedPointsCount = MutableStateFlow(0)
        val loggedPointsCount: StateFlow<Int> = _loggedPointsCount.asStateFlow()

        private val _sessionStartTimeMs = MutableStateFlow<Long?>(null)
        val sessionStartTimeMs: StateFlow<Long?> = _sessionStartTimeMs.asStateFlow()

        private val _sessionDistanceMeters = MutableStateFlow(0.0)
        val sessionDistanceMeters: StateFlow<Double> = _sessionDistanceMeters.asStateFlow()

        private val _handoverCount = MutableStateFlow(0)
        val handoverCount: StateFlow<Int> = _handoverCount.asStateFlow()

        private val _handoverCountSim1 = MutableStateFlow(0)
        val handoverCountSim1: StateFlow<Int> = _handoverCountSim1.asStateFlow()

        private val _handoverCountSim2 = MutableStateFlow(0)
        val handoverCountSim2: StateFlow<Int> = _handoverCountSim2.asStateFlow()

        // Real-time chart ring buffer
        private val _recentChartPoints = MutableStateFlow<List<ChartPoint>>(emptyList())
        val recentChartPoints: StateFlow<List<ChartPoint>> = _recentChartPoints.asStateFlow()

        // Continuous live map trail buffer persisted across tab switches
        private val _liveMapTrail = MutableStateFlow<List<MapTrailPoint>>(emptyList())
        val liveMapTrail: StateFlow<List<MapTrailPoint>> = _liveMapTrail.asStateFlow()

        private val _isStationaryHold = MutableStateFlow(false)
        val isStationaryHold: StateFlow<Boolean> = _isStationaryHold.asStateFlow()

        fun evaluateLogTrigger(
            settings: LoggingSettings,
            nowMs: Long,
            lastLogTimestampMs: Long,
            hasLastLoggedLocation: Boolean,
            distanceFromLastM: Float,
            hasGnssFix: Boolean,
            horizontalAccuracyM: Float,
            gnssSpeedMs: Float,
            isImuStationary: Boolean
        ): LogTriggerDecision {
            if (!hasLastLoggedLocation || lastLogTimestampMs == 0L) {
                return LogTriggerDecision(shouldLog = true, isStationaryHold = false)
            }

            val applyStationaryHold = !settings.isDemoMode && settings.smartStationaryFilter && isImuStationary
            val speedKmh = gnssSpeedMs * 3.6f
            val noiseFloorM = if (horizontalAccuracyM > 0f) horizontalAccuracyM * 2.2f else 20f

            return when (settings.triggerMode) {
                LogTriggerMode.TIME -> {
                    if (applyStationaryHold) {
                        val requiredDist = maxOf(18f, noiseFloorM)
                        val realMove = hasGnssFix && distanceFromLastM >= requiredDist &&
                            (speedKmh >= 4.0f || distanceFromLastM >= requiredDist * 1.25f)
                        LogTriggerDecision(shouldLog = realMove, isStationaryHold = !realMove)
                    } else {
                        val intervalMs = settings.timeIntervalSeconds * 1000L
                        LogTriggerDecision(shouldLog = nowMs - lastLogTimestampMs >= intervalMs, isStationaryHold = false)
                    }
                }
                LogTriggerMode.DISTANCE -> {
                    if (applyStationaryHold) {
                        val requiredDist = maxOf(settings.distanceThresholdMeters * 2.0f, noiseFloorM)
                        val realMove = hasGnssFix && distanceFromLastM >= requiredDist &&
                            (speedKmh >= 4.0f || distanceFromLastM >= requiredDist * 1.25f)
                        LogTriggerDecision(shouldLog = realMove, isStationaryHold = !realMove)
                    } else {
                        val requiredDist = if (gnssSpeedMs < 0.4f && horizontalAccuracyM > 5f) {
                            maxOf(settings.distanceThresholdMeters, horizontalAccuracyM)
                        } else {
                            settings.distanceThresholdMeters
                        }
                        LogTriggerDecision(shouldLog = distanceFromLastM >= requiredDist, isStationaryHold = false)
                    }
                }
                LogTriggerMode.HYBRID -> {
                    if (applyStationaryHold) {
                        val requiredDist = maxOf(settings.distanceThresholdMeters * 2.0f, noiseFloorM)
                        val realMove = hasGnssFix && distanceFromLastM >= requiredDist &&
                            (speedKmh >= 4.0f || distanceFromLastM >= requiredDist * 1.25f)
                        LogTriggerDecision(shouldLog = realMove, isStationaryHold = !realMove)
                    } else {
                        val intervalMs = settings.timeIntervalSeconds * 1000L
                        val requiredDist = if (gnssSpeedMs < 0.4f && horizontalAccuracyM > 5f) {
                            maxOf(settings.distanceThresholdMeters, horizontalAccuracyM)
                        } else {
                            settings.distanceThresholdMeters
                        }
                        val trigger = (nowMs - lastLogTimestampMs >= intervalMs) || (distanceFromLastM >= requiredDist)
                        LogTriggerDecision(shouldLog = trigger, isStationaryHold = false)
                    }
                }
            }
        }

        @Synchronized
        fun addChartPoint(point: ChartPoint) {
            val list = _recentChartPoints.value.toMutableList()
            list.add(point)
            if (list.size > 120) {
                list.removeAt(0)
            }
            _recentChartPoints.value = list
        }

        @Synchronized
        fun addMapTrailPoint(point: MapTrailPoint) {
            if (point.latitude == 0.0 && point.longitude == 0.0) return
            val current = _liveMapTrail.value
            val last = current.lastOrNull()
            if (last != null) {
                val results = FloatArray(1)
                Location.distanceBetween(last.latitude, last.longitude, point.latitude, point.longitude, results)
                if (results[0] < 1.5f) return
            }
            val list = current.toMutableList()
            list.add(point)
            if (list.size > 2000) {
                list.removeAt(0)
            }
            _liveMapTrail.value = list
        }

        @Synchronized
        fun clearLiveMapTrail() {
            _liveMapTrail.value = emptyList()
        }

        @Synchronized
        fun clearRecentChartPoints() {
            _recentChartPoints.value = emptyList()
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                if (!ensureForegroundStarted()) {
                    return START_NOT_STICKY
                }
                startLogging()
            }
            ACTION_PAUSE -> pauseLogging()
            ACTION_RESUME -> resumeLogging()
            ACTION_STOP -> stopLogging(andStopSelf = true, andShutdownApp = false)
            ACTION_ADD_WAYPOINT -> {
                val note = intent.getStringExtra(EXTRA_WAYPOINT_NOTE) ?: "Waypoint"
                val wType = intent.getStringExtra(EXTRA_WAYPOINT_TYPE) ?: WaypointType.MANUAL.code
                insertWaypointRecord(note, wType)
            }
            ACTION_SHUTDOWN -> stopLogging(andStopSelf = true, andShutdownApp = true)
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun isCsLang(): Boolean {
        val app = application as? SignalLoggerApp
        return SignalLoggerApp.resolveIsCs(app?.settings?.value?.language ?: "SYSTEM")
    }

    private fun ensureForegroundStarted(): Boolean {
        val isCs = isCsLang()
        val notification = buildNotification(
            if (isCs) "Terénní záznam aktivní" else "Field logging active",
            if (isCs) "Ukládání GNSS a RF telemetrie…" else "Recording GNSS & RF Telemetry..."
        )
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (_: SecurityException) {
            _serviceError.value = if (isCs) {
                "Chybí oprávnění k poloze pro spuštění záznamu na pozadí."
            } else {
                "Location permission is required to start background logging."
            }
            _isLogging.value = false
            stopSelf()
            false
        } catch (_: IllegalStateException) {
            _serviceError.value = if (isCs) {
                "Systém zablokoval spuštění služby na pozadí. Otevřete prosím aplikaci a spusťte záznam z popředí."
            } else {
                "Background foreground-service start was blocked by the OS. Please open the app to start logging."
            }
            _isLogging.value = false
            stopSelf()
            false
        }
    }

    private fun acquireWakeLockIfNeeded(forceRenew: Boolean = false) {
        try {
            if (wakeLock == null) {
                val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SignalLogger::LoggingWakeLock").apply {
                    setReferenceCounted(false)
                }
            }
            if (forceRenew || wakeLock?.isHeld != true) {
                wakeLock?.acquire(2 * 60 * 60 * 1000L) // B10: 2 h window renewed every 1 h
                lastWakeLockRenewElapsedMs = SystemClock.elapsedRealtime()
            }
        } catch (_: Exception) {}
    }

    private fun releaseWakeLockQuietly() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {}
    }

    private fun startLogging() {
        if (_isLogging.value) return

        val app = application as SignalLoggerApp
        acquireWakeLockIfNeeded()

        val startMs = System.currentTimeMillis()
        _isLogging.value = true
        _isPaused.value = false
        _isStationaryHold.value = false
        _loggedPointsCount.value = 0
        _sessionStartTimeMs.value = startMs
        _sessionDistanceMeters.value = 0.0
        _handoverCountSim1.value = 0
        _handoverCountSim2.value = 0
        _handoverCount.value = 0

        app.securityEngine.resetSessionBaselines(preserveNtp = true)
        app.gnssEngine.setLoggingActive(true)
        app.reconcileEngines()

        serviceScope.launch {
            sessionMutex.withLock {
                pendingRecords.clear()
                lastBufferFlushElapsedMs = SystemClock.elapsedRealtime()
                loggedCount = 0
                totalDistanceM = 0.0
                maxSpeedKmh = 0.0
                rsrpSum = 0.0
                rsrpCount = 0
                lastSim1Pci = -1
                lastSim1CellId = ""
                lastSim1Tac = ""
                lastSim1Band = ""
                lastSim1TechGroup = ""
                lastSim2Pci = -1
                lastSim2CellId = ""
                lastSim2Tac = ""
                lastCellBeepElapsedMs = 0L
                lastLearnedCellUpsertElapsedMs = 0L
                noServiceSinceElapsedMs = null
                noServiceWaypointFired = false
                wasSim12g = false
                hadGnssFixInSession = false
                gnssLostSinceElapsedMs = null
                gnssLossWaypointFired = false
                prevCriticalCheckIds = emptySet()
                lastLoggedLocation = null
                lastLogTimestampMs = 0L

                val dao = app.database.telemetryDao()
                val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                val prefix = if (isCsLang()) "Relace " else "Session "
                val sessionTitle = prefix + dateFormat.format(Date(startMs))

                val newSession = LogSession(
                    title = sessionTitle,
                    startTimeMs = startMs
                )
                val id = dao.insertSession(newSession)
                if (!_isLogging.value) {
                    dao.updateSession(
                        newSession.copy(
                            id = id,
                            endTimeMs = System.currentTimeMillis()
                        )
                    )
                    return@withLock
                }
                currentSessionId = id
                currentSession = newSession.copy(id = id)
                _activeSessionId.value = id

                // F11: Start streaming Raw GNSS logger if enabled
                val curSettings = app.settings.value
                if (curSettings.fieldsSelection.logRawGnssFile && !curSettings.isDemoMode) {
                    app.rawGnssLogger.startSession(id, curSettings.rawGnssRinexEnabled)
                    app.gnssEngine.setRawGnssSink(object : GnssTelemetryEngine.RawGnssSink {
                        override fun onLocation(location: Location) = app.rawGnssLogger.onLocation(location)
                        override fun onGnssStatus(status: GnssStatus) = app.rawGnssLogger.onGnssStatus(status)
                        override fun onGnssMeasurements(
                            event: GnssMeasurementsEvent,
                            approxLat: Double,
                            approxLon: Double,
                            approxAlt: Double
                        ) = app.rawGnssLogger.onGnssMeasurements(event, approxLat, approxLon, approxAlt)
                    })
                } else {
                    app.gnssEngine.setRawGnssSink(null)
                }

                QuickLogTileService.requestTileUpdate(this@TelemetryLoggingService)
                TelemetryWidgetProvider.updateWidgetsIfDue(this@TelemetryLoggingService, force = true)
                startLoop()
            }
        }
    }

    private fun pauseLogging() {
        if (_isLogging.value && !_isPaused.value) {
            _isPaused.value = true
            releaseWakeLockQuietly()
            val isCs = isCsLang()
            updateNotification(
                if (isCs) "Záznam POZASTAVEN – čeká na obnovení" else "Logging PAUSED - samples on hold"
            )
            QuickLogTileService.requestTileUpdate(this)
            TelemetryWidgetProvider.updateWidgetsIfDue(this, force = true)
            serviceScope.launch {
                sessionMutex.withLock {
                    val sId = currentSessionId ?: return@withLock
                    val app = application as SignalLoggerApp
                    flushPendingRecordsLocked(app.database.telemetryDao(), sId, System.currentTimeMillis())
                }
            }
        }
    }

    private fun resumeLogging() {
        if (_isLogging.value && _isPaused.value) {
            _isPaused.value = false
            acquireWakeLockIfNeeded()
            val isCs = isCsLang()
            updateNotification(
                if (isCs) "Záznam OBNOVEN – ukládání vzorků" else "Logging RESUMED - collecting samples"
            )
            QuickLogTileService.requestTileUpdate(this)
            TelemetryWidgetProvider.updateWidgetsIfDue(this, force = true)
        }
    }

    private fun insertWaypointRecord(note: String, waypointTypeCode: String = WaypointType.MANUAL.code) {
        if (!_isLogging.value) return
        serviceScope.launch {
            sessionMutex.withLock {
                val sId = currentSessionId ?: return@withLock
                if (!_isLogging.value) return@withLock
                recordSampleLocked(
                    sessionId = sId,
                    waypointNote = note.ifBlank { "Waypoint" },
                    waypointTypeCode = waypointTypeCode,
                    forceNow = true
                )
            }
        }
    }

    private fun startLoop() {
        logLoopJob?.cancel()
        logLoopJob = serviceScope.launch {
            val app = application as SignalLoggerApp
            while (isActive && _isLogging.value) {
                var loopDelayMs = 1000L
                if (!_isPaused.value) {
                    val elapsedLoopMs = SystemClock.elapsedRealtime()
                    if (elapsedLoopMs - lastWakeLockRenewElapsedMs >= 60 * 60 * 1000L) {
                        acquireWakeLockIfNeeded(forceRenew = true)
                    }
                    val currentSettings = app.settings.value
                    val gnss = app.gnssEngine.gnssState.value
                    val motion = app.environmentEngine.envState.value.motion
                    if (currentSettings.smartStationaryFilter && motion.isStationary && !currentSettings.isDemoMode) {
                        loopDelayMs = 5000L
                    }
                    val now = System.currentTimeMillis()

                    sessionMutex.withLock {
                        if (!_isLogging.value || _isPaused.value) return@withLock
                        val loc = Location("current").apply {
                            latitude = gnss.latitude
                            longitude = gnss.longitude
                            altitude = gnss.altitudeMsl ?: gnss.altitudeWgs84
                        }

                        val distFromLast = lastLoggedLocation?.distanceTo(loc) ?: Float.MAX_VALUE
                        val decision = evaluateLogTrigger(
                            settings = currentSettings,
                            nowMs = now,
                            lastLogTimestampMs = lastLogTimestampMs,
                            hasLastLoggedLocation = lastLoggedLocation != null,
                            distanceFromLastM = distFromLast,
                            hasGnssFix = gnss.hasFix,
                            horizontalAccuracyM = gnss.horizontalAccuracyM,
                            gnssSpeedMs = gnss.speedMs,
                            isImuStationary = motion.isStationary
                        )
                        _isStationaryHold.value = decision.isStationaryHold

                        val sId = currentSessionId
                        if (decision.shouldLog && sId != null) {
                            recordSampleLocked(sId, waypointNote = null, waypointTypeCode = "", forceNow = false)
                        }
                    }
                }
                delay(loopDelayMs)
            }
        }
    }

    private suspend fun recordSampleLocked(
        sessionId: Long,
        waypointNote: String?,
        waypointTypeCode: String = if (waypointNote != null) WaypointType.MANUAL.code else "",
        forceNow: Boolean
    ) {
        val app = application as SignalLoggerApp
        val currentSettings = app.settings.value
        val gnss = app.gnssEngine.gnssState.value
        val cellular = app.cellularEngine.cellularState.value
        val env = app.environmentEngine.envState.value
        val sec = app.securityEngine.securityState.value
        val motion = env.motion
        val now = System.currentTimeMillis()
        val elapsedNow = SystemClock.elapsedRealtime()

        val loc = Location("current").apply {
            latitude = gnss.latitude
            longitude = gnss.longitude
            altitude = gnss.altitudeMsl ?: gnss.altitudeWgs84
        }

        if (lastLoggedLocation != null && gnss.hasFix) {
            val stepDist = lastLoggedLocation!!.distanceTo(loc).toDouble()
            if (stepDist in 0.1..2000.0) {
                totalDistanceM += stepDist
                _sessionDistanceMeters.value = totalDistanceM
            }
        }
        if (gnss.hasFix || lastLoggedLocation == null) {
            lastLoggedLocation = loc
        }
        if (!forceNow) {
            lastLogTimestampMs = now
        }
        loggedCount++
        _loggedPointsCount.value = loggedCount

        if (gnss.speedKmh > maxSpeedKmh) {
            maxSpeedKmh = gnss.speedKmh.toDouble()
        }

        val sim1 = cellular.sim1
        val sim2 = cellular.sim2

        val fields = currentSettings.fieldsSelection
        val sampleRsrp = sim1.rsrp ?: sim2.rsrp
        if (fields.logCellularRf && sampleRsrp != null) {
            rsrpSum += sampleRsrp.toDouble()
            rsrpCount++
        }

        // Handover & TAC change detection on SIM 1 and SIM 2 independently (T16: pci >= 0)
        var handoverTacChanged = false
        val validSim1Ci = sim1.ci.isNotBlank() && sim1.ci != "N/A" && sim1.ci != "Na příjmu"
        if (validSim1Ci && sim1.pci >= 0) {
            if (lastSim1Pci >= 0 && lastSim1CellId.isNotBlank() &&
                (lastSim1Pci != sim1.pci || lastSim1CellId != sim1.ci)
            ) {
                _handoverCountSim1.value = _handoverCountSim1.value + 1
                if (lastSim1Tac.isNotBlank() && sim1.tac.isNotBlank() && sim1.tac != "N/A" && lastSim1Tac != sim1.tac) {
                    handoverTacChanged = true
                }
            }
            lastSim1Pci = sim1.pci
            lastSim1CellId = sim1.ci
            if (sim1.tac.isNotBlank() && sim1.tac != "N/A") lastSim1Tac = sim1.tac
        }

        val validSim2Ci = sim2.ci.isNotBlank() && sim2.ci != "N/A" && sim2.ci != "Na příjmu"
        if (validSim2Ci && sim2.pci >= 0) {
            if (lastSim2Pci >= 0 && lastSim2CellId.isNotBlank() &&
                (lastSim2Pci != sim2.pci || lastSim2CellId != sim2.ci)
            ) {
                _handoverCountSim2.value = _handoverCountSim2.value + 1
                if (lastSim2Tac.isNotBlank() && sim2.tac.isNotBlank() && sim2.tac != "N/A" && lastSim2Tac != sim2.tac) {
                    handoverTacChanged = true
                }
            }
            lastSim2Pci = sim2.pci
            lastSim2CellId = sim2.ci
            if (sim2.tac.isNotBlank() && sim2.tac != "N/A") lastSim2Tac = sim2.tac
        }
        _handoverCount.value = _handoverCountSim1.value + _handoverCountSim2.value

        val isCs = isCsLang()
        val curSim1TechGroup = SessionAnalytics.normalizeRatGroup(sim1.networkGen)
        val sim1NoServiceNow = curSim1TechGroup == "No Service"
        if (sim1NoServiceNow) {
            if (noServiceSinceElapsedMs == null) noServiceSinceElapsedMs = elapsedNow
        } else {
            noServiceSinceElapsedMs = null
            noServiceWaypointFired = false
        }
        val noServiceOver10s = sim1NoServiceNow && !noServiceWaypointFired &&
            (noServiceSinceElapsedMs?.let { elapsedNow - it >= 10_000L } == true)

        val sim1Is2gNow = curSim1TechGroup == "2G"
        val entered2g = sim1Is2gNow && !wasSim12g
        wasSim12g = sim1Is2gNow

        if (gnss.hasFix) {
            hadGnssFixInSession = true
            gnssLostSinceElapsedMs = null
            gnssLossWaypointFired = false
        } else if (hadGnssFixInSession) {
            if (gnssLostSinceElapsedMs == null) gnssLostSinceElapsedMs = elapsedNow
        }
        val gnssLossOver10s = !gnss.hasFix && hadGnssFixInSession && !gnssLossWaypointFired &&
            (gnssLostSinceElapsedMs?.let { elapsedNow - it >= 10_000L } == true)

        val curCriticalIds = sec.checks.filter { it.severity == ThreatSeverity.CRITICAL }.map { it.id }.toSet()
        val newCriticalCheck = curCriticalIds.firstOrNull { it !in prevCriticalCheckIds }
        prevCriticalCheckIds = curCriticalIds

        // F17: Optional TextToSpeech driving voice announcements (max 1 / 20s)
        if (currentSettings.voiceAlertsEnabled && !_isPaused.value) {
            val prevTech = lastSim1TechGroup
            if (newCriticalCheck != null) {
                val chkTitle = sec.checks.firstOrNull { it.id == newCriticalCheck }?.let {
                    if (isCs) it.titleCs else it.titleEn
                } ?: newCriticalCheck
                app.securityAlertNotifier.speakIfAllowed(
                    if (isCs) "Kritický alarm: $chkTitle" else "Critical alert: $chkTitle",
                    elapsedNow,
                    isCs
                )
            } else if (prevTech.isNotBlank() && prevTech != curSim1TechGroup) {
                val spoken = if (curSim1TechGroup == "No Service") {
                    if (isCs) "Ztráta mobilního signálu na SIM 1" else "SIM 1 mobile service lost"
                } else {
                    if (isCs) "SIM 1 přepnuto na $curSim1TechGroup" else "SIM 1 switched to $curSim1TechGroup"
                }
                app.securityAlertNotifier.speakIfAllowed(spoken, elapsedNow, isCs)
            }
        }
        // V3: Optional short beep on SIM 1 serving cell, band, or 4G→2G downgrade
        val sim1BandNow = sim1.band.takeIf { it.isNotBlank() && it != "N/A" }.orEmpty()
        val bandChanged = lastSim1Band.isNotBlank() && sim1BandNow.isNotBlank() && lastSim1Band != sim1BandNow
        val cellChanged = handoverTacChanged || (validSim1Ci && lastSim1CellId.isNotBlank() && _handoverCountSim1.value > 0 && lastSim1CellId == sim1.ci && bandChanged)
        val downgradedTo2g = lastSim1TechGroup in setOf("4G", "5G") && curSim1TechGroup == "2G"
        if (currentSettings.audioCellChangeBeep && !_isPaused.value &&
            (downgradedTo2g || bandChanged || handoverTacChanged) &&
            elapsedNow - lastCellBeepElapsedMs > 4_000L
        ) {
            lastCellBeepElapsedMs = elapsedNow
            playShortCellBeep(isDowngrade = downgradedTo2g)
        }
        if (sim1BandNow.isNotBlank()) lastSim1Band = sim1BandNow
        lastSim1TechGroup = curSim1TechGroup

        // F12: Automatic event waypoint resolution (when user did not manually supply a waypoint)
        var effectiveWaypointNote = waypointNote
        var effectiveWaypointType = waypointTypeCode
        if (effectiveWaypointNote == null && !currentSettings.isDemoMode) {
            val autoTrigger: Pair<WaypointType, String>? = when {
                newCriticalCheck != null -> WaypointType.AUTO_ALARM to (if (isCs) "Alarm: $newCriticalCheck" else "Alarm: $newCriticalCheck")
                entered2g -> WaypointType.AUTO_2G to (if (isCs) "Auto: Pád na 2G (${sim1.networkGen})" else "Auto: 2G downgrade (${sim1.networkGen})")
                noServiceOver10s -> {
                    noServiceWaypointFired = true
                    WaypointType.AUTO_NO_SERVICE to (if (isCs) "Auto: Bez služby >10s" else "Auto: No service >10s")
                }
                gnssLossOver10s -> {
                    gnssLossWaypointFired = true
                    WaypointType.AUTO_GNSS_LOSS to (if (isCs) "Auto: Ztráta GNSS >10s" else "Auto: GNSS loss >10s")
                }
                handoverTacChanged -> WaypointType.AUTO_TAC to (if (isCs) "Auto: Změna TAC (${sim1.tac})" else "Auto: TAC change (${sim1.tac})")
                else -> null
            }
            if (autoTrigger != null) {
                effectiveWaypointType = autoTrigger.first.code
                effectiveWaypointNote = autoTrigger.second
            }
        }

        // F1: Upsert learned cells into Room (throttled ~3s) when GNSS fix is valid;
        // A6: never learn cells while on 2G or when RF/IMSI/unknown/TA checks are >= WARNING
        if (!currentSettings.isDemoMode && gnss.hasFix && (gnss.latitude != 0.0 || gnss.longitude != 0.0) &&
            elapsedNow - lastLearnedCellUpsertElapsedMs >= 3_000L
        ) {
            lastLearnedCellUpsertElapsedMs = elapsedNow
            val gridId = GeohashUtils.encode(gnss.latitude, gnss.longitude, 6)
            val obsDay = now / 86_400_000L
            val obsList = buildList {
                fun collectSimObs(sim: com.example.model.SimCellInfo) {
                    if (!sim.isServing || sim.networkGen == "Searching") return
                    val rat = SessionAnalytics.normalizeRatGroup(sim.networkGen)
                    if (rat == "2G" ||
                        sim.networkGen.contains("2G", ignoreCase = true) ||
                        sim.networkGen.contains("GSM", ignoreCase = true) ||
                        sim.networkGen.contains("GPRS", ignoreCase = true) ||
                        sim.networkGen.contains("EDGE", ignoreCase = true)
                    ) {
                        return
                    }
                    val simTag = "sim${sim.slotIndex + 1}"
                    val blockedIds = setOf(
                        "${simTag}_imsi_catcher",
                        "${simTag}_unknown_cell",
                        "${simTag}_power_vs_ta",
                        "${simTag}_ta_vs_bts"
                    )
                    val hasActiveWarning = sec.checks.any { chk ->
                        chk.id in blockedIds &&
                            (chk.severity == ThreatSeverity.WARNING || chk.severity == ThreatSeverity.CRITICAL)
                    }
                    if (hasActiveWarning) return

                    val plmn = BtsGeoUtils.normalizeCzechOperatorPlmn(sim.plmn)
                        ?: BtsGeoUtils.normalizeCzechOperatorPlmn(sim.operatorAlpha)
                        ?: sim.plmn.filter { it.isDigit() }.takeIf { it.length >= 5 }
                        ?: return
                    val ciLong = sim.ci.toLongOrNull() ?: -1L
                    val tacInt = sim.tac.toIntOrNull() ?: 0
                    if (ciLong > 0L || sim.pci >= 0) {
                        add(
                            CellObservationEntity(
                                plmn = plmn,
                                rat = rat,
                                ci = if (ciLong > 0L) ciLong else -1L,
                                pci = sim.pci,
                                tac = tacInt,
                                arfcn = sim.earfcnOrArfcn,
                                gridId = gridId,
                                firstSeenMs = now,
                                lastSeenMs = now,
                                seenCount = 1,
                                maxRsrp = sim.rsrp,
                                seenDays = 1,
                                lastSeenDay = obsDay
                            )
                        )
                    }
                    sim.neighbors.forEach { n ->
                        if (n.pci >= 0 && n.earfcn > 0) {
                            add(
                                CellObservationEntity(
                                    plmn = plmn,
                                    rat = SessionAnalytics.normalizeRatGroup(n.tech.ifBlank { rat }),
                                    ci = -1L,
                                    pci = n.pci,
                                    tac = 0,
                                    arfcn = n.earfcn,
                                    gridId = gridId,
                                    firstSeenMs = now,
                                    lastSeenMs = now,
                                    seenCount = 1,
                                    maxRsrp = n.rsrp,
                                    seenDays = 1,
                                    lastSeenDay = obsDay
                                )
                            )
                        }
                    }
                }
                collectSimObs(sim1)
                collectSimObs(sim2)
            }
            if (obsList.isNotEmpty()) {
                serviceScope.launch(Dispatchers.IO) {
                    try {
                        app.database.cellObservationDao().upsertObservations(obsList)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {}
                }
            }
            // N4: Learn BTS coordinates via TA multilateration when enabled and no alarm on same SIM
            if (currentSettings.taLearningEnabled) {
                listOf(sim1, sim2).forEach { sim ->
                    val taDist = sim.estimatedDistanceM
                    val ciLong = sim.ci.toLongOrNull() ?: -1L
                    val plmn = BtsGeoUtils.normalizeCzechOperatorPlmn(sim.plmn)
                        ?: BtsGeoUtils.normalizeCzechOperatorPlmn(sim.operatorAlpha)
                        ?: sim.plmn.filter { it.isDigit() }.takeIf { it.length >= 5 }
                    val simTag = "sim${sim.slotIndex + 1}"
                    val hasAlarm = sec.checks.any { chk ->
                        chk.id.startsWith(simTag) &&
                            (chk.severity == ThreatSeverity.WARNING || chk.severity == ThreatSeverity.CRITICAL)
                    }
                    if (sim.isServing && plmn != null && ciLong > 0L && taDist != null && taDist > 0.0) {
                        serviceScope.launch(Dispatchers.IO) {
                            try {
                                app.taMultilateration.recordSampleAndSolve(
                                    plmn = plmn,
                                    rat = SessionAnalytics.normalizeRatGroup(sim.networkGen),
                                    ci = ciLong,
                                    lat = gnss.latitude,
                                    lon = gnss.longitude,
                                    hAccM = gnss.horizontalAccuracyM,
                                    taDistanceM = taDist,
                                    hasActiveAlarmOnSim = hasAlarm,
                                    nowMs = now
                                )
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {}
                        }
                    }
                }
            }
        }

        // Acoustic alert for critical jamming / 2G downgrade / spoofing
        if (currentSettings.audioAnomalyAlerts) {
            val hasCriticalAnomaly = gnss.jammingAlert ||
                sec.overallStatus == ThreatSeverity.CRITICAL ||
                sim1.anomalies.any { it.severity == AnomalySeverity.CRITICAL } ||
                sim2.anomalies.any { it.severity == AnomalySeverity.CRITICAL }
            if (hasCriticalAnomaly && elapsedNow - lastAnomalyAlertMs > 20_000L) {
                lastAnomalyAlertMs = elapsedNow
                playAlertBeep()
            }
        }

        val bestNeighbor = sim1.neighbors.firstOrNull()

        val usedSatsDetail = if (fields.logGnss) {
            formatSatelliteDetail(gnss.satellites.filter { it.usedInFix })
        } else ""
        val visibleSatsDetail = if (fields.logGnss) {
            formatSatelliteDetail(gnss.satellites)
        } else ""
        val sim1CaText = if (fields.logCellularRf) formatCaSummary(sim1.carrierAggregationSummary, sim1.aggregatedCarriers) else ""
        val sim2CaText = if (fields.logCellularRf) formatCaSummary(sim2.carrierAggregationSummary, sim2.aggregatedCarriers) else ""
        val secAlertsSummary = if (fields.logSpoofing) {
            sec.checks
                .filter { it.severity == ThreatSeverity.WARNING || it.severity == ThreatSeverity.CRITICAL }
                .joinToString("; ") { "${it.id}:${it.severity.name}(${it.measuredValue})" }
        } else ""
        val secInputsJson = if (fields.logSpoofing) app.securityEngine.getLastSecurityInputsJson() else ""

        val record = TelemetryRecord(
            sessionId = sessionId,
            timestampMs = now,
            latitude = if (fields.logGnss) gnss.latitude else 0.0,
            longitude = if (fields.logGnss) gnss.longitude else 0.0,
            altitudeMsl = if (fields.logGnss) (gnss.altitudeMsl ?: 0.0) else 0.0,
            altitudeWgs84 = if (fields.logGnss) gnss.altitudeWgs84 else 0.0,
            speedKmh = if (fields.logGnss && gnss.hasFix) gnss.speedKmh else 0f,
            speedMs = if (fields.logGnss && gnss.hasFix) gnss.speedMs else 0f,
            bearingDeg = if (fields.logGnss && gnss.hasFix) gnss.bearingDeg else motion.compassAzimuthDeg,
            horizontalAccuracyM = if (fields.logGnss) gnss.horizontalAccuracyM else 0f,
            verticalAccuracyM = if (fields.logGnss) gnss.verticalAccuracyM else 0f,
            satellitesInView = if (fields.logGnss) gnss.satellitesInView else 0,
            satellitesUsedInFix = if (fields.logGnss) gnss.satellitesUsedInFix else 0,
            pdop = if (fields.logGnss) gnss.pdop else 0f,
            hdop = if (fields.logGnss) gnss.hdop else 0f,
            vdop = if (fields.logGnss) gnss.vdop else 0f,
            dualFrequencyRatioPct = if (fields.logGnss) gnss.dualFrequencyRatioPct else 0f,
            agcInterferenceScore = if (fields.logGnss) gnss.agcInterferenceScore else 0f,
            constellationBreakdown = if (fields.logGnss) gnss.constellationCountMap.entries.joinToString(",") { "${it.key}:${it.value.first}/${it.value.second}" } else "",
            sim1Operator = if (fields.logCellularRf) sim1.operatorAlpha else "",
            sim1NetworkGen = if (fields.logCellularRf) sim1.networkGen else "",
            sim1TacLac = if (fields.logCellularRf) sim1.tac else "",
            sim1CellId = if (fields.logCellularRf) sim1.ci else "",
            sim1EnbOrGnb = if (fields.logCellularRf) sim1.enbOrGnbId else "",
            sim1SectorId = if (fields.logCellularRf) sim1.sectorId else "",
            sim1Pci = if (fields.logCellularRf) sim1.pci else 0,
            sim1Arfcn = if (fields.logCellularRf) sim1.earfcnOrArfcn else 0,
            sim1Band = if (fields.logCellularRf) sim1.band else "",
            sim1Rsrp = if (fields.logCellularRf) sim1.rsrp else null,
            sim1Rsrq = if (fields.logCellularRf) sim1.rsrq else null,
            sim1Rssi = if (fields.logCellularRf) sim1.rssi else null,
            sim1Sinr = if (fields.logCellularRf) sim1.sinr else null,
            sim1SsRsrp = if (fields.logCellularRf) sim1.ssRsrp else null,
            sim1SsRsrq = if (fields.logCellularRf) sim1.ssRsrq else null,
            sim1SsSinr = if (fields.logCellularRf) sim1.ssSinr else null,
            sim1CsiRsrp = if (fields.logCellularRf) sim1.csiRsrp else null,
            sim1CsiRsrq = if (fields.logCellularRf) sim1.csiRsrq else null,
            sim1CsiSinr = if (fields.logCellularRf) sim1.csiSinr else null,
            sim1TimingAdvance = if (fields.logCellularRf) sim1.timingAdvance else null,
            sim1EstimatedDistanceM = if (fields.logCellularRf) sim1.estimatedDistanceM else null,
            sim2Operator = if (fields.logCellularRf) sim2.operatorAlpha else "",
            sim2NetworkGen = if (fields.logCellularRf) sim2.networkGen else "",
            sim2TacLac = if (fields.logCellularRf) sim2.tac else "",
            sim2CellId = if (fields.logCellularRf) sim2.ci else "",
            sim2EnbOrGnb = if (fields.logCellularRf) sim2.enbOrGnbId else "",
            sim2SectorId = if (fields.logCellularRf) sim2.sectorId else "",
            sim2Pci = if (fields.logCellularRf) sim2.pci else 0,
            sim2Arfcn = if (fields.logCellularRf) sim2.earfcnOrArfcn else 0,
            sim2Band = if (fields.logCellularRf) sim2.band else "",
            sim2Rsrp = if (fields.logCellularRf) sim2.rsrp else null,
            sim2Rsrq = if (fields.logCellularRf) sim2.rsrq else null,
            sim2Rssi = if (fields.logCellularRf) sim2.rssi else null,
            sim2Sinr = if (fields.logCellularRf) sim2.sinr else null,
            sim2TimingAdvance = if (fields.logCellularRf) sim2.timingAdvance else null,
            sim2EstimatedDistanceM = if (fields.logCellularRf) sim2.estimatedDistanceM else null,
            bestNeighborRsrp = if (fields.logNeighbors) bestNeighbor?.rsrp else null,
            neighborServingDeltaDb = if (fields.logNeighbors) bestNeighbor?.deltaFromServingDb else null,
            pressureHpa = if (fields.logSensors) env.pressureHpa else null,
            baroRelativeAltM = if (fields.logSensors) env.relativeAltitudeM else null,
            seaLevelPressureHpa = if (fields.logSensors) env.seaLevelPressureHpa else null,
            pingRttMs = if (fields.logPing) cellular.pingRttMs else null,
            pingPacketLoss = if (fields.logPing) cellular.pingPacketLoss else false,
            sim1Plmn = if (fields.logCellularRf) sim1.plmn else "N/A",
            sim2Plmn = if (fields.logCellularRf) sim2.plmn else "N/A",
            batteryTempC = if (fields.logBattery) env.battery.temperatureC else null,
            batteryLevelPct = if (fields.logBattery) env.battery.levelPct else null,
            nmeaSentence = if (fields.logNmea) gnss.latestNmeaSentence else null,
            rawDopplerHz = if (fields.logGnss) gnss.rawDopplerHz else null,
            waypointNote = effectiveWaypointNote,
            waypointType = effectiveWaypointType,
            uniqueSatellitesInView = if (fields.logGnss) gnss.uniqueSatellitesInView else 0,
            uniqueSatellitesUsed = if (fields.logGnss) gnss.uniqueSatellitesUsedInFix else 0,
            usedSatellitesDetail = usedSatsDetail,
            visibleSatellitesDetail = visibleSatsDetail,
            sim1CaSummary = sim1CaText,
            sim2CaSummary = sim2CaText,
            sim1BtsLocation = if (fields.logCellularRf) sim1.btsMatch?.locationName.orEmpty() else "",
            sim1BtsDistanceM = if (fields.logCellularRf) sim1.btsMatch?.distanceMeters else null,
            sim1BtsAzimuthDeg = if (fields.logCellularRf) sim1.btsMatch?.azimuthDeg else null,
            sim2BtsLocation = if (fields.logCellularRf) sim2.btsMatch?.locationName.orEmpty() else "",
            sim2BtsDistanceM = if (fields.logCellularRf) sim2.btsMatch?.distanceMeters else null,
            sim2BtsAzimuthDeg = if (fields.logCellularRf) sim2.btsMatch?.azimuthDeg else null,
            securityRiskScore = if (fields.logSpoofing) sec.overallRiskScore else null,
            securityStatus = if (fields.logSpoofing) sec.overallStatus.name else "",
            securityGnssRisk = if (fields.logSpoofing) sec.gnssRiskScore else null,
            securityRfRisk = if (fields.logSpoofing) sec.rfRiskScore else null,
            securityTimeRisk = if (fields.logSpoofing) sec.timeRiskScore else null,
            gnssMinusNtpMs = if (fields.logSpoofing) sec.timeDiagnostics.gnssMinusNtpMs else null,
            sim1TaVsBtsDeltaM = if (fields.logSpoofing) sec.sim1RfMetrics.taVsBtsDeltaM else null,
            sim1RsrpResidualDb = if (fields.logSpoofing) sec.sim1RfMetrics.rsrpVsTaResidualDb else null,
            sim1RssiRsrpGapDb = if (fields.logSpoofing) sec.sim1RfMetrics.rssiMinusRsrpGapDb else null,
            securityAlertsSummary = secAlertsSummary,
            securityInputsJson = secInputsJson,
            tputDlKbps = app.throughputEngine.state.value.dlKbps,
            tputUlKbps = app.throughputEngine.state.value.ulKbps,
            tputTargetKbps = app.throughputEngine.state.value.let { if (it.isRunning) it.targetKbps.toFloat() else null },
            tputRttLoadedMs = app.throughputEngine.state.value.rttLoadedMs?.toLong(),
            tputStallMs = app.throughputEngine.state.value.stallMs.takeIf { it > 0L },
            mobileRxKbps = app.throughputEngine.state.value.mobileRxKbps,
            mobileTxKbps = app.throughputEngine.state.value.mobileTxKbps,
            linkDlEstKbps = app.throughputEngine.state.value.linkDlEstKbps?.toFloat(),
            tputMode = app.throughputEngine.state.value.mode.takeIf { it != "IDLE" }
        )

        // T12: Buffer telemetry records and flush every 10s, >= 20 rows, or on waypoint
        pendingRecords.add(record)
        val dao = app.database.telemetryDao()
        val shouldFlush = pendingRecords.size >= 20 ||
            elapsedNow - lastBufferFlushElapsedMs >= 10_000L ||
            forceNow ||
            effectiveWaypointNote != null
        if (shouldFlush) {
            flushPendingRecordsLocked(dao, sessionId, now)
            app.rawGnssLogger.flush()
        }

        val tpState = app.throughputEngine.state.value
        addChartPoint(
            ChartPoint(
                timestampMs = now,
                rsrp = sim1.rsrp?.toFloat(),
                rsrpSim2 = sim2.rsrp?.toFloat(),
                sinrSim1 = sim1.sinr,
                sinrSim2 = sim2.sinr,
                speedKmh = if (gnss.hasFix) gnss.speedKmh else 0f,
                satCount = gnss.satellitesUsedInFix,
                satInViewCount = gnss.satellitesInView,
                pdop = if (gnss.hasFix && gnss.pdop > 0f && gnss.pdop < 9.0f) gnss.pdop else null,
                agcScore = gnss.agcInterferenceScore,
                pingMs = cellular.pingRttMs?.toFloat(),
                accelMagnitude = motion.accelMagnitude,
                gyroZ = motion.gyroZ,
                compassAzimuth = motion.compassAzimuthDeg,
                batteryTempC = env.battery.temperatureC,
                sim1Operator = sim1.displayName.ifBlank { "SIM 1" },
                sim2Operator = sim2.displayName.ifBlank { "SIM 2" },
                tputDlKbps = tpState.dlKbps,
                tputUlKbps = tpState.ulKbps,
                tputTargetKbps = if (tpState.isRunning) tpState.targetKbps.toFloat() else null,
                mobileRxKbps = tpState.mobileRxKbps,
                mobileTxKbps = tpState.mobileTxKbps
            )
        )

        if (gnss.hasFix && (gnss.latitude != 0.0 || gnss.longitude != 0.0)) {
            addMapTrailPoint(
                MapTrailPoint(
                    latitude = gnss.latitude,
                    longitude = gnss.longitude,
                    sim1Rsrp = sim1.rsrp,
                    sim2Rsrp = sim2.rsrp,
                    speedKmh = gnss.speedKmh,
                    satellitesUsed = gnss.satellitesUsedInFix,
                    satellitesInView = gnss.satellitesInView,
                    pdop = gnss.pdop,
                    timestampMs = now,
                    horizontalAccuracyM = gnss.horizontalAccuracyM,
                    tputDlKbps = tpState.dlKbps,
                    tputTargetKbps = if (tpState.isRunning) tpState.targetKbps.toFloat() else null,
                    tputStallMs = tpState.stallMs.takeIf { it > 0L }
                )
            )
        }

        if (loggedCount % 5 == 0 || effectiveWaypointNote != null) {
            val wpPrefix = if (effectiveWaypointNote != null) "★ $effectiveWaypointNote | " else ""
            val ptsLabel = if (isCs) "Bodů" else "Pts"
            val uptimePrefix = _sessionStartTimeMs.value?.let { start ->
                val durMin = ((now - start) / 60_000L).coerceAtLeast(0L)
                val h = durMin / 60L
                val m = durMin % 60L
                if (isCs) "Běží ${h}h ${m}m | " else "Up ${h}h ${m}m | "
            }.orEmpty()
            val rfText = when {
                curSim1TechGroup == "2G" -> "RSSI: ${sim1.rssi ?: "—"} dBm"
                curSim1TechGroup == "3G" -> "RSCP: ${sim1.rscp ?: "—"} dBm"
                else -> "RSRP: ${sim1.rsrp ?: "—"} dBm"
            }
            updateNotification("${wpPrefix}${uptimePrefix}$ptsLabel: $loggedCount | Sat: ${gnss.satellitesUsedInFix}/${gnss.satellitesInView} | $rfText")
            TelemetryWidgetProvider.updateWidgetsIfDue(this, force = false)
            if (loggedCount % 15 == 0) {
                QuickLogTileService.requestTileUpdate(this)
            }
        }
    }

    private suspend fun flushPendingRecordsLocked(dao: TelemetryDao, sessionId: Long, nowMs: Long) {
        if (pendingRecords.isNotEmpty()) {
            val batch = pendingRecords.toList()
            pendingRecords.clear()
            dao.insertRecords(batch)
            lastBufferFlushElapsedMs = SystemClock.elapsedRealtime()
        }
        dao.updateSessionProgress(
            sessionId = sessionId,
            endTimeMs = nowMs,
            pointCount = loggedCount,
            distanceMeters = totalDistanceM,
            maxSpeedKmh = maxSpeedKmh
        )
    }

    private fun formatSatelliteDetail(satellites: List<com.example.model.SatelliteInfo>): String {
        if (satellites.isEmpty()) return ""
        return satellites
            .groupBy { "${it.constellationType}_${it.svid}" }
            .values
            .joinToString("; ") { group ->
                val first = group.first()
                val prefix = when (first.constellationName.uppercase()) {
                    "GPS" -> "G"
                    "GLONASS" -> "R"
                    "GALILEO" -> "E"
                    "BEIDOU" -> "C"
                    "QZSS" -> "J"
                    "SBAS" -> "S"
                    "IRNSS", "NAVIC" -> "I"
                    else -> first.constellationName.take(1).uppercase()
                }
                val bands = group.map { it.bandLabel }.distinct().joinToString("/")
                val maxCn0 = group.maxOfOrNull { it.cn0DbHz } ?: 0f
                "$prefix${first.svid}($bands@${maxCn0.toInt()})"
            }
    }

    private fun formatCaSummary(summary: String?, carriers: List<String>): String {
        val parts = mutableListOf<String>()
        if (!summary.isNullOrBlank()) parts.add(summary)
        if (carriers.isNotEmpty()) parts.add(carriers.joinToString(" + "))
        return parts.joinToString(" | ")
    }

    private fun playAlertBeep() {
        try {
            val tg = toneGenerator ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75).also {
                toneGenerator = it
            }
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 350)
        } catch (_: Exception) {
        }
    }

    private fun playShortCellBeep(isDowngrade: Boolean) {
        try {
            val tg = toneGenerator ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55).also {
                toneGenerator = it
            }
            val tone = if (isDowngrade) ToneGenerator.TONE_PROP_NACK else ToneGenerator.TONE_PROP_BEEP
            tg.startTone(tone, if (isDowngrade) 250 else 90)
        } catch (_: Exception) {
        }
    }

    private fun stopLogging(andStopSelf: Boolean = true, andShutdownApp: Boolean = false) {
        val app = application as SignalLoggerApp
        if (!_isLogging.value) {
            if (andShutdownApp) app.shutdownApp()
            if (andStopSelf) stopSelf()
            return
        }

        logLoopJob?.cancel()
        _isLogging.value = false
        _isPaused.value = false
        _isStationaryHold.value = false

        serviceScope.launch {
            withContext(NonCancellable) {
                sessionMutex.withLock {
                    // T4: Capture cellular/RF summary & avgRsrp BEFORE shutting down engines
                    val cellState = app.cellularEngine.cellularState.value
                    val sim1 = cellState.sim1
                    val sim2 = cellState.sim2
                    val hasSim2 = sim2.operatorAlpha.isNotBlank() &&
                        !sim2.operatorAlpha.equals("N/A", ignoreCase = true) &&
                        !sim2.operatorAlpha.equals("No SIM", ignoreCase = true) &&
                        !sim2.operatorAlpha.equals("Žádná SIM", ignoreCase = true) &&
                        !sim2.operatorAlpha.equals("No Service", ignoreCase = true)
                    val opSummary = if (hasSim2) "S1: ${sim1.operatorAlpha} | S2: ${sim2.operatorAlpha}" else sim1.operatorAlpha
                    val techSummary = if (hasSim2) "${sim1.networkGen} | ${sim2.networkGen}" else sim1.networkGen
                    val bandSummary = if (hasSim2) "${sim1.band} | ${sim2.band}" else sim1.band
                    val computedAvgRsrp = if (rsrpCount > 0) rsrpSum / rsrpCount else null
                    val endNow = System.currentTimeMillis()

                    currentSessionId?.let { sId ->
                        val dao = app.database.telemetryDao()
                        flushPendingRecordsLocked(dao, sId, endNow)
                        val session = dao.getSessionById(sId)
                        if (session != null) {
                            val updated = session.copy(
                                endTimeMs = endNow,
                                pointCount = loggedCount,
                                distanceMeters = totalDistanceM,
                                maxSpeedKmh = maxSpeedKmh,
                                avgRsrp = computedAvgRsrp,
                                operatorSummary = opSummary,
                                primaryTech = techSummary,
                                primaryBand = bandSummary
                            )
                            dao.updateSession(updated)
                        }
                    }

                    app.gnssEngine.setRawGnssSink(null)
                    app.gnssEngine.setLoggingActive(false)
                    app.rawGnssLogger.stopSession()
                    if (app.throughputEngine.state.value.isRunning) {
                        app.throughputEngine.stop("logging_stopped")
                    }

                    currentSessionId = null
                    currentSession = null
                    _activeSessionId.value = null
                    _sessionStartTimeMs.value = null

                    if (andShutdownApp) {
                        app.shutdownApp()
                    } else {
                        app.reconcileEngines()
                    }

                    QuickLogTileService.requestTileUpdate(this@TelemetryLoggingService)
                    TelemetryWidgetProvider.updateWidgetsIfDue(this@TelemetryLoggingService, force = true)
                    releaseWakeLockQuietly()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    if (andStopSelf) stopSelf()
                }
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val isCs = isCsLang()
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                if (isCs) "Služba terénního záznamu" else "Field Logger Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = if (isCs) {
                    "Notifikace běžícího záznamu GNSS a mobilní telemetrie"
                } else {
                    "Foreground telemetry recording notification"
                }
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(title: String, content: String): Notification {
        val isCs = isCsLang()
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = Intent(this, TelemetryLoggingService::class.java).apply {
            action = if (_isPaused.value) ACTION_RESUME else ACTION_PAUSE
        }
        val pausePendingIntent = PendingIntent.getService(
            this,
            1,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, TelemetryLoggingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun waypointAction(reqCode: Int, label: String): NotificationCompat.Action {
            val wpIntent = Intent(this, TelemetryLoggingService::class.java).apply {
                action = ACTION_ADD_WAYPOINT
                putExtra(EXTRA_WAYPOINT_NOTE, label)
                putExtra(EXTRA_WAYPOINT_TYPE, WaypointType.MANUAL.code)
            }
            val wpPi = PendingIntent.getService(
                this,
                reqCode,
                wpIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return NotificationCompat.Action(android.R.drawable.ic_input_add, label, wpPi)
        }

        val pauseLabel = when {
            _isPaused.value && isCs -> "Pokračovat"
            _isPaused.value -> "Resume"
            isCs -> "Pozastavit"
            else -> "Pause"
        }
        val stopLabel = if (isCs) "Zastavit" else "Stop"
        val presets = if (isCs) {
            listOf("Tunel", "Rušení", "BTS", "Bez signálu")
        } else {
            listOf("Tunnel", "Jamming", "BTS", "No Signal")
        }

        val builder = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(content)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .addAction(
                if (_isPaused.value) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                pauseLabel,
                pausePendingIntent
            )
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, stopLabel, stopPendingIntent)
        presets.forEachIndexed { idx, presetLabel ->
            builder.addAction(waypointAction(10 + idx, presetLabel))
        }
        return builder.build()
    }

    private fun updateNotification(content: String) {
        val notification = buildNotification("GNSS & Net Logger", content)
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        _isLogging.value = false
        _isPaused.value = false
        _isStationaryHold.value = false
        logLoopJob?.cancel()
        val sId = currentSessionId
        if (sId != null && pendingRecords.isNotEmpty()) {
            try {
                runBlocking(Dispatchers.IO) {
                    withTimeoutOrNull(1000L) {
                        sessionMutex.withLock {
                            val app = application as SignalLoggerApp
                            flushPendingRecordsLocked(app.database.telemetryDao(), sId, System.currentTimeMillis())
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        serviceScope.cancel()
        try {
            toneGenerator?.release()
            toneGenerator = null
        } catch (_: Exception) {}
        releaseWakeLockQuietly()
    }
}
