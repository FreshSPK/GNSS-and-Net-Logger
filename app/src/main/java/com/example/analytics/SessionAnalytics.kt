package com.example.analytics

import android.content.Context
import com.example.bts.BtsGeoUtils
import com.example.data.db.CoverageGridDao
import com.example.data.db.CoverageGridEntity
import com.example.data.db.LogSession
import com.example.data.db.TelemetryDao
import com.example.data.db.TelemetryRecord
import com.example.model.SimCellInfo
import com.example.model.TaCalibrationStats
import com.example.security.GeohashUtils
import java.util.Locale
import kotlin.math.floor

/**
 * F7: Aggregates multi-session telemetry into 50 m metric coverage grid (median RSRP, optional median SINR).
 * F8: Computes detailed session statistics (tech share, 5 dB histograms, handovers, outage, GNSS accuracy, battery %/h).
 * F13: Automatic Timing Advance step calibration (haversine / (TA * 78.12)).
 */
object SessionAnalytics {

    // =========================================================================
    // F7: Coverage Heatmap Grid (50 m)
    // =========================================================================

    private data class GridBucketKey(
        val gridKey: String,
        val simSlot: Int,
        val plmn: String,
        val rat: String
    )

    private class GridAccumulator(val cell: GeohashUtils.GridCell50m) {
        val rsrps = ArrayList<Int>(8)
        val sinrs = ArrayList<Float>(4)
    }

    fun normalizeRatGroup(networkGen: String): String {
        val u = networkGen.uppercase(Locale.ROOT)
        return when {
            u.contains("5G SA") || u == "NR" -> "5G SA"
            u.contains("5G") -> "5G NSA"
            u.contains("4G") || u.contains("LTE") -> "4G"
            u.contains("3G") -> "3G"
            u.contains("2G") || u.contains("GSM") || u.contains("EDGE") -> "2G"
            u.contains("NO SERVICE") || u.contains("SEARCH") || u.isBlank() -> "No Service"
            else -> networkGen
        }
    }

    fun medianFloat(values: List<Float>): Float {
        if (values.isEmpty()) return 0f
        val sorted = values.sorted()
        val m = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[m] else (sorted[m - 1] + sorted[m]) / 2f
    }

    fun buildCoverageGridEntities(records: List<TelemetryRecord>, nowMs: Long = System.currentTimeMillis()): List<CoverageGridEntity> {
        val map = LinkedHashMap<GridBucketKey, GridAccumulator>()
        accumulateRecordsIntoGrid(records, map)
        return finalizeGridMap(map, nowMs)
    }

    private fun accumulateRecordsIntoGrid(
        records: List<TelemetryRecord>,
        map: MutableMap<GridBucketKey, GridAccumulator>
    ) {
        for (r in records) {
            if (!r.latitude.isFinite() || !r.longitude.isFinite()) continue
            if (r.latitude == 0.0 && r.longitude == 0.0) continue
            if (r.latitude < -90.0 || r.latitude > 90.0 || r.longitude < -180.0 || r.longitude > 180.0) continue
            val cell = GeohashUtils.grid50mCell(r.latitude, r.longitude, 50.0)

            r.sim1Rsrp?.let { rsrp1 ->
                val plmn1 = r.sim1Plmn.takeIf { it.isNotBlank() && it != "N/A" } ?: "UNKNOWN"
                val rat1 = normalizeRatGroup(r.sim1NetworkGen)
                if (rat1 != "No Service") {
                    val key = GridBucketKey(cell.key, 1, plmn1, rat1)
                    val acc = map.getOrPut(key) { GridAccumulator(cell) }
                    acc.rsrps.add(rsrp1)
                    r.sim1Sinr?.let { if (it.isFinite()) acc.sinrs.add(it) }
                }
            }
            r.sim2Rsrp?.let { rsrp2 ->
                val plmn2 = r.sim2Plmn.takeIf { it.isNotBlank() && it != "N/A" } ?: "UNKNOWN"
                val rat2 = normalizeRatGroup(r.sim2NetworkGen)
                if (rat2 != "No Service") {
                    val key = GridBucketKey(cell.key, 2, plmn2, rat2)
                    val acc = map.getOrPut(key) { GridAccumulator(cell) }
                    acc.rsrps.add(rsrp2)
                    r.sim2Sinr?.let { if (it.isFinite()) acc.sinrs.add(it) }
                }
            }
        }
    }

    private fun finalizeGridMap(
        map: Map<GridBucketKey, GridAccumulator>,
        nowMs: Long
    ): List<CoverageGridEntity> {
        val result = ArrayList<CoverageGridEntity>(map.size)
        for ((k, acc) in map) {
            if (acc.rsrps.isEmpty()) continue
            val medRsrp = medianFloat(acc.rsrps.map { it.toFloat() })
            val medSinr = if (acc.sinrs.isNotEmpty()) medianFloat(acc.sinrs) else null
            result.add(
                CoverageGridEntity(
                    gridKey = k.gridKey,
                    simSlot = k.simSlot,
                    plmn = k.plmn,
                    rat = k.rat,
                    minLat = acc.cell.minLat,
                    maxLat = acc.cell.maxLat,
                    minLon = acc.cell.minLon,
                    maxLon = acc.cell.maxLon,
                    centerLat = acc.cell.centerLat,
                    centerLon = acc.cell.centerLon,
                    medianRsrp = medRsrp,
                    medianSinr = medSinr,
                    sampleCount = acc.rsrps.size,
                    updatedAtMs = nowMs
                )
            )
        }
        return result
    }

    suspend fun rebuildCoverageGridPaged(
        telemetryDao: TelemetryDao,
        coverageGridDao: CoverageGridDao,
        sessionIds: List<Long>? = null,
        onProgress: (Int) -> Unit = {}
    ): List<CoverageGridEntity> {
        val map = LinkedHashMap<GridBucketKey, GridAccumulator>()
        var afterId = 0L
        var scanned = 0
        val pageSize = 2000
        while (true) {
            val page = if (sessionIds.isNullOrEmpty()) {
                telemetryDao.getAllRecordsPage(afterId, pageSize)
            } else {
                telemetryDao.getRecordsPageForSessions(sessionIds, afterId, pageSize)
            }
            if (page.isEmpty()) break
            accumulateRecordsIntoGrid(page, map)
            scanned += page.size
            onProgress(scanned)
            afterId = page.last().id
            if (page.size < pageSize) break
        }
        val entities = finalizeGridMap(map, System.currentTimeMillis())
        coverageGridDao.replaceAll(entities)
        return entities
    }

    // =========================================================================
    // F8: Session Analytics
    // =========================================================================

    data class TechShareEntry(
        val tech: String,
        val durationSec: Double,
        val sharePct: Float
    )

    data class HistogramBin(
        val label: String,
        val count: Int,
        val pct: Float
    )

    data class HandoverPoint(
        val simSlot: Int,
        val timestampMs: Long,
        val latitude: Double,
        val longitude: Double,
        val fromCell: String,
        val toCell: String
    )

    data class SessionAnalyticsSummary(
        val sessionId: Long,
        val sessionTitle: String,
        val startTimeMs: Long,
        val durationSec: Double,
        val distanceMeters: Double,
        val pointCount: Int,
        val sim1TechShares: List<TechShareEntry>,
        val sim2TechShares: List<TechShareEntry>,
        val rsrpHistogramSim1: List<HistogramBin>,
        val sinrHistogramSim1: List<HistogramBin>,
        val sim1Handovers: Int,
        val sim2Handovers: Int,
        val handoverPoints: List<HandoverPoint>,
        val longestNoServiceSim1Sec: Double,
        val longestNoServiceSim2Sec: Double,
        val avgGnssHAccM: Double?,
        val worstGnssHAccM: Double?,
        val batteryDrainPctPerHour: Double?,
        val maxRiskScore: Int?,
        val alertsCount: Int,
        val tputPctAtTarget90: Float? = null,
        val tputOutagesGt2s: Int = 0,
        val tputSamplesCount: Int = 0
    )

    private val TECH_ORDER = listOf("5G SA", "5G NSA", "4G", "3G", "2G", "No Service")

    fun computeSessionAnalytics(session: LogSession, rawRecords: List<TelemetryRecord>): SessionAnalyticsSummary {
        val records = rawRecords.sortedBy { it.timestampMs }
        if (records.isEmpty()) {
            return SessionAnalyticsSummary(
                sessionId = session.id,
                sessionTitle = session.title,
                startTimeMs = session.startTimeMs,
                durationSec = ((session.endTimeMs ?: session.startTimeMs) - session.startTimeMs).coerceAtLeast(0L) / 1000.0,
                distanceMeters = session.distanceMeters,
                pointCount = 0,
                sim1TechShares = emptyList(),
                sim2TechShares = emptyList(),
                rsrpHistogramSim1 = emptyList(),
                sinrHistogramSim1 = emptyList(),
                sim1Handovers = 0,
                sim2Handovers = 0,
                handoverPoints = emptyList(),
                longestNoServiceSim1Sec = 0.0,
                longestNoServiceSim2Sec = 0.0,
                avgGnssHAccM = null,
                worstGnssHAccM = null,
                batteryDrainPctPerHour = null,
                maxRiskScore = null,
                alertsCount = 0
            )
        }

        val sim1Durations = LinkedHashMap<String, Double>().apply { TECH_ORDER.forEach { put(it, 0.0) } }
        val sim2Durations = LinkedHashMap<String, Double>().apply { TECH_ORDER.forEach { put(it, 0.0) } }

        var noSvcRun1 = 0.0
        var maxNoSvc1 = 0.0
        var noSvcRun2 = 0.0
        var maxNoSvc2 = 0.0

        val rsrps1 = mutableListOf<Int>()
        val sinrs1 = mutableListOf<Float>()
        val hAccs = mutableListOf<Float>()
        val handoverPoints = mutableListOf<HandoverPoint>()

        var lastCi1 = ""
        var lastPci1 = -1
        var ho1 = 0
        var lastCi2 = ""
        var lastPci2 = -1
        var ho2 = 0

        var maxRisk: Int? = null
        var alertsCount = 0
        var tputActiveDurSec = 0.0
        var tputAtTargetDurSec = 0.0
        var tputSamples = 0
        var tputOutagesGt2s = 0
        var inOutage = false
        var outageDurSec = 0.0

        for (i in records.indices) {
            val r = records[i]
            val dtSec = if (i < records.lastIndex) {
                ((records[i + 1].timestampMs - r.timestampMs).coerceIn(200L, 10_000L)) / 1000.0
            } else {
                1.0
            }
            val t1 = normalizeRatGroup(r.sim1NetworkGen)
            sim1Durations[t1] = (sim1Durations[t1] ?: 0.0) + dtSec
            if (t1 == "No Service") {
                noSvcRun1 += dtSec
                if (noSvcRun1 > maxNoSvc1) maxNoSvc1 = noSvcRun1
            } else {
                noSvcRun1 = 0.0
            }

            if (r.sim2Operator.isNotBlank() && r.sim2Operator != "No SIM" && r.sim2Operator != "Žádná SIM") {
                val t2 = normalizeRatGroup(r.sim2NetworkGen)
                sim2Durations[t2] = (sim2Durations[t2] ?: 0.0) + dtSec
                if (t2 == "No Service") {
                    noSvcRun2 += dtSec
                    if (noSvcRun2 > maxNoSvc2) maxNoSvc2 = noSvcRun2
                } else {
                    noSvcRun2 = 0.0
                }
            }

            r.sim1Rsrp?.let { rsrps1.add(it) }
            r.sim1Sinr?.let { if (it.isFinite()) sinrs1.add(it) }
            if (r.horizontalAccuracyM > 0f && r.horizontalAccuracyM.isFinite()) {
                hAccs.add(r.horizontalAccuracyM)
            }

            if (r.sim1CellId.isNotBlank() && r.sim1CellId != "N/A" && r.sim1Pci >= 0) {
                if (lastCi1.isNotBlank() && lastPci1 >= 0 && (lastCi1 != r.sim1CellId || lastPci1 != r.sim1Pci)) {
                    ho1++
                    if (r.latitude != 0.0 || r.longitude != 0.0) {
                        handoverPoints.add(HandoverPoint(1, r.timestampMs, r.latitude, r.longitude, "$lastCi1/$lastPci1", "${r.sim1CellId}/${r.sim1Pci}"))
                    }
                }
                lastCi1 = r.sim1CellId
                lastPci1 = r.sim1Pci
            }
            if (r.sim2CellId.isNotBlank() && r.sim2CellId != "N/A" && r.sim2Pci >= 0) {
                if (lastCi2.isNotBlank() && lastPci2 >= 0 && (lastCi2 != r.sim2CellId || lastPci2 != r.sim2Pci)) {
                    ho2++
                    if (r.latitude != 0.0 || r.longitude != 0.0) {
                        handoverPoints.add(HandoverPoint(2, r.timestampMs, r.latitude, r.longitude, "$lastCi2/$lastPci2", "${r.sim2CellId}/${r.sim2Pci}"))
                    }
                }
                lastCi2 = r.sim2CellId
                lastPci2 = r.sim2Pci
            }

            r.securityRiskScore?.let { s ->
                maxRisk = if (maxRisk == null) s else maxOf(maxRisk!!, s)
            }
            if (r.securityStatus == "WARNING" || r.securityStatus == "CRITICAL") {
                alertsCount++
            }

            val tgt = r.tputTargetKbps
            val rate = r.tputDlKbps ?: r.tputUlKbps
            if (tgt != null && tgt > 0 && rate != null && rate.isFinite()) {
                tputSamples++
                tputActiveDurSec += dtSec
                if (rate >= tgt * 0.90f) {
                    tputAtTargetDurSec += dtSec
                }
                val isStall = rate < tgt * 0.10f || (r.tputStallMs ?: 0L) >= 2000L
                if (isStall) {
                    outageDurSec += dtSec
                    if (!inOutage && (outageDurSec > 2.0 || (r.tputStallMs ?: 0L) > 2000L)) {
                        tputOutagesGt2s++
                        inOutage = true
                    }
                } else {
                    outageDurSec = 0.0
                    inOutage = false
                }
            } else {
                outageDurSec = 0.0
                inOutage = false
            }
        }

        val totalDur1 = sim1Durations.values.sum().coerceAtLeast(1.0)
        val shares1 = TECH_ORDER.mapNotNull { k ->
            val d = sim1Durations[k] ?: 0.0
            if (d > 0.0) TechShareEntry(k, d, ((d / totalDur1) * 100.0).toFloat()) else null
        }

        val totalDur2 = sim2Durations.values.sum()
        val shares2 = if (totalDur2 > 0.0) {
            TECH_ORDER.mapNotNull { k ->
                val d = sim2Durations[k] ?: 0.0
                if (d > 0.0) TechShareEntry(k, d, ((d / totalDur2) * 100.0).toFloat()) else null
            }
        } else emptyList()

        // 5 dB RSRP histogram (-125..-70 dBm)
        val rsrpBins = buildRsrpHistogram(rsrps1)
        val sinrBins = buildSinrHistogram(sinrs1)

        val spanMs = (records.last().timestampMs - records.first().timestampMs).coerceAtLeast(1L)
        val firstBat = records.firstOrNull { it.batteryLevelPct != null }
        val lastBat = records.lastOrNull { it.batteryLevelPct != null }
        val drainPerHr = if (firstBat != null && lastBat != null && lastBat.timestampMs - firstBat.timestampMs >= 60_000L) {
            val dPct = (firstBat.batteryLevelPct!! - lastBat.batteryLevelPct!!).toDouble()
            val dtHr = (lastBat.timestampMs - firstBat.timestampMs) / 3_600_000.0
            if (dtHr > 0.01) (dPct / dtHr) else null
        } else null

        val durationSec = maxOf(
            spanMs / 1000.0,
            ((session.endTimeMs ?: records.last().timestampMs) - session.startTimeMs).coerceAtLeast(0L) / 1000.0
        )

        return SessionAnalyticsSummary(
            sessionId = session.id,
            sessionTitle = session.title,
            startTimeMs = session.startTimeMs,
            durationSec = durationSec,
            distanceMeters = session.distanceMeters,
            pointCount = records.size,
            sim1TechShares = shares1,
            sim2TechShares = shares2,
            rsrpHistogramSim1 = rsrpBins,
            sinrHistogramSim1 = sinrBins,
            sim1Handovers = ho1,
            sim2Handovers = ho2,
            handoverPoints = handoverPoints,
            longestNoServiceSim1Sec = maxNoSvc1,
            longestNoServiceSim2Sec = maxNoSvc2,
            avgGnssHAccM = if (hAccs.isNotEmpty()) hAccs.average() else null,
            worstGnssHAccM = hAccs.maxOrNull()?.toDouble(),
            batteryDrainPctPerHour = drainPerHr,
            maxRiskScore = maxRisk,
            alertsCount = alertsCount,
            tputPctAtTarget90 = if (tputActiveDurSec > 0.0) ((tputAtTargetDurSec / tputActiveDurSec) * 100.0).toFloat() else null,
            tputOutagesGt2s = tputOutagesGt2s,
            tputSamplesCount = tputSamples
        )
    }

    private fun buildRsrpHistogram(values: List<Int>): List<HistogramBin> {
        if (values.isEmpty()) return emptyList()
        val buckets = linkedMapOf(
            "< -120" to 0,
            "-120..-115" to 0,
            "-115..-110" to 0,
            "-110..-105" to 0,
            "-105..-100" to 0,
            "-100..-95" to 0,
            "-95..-90" to 0,
            "-90..-85" to 0,
            "-85..-80" to 0,
            "> -80" to 0
        )
        for (v in values) {
            val k = when {
                v < -120 -> "< -120"
                v < -115 -> "-120..-115"
                v < -110 -> "-115..-110"
                v < -105 -> "-110..-105"
                v < -100 -> "-105..-100"
                v < -95 -> "-100..-95"
                v < -90 -> "-95..-90"
                v < -85 -> "-90..-85"
                v < -80 -> "-85..-80"
                else -> "> -80"
            }
            buckets[k] = (buckets[k] ?: 0) + 1
        }
        val n = values.size.toFloat()
        return buckets.entries.map { HistogramBin(it.key, it.value, (it.value / n) * 100f) }
    }

    private fun buildSinrHistogram(values: List<Float>): List<HistogramBin> {
        if (values.isEmpty()) return emptyList()
        val buckets = linkedMapOf(
            "< -5" to 0,
            "-5..0" to 0,
            "0..5" to 0,
            "5..10" to 0,
            "10..15" to 0,
            "15..20" to 0,
            "> 20" to 0
        )
        for (v in values) {
            val k = when {
                v < -5f -> "< -5"
                v < 0f -> "-5..0"
                v < 5f -> "0..5"
                v < 10f -> "5..10"
                v < 15f -> "10..15"
                v < 20f -> "15..20"
                else -> "> 20"
            }
            buckets[k] = (buckets[k] ?: 0) + 1
        }
        val n = values.size.toFloat()
        return buckets.entries.map { HistogramBin(it.key, it.value, (it.value / n) * 100f) }
    }

    // =========================================================================
    // F13: Automatic TA Calibration
    // =========================================================================

    private const val TA_CAL_PREFS = "signal_logger_ta_cal"
    private const val TA_CAL_KEY = "samples_v1"
    private const val MAX_CAL_SAMPLES = 300

    data class TaCalSample(val cellKey: String, val ratio: Double)

    fun recordTaCalibrationSampleIfEligible(
        context: Context,
        sim: SimCellInfo,
        gnssHasFix: Boolean,
        gnssHAccM: Float
    ) {
        if (!sim.isServing || !gnssHasFix || gnssHAccM <= 0f || gnssHAccM >= 10f) return
        val ta = sim.timingAdvance ?: return
        if (ta <= 0) return
        val match = sim.btsMatch ?: return
        if (!BtsGeoUtils.isExactMastCoordSource(match.coordSource)) return
        val distM = match.distanceMeters ?: return
        if (distM < 50.0) return
        val ratio = distM / (ta * 78.12)
        if (!ratio.isFinite() || ratio !in 0.3..4.0) return

        val cellKey = "${sim.plmn}|${sim.ci}"
        val sp = context.getSharedPreferences(TA_CAL_PREFS, Context.MODE_PRIVATE)
        val existing = parseCalSamples(sp.getString(TA_CAL_KEY, "").orEmpty()).toMutableList()
        existing.add(TaCalSample(cellKey, ratio))
        if (existing.size > MAX_CAL_SAMPLES) {
            existing.subList(0, existing.size - MAX_CAL_SAMPLES).clear()
        }
        sp.edit().putString(TA_CAL_KEY, serializeCalSamples(existing)).apply()
    }

    fun getTaCalibrationStats(context: Context): TaCalibrationStats {
        val sp = context.getSharedPreferences(TA_CAL_PREFS, Context.MODE_PRIVATE)
        val samples = parseCalSamples(sp.getString(TA_CAL_KEY, "").orEmpty())
        return computeTaCalibrationStats(samples)
    }

    fun clearTaCalibrationStats(context: Context) {
        context.getSharedPreferences(TA_CAL_PREFS, Context.MODE_PRIVATE).edit().remove(TA_CAL_KEY).apply()
    }

    fun computeTaCalibrationStats(samples: List<TaCalSample>): TaCalibrationStats {
        if (samples.isEmpty()) return TaCalibrationStats()
        val distinctCells = samples.map { it.cellKey }.toSet().size
        val sorted = samples.map { it.ratio }.sorted()
        val n = sorted.size
        val median = if (n % 2 == 1) sorted[n / 2] else (sorted[n / 2 - 1] + sorted[n / 2]) * 0.5
        val p05 = sorted[(floor(0.05 * (n - 1)).toInt()).coerceIn(0, n - 1)]
        val p95 = sorted[(floor(0.95 * (n - 1)).toInt()).coerceIn(0, n - 1)]
        val suggest2 = n >= 20 && distinctCells >= 3 && median in 1.7..2.3
        return TaCalibrationStats(
            sampleCount = n,
            distinctCellCount = distinctCells,
            medianRatio = median,
            p05Ratio = p05,
            p95Ratio = p95,
            suggestMode2 = suggest2
        )
    }

    private fun parseCalSamples(raw: String): List<TaCalSample> {
        if (raw.isBlank()) return emptyList()
        return raw.split(";").mapNotNull { entry ->
            val idx = entry.lastIndexOf('=')
            if (idx <= 0) return@mapNotNull null
            val k = entry.substring(0, idx)
            val r = entry.substring(idx + 1).toDoubleOrNull() ?: return@mapNotNull null
            TaCalSample(k, r)
        }
    }

    private fun serializeCalSamples(samples: List<TaCalSample>): String =
        samples.joinToString(";") { "${it.cellKey.replace(";", "_")}=${String.format(Locale.US, "%.4f", it.ratio)}" }
}
