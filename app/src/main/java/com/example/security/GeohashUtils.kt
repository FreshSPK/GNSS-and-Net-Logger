package com.example.security

import kotlin.math.cos
import kotlin.math.floor

/**
 * F1 (Geohash precision 6: ~1.22 km x 0.61 km) + neighbor ring helper,
 * and F7 (50 m metric coverage grid key & WGS-84 cell bounds).
 */
object GeohashUtils {
    private const val BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz"

    fun encode(latitude: Double, longitude: Double, precision: Int = 6): String {
        val clampedLat = latitude.coerceIn(-90.0, 90.0)
        val clampedLon = longitude.coerceIn(-180.0, 180.0)
        var latMin = -90.0
        var latMax = 90.0
        var lonMin = -180.0
        var lonMax = 180.0
        var isEven = true
        var bit = 0
        var ch = 0
        val result = StringBuilder(precision)

        while (result.length < precision) {
            if (isEven) {
                val mid = (lonMin + lonMax) * 0.5
                if (clampedLon >= mid) {
                    ch = ch or (1 shl (4 - bit))
                    lonMin = mid
                } else {
                    lonMax = mid
                }
            } else {
                val mid = (latMin + latMax) * 0.5
                if (clampedLat >= mid) {
                    ch = ch or (1 shl (4 - bit))
                    latMin = mid
                } else {
                    latMax = mid
                }
            }
            isEven = !isEven
            if (bit < 4) {
                bit++
            } else {
                result.append(BASE32[ch])
                bit = 0
                ch = 0
            }
        }
        return result.toString()
    }

    data class GeoBounds(
        val minLat: Double,
        val maxLat: Double,
        val minLon: Double,
        val maxLon: Double
    ) {
        val centerLat: Double get() = (minLat + maxLat) * 0.5
        val centerLon: Double get() = (minLon + maxLon) * 0.5
    }

    fun decodeBounds(geohash: String): GeoBounds {
        var latMin = -90.0
        var latMax = 90.0
        var lonMin = -180.0
        var lonMax = 180.0
        var isEven = true

        for (c in geohash) {
            val cd = BASE32.indexOf(c)
            if (cd < 0) continue
            for (mask in intArrayOf(16, 8, 4, 2, 1)) {
                if (isEven) {
                    val mid = (lonMin + lonMax) * 0.5
                    if ((cd and mask) != 0) lonMin = mid else lonMax = mid
                } else {
                    val mid = (latMin + latMax) * 0.5
                    if ((cd and mask) != 0) latMin = mid else latMax = mid
                }
                isEven = !isEven
            }
        }
        return GeoBounds(latMin, latMax, lonMin, lonMax)
    }

    /**
     * Returns the geohash itself plus its 8 immediate N/NE/E/SE/S/SW/W/NW neighbors (9 total).
     */
    fun selfAndNeighbors(latitude: Double, longitude: Double, precision: Int = 6): List<String> {
        val center = encode(latitude, longitude, precision)
        val b = decodeBounds(center)
        val dLat = (b.maxLat - b.minLat).coerceAtLeast(1e-6)
        val dLon = (b.maxLon - b.minLon).coerceAtLeast(1e-6)
        val set = LinkedHashSet<String>(9)
        set.add(center)
        for (dy in -1..1) {
            for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val nLat = (b.centerLat + dy * dLat).coerceIn(-89.999, 89.999)
                val nLon = ((b.centerLon + dx * dLon + 540.0) % 360.0) - 180.0
                set.add(encode(nLat, nLon, precision))
            }
        }
        return set.toList()
    }

    /**
     * F7: 50-meter metric grid cell key & WGS-84 bounding box (~50m N-S, ~50m E-W using cos(lat)).
     */
    data class GridCell50m(
        val key: String,
        val minLat: Double,
        val maxLat: Double,
        val minLon: Double,
        val maxLon: Double,
        val centerLat: Double,
        val centerLon: Double
    )

    private const val METERS_PER_DEG_LAT = 111_320.0

    fun grid50mCell(latitude: Double, longitude: Double, cellMeters: Double = 50.0): GridCell50m {
        val dLat = cellMeters / METERS_PER_DEG_LAT
        val iy = floor(latitude / dLat).toLong()
        val minLat = iy * dLat
        val maxLat = (iy + 1) * dLat
        val midLat = (minLat + maxLat) * 0.5
        val cosLat = cos(Math.toRadians(midLat)).coerceAtLeast(0.15)
        val dLon = cellMeters / (METERS_PER_DEG_LAT * cosLat)
        val ix = floor(longitude / dLon).toLong()
        val minLon = ix * dLon
        val maxLon = (ix + 1) * dLon
        return GridCell50m(
            key = "${iy}_$ix",
            minLat = minLat,
            maxLat = maxLat,
            minLon = minLon,
            maxLon = maxLon,
            centerLat = midLat,
            centerLon = (minLon + maxLon) * 0.5
        )
    }
}

/**
 * F1: Pure evaluator over cached regional CellObservationEntity rows (geohash + 8 neighbors)
 * and same-CI observations to detect unknown cells in well-explored grids (WARNING)
 * or CI conflicts with different PCI/TAC/ARFCN (CRITICAL).
 */
object LearnedCellEvaluator {
    private const val DAY_MS = 86_400_000L
    private const val CONFLICT_MAX_AGE_MS = 180L * DAY_MS

    fun evaluate(
        plmn: String,
        ciLong: Long?,
        pci: Int,
        tac: Int,
        arfcn: Int,
        areaObs: List<com.example.data.db.CellObservationEntity>,
        sameCiObs: List<com.example.data.db.CellObservationEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): LearnedCellCheckResult {
        if (plmn.isBlank()) return LearnedCellCheckResult()

        // 1. Check same CI with conflicting PCI / TAC / ARFCN across recent, established (seenDays >= 2) observations
        val cutoffMs = nowMs - CONFLICT_MAX_AGE_MS
        val conflict = if (ciLong != null && ciLong > 0L && sameCiObs.isNotEmpty()) {
            sameCiObs.any { prev ->
                prev.seenDays >= 2 &&
                    prev.lastSeenMs >= cutoffMs &&
                    (
                        (pci >= 0 && prev.pci >= 0 && prev.pci != pci) ||
                            (tac > 0 && prev.tac > 0 && prev.tac != tac) ||
                            (arfcn > 0 && prev.arfcn > 0 && prev.arfcn != arfcn)
                        )
            }
        } else false

        // 2. Area has enough history only when >= 5 distinct calendar days of observations exist;
        //    only cells with seenDays >= 2 count as "known" in the area.
        val distinctDays = areaObs.map { obs ->
            if (obs.lastSeenDay > 0L) obs.lastSeenDay else (obs.lastSeenMs / DAY_MS)
        }.distinct().size
        val hasEnoughHistory = distinctDays >= 5
        val unknown = if (hasEnoughHistory && (ciLong != null || pci >= 0)) {
            val seenInArea = areaObs.any { obs ->
                if (obs.seenDays < 2) return@any false
                val ciMatches = ciLong != null && ciLong > 0L && obs.ci == ciLong
                val radioMatches = pci >= 0 && obs.pci == pci && (arfcn <= 0 || obs.arfcn <= 0 || obs.arfcn == arfcn)
                ciMatches || radioMatches
            }
            !seenInArea
        } else false

        return LearnedCellCheckResult(unknown = unknown, conflict = conflict)
    }
}
