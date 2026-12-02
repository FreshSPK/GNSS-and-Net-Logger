package com.example.telemetry

import android.content.Context
import android.content.pm.PackageManager
import android.location.GnssMeasurementsEvent
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.OnNmeaMessageListener
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import com.example.model.GnssState
import com.example.model.SatelliteInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

class GnssTelemetryEngine(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private val _gnssState = MutableStateFlow(GnssState())
    val gnssState: StateFlow<GnssState> = _gnssState.asStateFlow()

    private var lastValidGpsLocation: Location? = null
    private var validFixesSinceAcquisition = 0
    private var agcBaselineDb: Double? = null
    private var agcSamplesCount = 0
    private var isNmeaDopAvailable = false
    @Volatile
    private var isStarted = false
    private var startElapsedMs: Long = 0L
    @Volatile
    private var lastFixElapsedMs: Long = 0L
    private var measuredTtffSec: Float? = null
    private var latestGeoidSepM: Double? = null
    private var hasEverSeenDualFreq = false
    private var hasEverSeenMultiConstellation = false
    private var hasEverSeenValidAdr = false
    private var latestNmeaLat: Double? = null
    private var latestNmeaLon: Double? = null
    private var latestNmeaFixElapsedMs: Long = 0L
    private data class NmeaFixSample(val utcMillisOfDay: Long, val lat: Double, val lon: Double)
    private val nmeaFixBuffer = ArrayDeque<NmeaFixSample>()
    @Volatile
    private var latestSatPrRates: Map<Pair<Int, Int>, Float> = emptyMap()
    private var jumpEventsCount = 0
    private val jumpTimestampsElapsed = ArrayDeque<Long>()
    private var lastJumpSpeedMs: Float? = null
    private var gnssThread: android.os.HandlerThread? = null
    private var gnssHandler: android.os.Handler? = null

    interface RawGnssSink {
        fun onLocation(location: Location)
        fun onGnssStatus(status: GnssStatus)
        fun onGnssMeasurements(event: GnssMeasurementsEvent, approxLat: Double, approxLon: Double, approxAlt: Double)
    }

    @Volatile
    private var rawSink: RawGnssSink? = null

    fun setRawGnssSink(sink: RawGnssSink?) {
        rawSink = sink
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            rawSink?.onLocation(location)
            if (filterGpsLocation(location)) {
                updateLocationState(location)
            }
        }
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    private val gnssStatusCallback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            rawSink?.onGnssStatus(status)
            parseGnssStatus(status)
        }
    }

    private val gnssMeasurementsCallback = object : GnssMeasurementsEvent.Callback() {
        override fun onGnssMeasurementsReceived(event: GnssMeasurementsEvent) {
            val st = _gnssState.value
            rawSink?.onGnssMeasurements(event, st.latitude, st.longitude, st.altitudeWgs84)
            analyzeAgcAndInterference(event)
            parseRawMeasurements(event)
        }
    }

    private val nmeaListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        OnNmeaMessageListener { message, _ ->
            processNmeaSentence(message.trim())
        }
    } else null

    fun start() {
        if (isStarted) return
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        isStarted = true
        startElapsedMs = android.os.SystemClock.elapsedRealtime()
        measuredTtffSec = null

        val thread = android.os.HandlerThread("GnssTelemetryWorker").apply { start() }
        val handler = android.os.Handler(thread.looper)
        gnssThread = thread
        gnssHandler = handler

        try {
            val lm = locationManager ?: return

            // CRITICAL: Listen EXCLUSIVELY to GPS_PROVIDER (do not gate on isProviderEnabled so enabling location later still delivers fixes).
            try {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locationListener, thread.looper)
            } catch (_: SecurityException) {
            } catch (_: Exception) {}

            // Register GnssStatus callback on background worker handler
            lm.registerGnssStatusCallback(gnssStatusCallback, handler)

            // Register GnssMeasurements callback for AGC Jamming & Raw Doppler/ADR
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    lm.registerGnssMeasurementsCallback(gnssMeasurementsCallback, handler)
                } catch (_: Exception) {}

                // Register NMEA message listener on background worker handler
                try {
                    nmeaListener?.let { lm.addNmeaListener(it, handler) }
                } catch (_: Exception) {}
            }
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
    }

    fun stop() {
        if (!isStarted) return
        isStarted = false
        try {
            locationManager?.removeUpdates(locationListener)
            locationManager?.unregisterGnssStatusCallback(gnssStatusCallback)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                locationManager?.unregisterGnssMeasurementsCallback(gnssMeasurementsCallback)
                nmeaListener?.let { locationManager?.removeNmeaListener(it) }
            }
        } catch (_: Exception) {}
        try {
            gnssThread?.quitSafely()
        } catch (_: Exception) {}
        gnssThread = null
        gnssHandler = null
        _gnssState.update {
            it.copy(
                hasGnssClockData = false,
                clockDiscontinuityCount = 0,
                fixElapsedMs = null,
                gnssHardwareUtcElapsedMs = null
            )
        }
    }

    fun resetState() {
        lastValidGpsLocation = null
        validFixesSinceAcquisition = 0
        agcBaselineDb = null
        agcSamplesCount = 0
        isNmeaDopAvailable = false
        lastFixElapsedMs = 0L
        measuredTtffSec = null
        latestGeoidSepM = null
        hasEverSeenDualFreq = false
        hasEverSeenMultiConstellation = false
        hasEverSeenValidAdr = false
        latestNmeaLat = null
        latestNmeaLon = null
        latestNmeaFixElapsedMs = 0L
        nmeaFixBuffer.clear()
        latestSatPrRates = emptyMap()
        jumpEventsCount = 0
        jumpTimestampsElapsed.clear()
        lastJumpSpeedMs = null
        _gnssState.value = GnssState()
    }

    fun checkFixTimeout() {
        val current = _gnssState.value
        if (!current.hasFix) return
        val now = android.os.SystemClock.elapsedRealtime()
        val elapsedSinceFix = if (lastFixElapsedMs > 0L) now - lastFixElapsedMs else Long.MAX_VALUE
        val timedOut = elapsedSinceFix > 8000L || (current.satellitesUsedInFix == 0 && elapsedSinceFix > 2500L)
        if (timedOut) {
            isNmeaDopAvailable = false
            validFixesSinceAcquisition = 0
            lastValidGpsLocation = null
            _gnssState.update {
                it.copy(
                    hasFix = false,
                    speedKmh = 0f,
                    speedMs = 0f,
                    speedAccuracyKmh = null,
                    horizontalAccuracyM = 0f,
                    verticalAccuracyM = 0f,
                    pdop = 0f,
                    hdop = 0f,
                    vdop = 0f
                )
            }
        }
    }

    fun resetAgcBaseline() {
        agcBaselineDb = null
        agcSamplesCount = 0
        _gnssState.update { it.copy(agcInterferenceScore = 0f, jammingAlert = false) }
    }

    fun updateDemoState(state: GnssState) {
        _gnssState.value = state
    }

    /**
     * Rejects invalid fixes, non-GPS providers, poor accuracy, and multipath jump spikes.
     */
    private fun filterGpsLocation(loc: Location): Boolean {
        // Must be GPS provider
        if (loc.provider != null && loc.provider != LocationManager.GPS_PROVIDER) return false

        // Track mock location status even before filtering
        val isMock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            loc.isMock
        } else {
            @Suppress("DEPRECATION")
            loc.isFromMockProvider
        }
        if (isMock) {
            _gnssState.update { it.copy(isMockLocation = true) }
        }

        // Coordinate validity
        if (loc.latitude == 0.0 && loc.longitude == 0.0) return false
        if (loc.latitude < -90.0 || loc.latitude > 90.0 || loc.longitude < -180.0 || loc.longitude > 180.0) return false

        // Accuracy filter: discard fixes with accuracy > 25 meters
        if (loc.hasAccuracy() && loc.accuracy > 25f) return false

        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        while (jumpTimestampsElapsed.isNotEmpty() && nowElapsed - jumpTimestampsElapsed.first() > 120_000L) {
            jumpTimestampsElapsed.removeFirst()
        }

        // Multipath jump filter (skip first 2 fixes after fix acquisition/re-acquisition)
        val last = lastValidGpsLocation
        if (last != null && validFixesSinceAcquisition >= 2) {
            val distM = last.distanceTo(loc)
            val dtSec = (loc.elapsedRealtimeNanos - last.elapsedRealtimeNanos) / 1e9
            if (dtSec in 0.1..15.0) {
                val impliedSpeedMs = distM / dtSec
                // If jump is > 65 m/s (234 km/h) without high-speed tag, it is a multipath/spoof spike
                if (impliedSpeedMs > 65.0 && (!loc.hasSpeed() || loc.speed < 45f)) {
                    jumpEventsCount++
                    jumpTimestampsElapsed.addLast(nowElapsed)
                    lastJumpSpeedMs = impliedSpeedMs.toFloat()
                    val recentJumps = jumpTimestampsElapsed.size
                    _gnssState.update {
                        it.copy(
                            jumpEventsCount = jumpEventsCount,
                            jumpsLast120s = recentJumps,
                            lastJumpSpeedMs = lastJumpSpeedMs
                        )
                    }
                    return false
                }
            }
        }

        lastValidGpsLocation = loc
        validFixesSinceAcquisition++
        return true
    }

    private fun updateLocationState(loc: Location) {
        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        lastFixElapsedMs = nowElapsed
        if (measuredTtffSec == null && startElapsedMs > 0L) {
            measuredTtffSec = ((nowElapsed - startElapsedMs) / 1000f).coerceAtLeast(0.1f)
        }

        while (jumpTimestampsElapsed.isNotEmpty() && nowElapsed - jumpTimestampsElapsed.first() > 120_000L) {
            jumpTimestampsElapsed.removeFirst()
        }

        val isMock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            loc.isMock
        } else {
            @Suppress("DEPRECATION")
            loc.isFromMockProvider
        }

        val speedMs = if (loc.hasSpeed()) loc.speed else 0f
        val speedKmh = speedMs * 3.6f
        val speedAccKmh = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && loc.hasSpeedAccuracy()) {
            loc.speedAccuracyMetersPerSecond * 3.6f
        } else null

        val hAcc = if (loc.hasAccuracy()) loc.accuracy else 0f
        val vAcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && loc.hasVerticalAccuracy()) {
            loc.verticalAccuracyMeters
        } else hAcc * 1.5f

        val geoid = latestGeoidSepM
        val wgsAlt = loc.altitude
        val mslAlt: Double? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && loc.hasMslAltitude()) {
            loc.mslAltitudeMeters
        } else if (geoid != null) {
            loc.altitude - geoid
        } else {
            null
        }

        val locUtcMsOfDay = if (loc.time > 0L) Math.floorMod(loc.time, 86_400_000L) else null
        val matchedNmea = if (locUtcMsOfDay != null && nmeaFixBuffer.isNotEmpty()) {
            nmeaFixBuffer
                .map { sample ->
                    val rawDiff = Math.floorMod(sample.utcMillisOfDay - locUtcMsOfDay, 86_400_000L)
                    val circDiff = min(rawDiff, 86_400_000L - rawDiff)
                    sample to circDiff
                }
                .filter { it.second <= 150L }
                .minByOrNull { it.second }
                ?.first
        } else null

        val nmeaDistM = if (matchedNmea != null) {
            com.example.bts.BtsGeoUtils.haversineDistanceMeters(
                loc.latitude, loc.longitude,
                matchedNmea.lat, matchedNmea.lon
            )
        } else null

        _gnssState.update { current ->
            current.copy(
                hasFix = true,
                latitude = loc.latitude,
                longitude = loc.longitude,
                altitudeMsl = mslAlt,
                altitudeWgs84 = wgsAlt,
                speedKmh = speedKmh,
                speedMs = speedMs,
                speedAccuracyKmh = speedAccKmh,
                geoidSeparationM = geoid,
                ttffSeconds = measuredTtffSec,
                bearingDeg = if (loc.hasBearing()) loc.bearing else current.bearingDeg,
                horizontalAccuracyM = hAcc,
                verticalAccuracyM = vAcc,
                isMockLocation = isMock,
                fixTimestampMs = loc.time.takeIf { it > 0L },
                fixElapsedMs = if (loc.time > 0L) (loc.elapsedRealtimeNanos / 1_000_000L).takeIf { it > 0L } ?: nowElapsed else null,
                jumpEventsCount = jumpEventsCount,
                jumpsLast120s = jumpTimestampsElapsed.size,
                lastJumpSpeedMs = lastJumpSpeedMs,
                nmeaLat = matchedNmea?.lat ?: latestNmeaLat,
                nmeaLon = matchedNmea?.lon ?: latestNmeaLon,
                nmeaVsLocationDistM = nmeaDistM
            )
        }
    }

    /**
     * NMEA parser directly matching standard GNSS specification (and GPSTest):
     * Validates NMEA XOR checksum, extracts UTC-matched coordinates, PDOP/HDOP/VDOP, and Geoid separation.
     */
    private fun processNmeaSentence(sentence: String) {
        if (sentence.isEmpty()) return

        val cleanSentence = sentence.trim()
        if (!isValidNmeaChecksum(cleanSentence)) return

        // Store sentence for display
        if (cleanSentence.startsWith("\$GNGGA") || cleanSentence.startsWith("\$GNRMC") || cleanSentence.startsWith("\$GPGGA")) {
            _gnssState.update { it.copy(latestNmeaSentence = cleanSentence) }
        }

        // Parse GSA sentences (PDOP, HDOP, VDOP)
        if (cleanSentence.startsWith("\$GNGSA") || cleanSentence.startsWith("\$GPGSA") ||
            cleanSentence.startsWith("\$GAGSA") || cleanSentence.startsWith("\$GLGSA") ||
            cleanSentence.startsWith("\$GBGSA") || cleanSentence.startsWith("\$BDGSA")) {

            val body = cleanSentence.substringBefore('*')
            val tokens = body.split(',')
            if (tokens.size >= 18) {
                val pdopVal = tokens[15].toFloatOrNull()
                val hdopVal = tokens[16].toFloatOrNull()
                val vdopVal = tokens[17].toFloatOrNull()

                if (pdopVal != null && pdopVal > 0f) {
                    isNmeaDopAvailable = true
                    _gnssState.update {
                        it.copy(
                            pdop = pdopVal,
                            hdop = hdopVal ?: (pdopVal * 0.7f),
                            vdop = vdopVal ?: (pdopVal * 0.7f)
                        )
                    }
                }
            }
        } else if (cleanSentence.startsWith("\$GNGGA") || cleanSentence.startsWith("\$GPGGA")) {
            val body = cleanSentence.substringBefore('*')
            val tokens = body.split(',')
            if (tokens.size > 11) {
                val fixQuality = tokens[6].toIntOrNull() ?: 0
                if (fixQuality > 0) {
                    val latLon = parseNmeaLatLon(tokens[2], tokens[3], tokens[4], tokens[5])
                    val utcMs = parseNmeaUtcMillisOfDay(tokens[1])
                    if (latLon != null) {
                        latestNmeaLat = latLon.first
                        latestNmeaLon = latLon.second
                        latestNmeaFixElapsedMs = android.os.SystemClock.elapsedRealtime()
                        if (utcMs != null) {
                            nmeaFixBuffer.addLast(NmeaFixSample(utcMs, latLon.first, latLon.second))
                            while (nmeaFixBuffer.size > 5) nmeaFixBuffer.removeFirst()
                        }
                    }
                }
                val hdopVal = tokens[8].toFloatOrNull()
                val geoidSep = tokens[11].toDoubleOrNull()
                if (geoidSep != null) {
                    latestGeoidSepM = geoidSep
                }
                if (hdopVal != null && hdopVal > 0f) {
                    _gnssState.update { c ->
                        c.copy(
                            hdop = hdopVal,
                            pdop = if (c.pdop <= 0f) hdopVal * 1.4f else c.pdop,
                            geoidSeparationM = geoidSep ?: c.geoidSeparationM
                        )
                    }
                }
            }
        } else if (cleanSentence.startsWith("\$GNRMC") || cleanSentence.startsWith("\$GPRMC")) {
            val body = cleanSentence.substringBefore('*')
            val tokens = body.split(',')
            if (tokens.size >= 7 && tokens[2] == "A") {
                val latLon = parseNmeaLatLon(tokens[3], tokens[4], tokens[5], tokens[6])
                val utcMs = parseNmeaUtcMillisOfDay(tokens[1])
                if (latLon != null) {
                    latestNmeaLat = latLon.first
                    latestNmeaLon = latLon.second
                    latestNmeaFixElapsedMs = android.os.SystemClock.elapsedRealtime()
                    if (utcMs != null) {
                        nmeaFixBuffer.addLast(NmeaFixSample(utcMs, latLon.first, latLon.second))
                        while (nmeaFixBuffer.size > 5) nmeaFixBuffer.removeFirst()
                    }
                }
            }
        }
    }

    private fun parseGnssStatus(status: GnssStatus) {
        val satCount = status.satelliteCount
        val satList = mutableListOf<SatelliteInfo>()
        var usedCount = 0
        var dualFreqUsedCount = 0
        var dualFreqViewCount = 0
        val uniqueInViewKeys = mutableSetOf<Long>()
        val uniqueUsedKeys = mutableSetOf<Long>()

        val constellationMap = mutableMapOf<String, Pair<Int, Int>>() // Constellation -> (used, total)

        for (i in 0 until satCount) {
            val constType = status.getConstellationType(i)
            val constName = getConstellationName(constType)
            val svid = status.getSvid(i)
            val cn0 = status.getCn0DbHz(i)
            val elev = status.getElevationDegrees(i)
            val azim = status.getAzimuthDegrees(i)
            val used = status.usedInFix(i)
            if (used) usedCount++

            val uniqueKey = (constType.toLong() shl 32) or (svid.toLong() and 0xFFFFFFFFL)
            uniqueInViewKeys.add(uniqueKey)
            if (used) uniqueUsedKeys.add(uniqueKey)

            var hasCarrier = false
            var carrierHz = 0f
            var bandLabel = "L1"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && status.hasCarrierFrequencyHz(i)) {
                hasCarrier = true
                carrierHz = status.getCarrierFrequencyHz(i)
                bandLabel = getCarrierBandLabel(constType, carrierHz)
                if (bandLabel.contains("L5") || bandLabel.contains("E5") || bandLabel.contains("B2")) {
                    dualFreqViewCount++
                    if (used) dualFreqUsedCount++
                }
            }

            satList.add(
                SatelliteInfo(
                    svid = svid,
                    constellationType = constType,
                    constellationName = constName,
                    cn0DbHz = cn0,
                    elevationDegrees = elev,
                    azimuthDegrees = azim,
                    hasCarrierFrequency = hasCarrier,
                    carrierFrequencyHz = carrierHz,
                    bandLabel = bandLabel,
                    usedInFix = used,
                    pseudorangeRateMps = latestSatPrRates[constType to svid]
                )
            )

            // Constellation count aggregation
            val currentPair = constellationMap[constName] ?: Pair(0, 0)
            constellationMap[constName] = Pair(
                currentPair.first + if (used) 1 else 0,
                currentPair.second + 1
            )
        }

        // Clear stale NMEA DOP when fewer than 4 satellites are used in fix
        if (usedCount < 4) {
            isNmeaDopAvailable = false
        }

        // Geometric DOP calculation if NMEA has not arrived yet
        var currentPdop = _gnssState.value.pdop
        var currentHdop = _gnssState.value.hdop
        var currentVdop = _gnssState.value.vdop

        if (!isNmeaDopAvailable || currentPdop <= 0f) {
            val usedSats = satList.filter { it.usedInFix }
            if (usedSats.size >= 4) {
                // Compute geometry spread: dispersion of unit vectors
                var sumSinEl = 0.0
                var sumCosElSinAz = 0.0
                var sumCosElCosAz = 0.0
                for (s in usedSats) {
                    val elRad = Math.toRadians(s.elevationDegrees.toDouble())
                    val azRad = Math.toRadians(s.azimuthDegrees.toDouble())
                    sumSinEl += sin(elRad)
                    sumCosElSinAz += cos(elRad) * sin(azRad)
                    sumCosElCosAz += cos(elRad) * cos(azRad)
                }
                val n = usedSats.size.toDouble()
                val meanSinEl = sumSinEl / n
                val meanHorizSpread = sqrt((sumCosElSinAz / n) * (sumCosElSinAz / n) + (sumCosElCosAz / n) * (sumCosElCosAz / n))
                
                // Good geometry produces low meanHorizSpread and balanced elevation
                val geomQuality = (1.0 - meanHorizSpread.coerceIn(0.0, 0.95)) * (meanSinEl.coerceIn(0.2, 0.85))
                val calculatedPdop = (2.5 / (geomQuality * sqrt(n / 4.0))).toFloat().coerceIn(0.8f, 15f)
                val calculatedHdop = (calculatedPdop * 0.65f).coerceIn(0.6f, 10f)
                val calculatedVdop = sqrt(calculatedPdop * calculatedPdop - calculatedHdop * calculatedHdop).coerceIn(0.6f, 12f)

                currentPdop = calculatedPdop
                currentHdop = calculatedHdop
                currentVdop = calculatedVdop
            } else {
                currentPdop = 0f
                currentHdop = 0f
                currentVdop = 0f
            }
        }

        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        val elapsedSinceFix = if (lastFixElapsedMs > 0L) nowElapsed - lastFixElapsedMs else Long.MAX_VALUE
        val fixStillValid = _gnssState.value.hasFix && when {
            usedCount == 0 -> elapsedSinceFix <= 2500L
            usedCount < 4 -> elapsedSinceFix <= 5000L
            else -> elapsedSinceFix <= 10000L
        }

        val dualRatio = if (usedCount > 0) {
            (dualFreqUsedCount.toFloat() / usedCount.toFloat() * 100f).coerceAtMost(100f)
        } else 0f

        val effectiveL5Count = if (usedCount > 0) dualFreqUsedCount else dualFreqViewCount
        val effectiveL1Count = if (usedCount > 0) {
            (usedCount - dualFreqUsedCount).coerceAtLeast(0)
        } else {
            (satCount - dualFreqViewCount).coerceAtLeast(0)
        }

        if (dualFreqViewCount > 0) {
            hasEverSeenDualFreq = true
        }
        val nonGpsInView = satList.count {
            it.constellationType == GnssStatus.CONSTELLATION_GALILEO ||
                it.constellationType == GnssStatus.CONSTELLATION_GLONASS ||
                it.constellationType == GnssStatus.CONSTELLATION_BEIDOU
        }
        if (nonGpsInView >= 3) {
            hasEverSeenMultiConstellation = true
        }

        if (!fixStillValid) {
            validFixesSinceAcquisition = 0
            lastValidGpsLocation = null
        }

        _gnssState.update { current ->
            current.copy(
                hasFix = fixStillValid,
                speedKmh = if (fixStillValid) current.speedKmh else 0f,
                speedMs = if (fixStillValid) current.speedMs else 0f,
                speedAccuracyKmh = if (fixStillValid) current.speedAccuracyKmh else null,
                horizontalAccuracyM = if (fixStillValid) current.horizontalAccuracyM else 0f,
                verticalAccuracyM = if (fixStillValid) current.verticalAccuracyM else 0f,
                satellitesInView = satCount,
                satellitesUsedInFix = usedCount,
                uniqueSatellitesInView = uniqueInViewKeys.size,
                uniqueSatellitesUsedInFix = uniqueUsedKeys.size,
                satellites = satList,
                hdop = currentHdop,
                vdop = currentVdop,
                pdop = currentPdop,
                l1Count = effectiveL1Count,
                l5Count = effectiveL5Count,
                l5InViewCount = dualFreqViewCount,
                dualFrequencyRatioPct = dualRatio,
                constellationCountMap = constellationMap,
                hasEverSeenDualFreq = hasEverSeenDualFreq,
                hasEverSeenMultiConstellation = hasEverSeenMultiConstellation
            )
        }
    }

    private fun analyzeAgcAndInterference(event: GnssMeasurementsEvent) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        var sumL1Agc = 0.0
        var countL1 = 0
        var sumAnyAgc = 0.0
        var countAny = 0
        for (m in event.measurements) {
            if (m.hasAutomaticGainControlLevelDb()) {
                val agc = m.automaticGainControlLevelDb
                sumAnyAgc += agc
                countAny++
                if (m.hasCarrierFrequencyHz() && m.carrierFrequencyHz in 1_559_000_000f..1_610_000_000f) {
                    sumL1Agc += agc
                    countL1++
                }
            }
        }

        val count = if (countL1 > 0) countL1 else countAny
        val avgAgc = if (countL1 > 0) sumL1Agc / countL1 else if (countAny > 0) sumAnyAgc / countAny else return

        val curState = _gnssState.value
        val cn0Values = deduplicateSatellites(curState.satellites).map { it.cn0DbHz }.filter { it > 0f }
        val avgCn0 = if (cn0Values.isNotEmpty()) cn0Values.average().toFloat() else 0f
        val cleanSkyForBaseline = avgCn0 >= 35f && curState.satellitesUsedInFix >= 8

        var currentBase = agcBaselineDb
        if (currentBase == null && cleanSkyForBaseline) {
            currentBase = avgAgc
            agcBaselineDb = currentBase
        }

        val diff = if (currentBase != null) currentBase - avgAgc else 0.0
        val interferenceScore = if (currentBase != null) (diff * 5f).toFloat().coerceIn(0f, 100f) else 0f
        val alertThresholdExceeded = interferenceScore > 65f

        if (currentBase != null && cleanSkyForBaseline && !alertThresholdExceeded) {
            val updatedBase = currentBase * 0.99 + avgAgc * 0.01
            agcBaselineDb = updatedBase
            currentBase = updatedBase
        }
        agcSamplesCount++
        val jamming = agcSamplesCount >= 60 && alertThresholdExceeded

        _gnssState.update { current ->
            current.copy(
                agcInterferenceScore = interferenceScore,
                jammingAlert = jamming,
                avgAgcDb = avgAgc,
                agcBaselineDb = currentBase
            )
        }
    }

    private fun parseRawMeasurements(event: GnssMeasurementsEvent) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return

        var adrValidCount = 0
        var multipathCount = 0
        var sumDopplerHz = 0.0
        var dopplerCount = 0
        val prRateBySat = LinkedHashMap<Pair<Int, Int>, Pair<Boolean, Double>>() // isL1Band -> prRate
        val prRateMap = HashMap<Pair<Int, Int>, Float>()

        for (m in event.measurements) {
            val state = m.accumulatedDeltaRangeState
            if ((state and android.location.GnssMeasurement.ADR_STATE_VALID) != 0) {
                adrValidCount++
            }
            if (m.multipathIndicator == android.location.GnssMeasurement.MULTIPATH_INDICATOR_DETECTED) {
                multipathCount++
            }

            val prRate = m.pseudorangeRateMetersPerSecond
            val key = m.constellationType to m.svid
            val freqHz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && m.hasCarrierFrequencyHz()) {
                m.carrierFrequencyHz
            } else 1575420000f
            val isL1Band = freqHz in 1_559_000_000f..1_610_000_000f
            if (prRate in -6000.0..6000.0 && prRate != 0.0) {
                val existingMap = prRateMap[key]
                if (existingMap == null || isL1Band) {
                    prRateMap[key] = prRate.toFloat()
                }
                if (m.pseudorangeRateUncertaintyMetersPerSecond < 10.0) {
                    val prev = prRateBySat[key]
                    if (prev == null || (!prev.first && isL1Band)) {
                        prRateBySat[key] = isL1Band to prRate
                    }
                }
                val dopplerHz = -(prRate * freqHz.toDouble() / 299792458.0)
                sumDopplerHz += dopplerHz
                dopplerCount++
            }
        }
        latestSatPrRates = prRateMap
        if (adrValidCount >= 3) {
            hasEverSeenValidAdr = true
        }

        val uniquePrRates = prRateBySat.values.map { it.second }
        val dopplerSpreadMps = if (uniquePrRates.size >= 5) {
            val mean = uniquePrRates.average()
            val variance = uniquePrRates.sumOf { (it - mean) * (it - mean) } / uniquePrRates.size
            sqrt(variance).toFloat()
        } else null

        // Extract GnssClock hardware UTC, drift, uncertainty, and discontinuity count
        val clock = event.clock
        val discontinuityCount = clock.hardwareClockDiscontinuityCount
        val driftNps = if (clock.hasDriftNanosPerSecond()) clock.driftNanosPerSecond else null
        val biasUncNanos = if (clock.hasBiasUncertaintyNanos()) clock.biasUncertaintyNanos else null
        val gnssHardwareUtcMs: Long? = if (clock.hasFullBiasNanos()) {
            val biasNanos = if (clock.hasBiasNanos()) clock.biasNanos else 0.0
            val gpsNanos = (clock.timeNanos - clock.fullBiasNanos).toDouble() - biasNanos
            val leapSec = if (clock.hasLeapSecond()) clock.leapSecond else 18
            val utcMs = (gpsNanos / 1_000_000.0).toLong() + 315964800000L - (leapSec * 1000L)
            if (utcMs > 1577836800000L) utcMs else null // Sanity > 2020-01-01
        } else null

        val avgDoppler = if (dopplerCount > 0) (sumDopplerHz / dopplerCount).toFloat() else null
        val nowElapsed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && clock.hasElapsedRealtimeNanos()) {
            clock.elapsedRealtimeNanos / 1_000_000L
        } else {
            android.os.SystemClock.elapsedRealtime()
        }
        _gnssState.update { current ->
            current.copy(
                rawDopplerHz = avgDoppler,
                adrValidCount = adrValidCount,
                multipathCount = multipathCount,
                dopplerSpreadMps = dopplerSpreadMps,
                clockDiscontinuityCount = discontinuityCount,
                clockDriftNanosPerSec = driftNps,
                clockBiasUncertaintyNanos = biasUncNanos,
                gnssHardwareUtcMs = gnssHardwareUtcMs ?: current.gnssHardwareUtcMs,
                gnssHardwareUtcElapsedMs = if (gnssHardwareUtcMs != null) nowElapsed else current.gnssHardwareUtcElapsedMs,
                hasGnssClockData = true,
                hasEverSeenValidAdr = hasEverSeenValidAdr
            )
        }
    }

    companion object {
        fun deduplicateSatellites(satellites: List<SatelliteInfo>): List<SatelliteInfo> {
            if (satellites.size <= 1) return satellites
            val chosen = LinkedHashMap<Pair<Int, Int>, SatelliteInfo>()
            for (sat in satellites) {
                val key = sat.constellationType to sat.svid
                val existing = chosen[key]
                val satIsL1 = sat.hasCarrierFrequency && sat.carrierFrequencyHz in 1_559_000_000f..1_610_000_000f
                val existingIsL1 = existing != null && existing.hasCarrierFrequency &&
                    existing.carrierFrequencyHz in 1_559_000_000f..1_610_000_000f
                if (existing == null) {
                    chosen[key] = sat
                } else if (!existingIsL1 && satIsL1) {
                    chosen[key] = sat
                } else if (existingIsL1 == satIsL1 && sat.cn0DbHz > existing.cn0DbHz) {
                    chosen[key] = sat
                }
            }
            return chosen.values.toList()
        }

        fun isValidNmeaChecksum(sentence: String): Boolean {
            val trimmed = sentence.trim()
            if (!trimmed.startsWith('$')) return false
            val starIdx = trimmed.indexOf('*')
            if (starIdx <= 1 || starIdx + 3 > trimmed.length) return false
            val expectedHex = trimmed.substring(starIdx + 1, starIdx + 3).toIntOrNull(16) ?: return false
            var xor = 0
            for (i in 1 until starIdx) {
                xor = xor xor (trimmed[i].code and 0xFF)
            }
            return (xor and 0xFF) == expectedHex
        }

        fun parseNmeaUtcMillisOfDay(timeRaw: String): Long? {
            val trimmed = timeRaw.trim()
            if (trimmed.length < 6) return null
            val dotIdx = trimmed.indexOf('.')
            val hhmmss = if (dotIdx >= 0) trimmed.substring(0, dotIdx) else trimmed
            if (hhmmss.length < 6) return null
            val hh = hhmmss.substring(0, 2).toLongOrNull() ?: return null
            val mm = hhmmss.substring(2, 4).toLongOrNull() ?: return null
            val ss = hhmmss.substring(4, 6).toLongOrNull() ?: return null
            if (hh !in 0..23 || mm !in 0..59 || ss !in 0..60) return null
            val fracMs = if (dotIdx >= 0 && dotIdx + 1 < trimmed.length) {
                val fracStr = trimmed.substring(dotIdx + 1).take(3).padEnd(3, '0')
                fracStr.toLongOrNull() ?: 0L
            } else 0L
            return ((hh * 3600L + mm * 60L + ss) * 1000L) + fracMs
        }

        fun parseNmeaLatLon(
            latRaw: String,
            latHemi: String,
            lonRaw: String,
            lonHemi: String
        ): Pair<Double, Double>? {
            val lat = parseNmeaCoord(latRaw, isLat = true, hemi = latHemi) ?: return null
            val lon = parseNmeaCoord(lonRaw, isLat = false, hemi = lonHemi) ?: return null
            return lat to lon
        }

        private fun parseNmeaCoord(raw: String, isLat: Boolean, hemi: String): Double? {
            if (raw.isBlank() || hemi.isBlank()) return null
            val dotIdx = raw.indexOf('.')
            val degDigits = if (isLat) 2 else 3
            if (dotIdx < degDigits + 1 && raw.length < degDigits + 2) return null
            val deg = raw.substring(0, degDigits).toDoubleOrNull() ?: return null
            val min = raw.substring(degDigits).toDoubleOrNull() ?: return null
            var dec = deg + (min / 60.0)
            if (hemi.equals("S", ignoreCase = true) || hemi.equals("W", ignoreCase = true)) {
                dec = -dec
            }
            return if (dec.isFinite()) dec else null
        }
    }

    private fun getConstellationName(type: Int): String {
        return when (type) {
            GnssStatus.CONSTELLATION_GPS -> "GPS"
            GnssStatus.CONSTELLATION_GLONASS -> "GLONASS"
            GnssStatus.CONSTELLATION_GALILEO -> "Galileo"
            GnssStatus.CONSTELLATION_BEIDOU -> "BeiDou"
            GnssStatus.CONSTELLATION_QZSS -> "QZSS"
            GnssStatus.CONSTELLATION_SBAS -> "SBAS"
            GnssStatus.CONSTELLATION_IRNSS -> "NavIC"
            else -> "Other"
        }
    }

    private fun getCarrierBandLabel(constellation: Int, freqHz: Float): String {
        val freqMhz = freqHz / 1e6
        return when (constellation) {
            GnssStatus.CONSTELLATION_GPS -> {
                when {
                    freqMhz in 1570.0..1580.0 -> "L1 (1575.42 MHz)"
                    freqMhz in 1170.0..1185.0 -> "L5 (1176.45 MHz)"
                    freqMhz in 1220.0..1235.0 -> "L2 (1227.60 MHz)"
                    else -> String.format(java.util.Locale.US, "%.1f MHz", freqMhz)
                }
            }
            GnssStatus.CONSTELLATION_GALILEO -> {
                when {
                    freqMhz in 1570.0..1580.0 -> "E1 (1575.42 MHz)"
                    freqMhz in 1170.0..1185.0 -> "E5a (1176.45 MHz)"
                    freqMhz in 1200.0..1215.0 -> "E5b (1207.14 MHz)"
                    else -> String.format(java.util.Locale.US, "%.1f MHz", freqMhz)
                }
            }
            GnssStatus.CONSTELLATION_BEIDOU -> {
                when {
                    freqMhz in 1555.0..1570.0 -> "B1I (1561.09 MHz)"
                    freqMhz in 1570.0..1580.0 -> "B1C (1575.42 MHz)"
                    freqMhz in 1170.0..1185.0 -> "B2a (1176.45 MHz)"
                    else -> String.format(java.util.Locale.US, "%.1f MHz", freqMhz)
                }
            }
            GnssStatus.CONSTELLATION_GLONASS -> {
                when {
                    freqMhz in 1595.0..1610.0 -> "G1 (~1602 MHz)"
                    freqMhz in 1240.0..1255.0 -> "G2 (~1246 MHz)"
                    else -> String.format(java.util.Locale.US, "%.1f MHz", freqMhz)
                }
            }
            GnssStatus.CONSTELLATION_QZSS,
            GnssStatus.CONSTELLATION_SBAS,
            GnssStatus.CONSTELLATION_IRNSS -> {
                when {
                    freqMhz in 1570.0..1580.0 -> "L1 (1575.42 MHz)"
                    freqMhz in 1170.0..1185.0 -> "L5 (1176.45 MHz)"
                    else -> String.format(java.util.Locale.US, "%.1f MHz", freqMhz)
                }
            }
            else -> String.format(java.util.Locale.US, "%.1f MHz", freqMhz)
        }
    }
}
