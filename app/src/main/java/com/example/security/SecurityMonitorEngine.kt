package com.example.security

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.bts.BtsGeoUtils
import com.example.data.db.SecurityIncidentDao
import com.example.data.db.SecurityIncidentEntity
import com.example.model.*
import com.example.telemetry.GnssTelemetryEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.Inet4Address
import java.net.Inet6Address
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

data class BtsDensityResult(
    val unknownInDenseDb: Boolean = false,
    val denseCellCount2km: Int = 0,
    val tacNotInDbNear5km: Boolean = false,
    val btsSitesWithin2km: Int = 0
)

data class LearnedCellCheckResult(
    val unknown: Boolean = false,
    val conflict: Boolean = false
)

class SecurityMonitorEngine(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _securityState = MutableStateFlow(SecurityAnalysisState())
    val securityState: StateFlow<SecurityAnalysisState> = _securityState.asStateFlow()

    private val evalLock = Any()

    @Volatile
    private var simulatedAttack: SimulatedAttackType = SimulatedAttackType.NONE

    @Volatile
    private var btsDensityLookup: ((plmn: String, tac: String, ci: String, hasMatch: Boolean, lat: Double, lon: Double) -> BtsDensityResult)? = null

    @Volatile
    private var btsCoverageLookup: ((plmn: String, lat: Double, lon: Double) -> BtsCoverage)? = null

    @Volatile
    private var btsCoverageMode: String = "AUTO" // AUTO | ALWAYS_NO_DB | ALWAYS_WITH_DB

    @Volatile
    private var almanacCheckEnabled: Boolean = true

    @Volatile
    private var throughputTestActive: Boolean = false

    @Volatile
    private var learnedCellLookup: ((sim: SimCellInfo, lat: Double, lon: Double) -> LearnedCellCheckResult)? = null

    @Volatile
    private var environmentProfile: EnvironmentProfile = EnvironmentProfile.AUTO
    @Volatile
    private var disabledCheckIds: Set<String> = emptySet()
    @Volatile
    private var alertHysteresisSeconds: Int = 5
    @Volatile
    private var alertSoundMode: AlertSoundMode = AlertSoundMode.VIBRATE
    @Volatile
    private var isCsLanguage: Boolean = true
    @Volatile
    private var externalGnssState: ExternalGnssState = ExternalGnssState()
    @Volatile
    private var alertNotifier: SecurityAlertNotifier? = null
    @Volatile
    private var incidentDao: SecurityIncidentDao? = null
    private var incidentObserveJob: Job? = null
    @Volatile
    private var activeSessionIdProvider: (() -> Long?)? = null
    @Volatile
    private var taCalibrationCallback: ((SimCellInfo, GnssState) -> Unit)? = null
    @Volatile
    private var lastCtxSnapshot: SecurityContextSnapshot? = null
    @Volatile
    private var lastTimeDiag: TimeSyncDiagnostics = TimeSyncDiagnostics()
    @Volatile
    private var lastSecurityInputJson: String = ""

    // Rolling NTP state anchored to SystemClock.elapsedRealtime()
    @Volatile
    private var ntpOffsetFromElapsedMs: Long? = null
    @Volatile
    private var ntpServerName: String = "—"
    @Volatile
    private var ntpRttMs: Long? = null
    @Volatile
    private var ntpStratum: Int? = null
    @Volatile
    private var ntpValidServersCount: Int = 0
    @Volatile
    private var ntpError: String? = null
    @Volatile
    private var lastNtpSyncEpochMs: Long? = null
    @Volatile
    private var lastNtpSyncElapsedMs: Long? = null
    @Volatile
    private var lastNtpAttemptElapsedMs: Long = 0L
    @Volatile
    private var isNtpSyncing: Boolean = false
    @Volatile
    private var isDeepScanning: Boolean = false
    @Volatile
    private var lastDeepScanTimeMs: Long? = null
    @Volatile
    private var pingEnabled: Boolean = true
    @Volatile
    private var sntpEnabled: Boolean = true
    @Volatile
    private var no3gPlmnPrefixes: Set<String> = setOf("230")
    @Volatile
    private var ntpSpreadMs: Long? = null

    // Monotonic kinematics, GNSS speed, DNS & TAC windows (S2, S6, S17)
    private var imuStationarySinceElapsedMs: Long? = null
    private val accelMagWindow = ArrayDeque<Pair<Long, Float>>() // elapsedMs, accelMag
    private val gnssSpeedWindow = ArrayDeque<Pair<Long, Float>>() // elapsedMs, speedMps
    private val altWindow = ArrayDeque<Triple<Long, Double, Float?>>() // elapsedMs, gnssAlt, baroAlt
    private val sim1TacHistory = ArrayDeque<Pair<Long, String>>() // elapsedMs, tac
    private val sim2TacHistory = ArrayDeque<Pair<Long, String>>()
    private var lastSim1Tac: String = ""
    private var lastSim2Tac: String = ""
    private var sustainedPingLossCount: Int = 0
    private var initialClockDiscontinuity: Int? = null
    private var prevClockDiscontinuity: Int? = null
    private var inFixClockJumps: Int = 0
    private val firstDnsByPlmn = HashMap<String, List<String>>()

    // Rolling windows for heading, sky freeze, Doppler-elev, C/N0 step, accuracy freeze, and sustained timers
    private data class HeadingSample(val elapsedMs: Long, val bearingDeg: Float, val yawRateRadPerSec: Float)
    private data class SatTrackSample(val elapsedMs: Long, val azDeg: Float, val elDeg: Float)
    private class TaTrackerState {
        val taSamples = ArrayDeque<Pair<Long, Int>>() // elapsedMs, ta
        var lastCi: String = ""
        var lastPci: Int = -1
        var baselineMedianTa: Int? = null
        var movingSinceElapsedMs: Long? = null
        var heldUntilElapsedMs: Long = 0L
        var heldDetail: String? = null
    }

    private val headingWindow = ArrayDeque<HeadingSample>()
    private var gyroMismatchStreak: Int = 0
    private var nmeaMismatchStreak: Int = 0
    private var extGnssMismatchStreak: Int = 0
    private var extGnssTimeSkewStreak: Int = 0
    private var lastTaCalEpochMs: Long = 0L
    private val freezeBaselineMap = HashMap<Pair<Int, Int>, SatTrackSample>()
    private val elevRingBySat = HashMap<Pair<Int, Int>, ArrayDeque<Pair<Long, Float>>>()
    private val cn0History = ArrayDeque<Triple<Long, Float, Int>>() // elapsedMs, avgCn0, satCount
    private val accFreezeHistory = ArrayDeque<Pair<Long, Float>>() // elapsedMs, hAcc

    private var l1OnlySinceElapsedMs: Long? = null
    private var constellationDropSinceElapsedMs: Long? = null
    private var adrMissingSinceElapsedMs: Long? = null
    private var sim1FsplOverTaStartMs: Long? = null
    private var sim1FsplOverTaLastTa: Int? = null
    private var sim2FsplOverTaStartMs: Long? = null
    private var sim2FsplOverTaLastTa: Int? = null
    private var sim1RfJamCritSinceMs: Long? = null
    private var sim2RfJamCritSinceMs: Long? = null
    private var dualSimJamSinceMs: Long? = null
    private var agcCn0SpoofSinceMs: Long? = null

    private val sim1TaTracker = TaTrackerState()
    private val sim2TaTracker = TaTrackerState()

    // Forensic incident log (deduplicated with 30s monotonic cooldown per check ID)
    private val incidents = mutableListOf<SecurityIncident>()
    private val lastIncidentByCheckId = mutableMapOf<String, Long>()
    private val incidentIdCounter = AtomicLong(1L)

    fun setSimulatedAttack(attack: SimulatedAttackType) {
        simulatedAttack = attack
    }

    fun setBtsDensityLookup(
        lookup: ((plmn: String, tac: String, ci: String, hasMatch: Boolean, lat: Double, lon: Double) -> BtsDensityResult)?
    ) {
        btsDensityLookup = lookup
    }

    fun setBtsCoverageLookup(lookup: ((plmn: String, lat: Double, lon: Double) -> BtsCoverage)?) {
        btsCoverageLookup = lookup
    }

    fun setBtsCoverageMode(mode: String) {
        btsCoverageMode = mode
    }

    fun setAlmanacCheckEnabled(enabled: Boolean) {
        almanacCheckEnabled = enabled
    }

    fun setThroughputTestActive(active: Boolean) {
        throughputTestActive = active
    }

    fun setLearnedCellLookup(
        lookup: ((sim: SimCellInfo, lat: Double, lon: Double) -> LearnedCellCheckResult)?
    ) {
        learnedCellLookup = lookup
    }

    fun configureSettings(
        profile: EnvironmentProfile,
        disabledChecks: Set<String>,
        hysteresisSeconds: Int,
        soundMode: AlertSoundMode,
        isCs: Boolean
    ) {
        environmentProfile = profile
        disabledCheckIds = disabledChecks
        alertHysteresisSeconds = hysteresisSeconds
        alertSoundMode = soundMode
        isCsLanguage = isCs
    }

    fun configureNetworkOptions(pingEnabled: Boolean, sntpEnabled: Boolean) {
        this.pingEnabled = pingEnabled
        val sntpChanged = this.sntpEnabled != sntpEnabled
        this.sntpEnabled = sntpEnabled
        if (!sntpEnabled && sntpChanged) {
            isNtpSyncing = false
            ntpOffsetFromElapsedMs = null
            ntpServerName = "—"
            ntpRttMs = null
            ntpStratum = null
            ntpValidServersCount = 0
            ntpSpreadMs = null
            ntpError = null
            _securityState.update { cur ->
                cur.copy(
                    timeDiagnostics = cur.timeDiagnostics.copy(
                        ntpTimeMs = null,
                        ntpServer = "—",
                        ntpRttMs = null,
                        ntpStratum = null,
                        ntpValidServersCount = 0,
                        ntpSpreadMs = null,
                        ntpError = null,
                        isNtpSyncing = false
                    )
                )
            }
        }
    }

    fun configureNo3gPlmnPrefixes(prefixes: Set<String>) {
        no3gPlmnPrefixes = prefixes.map { it.filter { ch -> ch.isDigit() } }.filter { it.isNotEmpty() }.toSet()
    }

    fun setExternalGnssState(state: ExternalGnssState) {
        externalGnssState = state
        _securityState.update { it.copy(externalGnss = state) }
    }

    fun setAlertNotifier(notifier: SecurityAlertNotifier?) {
        alertNotifier = notifier
    }

    fun setActiveSessionIdProvider(provider: (() -> Long?)?) {
        activeSessionIdProvider = provider
    }

    fun setTaCalibrationCallback(cb: ((SimCellInfo, GnssState) -> Unit)?) {
        taCalibrationCallback = cb
    }

    fun attachIncidentDao(dao: SecurityIncidentDao?) {
        incidentDao = dao
        incidentObserveJob?.cancel()
        if (dao != null) {
            incidentObserveJob = scope.launch(Dispatchers.IO) {
                try {
                    dao.observeRecent(500).collect { entities ->
                        val mapped = entities.map { e -> e.toDomainModel() }
                        synchronized(incidents) {
                            incidents.clear()
                            incidents.addAll(mapped)
                        }
                        _securityState.update { it.copy(recentIncidents = mapped) }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
        }
    }

    fun getLastSecurityInputsJson(): String = lastSecurityInputJson

    fun clearIncidents() {
        synchronized(incidents) {
            incidents.clear()
            lastIncidentByCheckId.clear()
        }
        val dao = incidentDao
        if (dao != null) {
            scope.launch(Dispatchers.IO) {
                try { dao.deleteAll() } catch (_: Exception) {}
            }
        }
        _securityState.update { it.copy(recentIncidents = emptyList()) }
    }

    fun resetSessionBaselines(preserveNtp: Boolean = false) {
        synchronized(evalLock) {
            imuStationarySinceElapsedMs = null
            accelMagWindow.clear()
            gnssSpeedWindow.clear()
            altWindow.clear()
            sim1TacHistory.clear()
            sim2TacHistory.clear()
            lastSim1Tac = ""
            lastSim2Tac = ""
            sustainedPingLossCount = 0
            initialClockDiscontinuity = null
            prevClockDiscontinuity = null
            inFixClockJumps = 0
            firstDnsByPlmn.clear()
            headingWindow.clear()
            gyroMismatchStreak = 0
            nmeaMismatchStreak = 0
            extGnssMismatchStreak = 0
            extGnssTimeSkewStreak = 0
            lastTaCalEpochMs = 0L
            freezeBaselineMap.clear()
            alertNotifier?.resetSessionState()
            elevRingBySat.clear()
            cn0History.clear()
            accFreezeHistory.clear()
            l1OnlySinceElapsedMs = null
            constellationDropSinceElapsedMs = null
            adrMissingSinceElapsedMs = null
            sim1FsplOverTaStartMs = null
            sim1FsplOverTaLastTa = null
            sim2FsplOverTaStartMs = null
            sim2FsplOverTaLastTa = null
            sim1RfJamCritSinceMs = null
            sim2RfJamCritSinceMs = null
            dualSimJamSinceMs = null
            agcCn0SpoofSinceMs = null
            resetTaTracker(sim1TaTracker)
            resetTaTracker(sim2TaTracker)
            simulatedAttack = SimulatedAttackType.NONE
            if (!preserveNtp) {
                ntpOffsetFromElapsedMs = null
                ntpServerName = "—"
                ntpRttMs = null
                ntpStratum = null
                ntpValidServersCount = 0
                ntpSpreadMs = null
                ntpError = null
                lastNtpSyncEpochMs = null
                lastNtpAttemptElapsedMs = 0L
            }
        }
    }

    private fun resetTaTracker(t: TaTrackerState) {
        t.taSamples.clear()
        t.lastCi = ""
        t.lastPci = -1
        t.baselineMedianTa = null
        t.movingSinceElapsedMs = null
        t.heldUntilElapsedMs = 0L
        t.heldDetail = null
    }

    fun setDeepScanActive(active: Boolean, completedEpochMs: Long? = null) {
        isDeepScanning = active
        if (completedEpochMs != null) {
            lastDeepScanTimeMs = completedEpochMs
        }
        _securityState.update {
            it.copy(
                isDeepScanning = isDeepScanning,
                lastDeepScanTimeMs = lastDeepScanTimeMs
            )
        }
    }

    fun syncNtpNow(force: Boolean = true) {
        if (!sntpEnabled) return
        val nowElapsed = SystemClock.elapsedRealtime()
        if (!force && isNtpSyncing) return
        if (!force && ntpOffsetFromElapsedMs != null && nowElapsed - lastNtpAttemptElapsedMs < 60_000L) return

        isNtpSyncing = true
        lastNtpAttemptElapsedMs = nowElapsed
        _securityState.update {
            it.copy(timeDiagnostics = it.timeDiagnostics.copy(isNtpSyncing = true))
        }
        scope.launch(Dispatchers.IO) {
            val result = SntpTimeClient.syncTime()
            isNtpSyncing = false
            result.onSuccess { res ->
                ntpOffsetFromElapsedMs = res.offsetFromElapsedMs
                ntpServerName = res.server
                ntpRttMs = res.rttMs
                ntpStratum = res.stratum
                ntpValidServersCount = res.validServersCount
                ntpSpreadMs = res.spreadMs
                ntpError = null
                lastNtpSyncEpochMs = res.syncedAtEpochMs
                lastNtpSyncElapsedMs = SystemClock.elapsedRealtime()
            }.onFailure { err ->
                ntpError = err.message ?: "NTP sync failed"
            }
            val nowE = SystemClock.elapsedRealtime()
            _securityState.update { cur ->
                cur.copy(
                    timeDiagnostics = cur.timeDiagnostics.copy(
                        ntpTimeMs = ntpOffsetFromElapsedMs?.let { nowE + it },
                        ntpServer = ntpServerName,
                        ntpRttMs = ntpRttMs,
                        ntpStratum = ntpStratum,
                        ntpValidServersCount = ntpValidServersCount,
                        ntpSpreadMs = ntpSpreadMs,
                        ntpError = ntpError,
                        lastNtpSyncEpochMs = lastNtpSyncEpochMs,
                        lastNtpSyncElapsedMs = lastNtpSyncElapsedMs,
                        isNtpSyncing = false
                    )
                )
            }
        }
    }

    fun evaluateNow(
        gnss: GnssState,
        cellular: CellularState,
        env: EnvironmentState,
        isDemoMode: Boolean
    ) = synchronized(evalLock) {
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowEpoch = System.currentTimeMillis()

        // Auto-sync NTP periodically (every 60s) when live & SNTP enabled
        if (!isDemoMode && sntpEnabled && (ntpOffsetFromElapsedMs == null || nowElapsed - lastNtpAttemptElapsedMs >= 60_000L)) {
            if (nowElapsed - lastNtpAttemptElapsedMs >= 15_000L) {
                syncNtpNow(force = false)
            }
        }

        // 1. Update IMU stationary state (S6 & S17: 2s accel stdDev < 0.05 & max |gyro| < 0.03, monotonic elapsed)
        val motion = env.motion
        accelMagWindow.addLast(nowElapsed to motion.accelMagnitude)
        while (accelMagWindow.isNotEmpty() && nowElapsed - accelMagWindow.first().first > 2000L) {
            accelMagWindow.removeFirst()
        }
        val accelStdDev = if (accelMagWindow.size >= 2) {
            val mean = accelMagWindow.sumOf { it.second.toDouble() } / accelMagWindow.size
            sqrt(accelMagWindow.sumOf { (it.second - mean) * (it.second - mean) } / accelMagWindow.size).toFloat()
        } else {
            abs(motion.accelMagnitude - 9.81f)
        }
        val maxGyro = maxOf(abs(motion.gyroX), abs(motion.gyroY), abs(motion.gyroZ))
        val isStationaryImu = accelStdDev < 0.05f && maxGyro < 0.03f
        if (isStationaryImu) {
            if (imuStationarySinceElapsedMs == null) {
                imuStationarySinceElapsedMs = nowElapsed
            }
        } else {
            imuStationarySinceElapsedMs = null
        }
        val imuStationarySec = imuStationarySinceElapsedMs?.let { ((nowElapsed - it) / 1000L).toInt().coerceIn(0, 3600) } ?: 0

        // Track GNSS speed Δv over the same 2s window (S6)
        if (!isDemoMode && gnss.hasFix) {
            val speedMps = (gnss.speedKmh / 3.6f).coerceAtLeast(0f)
            gnssSpeedWindow.addLast(nowElapsed to speedMps)
            while (gnssSpeedWindow.isNotEmpty() && nowElapsed - gnssSpeedWindow.first().first > 2200L) {
                gnssSpeedWindow.removeFirst()
            }
        } else {
            gnssSpeedWindow.clear()
        }
        val gnssSpeedDeltaWindowMps = if (gnssSpeedWindow.size >= 2) {
            val minV = gnssSpeedWindow.minOf { it.second }
            val maxV = gnssSpeedWindow.maxOf { it.second }
            maxV - minV
        } else 0f

        // 2. Update 5-second altitude delta window (GNSS vs Baro)
        val gnssAltForBaro = gnss.altitudeMsl ?: if (gnss.altitudeWgs84 != 0.0) gnss.altitudeWgs84 else null
        if (gnss.hasFix && gnssAltForBaro != null) {
            altWindow.addLast(Triple(nowElapsed, gnssAltForBaro, env.relativeAltitudeM))
            while (altWindow.isNotEmpty() && nowElapsed - altWindow.first().first > 6500L) {
                altWindow.removeFirst()
            }
        } else {
            altWindow.clear()
        }
        val oldestAlt = altWindow.firstOrNull()
        val gnssAltDelta = if (gnss.hasFix && gnssAltForBaro != null && oldestAlt != null && nowElapsed - oldestAlt.first >= 2500L) {
            (gnssAltForBaro - oldestAlt.second).toFloat()
        } else null
        val baroAltDelta = if (env.relativeAltitudeM != null && oldestAlt?.third != null && nowElapsed - oldestAlt.first >= 2500L) {
            env.relativeAltitudeM - oldestAlt.third!!
        } else null

        // 3. Track TAC changes over 2-minute window per SIM
        trackTacChange(cellular.sim1.tac, lastSim1Tac, sim1TacHistory, nowElapsed) { lastSim1Tac = it }
        trackTacChange(cellular.sim2.tac, lastSim2Tac, sim2TacHistory, nowElapsed) { lastSim2Tac = it }

        // 4. Track ping loss streak
        if (cellular.pingPacketLoss) {
            sustainedPingLossCount++
        } else if (cellular.pingRttMs != null) {
            sustainedPingLossCount = 0
        }

        if (gnss.hasGnssClockData && gnss.clockDiscontinuityCount >= 0) {
            if (initialClockDiscontinuity == null) {
                initialClockDiscontinuity = gnss.clockDiscontinuityCount
                prevClockDiscontinuity = gnss.clockDiscontinuityCount
            } else {
                val prev = prevClockDiscontinuity ?: gnss.clockDiscontinuityCount
                val step = (gnss.clockDiscontinuityCount - prev).coerceAtLeast(0)
                if (step > 0 && gnss.hasFix && gnss.satellitesUsedInFix >= 4) {
                    inFixClockJumps += step
                }
                prevClockDiscontinuity = gnss.clockDiscontinuityCount
            }
        }

        // 5. Heading Fusion (Gyroscope vs GNSS Bearing, S9: gated by hAcc <= 15m & speed > 14 km/h, signed modulo diff)
        var gnssBearingDelta4s: Float? = null
        var gyroYawDelta4s: Float? = null
        var gyroMismatchNow = false
        if (!isDemoMode && gnss.hasFix && gnss.horizontalAccuracyM <= 15f && gnss.speedKmh > 14f) {
            headingWindow.addLast(HeadingSample(nowElapsed, gnss.bearingDeg, motion.verticalYawRadPerSec))
            while (headingWindow.isNotEmpty() && nowElapsed - headingWindow.first().elapsedMs > 4500L) {
                headingWindow.removeFirst()
            }
            if (headingWindow.size >= 3 && nowElapsed - headingWindow.first().elapsedMs >= 2500L) {
                val oldest = headingWindow.first()
                val newest = headingWindow.last()
                val bDiff = ((newest.bearingDeg - oldest.bearingDeg + 540f) % 360f) - 180f
                gnssBearingDelta4s = bDiff

                var yawDegSum = 0.0
                for (i in 1 until headingWindow.size) {
                    val prev = headingWindow.elementAt(i - 1)
                    val cur = headingWindow.elementAt(i)
                    val dtSec = ((cur.elapsedMs - prev.elapsedMs) / 1000.0).coerceIn(0.0, 2.0)
                    val avgRad = (prev.yawRateRadPerSec + cur.yawRateRadPerSec) * 0.5
                    yawDegSum += Math.toDegrees(avgRad * dtSec)
                }
                gyroYawDelta4s = yawDegSum.toFloat()

                val turnDiff = abs(((bDiff - gyroYawDelta4s + 540f) % 360f) - 180f)
                val maxTurn = maxOf(abs(bDiff), abs(gyroYawDelta4s))
                if (turnDiff > 28f && maxTurn > 25f) {
                    gyroMismatchStreak++
                    if (gyroMismatchStreak >= 2) gyroMismatchNow = true
                } else {
                    gyroMismatchStreak = 0
                }
            }
        } else {
            headingWindow.clear()
            gyroMismatchStreak = 0
        }

        // Track consecutive NMEA mismatch epochs (S8)
        if (!isDemoMode && gnss.hasFix && gnss.nmeaVsLocationDistM != null) {
            val nmeaThresh = max(35.0, 3.0 * gnss.horizontalAccuracyM.toDouble())
            if (gnss.nmeaVsLocationDistM > nmeaThresh) {
                nmeaMismatchStreak++
            } else {
                nmeaMismatchStreak = 0
            }
        } else {
            nmeaMismatchStreak = 0
        }

        // 6. Stationary IMU vs Timing Advance Drop (S18: 15s median baseline & 3s move hysteresis)
        val (taDrop1, taDropDetail1) = trackStationaryTaDrop(
            sim = cellular.sim1,
            isStationary = isStationaryImu && !isDemoMode,
            stationarySec = imuStationarySec,
            nowElapsed = nowElapsed,
            tracker = sim1TaTracker
        )
        val (taDrop2, taDropDetail2) = trackStationaryTaDrop(
            sim = cellular.sim2,
            isStationary = isStationaryImu && !isDemoMode,
            stationarySec = imuStationarySec,
            nowElapsed = nowElapsed,
            tracker = sim2TaTracker
        )

        // Track S3 FSPL-over-TA 5s sustained timers & S14 RF jamming sustained timers
        val sim1Fspl5s = updateFsplOverTaTimer(cellular.sim1, nowElapsed, sim1FsplOverTaStartMs, sim1FsplOverTaLastTa) { s, t ->
            sim1FsplOverTaStartMs = s
            sim1FsplOverTaLastTa = t
        }
        val sim2Fspl5s = updateFsplOverTaTimer(cellular.sim2, nowElapsed, sim2FsplOverTaStartMs, sim2FsplOverTaLastTa) { s, t ->
            sim2FsplOverTaStartMs = s
            sim2FsplOverTaLastTa = t
        }

        val sim1Jam5s = updateRfJamCritTimer(cellular.sim1, nowElapsed, sim1RfJamCritSinceMs) { sim1RfJamCritSinceMs = it }
        val sim2Jam5s = updateRfJamCritTimer(cellular.sim2, nowElapsed, sim2RfJamCritSinceMs) { sim2RfJamCritSinceMs = it }
        val dualJamRaw = cellular.sim1.isServing && cellular.sim2.isServing &&
            (cellular.sim1.sinr ?: 10f) < -1f && (cellular.sim2.sinr ?: 10f) < -1f &&
            (cellular.sim1.rsrp ?: -140) > -95 && (cellular.sim2.rsrp ?: -140) > -95
        val dualJam10s = if (!isDemoMode && dualJamRaw) {
            if (dualSimJamSinceMs == null) dualSimJamSinceMs = nowElapsed
            nowElapsed - dualSimJamSinceMs!! >= 10_000L
        } else {
            dualSimJamSinceMs = null
            isDemoMode && dualJamRaw
        }

        // 7. GNSS Sky Freeze (>=60s) & Doppler vs Elevation Rate (>=60s sliding ring + median prRate) (S11, S12)
        val uniqueSats = GnssTelemetryEngine.deduplicateSatellites(gnss.satellites)
        var frozenConstellation = false
        var dopplerElevMismatches = 0
        if (!isDemoMode && uniqueSats.isNotEmpty()) {
            var matchedFreezeSats = 0
            var maxDeltaAzEl = 0f
            var longestSpanMs = 0L
            val activeKeys = HashSet<Pair<Int, Int>>()

            val prRateValues = uniqueSats.mapNotNull { it.pseudorangeRateMps }.sorted()
            val medianPrRate = if (prRateValues.isNotEmpty()) prRateValues[prRateValues.size / 2] else null

            for (s in uniqueSats) {
                val key = s.constellationType to s.svid
                activeKeys.add(key)

                // A. Dedicated sky freeze baseline (>= 60s, never reset prematurely)
                val base = freezeBaselineMap[key]
                if (base == null) {
                    freezeBaselineMap[key] = SatTrackSample(nowElapsed, s.azimuthDegrees, s.elevationDegrees)
                } else {
                    val span = nowElapsed - base.elapsedMs
                    if (span > longestSpanMs) longestSpanMs = span
                    val dElFreeze = s.elevationDegrees - base.elDeg
                    var dAzFreeze = abs(s.azimuthDegrees - base.azDeg)
                    if (dAzFreeze > 180f) dAzFreeze = 360f - dAzFreeze
                    val combined = dAzFreeze + abs(dElFreeze)
                    if (span >= 55_000L) {
                        matchedFreezeSats++
                        if (combined > maxDeltaAzEl) maxDeltaAzEl = combined
                    }
                }

                // B. Sliding >= 60s elevation ring buffer + median-adjusted prRate (S11)
                val ring = elevRingBySat.getOrPut(key) { ArrayDeque() }
                ring.addLast(nowElapsed to s.elevationDegrees)
                while (ring.isNotEmpty() && nowElapsed - ring.first().first > 75_000L) {
                    ring.removeFirst()
                }
                val windowBase = ring.firstOrNull()
                val prRate = s.pseudorangeRateMps
                if (windowBase != null &&
                    nowElapsed - windowBase.first >= 55_000L &&
                    s.elevationDegrees in 10f..80f &&
                    prRate != null &&
                    medianPrRate != null
                ) {
                    val dEl = s.elevationDegrees - windowBase.second
                    val prResid = prRate - medianPrRate
                    if ((dEl > 0.25f && prResid > 50f) || (dEl < -0.25f && prResid < -50f)) {
                        dopplerElevMismatches++
                    }
                }
            }
            freezeBaselineMap.keys.retainAll(activeKeys)
            elevRingBySat.keys.retainAll(activeKeys)
            if (matchedFreezeSats >= 6 && longestSpanMs >= 60_000L && maxDeltaAzEl < 0.05f) {
                frozenConstellation = true
            }
        } else if (isDemoMode || uniqueSats.isEmpty()) {
            freezeBaselineMap.clear()
            elevRingBySat.clear()
        }

        val liveAvgCn0 = uniqueSats.map { it.cn0DbHz }.filter { it > 0f }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
        var takeoverJumpDb: Float? = null
        if (!isDemoMode && liveAvgCn0 != null) {
            cn0History.addLast(Triple(nowElapsed, liveAvgCn0, uniqueSats.size))
            while (cn0History.isNotEmpty() && nowElapsed - cn0History.first().first > 4500L) {
                cn0History.removeFirst()
            }
            if (isStationaryImu && imuStationarySec >= 5 && uniqueSats.size >= 6 && cn0History.size >= 2) {
                val old = cn0History.first()
                if (nowElapsed - old.first >= 1500L && old.third >= 6) {
                    val jump = liveAvgCn0 - old.second
                    if (jump >= 9.0f) takeoverJumpDb = jump
                }
            }
        } else {
            cn0History.clear()
        }

        // Sustained timers for L1-only (>=10s), constellation drop (>=10s), ADR missing (>=15s) (S12, S19)
        val l1OnlyCond = gnss.hasEverSeenDualFreq && uniqueSats.size >= 8 && (liveAvgCn0 ?: 0f) > 32f && gnss.l5InViewCount == 0
        val l1Only10s = if (!isDemoMode && l1OnlyCond) {
            if (l1OnlySinceElapsedMs == null) l1OnlySinceElapsedMs = nowElapsed
            nowElapsed - l1OnlySinceElapsedMs!! >= 10_000L
        } else {
            l1OnlySinceElapsedMs = null
            isDemoMode && l1OnlyCond
        }

        val gpsSatsCount = uniqueSats.count { it.constellationType == 1 }
        val nonGpsSatsCount = uniqueSats.count { it.constellationType != 1 }
        val constDropCond = gnss.hasEverSeenMultiConstellation && gpsSatsCount >= 7 && (liveAvgCn0 ?: 0f) > 33f && nonGpsSatsCount == 0
        val constDrop10s = if (!isDemoMode && constDropCond) {
            if (constellationDropSinceElapsedMs == null) constellationDropSinceElapsedMs = nowElapsed
            nowElapsed - constellationDropSinceElapsedMs!! >= 10_000L
        } else {
            constellationDropSinceElapsedMs = null
            isDemoMode && constDropCond
        }

        val adrMissingCond = gnss.hasEverSeenValidAdr && gnss.satellitesUsedInFix >= 6 && (liveAvgCn0 ?: 0f) > 38f && gnss.adrValidCount == 0
        val adrMissing15s = if (!isDemoMode && adrMissingCond) {
            if (adrMissingSinceElapsedMs == null) adrMissingSinceElapsedMs = nowElapsed
            nowElapsed - adrMissingSinceElapsedMs!! >= 15_000L
        } else {
            adrMissingSinceElapsedMs = null
            isDemoMode && adrMissingCond
        }

        // S17: Frozen accuracy history over >= 15s time span
        var frozenAccWithHighHdop = false
        if (!isDemoMode && gnss.hasFix && gnss.horizontalAccuracyM > 0f) {
            accFreezeHistory.addLast(nowElapsed to gnss.horizontalAccuracyM)
            while (accFreezeHistory.isNotEmpty() && nowElapsed - accFreezeHistory.first().first > 18_000L) {
                accFreezeHistory.removeFirst()
            }
            if (accFreezeHistory.size >= 5 &&
                nowElapsed - accFreezeHistory.first().first >= 15_000L &&
                gnss.hdop >= 3.0f &&
                gnss.horizontalAccuracyM <= 1.5f
            ) {
                val minAcc = accFreezeHistory.minOf { it.second }
                val maxAcc = accFreezeHistory.maxOf { it.second }
                if (maxAcc - minAcc < 0.01f) {
                    frozenAccWithHighHdop = true
                }
            }
        } else {
            accFreezeHistory.clear()
        }

        // 8. Network / Device integrity flags & LinkProperties DNS inspection (S2, S7)
        val netFlags = readNetworkFlags()
        val activeDataPlmn = when {
            cellular.sim2.isDataActive && cellular.sim2.plmn.isNotBlank() -> cellular.sim2.plmn
            cellular.sim1.isDataActive && cellular.sim1.plmn.isNotBlank() -> cellular.sim1.plmn
            cellular.sim1.plmn.isNotBlank() -> cellular.sim1.plmn
            else -> ""
        }
        var dnsChangedWithinPlmn = false
        if (!isDemoMode && activeDataPlmn.isNotBlank() && netFlags.dnsServers.isNotEmpty()) {
            val initialDns = firstDnsByPlmn[activeDataPlmn]
            if (initialDns == null) {
                firstDnsByPlmn[activeDataPlmn] = netFlags.dnsServers
            } else if (initialDns != netFlags.dnsServers) {
                dnsChangedWithinPlmn = true
            }
        }

        val devOpts = try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        } catch (_: Exception) { false }
        val adbOn = try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        } catch (_: Exception) { false }
        val autoTimeEnabled = try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME, 1) == 1
        } catch (_: Exception) { true }

        val effectiveNtpMs = if (isDemoMode) {
            nowEpoch
        } else {
            ntpOffsetFromElapsedMs?.let { nowElapsed + it }
        }

        // S7: Return null if GNSS fix or hardware UTC is older than 3000ms
        val alignedFixTimeMs = if (isDemoMode) {
            nowEpoch
        } else {
            val raw = gnss.fixTimestampMs
            val capElapsed = gnss.fixElapsedMs
            if (raw != null && capElapsed != null) {
                val age = nowElapsed - capElapsed
                if (age in 0L..3000L) raw + age else null
            } else null
        }
        val alignedHwUtcMs = if (isDemoMode) {
            nowEpoch
        } else {
            val raw = gnss.gnssHardwareUtcMs
            val capElapsed = gnss.gnssHardwareUtcElapsedMs
            if (raw != null && capElapsed != null) {
                val age = nowElapsed - capElapsed
                if (age in 0L..3000L) raw + age else null
            } else null
        }

        // S1: Query cached BTS density / TAC proximity if GNSS fix is available
        val density1 = if (!isDemoMode && gnss.hasFix && cellular.sim1.isServing) {
            btsDensityLookup?.invoke(
                cellular.sim1.plmn,
                cellular.sim1.tac,
                cellular.sim1.ci,
                cellular.sim1.btsMatch != null,
                gnss.latitude,
                gnss.longitude
            ) ?: BtsDensityResult()
        } else BtsDensityResult()

        val density2 = if (!isDemoMode && gnss.hasFix && cellular.sim2.isServing) {
            btsDensityLookup?.invoke(
                cellular.sim2.plmn,
                cellular.sim2.tac,
                cellular.sim2.ci,
                cellular.sim2.btsMatch != null,
                gnss.latitude,
                gnss.longitude
            ) ?: BtsDensityResult()
        } else BtsDensityResult()

        // F1: Query learned cell map if GNSS fix is valid
        val learned1 = if (!isDemoMode && gnss.hasFix && cellular.sim1.isServing) {
            learnedCellLookup?.invoke(cellular.sim1, gnss.latitude, gnss.longitude) ?: LearnedCellCheckResult()
        } else LearnedCellCheckResult()
        val learned2 = if (!isDemoMode && gnss.hasFix && cellular.sim2.isServing) {
            learnedCellLookup?.invoke(cellular.sim2, gnss.latitude, gnss.longitude) ?: LearnedCellCheckResult()
        } else LearnedCellCheckResult()

        // F6 & A10: External BT GNSS distance & modulo-day latency-compensated UTC skew (3 epochs > 1500ms)
        val ext = externalGnssState
        val extFresh = ext.isEnabled && ext.latitude != null && ext.longitude != null &&
            (nowElapsed - ext.lastUpdateElapsedMs <= 10_000L)
        val extDistM = if (!isDemoMode && gnss.hasFix && extFresh) {
            BtsGeoUtils.haversineDistanceMeters(gnss.latitude, gnss.longitude, ext.latitude!!, ext.longitude!!)
        } else null
        val extTimeDiffMs = if (!isDemoMode && extFresh && ext.utcMs != null && alignedFixTimeMs != null) {
            val extAgeMs = (nowElapsed - ext.lastUpdateElapsedMs).coerceIn(0L, 15_000L)
            val alignedExtUtcMs = ext.utcMs + extAgeMs
            val dayMod = Math.floorMod(alignedFixTimeMs - alignedExtUtcMs, 86_400_000L)
            if (dayMod > 43_200_000L) dayMod - 86_400_000L else dayMod
        } else null
        val extThreshM = max(30.0, 3.0 * gnss.horizontalAccuracyM.toDouble())
        if (extDistM != null && extDistM > extThreshM) {
            extGnssMismatchStreak++
        } else {
            extGnssMismatchStreak = 0
        }
        if (extTimeDiffMs != null && abs(extTimeDiffMs) > 1500L) {
            extGnssTimeSkewStreak++
        } else {
            extGnssTimeSkewStreak = 0
        }

        // F13: Automatic TA Calibration sampling (throttled every 5s in live mode)
        if (!isDemoMode && gnss.hasFix && nowElapsed - lastTaCalEpochMs >= 5_000L) {
            lastTaCalEpochMs = nowElapsed
            taCalibrationCallback?.let { cb ->
                if (cellular.sim1.isServing) cb(cellular.sim1, gnss)
                if (cellular.sim2.isServing) cb(cellular.sim2, gnss)
            }
        }

        val effectiveNtpEnabled = isDemoMode || sntpEnabled
        val timeDiag = TimeSyncDiagnostics(
            ntpTimeMs = if (effectiveNtpEnabled) effectiveNtpMs else null,
            ntpServer = when {
                isDemoMode -> "demo.ntp.vut.cz"
                !sntpEnabled -> "—"
                else -> ntpServerName
            },
            ntpRttMs = if (isDemoMode) 12L else if (sntpEnabled) ntpRttMs else null,
            ntpStratum = if (isDemoMode) 2 else if (sntpEnabled) ntpStratum else null,
            ntpValidServersCount = if (isDemoMode) 3 else if (sntpEnabled) ntpValidServersCount else 0,
            ntpSpreadMs = if (isDemoMode || !sntpEnabled) null else ntpSpreadMs,
            ntpError = if (isDemoMode || !sntpEnabled) null else ntpError,
            lastNtpSyncEpochMs = if (isDemoMode) nowEpoch else if (sntpEnabled) lastNtpSyncEpochMs else null,
            lastNtpSyncElapsedMs = if (isDemoMode) nowElapsed else if (sntpEnabled) lastNtpSyncElapsedMs else null,
            isNtpSyncing = !isDemoMode && sntpEnabled && isNtpSyncing,
            systemTimeMs = nowEpoch,
            gnssFixTimeMs = alignedFixTimeMs,
            gnssHardwareUtcMs = alignedHwUtcMs,
            clockDiscontinuityCount = gnss.clockDiscontinuityCount,
            clockDriftNanosPerSec = gnss.clockDriftNanosPerSec,
            clockBiasUncertaintyNanos = gnss.clockBiasUncertaintyNanos
        )

        val sitesWithin2km = maxOf(density1.btsSitesWithin2km, density2.btsSitesWithin2km, density1.denseCellCount2km, density2.denseCellCount2km)

        val cov1 = when (btsCoverageMode) {
            "ALWAYS_NO_DB" -> BtsCoverage.NONE
            "ALWAYS_WITH_DB" -> BtsCoverage.OK
            else -> if (!isDemoMode && gnss.hasFix && cellular.sim1.isServing) {
                btsCoverageLookup?.invoke(cellular.sim1.plmn, gnss.latitude, gnss.longitude) ?: BtsCoverage.OK
            } else BtsCoverage.OK
        }
        val cov2 = when (btsCoverageMode) {
            "ALWAYS_NO_DB" -> BtsCoverage.NONE
            "ALWAYS_WITH_DB" -> BtsCoverage.OK
            else -> if (!isDemoMode && gnss.hasFix && cellular.sim2.isServing) {
                btsCoverageLookup?.invoke(cellular.sim2.plmn, gnss.latitude, gnss.longitude) ?: BtsCoverage.OK
            } else BtsCoverage.OK
        }

        // B5: AGC + C/N0 spoofing combo sustained >= 5s
        val l1Drop = if (gnss.avgAgcDb != null && gnss.agcBaselineDb != null) gnss.agcBaselineDb - gnss.avgAgcDb else null
        val l5Drop = if (gnss.avgAgcL5Db != null && gnss.agcL5BaselineDb != null) gnss.agcL5BaselineDb - gnss.avgAgcL5Db else null
        val maxAgcDrop = listOfNotNull(l1Drop, l5Drop).maxOrNull()
        val cn0Base = gnss.cn0BaselineDbHz
        val cn0Diff = if (liveAvgCn0 != null && cn0Base != null) liveAvgCn0 - cn0Base else null
        val comboRaw = gnss.agcWarmedUp && maxAgcDrop != null && cn0Diff != null && maxAgcDrop >= 3.0 && cn0Diff >= 3.0f
        val agcCn0Spoof5s = if (!isDemoMode && comboRaw) {
            if (agcCn0SpoofSinceMs == null) agcCn0SpoofSinceMs = nowElapsed
            nowElapsed - agcCn0SpoofSinceMs!! >= 5000L
        } else {
            agcCn0SpoofSinceMs = null
            isDemoMode && comboRaw
        }

        // B6: Sky geometry vs GPS YUMA / Galileo almanac
        val skyRes = if (!isDemoMode && almanacCheckEnabled && gnss.hasFix && alignedFixTimeMs != null) {
            SkyGeometryValidator.evaluate(
                satellites = gnss.satellites,
                latDeg = gnss.latitude,
                lonDeg = gnss.longitude,
                altM = gnss.altitudeWgs84,
                utcTimeMs = alignedFixTimeMs
            )
        } else null

        val ctxSnap = SecurityContextSnapshot(
            imuStationarySeconds = imuStationarySec,
            isImuStationaryNow = isStationaryImu && !isDemoMode,
            baroAltDelta5sM = baroAltDelta,
            gnssAltDelta5sM = gnssAltDelta,
            sim1TacChanges2Min = sim1TacHistory.size,
            sim2TacChanges2Min = sim2TacHistory.size,
            sustainedPingLossCount = sustainedPingLossCount,
            devOptionsEnabled = devOpts,
            adbEnabled = adbOn,
            hasVpnActive = netFlags.hasVpn,
            hasValidatedInternet = netFlags.hasValidatedInternet,
            initialClockDiscontinuity = initialClockDiscontinuity,
            inFixClockDiscontinuityJumps = inFixClockJumps,
            gnssBearingDelta4sDeg = gnssBearingDelta4s,
            gyroYawDelta4sDeg = gyroYawDelta4s,
            gyroTurnMismatchDetected = gyroMismatchNow,
            magneticFieldUt = motion.magneticFieldUt,
            stepsLast6s = motion.stepsLast6s,
            isWalkingDetected = motion.isWalkingDetected && !isDemoMode,
            stationaryTaDropDetectedSim1 = taDrop1,
            stationaryTaDropDetectedSim2 = taDrop2,
            stationaryTaDropDetailSim1 = taDropDetail1,
            stationaryTaDropDetailSim2 = taDropDetail2,
            frozenConstellationDetected = frozenConstellation,
            dopplerElevationMismatchCount = dopplerElevMismatches,
            cn0TakeoverJumpDb = takeoverJumpDb,
            frozenAccuracyWithHighHdop = frozenAccWithHighHdop,
            dnsServers = netFlags.dnsServers,
            hasPrivateCellularDns = netFlags.hasPrivateCellularDns,
            hasCaptivePortal = netFlags.hasCaptivePortal,
            isCellularDataSuspended = netFlags.isCellularDataSuspended,
            gnssSpeedDeltaWindowMps = gnssSpeedDeltaWindowMps,
            isAutoTimeEnabled = autoTimeEnabled,
            nmeaMismatchConsecutiveEpochs = if (isDemoMode) 3 else nmeaMismatchStreak,
            l1OnlySustained10s = l1Only10s,
            constellationDropSustained10s = constDrop10s,
            adrMissingSustained15s = adrMissing15s,
            sim1PowerVsTaFsplSustained5s = if (isDemoMode) false else sim1Fspl5s,
            sim2PowerVsTaFsplSustained5s = if (isDemoMode) false else sim2Fspl5s,
            sim1RfJamCriticalSustained5s = if (isDemoMode) true else sim1Jam5s,
            sim2RfJamCriticalSustained5s = if (isDemoMode) true else sim2Jam5s,
            dualSimJamSustained10s = dualJam10s,
            sim1UnknownInDenseDb = density1.unknownInDenseDb,
            sim2UnknownInDenseDb = density2.unknownInDenseDb,
            sim1TacNotInDbNear5km = density1.tacNotInDbNear5km,
            sim2TacNotInDbNear5km = density2.tacNotInDbNear5km,
            dnsChangedWithinPlmn = dnsChangedWithinPlmn,
            externalGnssDistM = extDistM,
            externalGnssTimeDiffMs = extTimeDiffMs,
            externalGnssMismatchSustained3Epochs = extGnssMismatchStreak >= 3,
            sim1LearnedUnknown = learned1.unknown,
            sim1LearnedConflict = learned1.conflict,
            sim2LearnedUnknown = learned2.unknown,
            sim2LearnedConflict = learned2.conflict,
            btsSitesWithin2km = sitesWithin2km,
            externalGnssTimeSkewSustained3Epochs = extGnssTimeSkewStreak >= 3,
            pingEvaluated = isDemoMode || pingEnabled,
            agcCn0SpoofSustained5s = agcCn0Spoof5s,
            skyGeometryResult = skyRes,
            throughputTestActive = throughputTestActive,
            sim1BtsCoverage = cov1,
            sim2BtsCoverage = cov2
        )

        val evaluated = SecurityAnalyzer.evaluate(
            gnssInput = gnss,
            cellularInput = cellular,
            timeDiagInput = timeDiag,
            ctx = ctxSnap,
            simulatedAttack = if (isDemoMode) simulatedAttack else SimulatedAttackType.NONE,
            environmentProfile = environmentProfile,
            disabledCheckIds = disabledCheckIds,
            no3gPlmnPrefixes = no3gPlmnPrefixes
        )

        lastCtxSnapshot = ctxSnap
        lastTimeDiag = timeDiag
        val serializedJson = SecurityInputSerializer.serialize(gnss, cellular, timeDiag, ctxSnap, evaluated)
        lastSecurityInputJson = serializedJson

        // F3: Record new WARNING / CRITICAL incidents into timeline + persistent DB
        recordIncidents(
            checks = evaluated.checks,
            nowEpoch = nowEpoch,
            nowElapsed = nowElapsed,
            lat = if (gnss.hasFix) gnss.latitude else null,
            lon = if (gnss.hasFix) gnss.longitude else null,
            inputsJson = serializedJson
        )

        // F5: Trigger alert notification with hysteresis & repeat cooldown
        alertNotifier?.processSecurityEvaluation(
            checks = evaluated.checks,
            nowElapsedMs = nowElapsed,
            hysteresisSeconds = alertHysteresisSeconds,
            soundMode = alertSoundMode,
            isCs = isCsLanguage
        )

        val currentIncidents = synchronized(incidents) { incidents.toList() }
        _securityState.update {
            evaluated.copy(
                recentIncidents = currentIncidents,
                isDeepScanning = isDeepScanning,
                lastDeepScanTimeMs = lastDeepScanTimeMs,
                externalGnss = ext
            )
        }
    }

    private fun updateFsplOverTaTimer(
        sim: SimCellInfo,
        nowElapsed: Long,
        startMs: Long?,
        lastTa: Int?,
        update: (Long?, Int?) -> Unit
    ): Boolean {
        val ta = sim.timingAdvance
        val rsrp = sim.rsrp
        if (!sim.isServing || ta == null || rsrp == null) {
            update(null, null)
            return false
        }
        val taStepM = if (ta > 0 && (sim.estimatedDistanceM ?: 0.0) > 0.0) sim.estimatedDistanceM!! / ta else 78.12
        val dMin = max(50.0, (ta - 1).coerceAtLeast(0) * taStepM)
        val freq = (sim.dlFreqMhz ?: sim.btsMatch?.let { BtsGeoUtils.bandToApproxFreqMhz(it.dbBand) } ?: 700.0).coerceIn(450.0, 6000.0)
        val fsplDb = BtsGeoUtils.calculateFsplDb(freq, dMin) ?: run {
            update(null, ta)
            return false
        }
        val rsrpMax = 40.0 - fsplDb
        val taStable = lastTa == null || abs(ta - lastTa) <= 1
        return if (rsrp > rsrpMax + 10.0 && taStable) {
            val start = startMs ?: nowElapsed
            update(start, ta)
            nowElapsed - start >= 5000L
        } else {
            update(null, ta)
            false
        }
    }

    private fun updateRfJamCritTimer(
        sim: SimCellInfo,
        nowElapsed: Long,
        sinceMs: Long?,
        update: (Long?) -> Unit
    ): Boolean {
        if (!sim.isServing || sim.rssi == null || sim.rsrp == null) {
            update(null)
            return false
        }
        val nRb = when (sim.channelBandwidthKhz) {
            1400 -> 6
            3000 -> 15
            5000 -> 25
            10000 -> 50
            15000 -> 75
            20000 -> 100
            else -> 100
        }
        val expGap = 10.0 * kotlin.math.log10(12.0 * nRb.toDouble())
        val gap = sim.rssi - sim.rsrp
        return if (gap > expGap + 9.0 && (sim.sinr ?: 10f) < 0f) {
            val start = sinceMs ?: nowElapsed
            update(start)
            nowElapsed - start >= 5000L
        } else {
            update(null)
            false
        }
    }

    private fun trackTacChange(
        currentTac: String,
        previousTac: String,
        history: ArrayDeque<Pair<Long, String>>,
        nowElapsed: Long,
        updatePrev: (String) -> Unit
    ) {
        if (currentTac.isNotBlank() && currentTac != "N/A" &&
            !currentTac.contains("RRC", ignoreCase = true) &&
            !currentTac.contains("Standby", ignoreCase = true)
        ) {
            if (previousTac.isNotBlank() && previousTac != currentTac) {
                history.addLast(nowElapsed to currentTac)
            }
            updatePrev(currentTac)
        }
        while (history.isNotEmpty() && nowElapsed - history.first().first > 120_000L) {
            history.removeFirst()
        }
    }

    private fun trackStationaryTaDrop(
        sim: SimCellInfo,
        isStationary: Boolean,
        stationarySec: Int,
        nowElapsed: Long,
        tracker: TaTrackerState
    ): Pair<Boolean, String?> {
        val currentTa = sim.timingAdvance
        if (!isStationary) {
            if (tracker.movingSinceElapsedMs == null) {
                tracker.movingSinceElapsedMs = nowElapsed
            } else if (nowElapsed - tracker.movingSinceElapsedMs!! >= 3000L) {
                tracker.taSamples.clear()
                tracker.baselineMedianTa = null
                tracker.lastCi = ""
                tracker.lastPci = -1
            }
            return (nowElapsed < tracker.heldUntilElapsedMs) to (if (nowElapsed < tracker.heldUntilElapsedMs) tracker.heldDetail else null)
        }
        tracker.movingSinceElapsedMs = null

        if (!sim.isServing || currentTa == null) {
            return (nowElapsed < tracker.heldUntilElapsedMs) to (if (nowElapsed < tracker.heldUntilElapsedMs) tracker.heldDetail else null)
        }

        // Keep 15s stationary TA history and derive median baseline (S18)
        tracker.taSamples.addLast(nowElapsed to currentTa)
        while (tracker.taSamples.isNotEmpty() && nowElapsed - tracker.taSamples.first().first > 15_000L) {
            tracker.taSamples.removeFirst()
        }
        val baseMedian = tracker.baselineMedianTa
        val cellSwitched = tracker.lastCi.isNotEmpty() && (sim.ci != tracker.lastCi || sim.pci != tracker.lastPci)

        if (baseMedian != null && baseMedian - currentTa >= 4 && currentTa <= 2 && (cellSwitched || sim.neighbors.isEmpty())) {
            val detail = "TA $baseMedian → $currentTa (PCI ${tracker.lastPci}→${sim.pci})"
            tracker.heldDetail = detail
            tracker.heldUntilElapsedMs = nowElapsed + 90_000L
            tracker.taSamples.clear()
            tracker.taSamples.addLast(nowElapsed to currentTa)
            tracker.baselineMedianTa = currentTa
            tracker.lastCi = sim.ci
            tracker.lastPci = sim.pci
            return true to detail
        }

        if (stationarySec >= 10 && tracker.taSamples.isNotEmpty()) {
            val sorted = tracker.taSamples.map { it.second }.sorted()
            tracker.baselineMedianTa = sorted[sorted.size / 2]
            tracker.lastCi = sim.ci
            tracker.lastPci = sim.pci
        }
        return (nowElapsed < tracker.heldUntilElapsedMs) to (if (nowElapsed < tracker.heldUntilElapsedMs) tracker.heldDetail else null)
    }

    private data class NetworkFlags(
        val hasVpn: Boolean = false,
        val hasValidatedInternet: Boolean = true,
        val dnsServers: List<String> = emptyList(),
        val hasPrivateCellularDns: Boolean = false,
        val hasCaptivePortal: Boolean = false,
        val isCellularDataSuspended: Boolean = false
    )

    private fun readNetworkFlags(): NetworkFlags {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return NetworkFlags()
            val net = cm.activeNetwork ?: return NetworkFlags(hasValidatedInternet = false)
            val caps = cm.getNetworkCapabilities(net) ?: return NetworkFlags(hasValidatedInternet = false)
            val vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            val wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            val cellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
            val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val captive = cellular && !wifi && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)

            val dnsList = try {
                cm.getLinkProperties(net)?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
            } catch (_: Exception) {
                emptyList()
            }

            val privateCellDns = if (cellular && !wifi && !vpn) {
                cm.getLinkProperties(net)?.dnsServers?.any { addr ->
                    when (addr) {
                        is Inet4Address -> addr.isSiteLocalAddress || addr.isLoopbackAddress
                        is Inet6Address -> addr.isSiteLocalAddress || (addr.address.isNotEmpty() && (addr.address[0].toInt() and 0xFE) == 0xFC)
                        else -> false
                    }
                } == true
            } else false

            val dataSuspended = if (cellular && !wifi &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
            ) {
                try {
                    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
                    val activeSubId = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                        try { SubscriptionManager.getActiveDataSubscriptionId() } catch (_: Exception) { -1 }
                    } else {
                        try { SubscriptionManager.getDefaultDataSubscriptionId() } catch (_: Exception) { -1 }
                    }
                    val subTm = if (activeSubId != -1) tm?.createForSubscriptionId(activeSubId) else tm
                    @Suppress("DEPRECATION")
                    (subTm ?: tm)?.dataState == TelephonyManager.DATA_SUSPENDED
                } catch (_: Exception) {
                    false
                }
            } else false

            NetworkFlags(
                hasVpn = vpn,
                hasValidatedInternet = validated,
                dnsServers = dnsList,
                hasPrivateCellularDns = privateCellDns,
                hasCaptivePortal = captive,
                isCellularDataSuspended = dataSuspended
            )
        } catch (_: Exception) {
            NetworkFlags()
        }
    }

    private fun recordIncidents(
        checks: List<SecurityCheckResult>,
        nowEpoch: Long,
        nowElapsed: Long,
        lat: Double?,
        lon: Double?,
        inputsJson: String
    ) {
        val activeSessionId = activeSessionIdProvider?.invoke()
        val dao = incidentDao
        val toPersist = mutableListOf<SecurityIncidentEntity>()

        synchronized(incidents) {
            for (chk in checks) {
                if (chk.severity == ThreatSeverity.WARNING || chk.severity == ThreatSeverity.CRITICAL) {
                    val lastMs = lastIncidentByCheckId[chk.id] ?: -60_000L
                    if (nowElapsed - lastMs >= 30_000L) {
                        lastIncidentByCheckId[chk.id] = nowElapsed
                        val entity = SecurityIncidentEntity(
                            sessionId = activeSessionId,
                            timestampMs = nowEpoch,
                            checkId = chk.id,
                            category = chk.category.name,
                            severity = chk.severity.name,
                            titleCs = chk.titleCs,
                            titleEn = chk.titleEn,
                            detailCs = "${chk.summaryCs} [${chk.measuredValue}]",
                            detailEn = "${chk.summaryEn} [${chk.measuredValue}]",
                            latitude = lat,
                            longitude = lon,
                            inputsJson = inputsJson
                        )
                        if (dao != null) {
                            toPersist.add(entity)
                        } else {
                            incidents.add(
                                0,
                                entity.copy(id = incidentIdCounter.getAndIncrement()).toDomainModel()
                            )
                            if (incidents.size > 200) {
                                incidents.removeAt(incidents.lastIndex)
                            }
                        }
                    }
                }
            }
        }
        if (dao != null && toPersist.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                try {
                    for (e in toPersist) {
                        dao.insertIncident(e)
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun SecurityIncidentEntity.toDomainModel(): SecurityIncident = SecurityIncident(
        id = id,
        timestampMs = timestampMs,
        category = runCatching { ThreatCategory.valueOf(category) }.getOrDefault(ThreatCategory.INTEGRITY),
        severity = runCatching { ThreatSeverity.valueOf(severity) }.getOrDefault(ThreatSeverity.WARNING),
        titleCs = titleCs,
        titleEn = titleEn,
        detailCs = detailCs,
        detailEn = detailEn,
        sessionId = sessionId,
        checkId = checkId,
        latitude = latitude,
        longitude = longitude,
        inputsJson = inputsJson,
        userNote = userNote,
        userVerdict = userVerdict
    )
}
