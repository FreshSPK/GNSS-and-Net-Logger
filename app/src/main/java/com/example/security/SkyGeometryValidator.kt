package com.example.security

import android.content.Context
import android.location.GnssStatus
import android.net.ConnectivityManager
import com.example.model.SatelliteInfo
import com.example.telemetry.CellularTelemetryEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.*

/**
 * B6: Sky geometry validator against daily downloaded GPS YUMA & Galileo almanacs.
 * Detects meaconing / replay / coarse spoofing where satellite elevation or visibility
 * disagrees with Keplerian orbital prediction for the reported position and time.
 */
object SkyGeometryValidator {
    private const val MU_WGS84 = 3.986005e14
    private const val OMEGA_DOT_E = 7.2921151467e-5
    private const val A_EARTH = 6378137.0
    private const val E2_EARTH = 6.69437999014e-3
    private const val GPS_EPOCH_UNIX_SEC = 315964800.0
    private const val DEFAULT_LEAP_SEC = 18.0
    private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L

    private val GPS_YUMA_URLS = listOf(
        "https://celestrak.org/GPS/almanac/Yuma/almanac.yuma.txt",
        "https://www.navcen.uscg.gov/sites/default/files/gps/almanac/current_yuma.alm"
    )
    private val GALILEO_YUMA_URLS = listOf(
        "https://www.gsc-europa.eu/sites/default/files/sites/all/files/current_almanac.xml"
    )

    data class AlmanacEntry(
        val constellationType: Int,
        val svid: Int,
        val health: Int,
        val eccentricity: Double,
        val toaSec: Double,
        val inclinationRad: Double,
        val omegaDotRadPerSec: Double,
        val sqrtA: Double,
        val omega0Rad: Double,
        val argPerigeeRad: Double,
        val meanAnomaly0Rad: Double,
        val week: Int
    )

    data class SkyCheckResult(
        val evaluated: Boolean = false,
        val comparedCount: Int = 0,
        val elevMismatchCount: Int = 0,
        val belowHorizonUsedCount: Int = 0,
        val maxElevDiffDeg: Double = 0.0,
        val mismatchRatio: Double = 0.0
    )

    @Volatile
    private var cachedEntries: List<AlmanacEntry> = emptyList()
    @Volatile
    private var lastLoadedAtMs: Long = 0L

    fun hasAlmanacLoaded(): Boolean = cachedEntries.isNotEmpty()

    suspend fun refreshAlmanacIfDue(context: Context, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "almanac").apply { mkdirs() }
        val gpsFile = File(dir, "gps_current.yuma")
        val galFile = File(dir, "galileo_current.xml")

        // Load existing cache first
        if (cachedEntries.isEmpty() || force) {
            val loaded = mutableListOf<AlmanacEntry>()
            if (gpsFile.exists() && gpsFile.length() > 100L) {
                loaded += parseYumaText(gpsFile.readText(), GnssStatus.CONSTELLATION_GPS)
            }
            if (galFile.exists() && galFile.length() > 100L) {
                loaded += parseGalileoXml(galFile.readText())
            }
            if (loaded.isNotEmpty()) {
                cachedEntries = loaded
                lastLoadedAtMs = maxOf(gpsFile.lastModified(), galFile.lastModified())
            }
        }

        val stale = force || !gpsFile.exists() || (System.currentTimeMillis() - gpsFile.lastModified() >= ONE_DAY_MS)
        if (!stale) return@withContext cachedEntries.isNotEmpty()

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val net = CellularTelemetryEngine.findCellularNetwork(cm) ?: cm?.activeNetwork
        var updated = false

        for (urlStr in GPS_YUMA_URLS) {
            val body = downloadText(urlStr, net)
            if (!body.isNullOrBlank() && body.contains("ID:", ignoreCase = true) && body.contains("SQRT(A)", ignoreCase = true)) {
                runCatching { gpsFile.writeText(body) }
                updated = true
                break
            }
        }
        for (urlStr in GALILEO_YUMA_URLS) {
            val body = downloadText(urlStr, net)
            if (!body.isNullOrBlank() && body.contains("<sv>", ignoreCase = true)) {
                runCatching { galFile.writeText(body) }
                updated = true
                break
            }
        }

        if (updated) {
            val loaded = mutableListOf<AlmanacEntry>()
            if (gpsFile.exists()) loaded += parseYumaText(gpsFile.readText(), GnssStatus.CONSTELLATION_GPS)
            if (galFile.exists()) loaded += parseGalileoXml(galFile.readText())
            if (loaded.isNotEmpty()) {
                cachedEntries = loaded
                lastLoadedAtMs = System.currentTimeMillis()
            }
        }
        cachedEntries.isNotEmpty()
    }

    private fun downloadText(urlStr: String, net: android.net.Network?): String? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(urlStr)
            conn = (if (net != null) net.openConnection(url) else url.openConnection()) as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 10000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "GNSS-Net-Logger/1.12")
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else null
        } catch (e: CancellationException) {
            throw e
        } catch (_: LinkageError) {
            null
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    fun setEntriesForTest(entries: List<AlmanacEntry>) {
        cachedEntries = entries
        lastLoadedAtMs = System.currentTimeMillis()
    }

    fun evaluate(
        satellites: List<SatelliteInfo>,
        latDeg: Double,
        lonDeg: Double,
        altM: Double,
        utcTimeMs: Long,
        entries: List<AlmanacEntry> = cachedEntries
    ): SkyCheckResult {
        if (entries.isEmpty() || utcTimeMs <= 0L || (latDeg == 0.0 && lonDeg == 0.0)) {
            return SkyCheckResult(evaluated = false)
        }
        val byKey = entries.associateBy { it.constellationType to it.svid }
        val usedSats = satellites
            .filter { it.usedInFix && (it.constellationType == GnssStatus.CONSTELLATION_GPS || it.constellationType == GnssStatus.CONSTELLATION_GALILEO) }
            .distinctBy { it.constellationType to it.svid }
        if (usedSats.isEmpty()) return SkyCheckResult(evaluated = false)

        val gpsSecTotal = (utcTimeMs / 1000.0) - GPS_EPOCH_UNIX_SEC + DEFAULT_LEAP_SEC
        val curWeek = floor(gpsSecTotal / 604800.0).toInt()
        val curTow = gpsSecTotal - curWeek * 604800.0

        var compared = 0
        var elevMismatch = 0
        var belowHorizon = 0
        var maxDiff = 0.0

        for (sat in usedSats) {
            val alm = byKey[sat.constellationType to sat.svid] ?: continue
            val azEl = computeAzElDeg(alm, curWeek, curTow, latDeg, lonDeg, altM) ?: continue
            val compElev = azEl.second
            val diff = abs(sat.elevationDegrees.toDouble() - compElev)
            compared++
            if (diff > maxDiff) maxDiff = diff
            if (compElev < -5.0) {
                belowHorizon++
            }
            if (diff > 10.0) {
                elevMismatch++
            }
        }
        if (compared == 0) return SkyCheckResult(evaluated = false)
        val flagged = maxOf(elevMismatch, belowHorizon)
        return SkyCheckResult(
            evaluated = true,
            comparedCount = compared,
            elevMismatchCount = elevMismatch,
            belowHorizonUsedCount = belowHorizon,
            maxElevDiffDeg = maxDiff,
            mismatchRatio = flagged.toDouble() / compared.toDouble()
        )
    }

    /**
     * Standard Keplerian almanac propagation to topocentric (azimuthDeg, elevationDeg).
     */
    fun computeAzElDeg(
        alm: AlmanacEntry,
        curWeek: Int,
        curTowSec: Double,
        latDeg: Double,
        lonDeg: Double,
        altM: Double
    ): Pair<Double, Double>? {
        val a = alm.sqrtA * alm.sqrtA
        if (!a.isFinite() || a < 1.0e7) return null
        val n = sqrt(MU_WGS84 / (a * a * a))
        val weekDiff = ((curWeek - alm.week) % 1024 + 1024) % 1024
        val effectiveWeekDiff = if (weekDiff > 512) weekDiff - 1024 else weekDiff
        val tk = (curTowSec - alm.toaSec) + effectiveWeekDiff * 604800.0
        val mk = alm.meanAnomaly0Rad + n * tk

        var ek = mk
        for (i in 0 until 6) {
            ek = mk + alm.eccentricity * sin(ek)
        }
        val sinE = sin(ek)
        val cosE = cos(ek)
        val vk = atan2(sqrt(max(0.0, 1.0 - alm.eccentricity * alm.eccentricity)) * sinE, cosE - alm.eccentricity)
        val phiK = vk + alm.argPerigeeRad
        val rk = a * (1.0 - alm.eccentricity * cosE)
        val xOrb = rk * cos(phiK)
        val yOrb = rk * sin(phiK)

        val omegaK = alm.omega0Rad + (alm.omegaDotRadPerSec - OMEGA_DOT_E) * tk - OMEGA_DOT_E * alm.toaSec
        val cosO = cos(omegaK)
        val sinO = sin(omegaK)
        val cosI = cos(alm.inclinationRad)
        val sinI = sin(alm.inclinationRad)

        val xs = xOrb * cosO - yOrb * cosI * sinO
        val ys = xOrb * sinO + yOrb * cosI * cosO
        val zs = yOrb * sinI

        val lat = Math.toRadians(latDeg)
        val lon = Math.toRadians(lonDeg)
        val sinLat = sin(lat)
        val cosLat = cos(lat)
        val sinLon = sin(lon)
        val cosLon = cos(lon)

        val nPrime = A_EARTH / sqrt(1.0 - E2_EARTH * sinLat * sinLat)
        val xr = (nPrime + altM) * cosLat * cosLon
        val yr = (nPrime + altM) * cosLat * sinLon
        val zr = (nPrime * (1.0 - E2_EARTH) + altM) * sinLat

        val dx = xs - xr
        val dy = ys - yr
        val dz = zs - zr

        val east = -sinLon * dx + cosLon * dy
        val north = -sinLat * cosLon * dx - sinLat * sinLon * dy + cosLat * dz
        val up = cosLat * cosLon * dx + cosLat * sinLon * dy + sinLat * dz

        val horiz = sqrt(east * east + north * north)
        val elevDeg = Math.toDegrees(atan2(up, horiz))
        val azDeg = (Math.toDegrees(atan2(east, north)) + 360.0) % 360.0
        return azDeg to elevDeg
    }

    fun parseYumaText(text: String, constellationType: Int = GnssStatus.CONSTELLATION_GPS): List<AlmanacEntry> {
        val out = mutableListOf<AlmanacEntry>()
        val blocks = text.split(Regex("(?=\\*\\*\\*\\*\\*\\*\\*\\*)"))
        for (block in blocks) {
            fun getVal(label: String): Double? {
                val line = block.lineSequence().firstOrNull { it.trim().startsWith(label, ignoreCase = true) } ?: return null
                return line.substringAfter(":").trim().replace(Regex("\\s+.*"), "").toDoubleOrNull()
            }
            val id = getVal("ID")?.toInt() ?: continue
            val health = getVal("Health")?.toInt() ?: 0
            val ecc = getVal("Eccentricity") ?: continue
            val toa = getVal("Time of Applicability") ?: continue
            val inc = getVal("Orbital Inclination") ?: continue
            val omegaDot = getVal("Rate of Right Ascen") ?: continue
            val sqrtA = getVal("SQRT(A)") ?: continue
            val omega0 = getVal("Right Ascen at Week") ?: continue
            val argP = getVal("Argument of Perigee") ?: continue
            val m0 = getVal("Mean Anom") ?: continue
            val week = getVal("week")?.toInt() ?: 0
            if (health != 0) continue
            out.add(
                AlmanacEntry(
                    constellationType = constellationType,
                    svid = id,
                    health = health,
                    eccentricity = ecc,
                    toaSec = toa,
                    inclinationRad = inc,
                    omegaDotRadPerSec = omegaDot,
                    sqrtA = sqrtA,
                    omega0Rad = omega0,
                    argPerigeeRad = argP,
                    meanAnomaly0Rad = m0,
                    week = week
                )
            )
        }
        return out
    }

    fun parseGalileoXml(xml: String): List<AlmanacEntry> {
        val out = mutableListOf<AlmanacEntry>()
        val svBlocks = Regex("<sv>(.*?)</sv>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).findAll(xml)
        for (match in svBlocks) {
            val b = match.groupValues[1]
            fun tagVal(tag: String): Double? =
                Regex("<$tag>\\s*([^<]+?)\\s*</$tag>", RegexOption.IGNORE_CASE).find(b)?.groupValues?.get(1)?.toDoubleOrNull()
            val svid = tagVal("SVID")?.toInt() ?: continue
            val e = tagVal("e") ?: continue
            val t0a = tagVal("t0a") ?: continue
            val deltaI = tagVal("deltaI") ?: 0.0
            val omegaDot = tagVal("omegaDot") ?: continue
            val aSqrt = tagVal("aSqrt") ?: continue
            val omega0 = tagVal("omega0") ?: continue
            val w = tagVal("w") ?: continue
            val m0 = tagVal("m0") ?: continue
            val wn = tagVal("wna")?.toInt() ?: 0
            // Galileo nominal inclination 56 deg (semi-circles / rad in GSC XML is semi-circles for angles? GSC provides semi-circles or rad)
            val incRad = if (abs(deltaI) < 0.3) Math.toRadians(56.0) + deltaI * Math.PI else deltaI
            out.add(
                AlmanacEntry(
                    constellationType = GnssStatus.CONSTELLATION_GALILEO,
                    svid = svid,
                    health = 0,
                    eccentricity = e,
                    toaSec = t0a,
                    inclinationRad = incRad,
                    omegaDotRadPerSec = if (abs(omegaDot) < 1e-6) omegaDot else omegaDot * Math.PI,
                    sqrtA = aSqrt,
                    omega0Rad = if (abs(omega0) > 1.0 && abs(omega0) <= Math.PI + 0.1) omega0 else omega0 * Math.PI,
                    argPerigeeRad = if (abs(w) > 1.0 && abs(w) <= Math.PI + 0.1) w else w * Math.PI,
                    meanAnomaly0Rad = if (abs(m0) > 1.0 && abs(m0) <= Math.PI + 0.1) m0 else m0 * Math.PI,
                    week = wn
                )
            )
        }
        return out
    }
}
