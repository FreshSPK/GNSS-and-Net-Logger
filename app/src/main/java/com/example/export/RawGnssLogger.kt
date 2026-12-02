package com.example.export

import android.content.Context
import android.location.GnssClock
import android.location.GnssMeasurement
import android.location.GnssMeasurementsEvent
import android.location.GnssStatus
import android.location.Location
import android.os.Build
import com.example.SignalLoggerApp
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.floor
import kotlin.math.roundToInt

data class SessionRawGnssFiles(
    val gnssLoggerFile: File?,
    val rinexObsFile: File?
)

/**
 * F11: Streaming Raw GNSS file writer (Google GnssLogger CSV: Raw, Fix, Status + optional RINEX 3.03 .obs).
 * Writes directly to app-private session files during recording without bloating Room DB.
 */
class RawGnssLogger(private val context: Context) {

    private var activeSessionId: Long? = null
    private var gnssWriter: BufferedWriter? = null
    private var rinexWriter: BufferedWriter? = null
    private var rinexEnabled: Boolean = false
    private var rinexHeaderWritten: Boolean = false
    private var gnssFile: File? = null
    private var rinexFile: File? = null
    private val writeLock = Any()
    private val glonassSlotFrq = mutableMapOf<Int, Int>()

    fun startSession(sessionId: Long, includeRinex: Boolean) {
        synchronized(writeLock) {
            stopSession()
            val dir = getRawDir(context)
            val appVer = SignalLoggerApp.getAppVersionName(context)
            gnssFile = File(dir, "session_${sessionId}_gnss.txt")
            gnssWriter = BufferedWriter(FileWriter(gnssFile!!, false), 16 * 1024).apply {
                appendGnssLoggerHeader(this, appVer)
            }
            rinexEnabled = includeRinex
            rinexHeaderWritten = false
            if (includeRinex) {
                rinexFile = File(dir, "session_${sessionId}.obs")
                rinexWriter = BufferedWriter(FileWriter(rinexFile!!, false), 16 * 1024)
            }
            activeSessionId = sessionId
        }
    }

    fun onLocation(loc: Location) {
        synchronized(writeLock) {
            val w = gnssWriter ?: return
            try {
                w.append(formatGnssLoggerFixLine(loc))
                w.newLine()
            } catch (_: Exception) {}
        }
    }

    fun onGnssStatus(status: GnssStatus) {
        synchronized(writeLock) {
            val w = gnssWriter ?: return
            try {
                val nowMs = System.currentTimeMillis()
                for (i in 0 until status.satelliteCount) {
                    val constellation = status.getConstellationType(i)
                    val svid = status.getSvid(i)
                    val carrierHz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && status.hasCarrierFrequencyHz(i)) {
                        status.getCarrierFrequencyHz(i)
                    } else 0f
                    if (constellation == GnssStatus.CONSTELLATION_GLONASS &&
                        svid in 1..24 &&
                        carrierHz > 1_595_000_000f &&
                        carrierHz < 1_610_000_000f
                    ) {
                        val fcn = ((carrierHz.toDouble() - 1_602_000_000.0) / 562_500.0).roundToInt()
                        if (fcn in -7..6) {
                            glonassSlotFrq[svid] = fcn
                        }
                    }
                    w.append(
                        formatGnssLoggerStatusLine(
                            unixTimeMs = nowMs,
                            totalSats = status.satelliteCount,
                            satIdx = i,
                            constellation = constellation,
                            svid = svid,
                            azimuth = status.getAzimuthDegrees(i),
                            elevation = status.getElevationDegrees(i),
                            usedInFix = status.usedInFix(i),
                            cn0 = status.getCn0DbHz(i),
                            carrierFreqHz = carrierHz
                        )
                    )
                    w.newLine()
                }
            } catch (_: Exception) {}
        }
    }

    fun onGnssMeasurements(event: GnssMeasurementsEvent, approxLat: Double, approxLon: Double, approxAlt: Double) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        synchronized(writeLock) {
            val w = gnssWriter
            val rw = rinexWriter
            if (w == null && rw == null) return
            try {
                val clock = event.clock
                val nowElapsedNs = android.os.SystemClock.elapsedRealtimeNanos()
                if (w != null) {
                    for (m in event.measurements) {
                        w.append(formatGnssLoggerRawLine(clock, m, nowElapsedNs))
                        w.newLine()
                    }
                }
                if (rinexEnabled && rw != null && event.measurements.isNotEmpty()) {
                    val gpsTimeNs = computeGpsTimeNanos(clock)
                    if (gpsTimeNs != null) {
                        if (!rinexHeaderWritten) {
                            rinexHeaderWritten = true
                            val appVer = SignalLoggerApp.getAppVersionName(context)
                            rw.append(
                                formatRinexHeader(
                                    approxLat = approxLat,
                                    approxLon = approxLon,
                                    approxAlt = approxAlt,
                                    firstGpsTimeNs = gpsTimeNs,
                                    appVersion = appVer,
                                    glonassSlotFrq = glonassSlotFrq.toMap()
                                )
                            )
                        }
                        val epochBlock = formatRinexEpochFromMeasurements(gpsTimeNs, event.measurements, glonassSlotFrq)
                        if (epochBlock.isNotEmpty()) {
                            rw.append(epochBlock)
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    fun flush() {
        synchronized(writeLock) {
            try { gnssWriter?.flush() } catch (_: Exception) {}
            try { rinexWriter?.flush() } catch (_: Exception) {}
        }
    }

    fun stopSession() {
        synchronized(writeLock) {
            try { gnssWriter?.flush(); gnssWriter?.close() } catch (_: Exception) {}
            try { rinexWriter?.flush(); rinexWriter?.close() } catch (_: Exception) {}
            gnssWriter = null
            rinexWriter = null
            activeSessionId = null
            rinexHeaderWritten = false
            glonassSlotFrq.clear()
        }
    }

    companion object {
        private const val SPEED_OF_LIGHT_MPS = 299_792_458.0
        private const val GPS_WEEK_NANOS = 604_800_000_000_000L
        private const val DAY_NANOS = 86_400_000_000_000L
        private const val GPS_EPOCH_UNIX_MS = 315_964_800_000L
        internal const val GPS_UTC_LEAP_S = 18

        fun getRawDir(context: Context): File =
            File(context.filesDir, "raw_gnss").apply { mkdirs() }

        fun findSessionFiles(context: Context, sessionId: Long): SessionRawGnssFiles {
            val dir = getRawDir(context)
            val txt = File(dir, "session_${sessionId}_gnss.txt").takeIf { it.exists() && it.length() > 0L }
            val obs = File(dir, "session_${sessionId}.obs").takeIf { it.exists() && it.length() > 0L }
            return SessionRawGnssFiles(txt, obs)
        }

        private fun appendGnssLoggerHeader(w: BufferedWriter, appVersion: String = "1.11") {
            w.append("# \n")
            w.append("# Header Description:\n")
            w.append("# Version: v$appVersion (GNSS & Net Logger)\n")
            w.append("# \n")
            w.append("# Raw,utcTimeMillis,TimeNanos,LeapSecond,TimeUncertaintyNanos,FullBiasNanos,BiasNanos,BiasUncertaintyNanos,DriftNanosPerSecond,DriftUncertaintyNanosPerSecond,HardwareClockDiscontinuityCount,Svid,TimeOffsetNanos,State,ReceivedSvTimeNanos,ReceivedSvTimeUncertaintyNanos,Cn0DbHz,PseudorangeRateMetersPerSecond,PseudorangeRateUncertaintyMetersPerSecond,AccumulatedDeltaRangeState,AccumulatedDeltaRangeMeters,AccumulatedDeltaRangeUncertaintyMeters,CarrierFrequencyHz,CarrierCycles,CarrierPhase,CarrierPhaseUncertainty,MultipathIndicator,SnrInDb,ConstellationType,AgcDb,BasebandCn0DbHz\n")
            w.append("# Fix,Provider,Latitude,Longitude,Altitude,Speed,Accuracy,(UTC)TimeInMs\n")
            w.append("# Status,UnixTimeMillis,SignalCount,SignalIndex,ConstellationType,Svid,CarrierFrequencyHz,Cn0DbHz,AzimuthDegrees,ElevationDegrees,UsedInFix,HasAlmanacData,HasEphemerisData,BasebandCn0DbHz\n")
            w.flush()
        }

        fun formatGnssLoggerFixLine(loc: Location): String {
            return String.format(
                Locale.US,
                "Fix,%s,%.8f,%.8f,%.3f,%.3f,%.3f,%d",
                loc.provider ?: "gps",
                loc.latitude,
                loc.longitude,
                loc.altitude,
                if (loc.hasSpeed()) loc.speed else 0f,
                if (loc.hasAccuracy()) loc.accuracy else 0f,
                loc.time
            )
        }

        fun formatGnssLoggerStatusLine(
            unixTimeMs: Long,
            totalSats: Int,
            satIdx: Int,
            constellation: Int,
            svid: Int,
            azimuth: Float,
            elevation: Float,
            usedInFix: Boolean,
            cn0: Float,
            carrierFreqHz: Float
        ): String {
            return String.format(
                Locale.US,
                "Status,%d,%d,%d,%d,%d,%.1f,%.2f,%.2f,%.2f,%s,false,false,",
                unixTimeMs,
                totalSats,
                satIdx,
                constellation,
                svid,
                carrierFreqHz,
                cn0,
                azimuth,
                elevation,
                if (usedInFix) "1" else "0"
            )
        }

        fun formatGnssLoggerRawLine(clock: GnssClock, m: GnssMeasurement, elapsedRealtimeNanos: Long): String {
            val utcMs = if (clock.hasFullBiasNanos()) {
                val bias = if (clock.hasBiasNanos()) clock.biasNanos else 0.0
                val gpsNs = (clock.timeNanos - clock.fullBiasNanos).toDouble() - bias
                val leap = if (clock.hasLeapSecond()) clock.leapSecond else 18
                ((gpsNs / 1_000_000.0).toLong() + GPS_EPOCH_UNIX_MS - leap * 1000L)
            } else {
                System.currentTimeMillis()
            }
            val agcDb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && m.hasAutomaticGainControlLevelDb()) {
                String.format(Locale.US, "%.2f", m.automaticGainControlLevelDb)
            } else ""
            val carrierFreq = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && m.hasCarrierFrequencyHz()) {
                String.format(Locale.US, "%.1f", m.carrierFrequencyHz)
            } else ""
            val bbCn0 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && m.hasBasebandCn0DbHz()) {
                String.format(Locale.US, "%.2f", m.basebandCn0DbHz)
            } else ""

            return buildString {
                append("Raw,")
                append(utcMs).append(',')
                append(clock.timeNanos).append(',')
                append(if (clock.hasLeapSecond()) clock.leapSecond else "").append(',')
                append(if (clock.hasTimeUncertaintyNanos()) clock.timeUncertaintyNanos else "").append(',')
                append(if (clock.hasFullBiasNanos()) clock.fullBiasNanos else "").append(',')
                append(if (clock.hasBiasNanos()) clock.biasNanos else "").append(',')
                append(if (clock.hasBiasUncertaintyNanos()) clock.biasUncertaintyNanos else "").append(',')
                append(if (clock.hasDriftNanosPerSecond()) clock.driftNanosPerSecond else "").append(',')
                append(if (clock.hasDriftUncertaintyNanosPerSecond()) clock.driftUncertaintyNanosPerSecond else "").append(',')
                append(clock.hardwareClockDiscontinuityCount).append(',')
                append(m.svid).append(',')
                append(m.timeOffsetNanos).append(',')
                append(m.state).append(',')
                append(m.receivedSvTimeNanos).append(',')
                append(m.receivedSvTimeUncertaintyNanos).append(',')
                append(String.format(Locale.US, "%.2f", m.cn0DbHz)).append(',')
                append(String.format(Locale.US, "%.4f", m.pseudorangeRateMetersPerSecond)).append(',')
                append(String.format(Locale.US, "%.4f", m.pseudorangeRateUncertaintyMetersPerSecond)).append(',')
                append(m.accumulatedDeltaRangeState).append(',')
                append(String.format(Locale.US, "%.4f", m.accumulatedDeltaRangeMeters)).append(',')
                append(String.format(Locale.US, "%.4f", m.accumulatedDeltaRangeUncertaintyMeters)).append(',')
                append(carrierFreq).append(',')
                append(',') // CarrierCycles
                append(',') // CarrierPhase
                append(',') // CarrierPhaseUncertainty
                append(m.multipathIndicator).append(',')
                append(if (m.hasSnrInDb()) m.snrInDb else "").append(',')
                append(m.constellationType).append(',')
                append(agcDb).append(',')
                append(bbCn0)
            }
        }

        private fun computeGpsTimeNanos(clock: GnssClock): Double? {
            if (!clock.hasFullBiasNanos()) return null
            val bias = if (clock.hasBiasNanos()) clock.biasNanos else 0.0
            return (clock.timeNanos - clock.fullBiasNanos).toDouble() - bias
        }

        fun formatRinexHeader(
            approxLat: Double,
            approxLon: Double,
            approxAlt: Double,
            firstGpsTimeNs: Double,
            appVersion: String = "1.11",
            glonassSlotFrq: Map<Int, Int> = emptyMap()
        ): String {
            val utcMs = (firstGpsTimeNs / 1_000_000.0).toLong() + GPS_EPOCH_UNIX_MS
            val sdf = SimpleDateFormat("yyyy MM dd HH mm ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            val createdFmt = SimpleDateFormat("yyyyMMdd HHmmss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            val dt = Date(utcMs)
            val dateLine = sdf.format(dt)
            // Simple spherical ECEF approximation for header APPROX POSITION XYZ
            val latR = Math.toRadians(approxLat)
            val lonR = Math.toRadians(approxLon)
            val r = 6_378_137.0 + approxAlt
            val x = r * kotlin.math.cos(latR) * kotlin.math.cos(lonR)
            val y = r * kotlin.math.cos(latR) * kotlin.math.sin(lonR)
            val z = r * kotlin.math.sin(latR)

            val pgmStr = "GNSSNetLogger $appVersion".take(20)
            val recType = (Build.MODEL ?: "Android").take(20)
            val recVers = ("Android " + (Build.VERSION.RELEASE ?: "")).take(20)

            return buildString {
                append(String.format(Locale.US, "     3.03           OBSERVATION DATA    M: Mixed            RINEX VERSION / TYPE\n"))
                append(String.format(Locale.US, "%-20s%-20s%-20sPGM / RUN BY / DATE\n", pgmStr, "Android", "${createdFmt.format(Date())} UTC"))
                append(String.format(Locale.US, "%-60sMARKER NAME\n", "MOBILE_PHONE"))
                append(String.format(Locale.US, "%-20s%-40sOBSERVER / AGENCY\n", "FieldUser", "VUT FEKT UREL"))
                append(String.format(Locale.US, "%-20s%-20s%-20sREC # / TYPE / VERS\n", "ANDROID", recType, recVers))
                append(String.format(Locale.US, "%-20s%-40sANT # / TYPE\n", "INTERNAL", "Phone Internal GNSS"))
                append(String.format(Locale.US, "%14.4f%14.4f%14.4f                  APPROX POSITION XYZ\n", x, y, z))
                append(String.format(Locale.US, "%14.4f%14.4f%14.4f                  ANTENNA: DELTA H/E/N\n", 0.0, 0.0, 0.0))
                append("G    4 C1C L1C D1C S1C                                      SYS / # / OBS TYPES\n")
                append("E    4 C1C L1C D1C S1C                                      SYS / # / OBS TYPES\n")
                append("R    4 C1C L1C D1C S1C                                      SYS / # / OBS TYPES\n")
                append("C    4 C2I L2I D2I S2I                                      SYS / # / OBS TYPES\n")
                if (glonassSlotFrq.isEmpty()) {
                    append("  0                                                         GLONASS SLOT / FRQ #\n")
                } else {
                    val entries = glonassSlotFrq.entries.sortedBy { it.key }
                    entries.chunked(8).forEachIndexed { chunkIdx, chunk ->
                        val prefix = if (chunkIdx == 0) String.format(Locale.US, "%3d ", entries.size) else "    "
                        val body = chunk.joinToString("") { (slot, fcn) ->
                            String.format(Locale.US, "R%02d %2d ", slot, fcn)
                        }
                        append((prefix + body).padEnd(60, ' ').take(60))
                        append("GLONASS SLOT / FRQ #\n")
                    }
                }
                append(" C1C    0.000 C1P    0.000 C2C    0.000 C2P    0.000        GLONASS COD/PHS/BIS\n")
                append(String.format(Locale.US, "  %s.0000000     GPS         TIME OF FIRST OBS\n", dateLine))
                append("                                                            END OF HEADER\n")
            }
        }

        internal fun isValidMeasurementState(sysChar: Char, state: Int): Boolean {
            val towDecoded = (state and GnssMeasurement.STATE_TOW_DECODED) != 0
            val towKnown = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                (state and GnssMeasurement.STATE_TOW_KNOWN) != 0
            } else false
            return when (sysChar) {
                'G', 'J' -> towDecoded || towKnown
                'E' -> ((state and GnssMeasurement.STATE_GAL_E1BC_CODE_LOCK) != 0) && (towDecoded || towKnown)
                'C' -> ((state and GnssMeasurement.STATE_BDS_D2_SUBFRAME_SYNC) != 0) || towDecoded || towKnown
                'R' -> {
                    val gloDecoded = (state and GnssMeasurement.STATE_GLO_TOD_DECODED) != 0
                    val gloKnown = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        (state and GnssMeasurement.STATE_GLO_TOD_KNOWN) != 0
                    } else false
                    gloDecoded || gloKnown
                }
                else -> false
            }
        }

        internal fun formatRinexEpochFromMeasurements(
            gpsTimeNs: Double,
            measurements: Collection<GnssMeasurement>,
            glonassSlotFrq: Map<Int, Int> = emptyMap()
        ): String {
            val rows = mutableListOf<String>()
            val gpsWeek = floor(gpsTimeNs / GPS_WEEK_NANOS.toDouble()).toLong()
            val tRxGpsNs = gpsTimeNs - gpsWeek * GPS_WEEK_NANOS.toDouble()

            for (m in measurements) {
                val sysChar = when (m.constellationType) {
                    GnssStatus.CONSTELLATION_GPS -> 'G'
                    GnssStatus.CONSTELLATION_GALILEO -> 'E'
                    GnssStatus.CONSTELLATION_GLONASS -> 'R'
                    GnssStatus.CONSTELLATION_BEIDOU -> 'C'
                    else -> continue
                }
                if (m.svid !in 1..99) continue
                if (!isValidMeasurementState(sysChar, m.state)) continue

                val freqHz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && m.hasCarrierFrequencyHz()) {
                    m.carrierFrequencyHz.toDouble()
                } else {
                    when (sysChar) {
                        'R' -> 1_602_000_000.0 + (glonassSlotFrq[m.svid] ?: 0) * 562_500.0
                        'C' -> 1_561_098_000.0
                        else -> 1_575_420_000.0
                    }
                }
                val isL1 = freqHz in 1_555_000_000.0..1_615_000_000.0
                if (!isL1) continue

                val prMeters = computePseudorangeMeters(sysChar, tRxGpsNs, m) ?: continue
                if (prMeters !in 15_000_000.0..45_000_000.0) continue

                val lambdaM = SPEED_OF_LIGHT_MPS / freqHz
                val adrValid = (m.accumulatedDeltaRangeState and GnssMeasurement.ADR_STATE_VALID) != 0 &&
                    m.accumulatedDeltaRangeMeters.isFinite()
                val adrField = if (adrValid) {
                    String.format(Locale.US, "%14.3f", m.accumulatedDeltaRangeMeters / lambdaM)
                } else {
                    "              "
                }
                val lli = if (adrValid && (m.accumulatedDeltaRangeState and GnssMeasurement.ADR_STATE_CYCLE_SLIP) != 0) '1' else ' '
                val dopplerHz = -m.pseudorangeRateMetersPerSecond / lambdaM
                val cn0 = m.cn0DbHz.toDouble()

                rows.add(
                    String.format(
                        Locale.US,
                        "%c%02d%14.3f  %s%c %14.3f  %14.3f  \n",
                        sysChar,
                        m.svid,
                        prMeters,
                        adrField,
                        lli,
                        dopplerHz,
                        cn0
                    )
                )
            }
            if (rows.isEmpty()) return ""

            val utcMs = (gpsTimeNs / 1_000_000.0).toLong() + GPS_EPOCH_UNIX_MS
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMs }
            val secWhole = cal.get(Calendar.SECOND)
            val secFrac = (utcMs % 1000L) / 1000.0
            val header = String.format(
                Locale.US,
                "> %04d %02d %02d %02d %02d%11.7f  0%3d\n",
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH),
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE),
                secWhole + secFrac,
                rows.size
            )
            return header + rows.joinToString("")
        }

        internal fun computePseudorangeMeters(sysChar: Char, tRxGpsNs: Double, m: GnssMeasurement): Double? {
            if (m.receivedSvTimeNanos <= 0L) return null
            val tRxNs = when (sysChar) {
                'R' -> Math.floorMod(
                    tRxGpsNs.toLong() - GPS_UTC_LEAP_S * 1_000_000_000L + 10_800_000_000_000L,
                    DAY_NANOS
                ).toDouble()
                'C' -> tRxGpsNs - 14_000_000_000.0 // BDS-GPS 14s offset
                else -> tRxGpsNs
            }
            var dtNs = tRxNs - (m.receivedSvTimeNanos.toDouble() + m.timeOffsetNanos)
            val period = if (sysChar == 'R') DAY_NANOS.toDouble() else GPS_WEEK_NANOS.toDouble()
            while (dtNs > period * 0.5) dtNs -= period
            while (dtNs < -period * 0.5) dtNs += period
            if (dtNs <= 0.0 || dtNs > 0.25e9) return null
            return dtNs * 1e-9 * SPEED_OF_LIGHT_MPS
        }
    }
}
