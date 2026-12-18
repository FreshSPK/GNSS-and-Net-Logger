package com.example.ui.tabs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.bts.BtsGeoUtils
import com.example.data.db.LogSession
import com.example.data.db.TelemetryRecord
import com.example.model.ChartPoint
import com.example.ui.components.DualRealtimeSparklineChart
import com.example.ui.components.RealtimeSparklineChart
import com.example.ui.components.SessionReplayPlayerBar
import com.example.ui.components.SessionReplayState
import com.example.ui.theme.*
import java.util.Locale
import kotlin.math.roundToInt

private data class ChartSeriesBundle(
    val timestamps: List<Long>,
    val rsrpSim1: List<Float?>,
    val rsrpSim2: List<Float?>,
    val sinrSim1: List<Float?>,
    val sinrSim2: List<Float?>,
    val speed: List<Float>,
    val satsUsed: List<Float>,
    val satsInView: List<Float>,
    val pdop: List<Float?>,
    val agc: List<Float>,
    val ping: List<Float?>,
    val accel: List<Float>,
    val gyro: List<Float>,
    val compass: List<Float>,
    val batteryTemp: List<Float?>
)

private enum class CompareSubMode { SIM1_VS_SIM2, SESSIONS }
private enum class CompareXAxis { TIME, DISTANCE }

private data class ResampledComparison(
    val bins: Int,
    val rsrpA: List<Float?>,
    val rsrpB: List<Float?>,
    val deltaRsrp: List<Float?>,
    val satsA: List<Float?>,
    val satsB: List<Float?>,
    val xStartLabel: String,
    val xEndLabel: String
)

private fun downsampleRecordsToChartPoints(records: List<TelemetryRecord>, maxPts: Int = 240): List<ChartPoint> {
    if (records.isEmpty()) return emptyList()
    val step = (records.size / maxPts).coerceAtLeast(1)
    return records.filterIndexed { idx, _ -> idx % step == 0 || idx == records.lastIndex }
        .map { r ->
            ChartPoint(
                timestampMs = r.timestampMs,
                rsrp = r.sim1Rsrp?.toFloat(),
                rsrpSim2 = r.sim2Rsrp?.toFloat(),
                sinrSim1 = r.sim1Sinr,
                sinrSim2 = r.sim2Sinr,
                speedKmh = r.speedKmh,
                satCount = r.satellitesUsedInFix,
                satInViewCount = r.satellitesInView,
                pdop = if (r.satellitesUsedInFix >= 4 && r.pdop > 0f && r.pdop < 9.0f) r.pdop else null,
                agcScore = r.agcInterferenceScore,
                pingMs = r.pingRttMs?.toFloat(),
                accelMagnitude = 9.81f,
                gyroZ = 0f,
                compassAzimuth = r.bearingDeg,
                batteryTempC = r.batteryTempC,
                sim1Operator = r.sim1Operator.ifBlank { "SIM 1" },
                sim2Operator = r.sim2Operator.ifBlank { "SIM 2" }
            )
        }
}

private fun cumulativeDistancesMeters(records: List<TelemetryRecord>): List<Double> {
    if (records.isEmpty()) return emptyList()
    val out = ArrayList<Double>(records.size)
    var acc = 0.0
    var prevLat: Double? = null
    var prevLon: Double? = null
    for (r in records) {
        if (r.latitude != 0.0 || r.longitude != 0.0) {
            if (prevLat != null && prevLon != null) {
                val d = BtsGeoUtils.haversineDistanceMeters(prevLat, prevLon, r.latitude, r.longitude)
                if (d.isFinite() && d in 0.0..5_000.0) acc += d
            }
            prevLat = r.latitude
            prevLon = r.longitude
        }
        out.add(acc)
    }
    return out
}

private fun resamplePair(
    recA: List<TelemetryRecord>,
    recB: List<TelemetryRecord>,
    axis: CompareXAxis,
    bins: Int = 80
): ResampledComparison {
    fun progressAndValues(recs: List<TelemetryRecord>): Triple<List<Double>, List<Float?>, List<Float?>> {
        if (recs.isEmpty()) return Triple(emptyList(), emptyList(), emptyList())
        val xs = if (axis == CompareXAxis.TIME) {
            val t0 = recs.first().timestampMs
            val span = (recs.last().timestampMs - t0).coerceAtLeast(1L).toDouble()
            recs.map { (it.timestampMs - t0) / span }
        } else {
            val d = cumulativeDistancesMeters(recs)
            val maxD = (d.lastOrNull() ?: 1.0).coerceAtLeast(1.0)
            d.map { it / maxD }
        }
        return Triple(xs, recs.map { it.sim1Rsrp?.toFloat() }, recs.map { it.satellitesUsedInFix.toFloat() })
    }

    fun sampleAt(xs: List<Double>, vals: List<Float?>, targetFrac: Double): Float? {
        if (xs.isEmpty()) return null
        var bestIdx = 0
        var bestDiff = kotlin.math.abs(xs[0] - targetFrac)
        for (i in 1 until xs.size) {
            val diff = kotlin.math.abs(xs[i] - targetFrac)
            if (diff < bestDiff) {
                bestDiff = diff
                bestIdx = i
            }
        }
        return vals.getOrNull(bestIdx)
    }

    val (xsA, rA, sA) = progressAndValues(recA)
    val (xsB, rB, sB) = progressAndValues(recB)
    val outRsrpA = ArrayList<Float?>(bins)
    val outRsrpB = ArrayList<Float?>(bins)
    val outDelta = ArrayList<Float?>(bins)
    val outSatsA = ArrayList<Float?>(bins)
    val outSatsB = ArrayList<Float?>(bins)

    for (b in 0 until bins) {
        val f = if (bins > 1) b.toDouble() / (bins - 1) else 0.0
        val va = sampleAt(xsA, rA, f)
        val vb = sampleAt(xsB, rB, f)
        outRsrpA.add(va)
        outRsrpB.add(vb)
        outDelta.add(if (va != null && vb != null) va - vb else null)
        outSatsA.add(sampleAt(xsA, sA, f))
        outSatsB.add(sampleAt(xsB, sB, f))
    }

    val endLbl = if (axis == CompareXAxis.TIME) {
        val maxSec = maxOf(
            recA.let { if (it.size >= 2) (it.last().timestampMs - it.first().timestampMs) / 1000L else 0L },
            recB.let { if (it.size >= 2) (it.last().timestampMs - it.first().timestampMs) / 1000L else 0L }
        )
        "${maxSec}s (100%)"
    } else {
        val maxKm = maxOf(
            cumulativeDistancesMeters(recA).lastOrNull() ?: 0.0,
            cumulativeDistancesMeters(recB).lastOrNull() ?: 0.0
        ) / 1000.0
        String.format(Locale.US, "%.2f km", maxKm)
    }

    return ResampledComparison(
        bins = bins,
        rsrpA = outRsrpA,
        rsrpB = outRsrpB,
        deltaRsrp = outDelta,
        satsA = outSatsA,
        satsB = outSatsB,
        xStartLabel = if (axis == CompareXAxis.TIME) "0s" else "0.00 km",
        xEndLabel = endLbl
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChartsTab(
    chartPoints: List<ChartPoint>,
    historicalSessionTitle: String? = null,
    historicalRecords: List<TelemetryRecord>? = null,
    onClearHistorical: () -> Unit = {},
    lang: String,
    sessions: List<LogSession> = emptyList(),
    loadRecords: suspend (Long) -> List<TelemetryRecord> = { emptyList() },
    replayState: SessionReplayState? = null,
    onToggleReplayPlay: () -> Unit = {},
    onSeekReplay: (Int) -> Unit = {},
    onCycleReplaySpeed: () -> Unit = {},
    onCloseReplay: () -> Unit = {}
) {
    val isCs = lang != "EN"

    BackHandler(enabled = historicalRecords != null) {
        onClearHistorical()
    }

    var compareEnabled by remember { mutableStateOf(false) }
    var compareSubMode by remember { mutableStateOf(CompareSubMode.SIM1_VS_SIM2) }
    var compareXAxis by remember { mutableStateOf(CompareXAxis.TIME) }
    var sessionA by remember(sessions) { mutableStateOf(sessions.firstOrNull()) }
    var sessionB by remember(sessions) { mutableStateOf(sessions.getOrNull(1) ?: sessions.firstOrNull()) }
    var recordsA by remember { mutableStateOf<List<TelemetryRecord>>(emptyList()) }
    var recordsB by remember { mutableStateOf<List<TelemetryRecord>>(emptyList()) }
    var menuAExpanded by remember { mutableStateOf(false) }
    var menuBExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(compareEnabled, compareSubMode, sessionA?.id, sessionB?.id) {
        if (compareEnabled && compareSubMode == CompareSubMode.SESSIONS) {
            recordsA = sessionA?.let { runCatching { loadRecords(it.id) }.getOrDefault(emptyList()) } ?: emptyList()
            recordsB = sessionB?.let { runCatching { loadRecords(it.id) }.getOrDefault(emptyList()) } ?: emptyList()
        }
    }

    val activeSourceRecords = remember(historicalRecords, replayState?.records) {
        when {
            historicalRecords != null -> historicalRecords
            replayState != null && replayState.records.isNotEmpty() -> replayState.records
            else -> null
        }
    }

    // Convert historical / replay records if active; otherwise use live ring buffer
    val effectivePoints = remember(chartPoints, activeSourceRecords) {
        if (activeSourceRecords != null) {
            downsampleRecordsToChartPoints(activeSourceRecords)
        } else {
            chartPoints
        }
    }

    // F10: Synced cursor index mapped into effectivePoints
    val replayCursorIdx = remember(replayState?.currentIndex, replayState?.records?.size, effectivePoints.size) {
        val rs = replayState
        if (rs == null || rs.records.isEmpty() || effectivePoints.size < 2) {
            null
        } else {
            val frac = rs.currentIndex.toDouble() / rs.records.lastIndex.coerceAtLeast(1)
            (frac * effectivePoints.lastIndex).roundToInt().coerceIn(0, effectivePoints.lastIndex)
        }
    }

    val series = remember(effectivePoints) {
        ChartSeriesBundle(
            timestamps = effectivePoints.map { it.timestampMs },
            rsrpSim1 = effectivePoints.map { it.rsrp },
            rsrpSim2 = effectivePoints.map { it.rsrpSim2 },
            sinrSim1 = effectivePoints.map { it.sinrSim1 },
            sinrSim2 = effectivePoints.map { it.sinrSim2 },
            speed = effectivePoints.map { it.speedKmh },
            satsUsed = effectivePoints.map { it.satCount.toFloat() },
            satsInView = effectivePoints.map { it.satInViewCount.toFloat() },
            pdop = effectivePoints.map { it.pdop },
            agc = effectivePoints.map { it.agcScore },
            ping = effectivePoints.map { it.pingMs },
            accel = effectivePoints.map { it.accelMagnitude },
            gyro = effectivePoints.map { it.gyroZ },
            compass = effectivePoints.map { it.compassAzimuth },
            batteryTemp = effectivePoints.map { it.batteryTempC }
        )
    }

    val deltaSim1MinusSim2 = remember(series.rsrpSim1, series.rsrpSim2) {
        series.rsrpSim1.indices.map { idx ->
            val a = series.rsrpSim1.getOrNull(idx)
            val b = series.rsrpSim2.getOrNull(idx)
            if (a != null && b != null) a - b else null
        }
    }

    val activeSourceDistancesKm = remember(activeSourceRecords) {
        activeSourceRecords?.let {
            (cumulativeDistancesMeters(it).lastOrNull() ?: 0.0) / 1000.0
        }
    }

    val timestamps = series.timestamps
    val rsrpSim1Values = series.rsrpSim1
    val rsrpSim2Values = series.rsrpSim2
    val sinrSim1Values = series.sinrSim1
    val sinrSim2Values = series.sinrSim2
    val speedValues = series.speed
    val satValues = series.satsUsed
    val satInViewValues = series.satsInView
    val pdopValues = series.pdop
    val agcValues = series.agc
    val pingValues = series.ping
    val accelValues = series.accel
    val gyroValues = series.gyro
    val compassValues = series.compass
    val batteryTempValues = series.batteryTemp

    val lastPoint = effectivePoints.lastOrNull()
    val lastRsrp1 = lastPoint?.rsrp?.let { String.format(Locale.US, "%.0f", it) } ?: "—"
    val lastRsrp2 = lastPoint?.rsrpSim2?.let { String.format(Locale.US, "%.0f", it) } ?: "—"
    val lastSinr1 = lastPoint?.sinrSim1?.let { String.format(Locale.US, "%.0f", it) } ?: "—"
    val lastSinr2 = lastPoint?.sinrSim2?.let { String.format(Locale.US, "%.0f", it) } ?: "—"
    val sim1Label = lastPoint?.sim1Operator?.takeIf { it.isNotBlank() } ?: "SIM 1"
    val sim2Label = lastPoint?.sim2Operator?.takeIf { it.isNotBlank() } ?: "SIM 2"

    val lastSpeed = lastPoint?.let { String.format(Locale.US, "%.1f", it.speedKmh) } ?: "0.0"
    val lastSats = lastPoint?.satCount?.toString() ?: "0"
    val lastSatsInView = lastPoint?.satInViewCount?.toString() ?: "0"
    val lastPdop = lastPoint?.pdop?.let { String.format(Locale.US, "%.2f", it) } ?: "—"
    val lastAgc = lastPoint?.let { String.format(Locale.US, "%.1f", it.agcScore) } ?: "0.0"
    val lastPing = lastPoint?.pingMs?.let { String.format(Locale.US, "%.0f", it) } ?: "—"
    val lastAccel = lastPoint?.let { String.format(Locale.US, "%.2f", it.accelMagnitude) } ?: "—"
    val lastGyro = lastPoint?.let { String.format(Locale.US, "%.2f", it.gyroZ) } ?: "—"
    val lastCompass = lastPoint?.let { String.format(Locale.US, "%.0f", it.compassAzimuth) } ?: "—"
    val lastTemp = lastPoint?.batteryTempC?.let { String.format(Locale.US, "%.1f", it) } ?: "—"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        if (replayState != null && replayState.records.isNotEmpty()) {
            SessionReplayPlayerBar(
                state = replayState,
                isCs = isCs,
                onTogglePlay = onToggleReplayPlay,
                onSeek = onSeekReplay,
                onCycleSpeed = onCycleReplaySpeed,
                onClose = onCloseReplay
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (historicalRecords != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = CyanSecondary)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isCs) "Analýza relace: ${historicalSessionTitle ?: ""}" else "Session Charts: ${historicalSessionTitle ?: ""}",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = if (isCs) "Přejetím prstem po grafu odečtete hodnoty" else "Touch & drag any chart to inspect sample values",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp)
                        )
                    }
                    IconButton(onClick = onClearHistorical, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Zpět na živé grafy", tint = Color.White)
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        } else {
            Text(
                text = if (isCs) "Časové průběhy v reálném čase" else "Real-time Telemetry Waveforms",
                style = MaterialTheme.typography.titleMedium,
                color = CyanTertiary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (isCs) "Přejetím prstem po ose grafu odečtete hodnotu v čase" else "Touch & drag horizontally on any chart to inspect values",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondaryDark
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        // F9: Compare Mode Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSlate800),
            border = BorderStroke(1.dp, if (compareEnabled) CyanPrimary.copy(alpha = 0.6f) else DarkSlate700)
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(imageVector = Icons.Default.CompareArrows, contentDescription = null, tint = CyanTertiary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isCs) "Porovnání & Δ (Compare)" else "Compare Mode & Δ Overlay",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = CyanTertiary
                        )
                    }
                    Switch(
                        checked = compareEnabled,
                        onCheckedChange = { compareEnabled = it },
                        modifier = Modifier.testTag("charts_compare_toggle")
                    )
                }

                if (compareEnabled) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = compareSubMode == CompareSubMode.SIM1_VS_SIM2,
                            onClick = { compareSubMode = CompareSubMode.SIM1_VS_SIM2 },
                            modifier = Modifier.testTag("compare_mode_sim_chip"),
                            label = { Text("SIM 1 vs SIM 2", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = compareSubMode == CompareSubMode.SESSIONS,
                            onClick = { compareSubMode = CompareSubMode.SESSIONS },
                            enabled = sessions.isNotEmpty(),
                            modifier = Modifier.testTag("compare_mode_sessions_chip"),
                            label = { Text(if (isCs) "2 relace (A vs B)" else "2 Sessions (A vs B)", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = compareXAxis == CompareXAxis.DISTANCE,
                            onClick = {
                                compareXAxis = if (compareXAxis == CompareXAxis.TIME) CompareXAxis.DISTANCE else CompareXAxis.TIME
                            },
                            modifier = Modifier.testTag("compare_xaxis_chip"),
                            label = {
                                Text(
                                    text = if (compareXAxis == CompareXAxis.DISTANCE) {
                                        if (isCs) "Osa X: Vzdálenost (km)" else "X-Axis: Distance (km)"
                                    } else {
                                        if (isCs) "Osa X: Čas" else "X-Axis: Time"
                                    },
                                    fontSize = 11.sp
                                )
                            }
                        )
                    }

                    if (compareSubMode == CompareSubMode.SESSIONS && sessions.isNotEmpty()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedButton(
                                    onClick = { menuAExpanded = true },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("compare_session_a_button")
                                ) {
                                    Text(
                                        text = "A: ${sessionA?.title ?: "—"}",
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                DropdownMenu(expanded = menuAExpanded, onDismissRequest = { menuAExpanded = false }) {
                                    sessions.forEach { s ->
                                        DropdownMenuItem(
                                            text = { Text("${s.title} (${s.pointCount} b.)") },
                                            onClick = {
                                                sessionA = s
                                                menuAExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedButton(
                                    onClick = { menuBExpanded = true },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("compare_session_b_button")
                                ) {
                                    Text(
                                        text = "B: ${sessionB?.title ?: "—"}",
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                DropdownMenu(expanded = menuBExpanded, onDismissRequest = { menuBExpanded = false }) {
                                    sessions.forEach { s ->
                                        DropdownMenuItem(
                                            text = { Text("${s.title} (${s.pointCount} b.)") },
                                            onClick = {
                                                sessionB = s
                                                menuBExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (compareEnabled && compareSubMode == CompareSubMode.SESSIONS) {
            val comp = remember(recordsA, recordsB, compareXAxis) {
                resamplePair(recordsA, recordsB, compareXAxis)
            }
            val lastA = comp.rsrpA.lastOrNull { it != null }?.let { String.format(Locale.US, "%.0f", it) } ?: "—"
            val lastB = comp.rsrpB.lastOrNull { it != null }?.let { String.format(Locale.US, "%.0f", it) } ?: "—"
            val avgDelta = comp.deltaRsrp.filterNotNull().takeIf { it.isNotEmpty() }?.average()
                ?.let { String.format(Locale.US, "%+.1f", it) } ?: "—"

            DualRealtimeSparklineChart(
                title = if (isCs) "Porovnání RSRP: Relace A vs B" else "RSRP Overlay: Session A vs B",
                label1 = "A: ${sessionA?.title ?: "A"}",
                currentValue1 = lastA,
                values1 = comp.rsrpA,
                color1 = CyanTertiary,
                label2 = "B: ${sessionB?.title ?: "B"}",
                currentValue2 = lastB,
                values2 = comp.rsrpB,
                color2 = AmberWarning,
                unit = "dBm",
                minY = -125f,
                maxY = -65f,
                xStartLabel = comp.xStartLabel,
                xEndLabel = comp.xEndLabel
            )
            Spacer(modifier = Modifier.height(12.dp))
            RealtimeSparklineChart(
                title = if (isCs) "Rozdíl Δ RSRP (A − B) [průměr $avgDelta dB]" else "Delta RSRP (A − B) [avg $avgDelta dB]",
                currentValue = comp.deltaRsrp.lastOrNull { it != null }?.let { String.format(Locale.US, "%+.1f", it) } ?: "—",
                unit = "dB",
                values = comp.deltaRsrp,
                lineColor = Purple5G,
                minY = -25f,
                maxY = 25f,
                xStartLabel = comp.xStartLabel,
                xEndLabel = comp.xEndLabel
            )
            Spacer(modifier = Modifier.height(12.dp))
            DualRealtimeSparklineChart(
                title = if (isCs) "Použité satelity GNSS: A vs B" else "Satellites Used: Session A vs B",
                label1 = "A",
                currentValue1 = comp.satsA.lastOrNull { it != null }?.roundToInt()?.toString() ?: "0",
                values1 = comp.satsA,
                color1 = EmeraldSignal,
                label2 = "B",
                currentValue2 = comp.satsB.lastOrNull { it != null }?.roundToInt()?.toString() ?: "0",
                values2 = comp.satsB,
                color2 = BlueSatellite,
                unit = if (isCs) "sat." else "sats",
                minY = 0f,
                maxY = 45f,
                xStartLabel = comp.xStartLabel,
                xEndLabel = comp.xEndLabel
            )
            Spacer(modifier = Modifier.height(14.dp))
        } else {
            val customXStart = if (compareEnabled && compareXAxis == CompareXAxis.DISTANCE && activeSourceDistancesKm != null) "0.00 km" else null
            val customXEnd = if (compareEnabled && compareXAxis == CompareXAxis.DISTANCE && activeSourceDistancesKm != null) {
                String.format(Locale.US, "%.2f km", activeSourceDistancesKm)
            } else null

            // 1. Serving RSRP Chart (SIM 1 vs SIM 2)
            DualRealtimeSparklineChart(
                title = if (isCs) "RSRP signál v čase (SIM 1 vs SIM 2)" else "RSRP Signal over Time (SIM 1 vs SIM 2)",
                label1 = "S1: $sim1Label",
                currentValue1 = lastRsrp1,
                values1 = rsrpSim1Values,
                color1 = CyanTertiary,
                label2 = "S2: $sim2Label",
                currentValue2 = lastRsrp2,
                values2 = rsrpSim2Values,
                color2 = AmberWarning,
                timestampsMs = timestamps,
                unit = "dBm",
                minY = -125f,
                maxY = -65f,
                externalCursorIndex = replayCursorIdx,
                xStartLabel = customXStart,
                xEndLabel = customXEnd
            )

            if (compareEnabled && compareSubMode == CompareSubMode.SIM1_VS_SIM2) {
                Spacer(modifier = Modifier.height(14.dp))
                val avgSimDelta = deltaSim1MinusSim2.filterNotNull().takeIf { it.isNotEmpty() }?.average()
                    ?.let { String.format(Locale.US, "%+.1f", it) } ?: "—"
                RealtimeSparklineChart(
                    title = if (isCs) "Rozdíl Δ RSRP (SIM 1 − SIM 2) [prům. $avgSimDelta dB]" else "Delta RSRP (SIM 1 − SIM 2) [avg $avgSimDelta dB]",
                    currentValue = deltaSim1MinusSim2.lastOrNull { it != null }?.let { String.format(Locale.US, "%+.1f", it) } ?: "—",
                    unit = "dB",
                    values = deltaSim1MinusSim2,
                    timestampsMs = timestamps,
                    lineColor = Purple5G,
                    minY = -25f,
                    maxY = 25f,
                    externalCursorIndex = replayCursorIdx,
                    xStartLabel = customXStart,
                    xEndLabel = customXEnd
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2. Serving SINR Chart (SIM 1 vs SIM 2)
            DualRealtimeSparklineChart(
                title = if (isCs) "SINR odstup od šumu (SIM 1 vs SIM 2)" else "SINR Quality over Time (SIM 1 vs SIM 2)",
                label1 = "S1",
                currentValue1 = lastSinr1,
                values1 = sinrSim1Values,
                color1 = EmeraldSignal,
                label2 = "S2",
                currentValue2 = lastSinr2,
                values2 = sinrSim2Values,
                color2 = Purple5G,
                timestampsMs = timestamps,
                unit = "dB",
                minY = -10f,
                maxY = 30f,
                externalCursorIndex = replayCursorIdx,
                xStartLabel = customXStart,
                xEndLabel = customXEnd
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 3. Speed Chart (adaptive maxY expands seamlessly above 120 km/h on highways)
            RealtimeSparklineChart(
                title = if (isCs) "Rychlost pohybu vozidla / chodce" else "Movement Speed (Vehicle / Walk)",
                currentValue = lastSpeed,
                unit = "km/h",
                values = speedValues,
                timestampsMs = timestamps,
                lineColor = EmeraldSignal,
                minY = 0f,
                maxY = 80f,
                externalCursorIndex = replayCursorIdx,
                xStartLabel = customXStart,
                xEndLabel = customXEnd
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 4. Satellite Used vs Visible Count Chart
            DualRealtimeSparklineChart(
                title = if (isCs) "Počet satelitů (použité vs. viditelné)" else "Satellites (Used in Fix vs. Visible)",
                label1 = if (isCs) "Ve fixu" else "Used",
                currentValue1 = lastSats,
                values1 = satValues,
                color1 = EmeraldSignal,
                label2 = if (isCs) "Viditelné" else "Visible",
                currentValue2 = lastSatsInView,
                values2 = satInViewValues,
                color2 = BlueSatellite,
                timestampsMs = timestamps,
                unit = if (isCs) "sat." else "sats",
                minY = 0f,
                maxY = 60f,
                externalCursorIndex = replayCursorIdx,
                xStartLabel = customXStart,
                xEndLabel = customXEnd
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 5. PDOP Geometry Chart
            RealtimeSparklineChart(
                title = if (isCs) "3D geometrie PDOP v čase (< 0.7 nejlepší, > 3.5 nejhorší)" else "PDOP 3D Constellation Geometry (< 0.7 best, > 3.5 worst)",
                currentValue = lastPdop,
                unit = "PDOP",
                values = pdopValues,
                timestampsMs = timestamps,
                lineColor = CyanTertiary,
                minY = 0f,
                maxY = 4f,
                externalCursorIndex = replayCursorIdx,
                xStartLabel = customXStart,
                xEndLabel = customXEnd
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 6. AGC Interference Chart
            RealtimeSparklineChart(
                title = if (isCs) "AGC Interferenční index (Rušení GNSS)" else "AGC Interference Index (GNSS Jamming)",
                currentValue = lastAgc,
                unit = "%",
                values = agcValues,
                timestampsMs = timestamps,
                lineColor = Color(0xFFF43F5E),
                minY = 0f,
                maxY = 100f,
                externalCursorIndex = replayCursorIdx,
                xStartLabel = customXStart,
                xEndLabel = customXEnd
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 7. Ping Latency Chart
            RealtimeSparklineChart(
                title = if (isCs) "Latence pingu (8.8.8.8)" else "Ping RTT Latency (8.8.8.8)",
                currentValue = lastPing,
                unit = "ms",
                values = pingValues,
                timestampsMs = timestamps,
                lineColor = AmberWarning,
                minY = 0f,
                maxY = 150f,
                externalCursorIndex = replayCursorIdx,
                xStartLabel = customXStart,
                xEndLabel = customXEnd
            )

            if (activeSourceRecords == null) {
                Spacer(modifier = Modifier.height(14.dp))

                RealtimeSparklineChart(
                    title = if (isCs) "Akcelerometr: Výsledné přetížení / otřesy" else "Accelerometer: Resultant G-Force / Jolt",
                    currentValue = lastAccel,
                    unit = "m/s²",
                    values = accelValues,
                    timestampsMs = timestamps,
                    lineColor = Color(0xFFA855F7),
                    minY = 5f,
                    maxY = 18f,
                    externalCursorIndex = replayCursorIdx
                )

                Spacer(modifier = Modifier.height(14.dp))

                RealtimeSparklineChart(
                    title = if (isCs) "Gyroskop: Úhlová rychlost zatáčení (Z-osa)" else "Gyroscope: Yaw Angular Velocity (Z-axis)",
                    currentValue = lastGyro,
                    unit = "rad/s",
                    values = gyroValues,
                    timestampsMs = timestamps,
                    lineColor = Color(0xFFEC4899),
                    minY = -1.5f,
                    maxY = 1.5f,
                    externalCursorIndex = replayCursorIdx
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            RealtimeSparklineChart(
                title = if (isCs) "Azimut natočení / kurzu" else "Compass / Course Azimuth",
                currentValue = lastCompass,
                unit = "°",
                values = compassValues,
                timestampsMs = timestamps,
                lineColor = Color(0xFFF97316),
                minY = 0f,
                maxY = 360f,
                externalCursorIndex = replayCursorIdx,
                xStartLabel = customXStart,
                xEndLabel = customXEnd
            )

            Spacer(modifier = Modifier.height(14.dp))

            RealtimeSparklineChart(
                title = if (isCs) "Teplota baterie telefonu (Termální monitoring)" else "Battery Temperature (Thermal Monitoring)",
                currentValue = lastTemp,
                unit = "°C",
                values = batteryTempValues,
                timestampsMs = timestamps,
                lineColor = Color(0xFFE11D48),
                minY = 20f,
                maxY = 48f,
                externalCursorIndex = replayCursorIdx,
                xStartLabel = customXStart,
                xEndLabel = customXEnd
            )

            // T6: Throughput time series (vs target) and Flow × SINR scatter
            val tputDlSeries = if (activeSourceRecords != null) {
                activeSourceRecords.map { it.tputDlKbps ?: it.tputUlKbps }
            } else {
                effectivePoints.map { it.tputDlKbps ?: it.tputUlKbps }
            }
            val tputTgtLast = if (activeSourceRecords != null) {
                activeSourceRecords.lastOrNull { it.tputTargetKbps != null }?.tputTargetKbps
            } else {
                effectivePoints.lastOrNull { it.tputTargetKbps != null }?.tputTargetKbps?.toInt()
            }
            if (tputDlSeries.any { it != null }) {
                Spacer(modifier = Modifier.height(14.dp))
                val lastFlow = tputDlSeries.lastOrNull { it != null }?.let { String.format(Locale.US, "%.0f", it) } ?: "—"
                val maxFlow = maxOf(
                    (tputDlSeries.filterNotNull().maxOrNull() ?: 1000f) * 1.15f,
                    (tputTgtLast?.toFloat() ?: 1000f) * 1.25f
                )
                RealtimeSparklineChart(
                    title = if (isCs) "Datový tok vs cíl (${tputTgtLast ?: "—"} kb/s)" else "Throughput vs Target (${tputTgtLast ?: "—"} kbps)",
                    currentValue = lastFlow,
                    unit = "kb/s",
                    values = tputDlSeries,
                    timestampsMs = timestamps,
                    lineColor = EmeraldSignal,
                    minY = 0f,
                    maxY = maxFlow,
                    externalCursorIndex = replayCursorIdx,
                    xStartLabel = customXStart,
                    xEndLabel = customXEnd
                )

                val scatterPairs = if (activeSourceRecords != null) {
                    activeSourceRecords.mapNotNull { r ->
                        val f = r.tputDlKbps ?: r.tputUlKbps
                        val s = r.sim1Sinr
                        if (f != null && s != null && f.isFinite() && s.isFinite()) s to f else null
                    }
                } else {
                    effectivePoints.mapNotNull { p ->
                        val f = p.tputDlKbps ?: p.tputUlKbps
                        val s = p.sinrSim1
                        if (f != null && s != null && f.isFinite() && s.isFinite()) s to f else null
                    }
                }
                if (scatterPairs.size >= 2) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = DarkSlate800)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = if (isCs) "Korelace: Datový tok × SINR (dB)" else "Scatter: Throughput × SINR (dB)",
                                style = MaterialTheme.typography.titleSmall,
                                color = CyanTertiary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            androidx.compose.foundation.Canvas(
                                modifier = Modifier.fillMaxWidth().height(120.dp)
                            ) {
                                val minX = -5f
                                val maxX = 30f
                                val maxY = maxFlow.coerceAtLeast(100f)
                                scatterPairs.forEach { (sinr, flow) ->
                                    val px = ((sinr - minX) / (maxX - minX)).coerceIn(0f, 1f) * size.width
                                    val py = size.height - (flow / maxY).coerceIn(0f, 1f) * size.height
                                    drawCircle(
                                        color = EmeraldSignal.copy(alpha = 0.8f),
                                        radius = 4.dp.toPx(),
                                        center = androidx.compose.ui.geometry.Offset(px, py)
                                    )
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("-5 dB", style = MaterialTheme.typography.bodySmall, color = TextSecondaryDark)
                                Text("SINR", style = MaterialTheme.typography.bodySmall, color = TextSecondaryDark)
                                Text("+30 dB", style = MaterialTheme.typography.bodySmall, color = TextSecondaryDark)
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_vut_logo),
                contentDescription = "VUT Logo",
                modifier = Modifier.height(28.dp).width(90.dp)
            )
        }
    }
}
