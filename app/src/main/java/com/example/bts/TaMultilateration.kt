package com.example.bts

import com.example.data.db.LearnedBtsPositionDao
import com.example.data.db.LearnedBtsPositionEntity
import kotlin.math.*

/**
 * N4: Estimates BTS site coordinates purely from Timing Advance (TA) circles
 * using Gauss-Newton nonlinear least-squares multilateration.
 *
 * Quality gates:
 * - >= 6 fresh TA samples
 * - >= 3 distinct measurement points separated by > 300 m
 * - hAcc < 20 m
 * - Angular spread around solved site > 60 deg
 * - RMS residual < 150 m
 */
class TaMultilateration(
    private val dao: LearnedBtsPositionDao? = null
) {
    data class TaSample(
        val lat: Double,
        val lon: Double,
        val radiusM: Double,
        val timestampMs: Long
    )

    data class SolvedPosition(
        val latitude: Double,
        val longitude: Double,
        val rmsErrorM: Double,
        val sampleCount: Int,
        val distinctSiteCount: Int,
        val angularSpreadDeg: Double
    )

    private val buffers = LinkedHashMap<Triple<String, String, Long>, MutableList<TaSample>>()

    suspend fun recordSampleAndSolve(
        plmn: String,
        rat: String,
        ci: Long,
        lat: Double,
        lon: Double,
        hAccM: Float,
        taDistanceM: Double,
        hasActiveAlarmOnSim: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): SolvedPosition? {
        if (hasActiveAlarmOnSim) return null
        if (plmn.isBlank() || ci <= 0L) return null
        if (lat == 0.0 && lon == 0.0) return null
        if (hAccM <= 0f || hAccM >= 20f) return null
        if (!taDistanceM.isFinite() || taDistanceM < 0.0 || taDistanceM > 35_000.0) return null

        val key = Triple(plmn, rat, ci)
        val list = synchronized(buffers) {
            buffers.getOrPut(key) { mutableListOf() }.also { l ->
                val duplicateNear = l.any {
                    BtsGeoUtils.haversineDistanceMeters(it.lat, it.lon, lat, lon) < 25.0 &&
                        abs(it.radiusM - taDistanceM) < 10.0
                }
                if (!duplicateNear) {
                    l.add(TaSample(lat, lon, taDistanceM, nowMs))
                    if (l.size > 40) l.removeAt(0)
                }
            }.toList()
        }

        val solved = solve(list) ?: return null
        dao?.upsert(
            LearnedBtsPositionEntity(
                plmn = plmn,
                rat = rat,
                ci = ci,
                latitude = solved.latitude,
                longitude = solved.longitude,
                rmsErrorM = solved.rmsErrorM,
                sampleCount = solved.sampleCount,
                distinctSiteCount = solved.distinctSiteCount,
                angularSpreadDeg = solved.angularSpreadDeg,
                updatedAtMs = nowMs
            )
        )
        return solved
    }

    fun clear() {
        synchronized(buffers) { buffers.clear() }
    }

    companion object {
        const val MIN_SAMPLES = 6
        const val MIN_DISTINCT_SITES = 3
        const val MIN_SITE_SEPARATION_M = 300.0
        const val MIN_ANGULAR_SPREAD_DEG = 60.0
        const val MAX_RMS_ERROR_M = 150.0
        const val TA_LEARNED_TOLERANCE_M = 4500.0

        /**
         * Pure Gauss-Newton multilateration solver in local ENU tangent plane.
         */
        fun solve(samples: List<TaSample>): SolvedPosition? {
            if (samples.size < MIN_SAMPLES) return null
            val distinctSites = mutableListOf<TaSample>()
            for (s in samples) {
                if (distinctSites.none { BtsGeoUtils.haversineDistanceMeters(it.lat, it.lon, s.lat, s.lon) < MIN_SITE_SEPARATION_M }) {
                    distinctSites.add(s)
                }
            }
            if (distinctSites.size < MIN_DISTINCT_SITES) return null

            val refLat = samples.map { it.lat }.average()
            val refLon = samples.map { it.lon }.average()
            val mPerDegLat = 111_132.92
            val mPerDegLon = 111_412.84 * cos(Math.toRadians(refLat))
            if (mPerDegLon <= 100.0) return null

            val xs = samples.map { (it.lon - refLon) * mPerDegLon }.toDoubleArray()
            val ys = samples.map { (it.lat - refLat) * mPerDegLat }.toDoubleArray()
            val rs = samples.map { it.radiusM }.toDoubleArray()

            // Weighted centroid initial guess (closer TA samples weigh higher)
            var wSum = 0.0
            var ex = 0.0
            var ey = 0.0
            for (i in samples.indices) {
                val w = 1.0 / (rs[i] + 100.0)
                ex += xs[i] * w
                ey += ys[i] * w
                wSum += w
            }
            ex /= wSum
            ey /= wSum

            // Gauss-Newton with Levenberg-Marquardt damping
            var lambda = 1e-2
            for (iter in 0 until 25) {
                var jtj00 = lambda
                var jtj01 = 0.0
                var jtj11 = lambda
                var jtr0 = 0.0
                var jtr1 = 0.0

                for (i in samples.indices) {
                    val dx = ex - xs[i]
                    val dy = ey - ys[i]
                    val d = max(1e-3, sqrt(dx * dx + dy * dy))
                    val res = d - rs[i]
                    val j0 = dx / d
                    val j1 = dy / d
                    jtj00 += j0 * j0
                    jtj01 += j0 * j1
                    jtj11 += j1 * j1
                    jtr0 += j0 * res
                    jtr1 += j1 * res
                }

                val det = jtj00 * jtj11 - jtj01 * jtj01
                if (abs(det) < 1e-12) return null
                val stepX = -(jtj11 * jtr0 - jtj01 * jtr1) / det
                val stepY = -(-jtj01 * jtr0 + jtj00 * jtr1) / det
                ex += stepX
                ey += stepY
                if (sqrt(stepX * stepX + stepY * stepY) < 0.25) break
            }

            if (!ex.isFinite() || !ey.isFinite()) return null

            var sqSum = 0.0
            val bearings = DoubleArray(samples.size)
            for (i in samples.indices) {
                val dx = xs[i] - ex
                val dy = ys[i] - ey
                val d = sqrt(dx * dx + dy * dy)
                val err = d - rs[i]
                sqSum += err * err
                bearings[i] = (Math.toDegrees(atan2(dx, dy)) + 360.0) % 360.0
            }
            val rms = sqrt(sqSum / samples.size)
            if (!rms.isFinite() || rms > MAX_RMS_ERROR_M) return null

            val spread = computeAngularSpreadDeg(bearings)
            if (spread < MIN_ANGULAR_SPREAD_DEG) return null

            val solvedLat = refLat + ey / mPerDegLat
            val solvedLon = refLon + ex / mPerDegLon
            if (solvedLat !in -90.0..90.0 || solvedLon !in -180.0..180.0) return null

            return SolvedPosition(
                latitude = solvedLat,
                longitude = solvedLon,
                rmsErrorM = rms,
                sampleCount = samples.size,
                distinctSiteCount = distinctSites.size,
                angularSpreadDeg = spread
            )
        }

        /**
         * Returns effective angular coverage span = 360 - largest gap between sorted azimuths.
         */
        fun computeAngularSpreadDeg(azimuthsDeg: DoubleArray): Double {
            if (azimuthsDeg.size < 2) return 0.0
            val sorted = azimuthsDeg.sorted()
            var maxGap = 0.0
            for (i in 1 until sorted.size) {
                val gap = sorted[i] - sorted[i - 1]
                if (gap > maxGap) maxGap = gap
            }
            val wrapGap = (360.0 - sorted.last()) + sorted.first()
            if (wrapGap > maxGap) maxGap = wrapGap
            return (360.0 - maxGap).coerceIn(0.0, 360.0)
        }
    }
}
