package com.example.ui.tabs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Point
import android.graphics.drawable.BitmapDrawable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsNotFixed
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.analytics.SessionAnalytics
import com.example.bts.BtsGeoUtils
import com.example.data.db.BtsTowerEntity
import com.example.data.db.CoverageGridEntity
import com.example.data.db.TelemetryRecord
import com.example.map.OfflineMapManager
import com.example.model.CellularState
import com.example.model.GnssState
import com.example.model.MapTrailPoint
import com.example.model.SecurityIncident
import com.example.model.WaypointType
import com.example.ui.components.SessionReplayPlayerBar
import com.example.ui.components.SessionReplayState
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import org.osmdroid.events.DelayedMapListener
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.modules.OfflineTileProvider
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.tileprovider.util.SimpleRegisterReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.FolderOverlay
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

enum class MapVisualizationMode {
    RSRP_SIGNAL,
    DELTA_S1_S2,
    COVERAGE,
    SPEED,
    SATELLITES,
    PDOP,
    ACCURACY,
    THROUGHPUT,
    BTS_ONLY
}

private data class SelectedBtsSite(
    val plmn: String,
    val operatorName: String,
    val locationName: String,
    val enodebId: Long,
    val primaryCellId: Long,
    val primaryBand: String,
    val primaryPci: Int,
    val primaryTac: Int,
    val latitude: Double,
    val longitude: Double,
    val coordSource: String,
    val districtCode: String,
    val updatedDate: String,
    val bandsSummary: List<String>,
    val isServingSlot: Int? = null,
    val siteCells: List<BtsTowerEntity> = emptyList(),
    val isLoadingCells: Boolean = false
)

private fun shortMapOperatorName(raw: String): String {
    val cleaned = raw.replace(Regex("""\s*[-–]?\s*CZ$""", RegexOption.IGNORE_CASE), "").trim()
    return cleaned.ifEmpty { raw }
}

private fun computeSegmentColor(
    mode: MapVisualizationMode,
    simSlot: Int,
    sim1Rsrp: Int?,
    sim2Rsrp: Int?,
    speedKmh: Float,
    satellitesUsed: Int,
    pdop: Float,
    horizontalAccuracyM: Float = 0f,
    tputDlKbps: Float? = null,
    tputTargetKbps: Float? = null,
    tputStallMs: Long? = null
): Int {
    return when (mode) {
        MapVisualizationMode.RSRP_SIGNAL -> {
            val rsrp = if (simSlot == 1) sim1Rsrp else sim2Rsrp
            when {
                rsrp == null -> AndroidColor.parseColor("#64748B")
                rsrp >= -80 -> AndroidColor.parseColor("#10B981")
                rsrp >= -90 -> AndroidColor.parseColor("#84CC16")
                rsrp >= -105 -> AndroidColor.parseColor("#F59E0B")
                else -> AndroidColor.parseColor("#F43F5E")
            }
        }
        MapVisualizationMode.DELTA_S1_S2 -> {
            val delta = if (sim1Rsrp != null && sim2Rsrp != null) sim1Rsrp - sim2Rsrp else null
            when {
                delta == null -> AndroidColor.parseColor("#64748B")
                delta > 5 -> AndroidColor.parseColor("#10B981")
                delta >= -5 -> AndroidColor.parseColor("#06B6D4")
                else -> AndroidColor.parseColor("#EC4899")
            }
        }
        MapVisualizationMode.COVERAGE -> AndroidColor.TRANSPARENT
        MapVisualizationMode.SPEED -> {
            when {
                speedKmh < 10f -> AndroidColor.parseColor("#3B82F6")
                speedKmh < 50f -> AndroidColor.parseColor("#06B6D4")
                speedKmh < 90f -> AndroidColor.parseColor("#10B981")
                else -> AndroidColor.parseColor("#F43F5E")
            }
        }
        MapVisualizationMode.SATELLITES -> {
            when {
                satellitesUsed < 5 -> AndroidColor.parseColor("#F43F5E")   // Red
                satellitesUsed <= 20 -> AndroidColor.parseColor("#F97316") // Orange
                satellitesUsed <= 30 -> AndroidColor.parseColor("#EAB308") // Yellow / Gold
                satellitesUsed <= 50 -> AndroidColor.parseColor("#10B981") // Emerald Green
                else -> AndroidColor.parseColor("#8B5CF6")                 // Distinct Violet
            }
        }
        MapVisualizationMode.PDOP -> {
            when {
                satellitesUsed < 4 || pdop <= 0f || pdop >= 9.0f -> AndroidColor.parseColor("#64748B")
                pdop < 0.7f -> AndroidColor.parseColor("#10B981")          // Emerald Green (Best)
                pdop < 1.5f -> AndroidColor.parseColor("#EAB308")          // Yellow / Gold
                pdop < 2.5f -> AndroidColor.parseColor("#F97316")          // Orange
                pdop <= 3.5f -> AndroidColor.parseColor("#8B5CF6")         // Distinct Violet
                else -> AndroidColor.parseColor("#F43F5E")                 // Red (Worst)
            }
        }
        MapVisualizationMode.ACCURACY -> {
            when {
                satellitesUsed < 4 || horizontalAccuracyM <= 0f -> AndroidColor.parseColor("#64748B")
                horizontalAccuracyM <= 2.0f -> AndroidColor.parseColor("#10B981") // Dual-freq L1+L5 High
                horizontalAccuracyM <= 5.0f -> AndroidColor.parseColor("#EAB308") // Very good
                horizontalAccuracyM <= 12.0f -> AndroidColor.parseColor("#F97316") // Moderate
                horizontalAccuracyM <= 25.0f -> AndroidColor.parseColor("#8B5CF6") // Degraded
                else -> AndroidColor.parseColor("#F43F5E") // Poor / Jamming / Indoor
            }
        }
        MapVisualizationMode.THROUGHPUT -> {
            val rate = tputDlKbps
            val tgt = tputTargetKbps
            when {
                (tputStallMs ?: 0L) >= 2000L -> AndroidColor.parseColor("#F43F5E") // Stall >2s
                rate == null || tgt == null || tgt <= 0f -> AndroidColor.parseColor("#64748B")
                rate >= tgt * 0.90f -> AndroidColor.parseColor("#10B981") // >=90% target
                rate >= tgt * 0.50f -> AndroidColor.parseColor("#F59E0B") // 50–90%
                else -> AndroidColor.parseColor("#F43F5E") // <50%
            }
        }
        MapVisualizationMode.BTS_ONLY -> AndroidColor.TRANSPARENT
    }
}

private fun operatorMarkerArgb(plmn: String): Int = when (plmn) {
    "23001" -> TMobileMagenta.toArgb()
    "23002" -> O2Blue.toArgb()
    "23003" -> VodafoneRed.toArgb()
    else -> CyanTertiary.toArgb()
}

private fun operatorComposeColor(plmn: String): Color = when (plmn) {
    "23001" -> TMobileMagenta
    "23002" -> O2Blue
    "23003" -> VodafoneRed
    else -> CyanTertiary
}

private fun createBtsMarkerDrawableCached(
    context: Context,
    cache: MutableMap<String, BitmapDrawable>,
    fillArgb: Int,
    strokeArgb: Int,
    label: String,
    isServing: Boolean = false
): BitmapDrawable {
    val key = "$fillArgb:$strokeArgb:$label:$isServing"
    cache[key]?.let { return it }
    val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
    val baseDp = if (isServing) 28f else 20f
    val sizePx = (baseDp * density).toInt().coerceAtLeast(24)
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = sizePx / 2f
    val cy = sizePx / 2f
    val strokeW = (if (isServing) 2.2f else 1.4f) * density
    val radius = sizePx / 2f - strokeW

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillArgb
        style = Paint.Style.FILL
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = strokeArgb
        style = Paint.Style.STROKE
        strokeWidth = strokeW
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        textSize = (if (isServing) 9.5f else 7.2f) * density
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    canvas.drawCircle(cx, cy, radius, fillPaint)
    canvas.drawCircle(cx, cy, radius, strokePaint)
    val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
    canvas.drawText(label, cx, baseline, textPaint)
    return BitmapDrawable(context.resources, bmp).also { cache[key] = it }
}

private fun douglasPeuckerGeoPoints(points: List<GeoPoint>, toleranceDeg: Double): List<GeoPoint> {
    if (points.size <= 2 || toleranceDeg <= 0.0) return points
    val keep = BooleanArray(points.size)
    keep[0] = true
    keep[points.lastIndex] = true
    val stack = ArrayDeque<Pair<Int, Int>>()
    stack.addLast(0 to points.lastIndex)
    val tolSq = toleranceDeg * toleranceDeg
    while (stack.isNotEmpty()) {
        val (start, end) = stack.removeLast()
        if (end - start <= 1) continue
        val ax = points[start].longitude
        val ay = points[start].latitude
        val bx = points[end].longitude
        val by = points[end].latitude
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        var maxDistSq = -1.0
        var maxIdx = -1
        for (i in (start + 1) until end) {
            val px = points[i].longitude
            val py = points[i].latitude
            val dSq = if (lenSq <= 1e-18) {
                val ex = px - ax
                val ey = py - ay
                ex * ex + ey * ey
            } else {
                val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0.0, 1.0)
                val projX = ax + t * dx
                val projY = ay + t * dy
                val ex = px - projX
                val ey = py - projY
                ex * ex + ey * ey
            }
            if (dSq > maxDistSq) {
                maxDistSq = dSq
                maxIdx = i
            }
        }
        if (maxIdx != -1 && maxDistSq > tolSq) {
            keep[maxIdx] = true
            stack.addLast(start to maxIdx)
            stack.addLast(maxIdx to end)
        }
    }
    return buildList(points.size) {
        for (i in points.indices) {
            if (keep[i]) add(points[i])
        }
    }
}

@Composable
fun MapTab(
    gnss: GnssState,
    cellular: CellularState,
    liveTrail: List<MapTrailPoint>,
    replayRecords: List<TelemetryRecord>?,
    focusedReplayPoint: TelemetryRecord? = null,
    darkMapMode: Boolean = true,
    onToggleDarkMap: (Boolean) -> Unit = {},
    lang: String,
    onClearReplay: () -> Unit,
    onClearFocusedPoint: () -> Unit = {},
    onClearLiveTrail: () -> Unit = {},
    loadNearbyBts: suspend (lat: Double, lon: Double) -> List<BtsTowerEntity> = { _, _ -> emptyList() },
    loadSiteCells: suspend (plmn: String, enodebId: Long, cellId: Long) -> List<BtsTowerEntity> = { _, _, _ -> emptyList() },
    onInspectBtsInDb: (query: String) -> Unit = {},
    focusedBts: Triple<Double, Double, String>? = null,
    onClearFocusedBts: () -> Unit = {},
    coverageCells: List<CoverageGridEntity> = emptyList(),
    isRebuildingCoverage: Boolean = false,
    coverageScanProgress: Int = 0,
    onRebuildCoverage: () -> Unit = {},
    onExportCoverageGeoJson: () -> Unit = {},
    offlineMapOnly: Boolean = false,
    onToggleOfflineMapOnly: (Boolean) -> Unit = {},
    offlineTileCacheMaxMb: Int = 500,
    onSelectTileCacheMaxMb: (Int) -> Unit = {},
    importedMbtilesPath: String = "",
    importedMbtilesName: String = "",
    onImportMbtiles: () -> Unit = {},
    onClearMbtiles: () -> Unit = {},
    onClearOfflineCache: () -> Unit = {},
    replayState: SessionReplayState? = null,
    onToggleReplayPlay: () -> Unit = {},
    onSeekReplay: (Int) -> Unit = {},
    onCycleReplaySpeed: () -> Unit = {},
    onCloseReplay: () -> Unit = {},
    focusedIncident: SecurityIncident? = null,
    onClearFocusedIncident: () -> Unit = {},
    handoverMarkers: List<SessionAnalytics.HandoverPoint> = emptyList(),
    onClearHandoverMarkers: () -> Unit = {}
) {
    val isCs = lang != "EN"
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val coroutineScope = rememberCoroutineScope()
    var mapViewInstance by remember { mutableStateOf<MapView?>(null) }
    var copyrightOverlay by remember { mutableStateOf<CopyrightOverlay?>(null) }
    var locationMarker by remember { mutableStateOf<Marker?>(null) }
    var selectedPointMarker by remember { mutableStateOf<Marker?>(null) }
    var replayCursorMarker by remember { mutableStateOf<Marker?>(null) }
    var accuracyCircleOverlay by remember { mutableStateOf<Polygon?>(null) }
    var activeMode by remember { mutableStateOf(MapVisualizationMode.RSRP_SIGNAL) }
    var mapRsrpSimSlot by remember {
        mutableStateOf(if (cellular.sim2.isDataActive && !cellular.sim1.isDataActive) 2 else 1)
    }
    var covSimFilter by remember { mutableStateOf(1) }
    var covPlmnFilter by remember { mutableStateOf<String?>(null) }
    var covRatFilter by remember { mutableStateOf<String?>(null) }
    var showOfflineDownloadDialog by remember { mutableStateOf(false) }

    var autoFollow by remember { mutableStateOf(true) }
    var showBtsLayer by remember { mutableStateOf(true) }
    var selectedReplayPoint by remember { mutableStateOf<TelemetryRecord?>(null) }
    var selectedBtsSite by remember { mutableStateOf<SelectedBtsSite?>(null) }
    var mapViewportCenter by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var btsQueryCenter by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var mapZoomLevel by remember { mutableStateOf(16.5) }

    val latestReplayRecords by rememberUpdatedState(replayRecords)
    val latestActiveMode by rememberUpdatedState(activeMode)
    val latestContext by rememberUpdatedState(context)

    val btsDrawableCache = remember { HashMap<String, BitmapDrawable>() }
    val coverageFolder = remember { FolderOverlay() }
    val accuracyFolder = remember { FolderOverlay() }
    val routeFolder = remember { FolderOverlay() }
    val btsFolder = remember { FolderOverlay() }
    val markersFolder = remember { FolderOverlay() }
    var sim1LinkPolyline by remember { mutableStateOf<Polyline?>(null) }
    var sim2LinkPolyline by remember { mutableStateOf<Polyline?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Intercept system Back gesture inside MapTab before MainActivity handles tab switching
    BackHandler(
        enabled = selectedBtsSite != null || selectedReplayPoint != null || focusedBts != null || replayRecords != null
    ) {
        when {
            selectedBtsSite != null -> selectedBtsSite = null
            selectedReplayPoint != null -> {
                selectedReplayPoint = null
                onClearFocusedPoint()
            }
            focusedBts != null -> onClearFocusedBts()
            replayRecords != null -> {
                onClearFocusedPoint()
                onClearReplay()
            }
        }
    }

    // Lifecycle sync for OSMDroid MapView (actual detach happens in AndroidView.onRelease)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val target = mapViewInstance ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> target.onResume()
                Lifecycle.Event.ON_PAUSE -> target.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Enforce F14 offlineMapOnly on MapView
    LaunchedEffect(mapViewInstance, offlineMapOnly, importedMbtilesPath) {
        val mv = mapViewInstance ?: return@LaunchedEffect
        val mbtilesFile = importedMbtilesPath.takeIf { it.isNotBlank() }?.let { File(it) }
        if (mbtilesFile != null && mbtilesFile.exists()) {
            val info = OfflineMapManager.readMbtilesInfo(mbtilesFile)
            val ext = when (info?.format?.lowercase()) {
                "jpg", "jpeg" -> ".jpg"
                "webp" -> ".webp"
                else -> ".png"
            }
            val srcName = info?.providerName?.takeIf { it.isNotBlank() }
                ?: info?.name?.takeIf { it.isNotBlank() }
                ?: mbtilesFile.nameWithoutExtension
            runCatching {
                val offlineProvider = OfflineTileProvider(SimpleRegisterReceiver(context), arrayOf(mbtilesFile))
                mv.setTileProvider(offlineProvider)
                mv.setTileSource(
                    XYTileSource(
                        srcName,
                        info?.minZoom ?: 0,
                        info?.maxZoom ?: 18,
                        256,
                        ext,
                        arrayOf(""),
                        "© OpenStreetMap contributors"
                    )
                )
                mv.setUseDataConnection(false)
            }
        } else {
            if (mv.tileProvider is OfflineTileProvider) {
                mv.setTileProvider(MapTileProviderBasic(context, TileSourceFactory.MAPNIK))
            }
            mv.setTileSource(TileSourceFactory.MAPNIK)
            mv.setUseDataConnection(!offlineMapOnly)
        }
        mv.invalidate()
    }

    // Apply dark or light tile color filter when darkMapMode or MapView changes
    LaunchedEffect(mapViewInstance, darkMapMode, importedMbtilesPath) {
        val mv = mapViewInstance ?: return@LaunchedEffect
        if (darkMapMode) {
            val invertMatrix = ColorMatrix(
                floatArrayOf(
                    -0.92f, 0f, 0f, 0f, 232f,
                    0f, -0.92f, 0f, 0f, 232f,
                    0f, 0f, -0.92f, 0f, 238f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            mv.overlayManager.tilesOverlay.setColorFilter(ColorMatrixColorFilter(invertMatrix))
            copyrightOverlay?.setTextColor(AndroidColor.argb(230, 226, 232, 240))
        } else {
            mv.overlayManager.tilesOverlay.setColorFilter(null)
            copyrightOverlay?.setTextColor(AndroidColor.argb(230, 15, 23, 42))
        }
        mv.invalidate()
    }

    // Update live position marker & auto-follow smoothly in Live mode (no zoom reset)
    LaunchedEffect(gnss.latitude, gnss.longitude, replayRecords, focusedReplayPoint, autoFollow, activeMode, mapViewInstance) {
        val mv = mapViewInstance ?: return@LaunchedEffect
        if (replayRecords == null && activeMode != MapVisualizationMode.BTS_ONLY && gnss.hasFix && (gnss.latitude != 0.0 || gnss.longitude != 0.0)) {
            val point = GeoPoint(gnss.latitude, gnss.longitude)
            locationMarker?.position = point
            if (autoFollow && focusedReplayPoint == null && focusedBts == null && focusedIncident == null) {
                mv.controller.animateTo(point)
            }
            mv.invalidate()
        }
    }

    // Center camera when jumping to a focused BTS tower
    LaunchedEffect(focusedBts, mapViewInstance) {
        val mv = mapViewInstance ?: return@LaunchedEffect
        val target = focusedBts ?: return@LaunchedEffect
        autoFollow = false
        showBtsLayer = true
        mv.controller.setZoom(16.5)
        mv.controller.setCenter(GeoPoint(target.first, target.second))
        mv.invalidate()
    }

    // Center camera on F3 focusedIncident
    LaunchedEffect(focusedIncident, mapViewInstance) {
        val mv = mapViewInstance ?: return@LaunchedEffect
        val inc = focusedIncident ?: return@LaunchedEffect
        val lat = inc.latitude ?: return@LaunchedEffect
        val lon = inc.longitude ?: return@LaunchedEffect
        if (lat == 0.0 && lon == 0.0) return@LaunchedEffect
        autoFollow = false
        mv.controller.setZoom(16.5)
        mv.controller.setCenter(GeoPoint(lat, lon))
        mv.invalidate()
    }

    // F10: Moving replay cursor marker & subtle camera follow
    LaunchedEffect(replayState?.currentIndex, replayState?.records, mapViewInstance) {
        val mv = mapViewInstance ?: return@LaunchedEffect
        replayCursorMarker?.let { markersFolder.remove(it) }
        replayCursorMarker = null
        val rs = replayState
        if (rs != null && rs.records.isNotEmpty()) {
            val rec = rs.records.getOrNull(rs.currentIndex.coerceIn(0, rs.records.lastIndex))
            if (rec != null && (rec.latitude != 0.0 || rec.longitude != 0.0)) {
                val pt = GeoPoint(rec.latitude, rec.longitude)
                val marker = Marker(mv).apply {
                    position = pt
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = createBtsMarkerDrawableCached(
                        context = context,
                        cache = btsDrawableCache,
                        fillArgb = EmeraldSignal.toArgb(),
                        strokeArgb = AndroidColor.WHITE,
                        label = "▶",
                        isServing = true
                    )
                    title = "#${rs.currentIndex + 1} (${rec.sim1Rsrp ?: "—"} dBm)"
                }
                markersFolder.add(marker)
                replayCursorMarker = marker
                if (rs.isPlaying) {
                    mv.controller.animateTo(pt)
                }
            }
        }
        mv.invalidate()
    }

    // F7: Render 50m Coverage Grid Polygons when MapVisualizationMode.COVERAGE is active
    LaunchedEffect(activeMode, coverageCells, covSimFilter, covPlmnFilter, covRatFilter, mapViewportCenter, mapZoomLevel, mapViewInstance) {
        val mv = mapViewInstance ?: return@LaunchedEffect
        coverageFolder.items?.clear()
        if (activeMode == MapVisualizationMode.COVERAGE) {
            val centerLat = mv.mapCenter.latitude
            val centerLon = mv.mapCenter.longitude
            val filtered = coverageCells
                .filter {
                    it.sampleCount >= 3 &&
                        it.simSlot == covSimFilter &&
                        (covPlmnFilter == null || it.plmn == covPlmnFilter) &&
                        (covRatFilter == null || it.rat == covRatFilter)
                }
                .sortedBy {
                    val dLat = it.centerLat - centerLat
                    val dLon = it.centerLon - centerLon
                    dLat * dLat + dLon * dLon
                }
                .take(500)

            for (c in filtered) {
                val baseArgb = computeSegmentColor(
                    mode = MapVisualizationMode.RSRP_SIGNAL,
                    simSlot = 1,
                    sim1Rsrp = c.medianRsrp.toInt(),
                    sim2Rsrp = null,
                    speedKmh = 0f,
                    satellitesUsed = 10,
                    pdop = 1f
                )
                val poly = Polygon(mv).apply {
                    points = listOf(
                        GeoPoint(c.minLat, c.minLon),
                        GeoPoint(c.minLat, c.maxLon),
                        GeoPoint(c.maxLat, c.maxLon),
                        GeoPoint(c.maxLat, c.minLon)
                    )
                    fillPaint.color = AndroidColor.argb(
                        115,
                        AndroidColor.red(baseArgb),
                        AndroidColor.green(baseArgb),
                        AndroidColor.blue(baseArgb)
                    )
                    outlinePaint.color = baseArgb
                    outlinePaint.strokeWidth = 1.2f
                    title = "${c.rat} (${c.plmn}) • ${c.medianRsrp.toInt()} dBm (n=${c.sampleCount})"
                }
                coverageFolder.add(poly)
            }
        }
        mv.invalidate()
    }

    // Center camera when opening replay session or jumping to a specific history point
    LaunchedEffect(replayRecords, focusedReplayPoint, mapViewInstance) {
        val mv = mapViewInstance ?: return@LaunchedEffect
        if (focusedReplayPoint != null && (focusedReplayPoint.latitude != 0.0 || focusedReplayPoint.longitude != 0.0)) {
            autoFollow = false
            selectedBtsSite = null
            selectedReplayPoint = focusedReplayPoint
            if (activeMode == MapVisualizationMode.BTS_ONLY) {
                activeMode = MapVisualizationMode.RSRP_SIGNAL
            }
            mv.controller.setZoom(17.5)
            mv.controller.setCenter(GeoPoint(focusedReplayPoint.latitude, focusedReplayPoint.longitude))
            mv.invalidate()
        } else if (replayRecords != null && replayRecords.isNotEmpty()) {
            selectedReplayPoint = null
            if (activeMode == MapVisualizationMode.BTS_ONLY) {
                activeMode = MapVisualizationMode.RSRP_SIGNAL
            }
            val firstValid = replayRecords.firstOrNull { it.latitude != 0.0 || it.longitude != 0.0 }
            if (firstValid != null) {
                mv.controller.setZoom(15.5)
                mv.controller.setCenter(GeoPoint(firstValid.latitude, firstValid.longitude))
                mv.invalidate()
            }
        } else {
            selectedReplayPoint = null
        }
    }

    // Highlight marker for tapped replay route point
    LaunchedEffect(selectedReplayPoint, activeMode, mapViewInstance) {
        val mv = mapViewInstance ?: return@LaunchedEffect
        selectedPointMarker?.let { markersFolder.remove(it) }
        selectedPointMarker = null

        val pt = selectedReplayPoint
        if (pt != null && activeMode != MapVisualizationMode.BTS_ONLY && (pt.latitude != 0.0 || pt.longitude != 0.0)) {
            val idx = (replayRecords?.indexOfFirst { it.id == pt.id } ?: -1).let { if (it >= 0) "#${it + 1}" else "•" }
            val highlight = Marker(mv).apply {
                position = GeoPoint(pt.latitude, pt.longitude)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = createBtsMarkerDrawableCached(
                    context = context,
                    cache = btsDrawableCache,
                    fillArgb = CyanTertiary.toArgb(),
                    strokeArgb = AndroidColor.WHITE,
                    label = idx,
                    isServing = true
                )
                setOnMarkerClickListener { _, _ -> true }
            }
            markersFolder.add(highlight)
            selectedPointMarker = highlight
        }
        mv.invalidate()
    }

    // Unified colored polyline renderer for BOTH Live trail AND Historical Replay (suppressed in BTS_ONLY / COVERAGE)
    val zoomBucket = remember(mapZoomLevel) { floor(mapZoomLevel * 2.0) / 2.0 }
    LaunchedEffect(replayRecords, liveTrail, activeMode, mapRsrpSimSlot, focusedReplayPoint, focusedIncident, handoverMarkers, zoomBucket, mapViewInstance) {
        val mv = mapViewInstance ?: return@LaunchedEffect
        routeFolder.items?.clear()

        if (activeMode == MapVisualizationMode.BTS_ONLY || activeMode == MapVisualizationMode.COVERAGE) {
            locationMarker?.let { markersFolder.remove(it) }
            mv.invalidate()
            return@LaunchedEffect
        }

        val centerLat = mv.mapCenter.latitude.coerceIn(-80.0, 80.0)
        val metersPerPx = (156543.03392 * cos(Math.toRadians(centerLat))) / Math.pow(2.0, zoomBucket)
        val dpToleranceDeg = (1.5 * metersPerPx * context.resources.displayMetrics.density) / 111320.0

        if (replayRecords != null && replayRecords.isNotEmpty()) {
            val validIndexedRecords = replayRecords.withIndex().filter {
                it.value.latitude != 0.0 || it.value.longitude != 0.0
            }
            if (validIndexedRecords.size >= 2) {
                val selectNearestRecord: (GeoPoint) -> Boolean = { tapPos ->
                    val nearest = validIndexedRecords.minByOrNull { (_, rec) ->
                        val dLat = rec.latitude - tapPos.latitude
                        val dLon = rec.longitude - tapPos.longitude
                        dLat * dLat + dLon * dLon
                    }?.value
                    if (nearest != null) {
                        selectedBtsSite = null
                        selectedReplayPoint = nearest
                        true
                    } else {
                        false
                    }
                }
                var curPoints = mutableListOf<GeoPoint>()
                var curColor = 0

                for (i in 0 until validIndexedRecords.size - 1) {
                    val r = validIndexedRecords[i].value
                    val nextR = validIndexedRecords[i + 1].value
                    val segColor = computeSegmentColor(
                        mode = activeMode,
                        simSlot = mapRsrpSimSlot,
                        sim1Rsrp = r.sim1Rsrp,
                        sim2Rsrp = r.sim2Rsrp,
                        speedKmh = r.speedKmh,
                        satellitesUsed = r.satellitesUsedInFix,
                        pdop = r.pdop,
                        horizontalAccuracyM = r.horizontalAccuracyM,
                        tputDlKbps = r.tputDlKbps ?: r.tputUlKbps,
                        tputTargetKbps = r.tputTargetKbps?.toFloat(),
                        tputStallMs = r.tputStallMs
                    )

                    if (curPoints.isEmpty()) {
                        curPoints.add(GeoPoint(r.latitude, r.longitude))
                        curPoints.add(GeoPoint(nextR.latitude, nextR.longitude))
                        curColor = segColor
                    } else if (segColor == curColor) {
                        curPoints.add(GeoPoint(nextR.latitude, nextR.longitude))
                    } else {
                        val poly = Polyline(mv).apply {
                            outlinePaint.strokeWidth = 10f
                            outlinePaint.color = curColor
                            outlinePaint.strokeCap = Paint.Cap.ROUND
                            outlinePaint.strokeJoin = Paint.Join.ROUND
                            setPoints(douglasPeuckerGeoPoints(curPoints, dpToleranceDeg))
                            setOnClickListener { _, _, eventPos -> selectNearestRecord(eventPos) }
                        }
                        routeFolder.add(poly)

                        curPoints = mutableListOf(GeoPoint(r.latitude, r.longitude), GeoPoint(nextR.latitude, nextR.longitude))
                        curColor = segColor
                    }
                }

                if (curPoints.isNotEmpty()) {
                    val poly = Polyline(mv).apply {
                        outlinePaint.strokeWidth = 10f
                        outlinePaint.color = curColor
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                        outlinePaint.strokeJoin = Paint.Join.ROUND
                        setPoints(douglasPeuckerGeoPoints(curPoints, dpToleranceDeg))
                        setOnClickListener { _, _, eventPos -> selectNearestRecord(eventPos) }
                    }
                    routeFolder.add(poly)
                }
            }

            // Start, End, F12 Typed Waypoint, and Focused Point markers using pre-indexed positions (O(N))
            validIndexedRecords.forEachIndexed { posIdx, (origIdx, r) ->
                val wpType = WaypointType.fromCode(r.waypointType)
                val isWaypoint = wpType != null || !r.waypointNote.isNullOrBlank()
                val isFocused = focusedReplayPoint != null && r.id == focusedReplayPoint.id
                val sessionIdx = origIdx + 1
                if (isFocused || isWaypoint || posIdx == 0 || posIdx == validIndexedRecords.lastIndex) {
                    val m = Marker(mv).apply {
                        position = GeoPoint(r.latitude, r.longitude)
                        title = when {
                            isFocused -> if (isCs) "Vybraný bod #$sessionIdx" else "Selected #$sessionIdx"
                            wpType != null -> "${if (wpType == WaypointType.MANUAL) "★" else "●"} ${r.waypointNote?.takeIf { it.isNotBlank() } ?: if (isCs) wpType.labelCs else wpType.labelEn}"
                            isWaypoint -> "★ ${r.waypointNote}"
                            posIdx == 0 -> "Start"
                            else -> if (isCs) "Konec" else "End"
                        }
                        if (isWaypoint && !isFocused) {
                            val badgeFill = when (wpType) {
                                WaypointType.AUTO_NO_SERVICE, WaypointType.AUTO_ALARM -> RoseCritical.toArgb()
                                WaypointType.AUTO_2G, WaypointType.AUTO_GNSS_LOSS -> AmberWarning.toArgb()
                                WaypointType.AUTO_TAC -> Purple5G.toArgb()
                                WaypointType.SPEEDTEST -> EmeraldSignal.toArgb()
                                else -> CyanTertiary.toArgb()
                            }
                            val badgeTag = when (wpType) {
                                WaypointType.AUTO_NO_SERVICE -> "NO"
                                WaypointType.AUTO_2G -> "2G"
                                WaypointType.AUTO_GNSS_LOSS -> "GN"
                                WaypointType.AUTO_ALARM -> "AL"
                                WaypointType.AUTO_TAC -> "HO"
                                WaypointType.SPEEDTEST -> "ST"
                                else -> "WP"
                            }
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            icon = createBtsMarkerDrawableCached(
                                context = context,
                                cache = btsDrawableCache,
                                fillArgb = badgeFill,
                                strokeArgb = AndroidColor.WHITE,
                                label = badgeTag,
                                isServing = false
                            )
                        } else {
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        }
                        setOnMarkerClickListener { _, _ ->
                            selectedBtsSite = null
                            selectedReplayPoint = r
                            true
                        }
                    }
                    routeFolder.add(m)
                }
            }

            // F8 Handover pins when navigated from Session Analytics
            handoverMarkers.forEach { ho ->
                if (ho.latitude != 0.0 || ho.longitude != 0.0) {
                    val m = Marker(mv).apply {
                        position = GeoPoint(ho.latitude, ho.longitude)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = createBtsMarkerDrawableCached(
                            context = context,
                            cache = btsDrawableCache,
                            fillArgb = Purple5G.toArgb(),
                            strokeArgb = AndroidColor.WHITE,
                            label = "HO${ho.simSlot}",
                            isServing = true
                        )
                        title = "SIM ${ho.simSlot} Handover"
                        snippet = "${ho.fromCell} → ${ho.toCell}"
                    }
                    routeFolder.add(m)
                }
            }

            // Hide live cursor marker while replaying historical track
            locationMarker?.let { markersFolder.remove(it) }
        } else {
            // LIVE MODE: draw segmented colored path from background liveTrail
            if (liveTrail.size >= 2) {
                var curPoints = mutableListOf<GeoPoint>()
                var curColor = 0

                for (i in 0 until liveTrail.size - 1) {
                    val p = liveTrail[i]
                    val nextP = liveTrail[i + 1]
                    val segColor = computeSegmentColor(
                        mode = activeMode,
                        simSlot = mapRsrpSimSlot,
                        sim1Rsrp = p.sim1Rsrp,
                        sim2Rsrp = p.sim2Rsrp,
                        speedKmh = p.speedKmh,
                        satellitesUsed = p.satellitesUsed,
                        pdop = p.pdop,
                        horizontalAccuracyM = p.horizontalAccuracyM,
                        tputDlKbps = p.tputDlKbps,
                        tputTargetKbps = p.tputTargetKbps,
                        tputStallMs = p.tputStallMs
                    )

                    if (curPoints.isEmpty()) {
                        curPoints.add(GeoPoint(p.latitude, p.longitude))
                        curPoints.add(GeoPoint(nextP.latitude, nextP.longitude))
                        curColor = segColor
                    } else if (segColor == curColor) {
                        curPoints.add(GeoPoint(nextP.latitude, nextP.longitude))
                    } else {
                        val poly = Polyline(mv).apply {
                            outlinePaint.strokeWidth = 9f
                            outlinePaint.color = curColor
                            outlinePaint.strokeCap = Paint.Cap.ROUND
                            outlinePaint.strokeJoin = Paint.Join.ROUND
                            setPoints(douglasPeuckerGeoPoints(curPoints, dpToleranceDeg))
                        }
                        routeFolder.add(poly)

                        curPoints = mutableListOf(GeoPoint(p.latitude, p.longitude), GeoPoint(nextP.latitude, nextP.longitude))
                        curColor = segColor
                    }
                }

                if (curPoints.isNotEmpty()) {
                    val poly = Polyline(mv).apply {
                        outlinePaint.strokeWidth = 9f
                        outlinePaint.color = curColor
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                        outlinePaint.strokeJoin = Paint.Join.ROUND
                        setPoints(douglasPeuckerGeoPoints(curPoints, dpToleranceDeg))
                    }
                    routeFolder.add(poly)
                }
            }

            locationMarker?.let { marker ->
                if (markersFolder.items?.contains(marker) != true) {
                    markersFolder.add(marker)
                }
            }
        }

        // F3 Focused Incident Pin
        focusedIncident?.let { inc ->
            val lat = inc.latitude
            val lon = inc.longitude
            if (lat != null && lon != null && (lat != 0.0 || lon != 0.0)) {
                val incMarker = Marker(mv).apply {
                    position = GeoPoint(lat, lon)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = createBtsMarkerDrawableCached(
                        context = context,
                        cache = btsDrawableCache,
                        fillArgb = RoseCritical.toArgb(),
                        strokeArgb = AndroidColor.WHITE,
                        label = "!",
                        isServing = true
                    )
                    title = if (isCs) inc.titleCs else inc.titleEn
                    snippet = if (isCs) inc.detailCs else inc.detailEn
                }
                routeFolder.add(incMarker)
            }
        }
        mv.invalidate()
    }

    // Live CEP68 GNSS horizontal accuracy circle overlay when ACCURACY mode is active
    LaunchedEffect(activeMode, gnss.latitude, gnss.longitude, gnss.horizontalAccuracyM, gnss.satellitesUsedInFix, gnss.pdop, gnss.hasFix, replayRecords, mapViewInstance) {
        val mv = mapViewInstance ?: return@LaunchedEffect
        accuracyFolder.items?.clear()
        accuracyCircleOverlay = null
        if (activeMode == MapVisualizationMode.ACCURACY && replayRecords == null &&
            gnss.hasFix && (gnss.latitude != 0.0 || gnss.longitude != 0.0) &&
            gnss.horizontalAccuracyM > 0f && gnss.horizontalAccuracyM <= 250f
        ) {
            val accColor = computeSegmentColor(
                mode = MapVisualizationMode.ACCURACY,
                simSlot = 1,
                sim1Rsrp = null,
                sim2Rsrp = null,
                speedKmh = 0f,
                satellitesUsed = gnss.satellitesUsedInFix,
                pdop = gnss.pdop,
                horizontalAccuracyM = gnss.horizontalAccuracyM
            )
            val circle = Polygon(mv).apply {
                points = Polygon.pointsAsCircle(
                    GeoPoint(gnss.latitude, gnss.longitude),
                    gnss.horizontalAccuracyM.toDouble()
                )
                fillPaint.color = AndroidColor.argb(46, AndroidColor.red(accColor), AndroidColor.green(accColor), AndroidColor.blue(accColor))
                outlinePaint.color = accColor
                outlinePaint.strokeWidth = 3.5f
            }
            accuracyFolder.add(circle)
            accuracyCircleOverlay = circle
        }
        mv.invalidate()
    }

    // Update BTS query center only when map center or auto-followed UE moves > 200 m
    LaunchedEffect(mapViewportCenter, gnss.latitude, gnss.longitude, gnss.hasFix, autoFollow, activeMode) {
        val cand = (if (!autoFollow || activeMode == MapVisualizationMode.BTS_ONLY) mapViewportCenter else null)
            ?: if (gnss.hasFix && (gnss.latitude != 0.0 || gnss.longitude != 0.0)) gnss.latitude to gnss.longitude else null
            ?: mapViewportCenter
            ?: return@LaunchedEffect
        val prev = btsQueryCenter
        if (prev == null || BtsGeoUtils.haversineDistanceMeters(prev.first, prev.second, cand.first, cand.second) > 200.0) {
            btsQueryCenter = cand
        }
    }

    // Separate lightweight RF link line updater (runs per GNSS tick without touching BTS DB markers)
    LaunchedEffect(
        showBtsLayer,
        activeMode,
        replayRecords,
        gnss.latitude,
        gnss.longitude,
        gnss.hasFix,
        cellular.sim1.btsMatch,
        cellular.sim2.btsMatch,
        mapViewInstance
    ) {
        val mv = mapViewInstance ?: return@LaunchedEffect
        val uePoint = if (gnss.hasFix && (gnss.latitude != 0.0 || gnss.longitude != 0.0)) {
            GeoPoint(gnss.latitude, gnss.longitude)
        } else null
        val drawLinks = showBtsLayer && uePoint != null && replayRecords == null && activeMode != MapVisualizationMode.BTS_ONLY

        fun updateLink(existing: Polyline?, match: com.example.model.BtsMatchInfo?): Polyline? {
            if (!drawLinks || match?.latitude == null || match.longitude == null) {
                existing?.let { routeFolder.remove(it) }
                return null
            }
            val btsPt = GeoPoint(match.latitude, match.longitude)
            val opArgb = operatorMarkerArgb(match.operatorPlmn)
            val poly = existing ?: Polyline().apply {
                outlinePaint.alpha = 210
                outlinePaint.strokeWidth = 6f
                outlinePaint.pathEffect = DashPathEffect(floatArrayOf(18f, 12f), 0f)
            }
            poly.outlinePaint.color = opArgb
            poly.outlinePaint.alpha = 210
            poly.setPoints(listOf(uePoint!!, btsPt))
            if (routeFolder.items?.contains(poly) != true) {
                routeFolder.add(poly)
            }
            return poly
        }

        sim1LinkPolyline = updateLink(sim1LinkPolyline, cellular.sim1.btsMatch)
        sim2LinkPolyline = updateLink(sim2LinkPolyline, cellular.sim2.btsMatch)
        mv.invalidate()
    }

    val isClusteredZoom = remember(mapZoomLevel) { mapZoomLevel < 12.0 }

    // Render BTS markers only when serving BTS, focused BTS, visibility, >200m center move, or zoom cluster mode changes (debounced 300 ms)
    LaunchedEffect(
        showBtsLayer,
        cellular.sim1.btsMatch,
        cellular.sim2.btsMatch,
        focusedBts,
        replayRecords,
        btsQueryCenter,
        isClusteredZoom,
        mapViewInstance
    ) {
        val mv = mapViewInstance ?: return@LaunchedEffect
        if (!showBtsLayer) {
            btsFolder.items?.clear()
            mv.invalidate()
            return@LaunchedEffect
        }
        delay(300)

        btsFolder.items?.clear()
        val servingCoords = mutableSetOf<String>()
        val occupiedMarkerCoords = mutableListOf<Pair<Double, Double>>()

        fun displayPointFanned(rawLat: Double, rawLon: Double): GeoPoint {
            val overlapCount = occupiedMarkerCoords.count { (la, lo) ->
                abs(la - rawLat) < 0.00005 && abs(lo - rawLon) < 0.00005
            }
            occupiedMarkerCoords.add(rawLat to rawLon)
            if (overlapCount == 0) return GeoPoint(rawLat, rawLon)
            val angle = (overlapCount - 1) * (Math.PI / 3.0)
            return GeoPoint(rawLat + 0.00009 * sin(angle), rawLon + 0.00013 * cos(angle))
        }

        // 0. N4: Learned BTS positions from TA multilateration
        val learnedApp = context.applicationContext as? com.example.SignalLoggerApp
        if (learnedApp != null) {
            val learnedSites = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    learnedApp.database.learnedBtsPositionDao().getAll()
                }
            }.getOrDefault(emptyList())
            learnedSites.forEach { lb ->
                val lm = Marker(mv).apply {
                    position = GeoPoint(lb.latitude, lb.longitude)
                    title = if (isCs) {
                        "Naučená BTS ${lb.plmn} CI ${lb.ci} (±${lb.rmsErrorM.toInt()} m, n=${lb.sampleCount})"
                    } else {
                        "Learned BTS ${lb.plmn} CI ${lb.ci} (±${lb.rmsErrorM.toInt()} m, n=${lb.sampleCount})"
                    }
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = createBtsMarkerDrawableCached(
                        context = context,
                        cache = btsDrawableCache,
                        fillArgb = AndroidColor.parseColor("#8B5CF6"),
                        strokeArgb = AndroidColor.parseColor("#E2E8F0"),
                        label = "TA",
                        isServing = false
                    )
                }
                btsFolder.add(lm)
            }
        }

        // 1. Serving SIM 1 & SIM 2 BTS markers
        val servingMatches = listOf(1 to cellular.sim1.btsMatch, 2 to cellular.sim2.btsMatch)
        for ((slot, match) in servingMatches) {
            if (match?.latitude != null && match.longitude != null) {
                val markerDisplayPt = displayPointFanned(match.latitude, match.longitude)
                val siteKey = "${match.operatorPlmn}:${match.enodebId}:${match.locationName}"
                servingCoords.add(siteKey)
                val opArgb = operatorMarkerArgb(match.operatorPlmn)

                val marker = Marker(mv).apply {
                    position = markerDisplayPt
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = createBtsMarkerDrawableCached(
                        context = context,
                        cache = btsDrawableCache,
                        fillArgb = opArgb,
                        strokeArgb = AndroidColor.WHITE,
                        label = "S$slot",
                        isServing = true
                    )
                    setOnMarkerClickListener { _, _ ->
                        selectedReplayPoint = null
                        val initial = SelectedBtsSite(
                            plmn = match.operatorPlmn,
                            operatorName = shortMapOperatorName(match.operatorName),
                            locationName = match.locationName,
                            enodebId = match.enodebId,
                            primaryCellId = match.cellId,
                            primaryBand = match.dbBand,
                            primaryPci = 0,
                            primaryTac = 0,
                            latitude = match.latitude,
                            longitude = match.longitude,
                            coordSource = match.coordSource,
                            districtCode = match.districtCode,
                            updatedDate = match.updatedDate,
                            bandsSummary = match.coLocatedBands,
                            isServingSlot = slot,
                            isLoadingCells = true
                        )
                        selectedBtsSite = initial
                        coroutineScope.launch {
                            val cells = runCatching {
                                loadSiteCells(match.operatorPlmn, match.enodebId, match.cellId)
                            }.getOrDefault(emptyList())
                            val cur = selectedBtsSite
                            if (cur != null && cur.plmn == match.operatorPlmn &&
                                cur.enodebId == match.enodebId && cur.primaryCellId == match.cellId
                            ) {
                                selectedBtsSite = initial.copy(siteCells = cells, isLoadingCells = false)
                            }
                        }
                        true
                    }
                }
                btsFolder.add(marker)
            }
        }

        // 2. Focused BTS pin
        focusedBts?.let { (lat, lon, label) ->
            val focusMarker = Marker(mv).apply {
                position = GeoPoint(lat, lon)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = createBtsMarkerDrawableCached(
                    context = context,
                    cache = btsDrawableCache,
                    fillArgb = AmberWarning.toArgb(),
                    strokeArgb = AndroidColor.WHITE,
                    label = "BTS",
                    isServing = true
                )
                title = label
                snippet = String.format(Locale.US, "%.5f, %.5f", lat, lon)
            }
            btsFolder.add(focusMarker)
        }

        // 3. Nearby imported Czech BTS towers in database around trigger center
        val queryLat = btsQueryCenter?.first
            ?: focusedBts?.first
            ?: replayRecords?.firstOrNull { it.latitude != 0.0 || it.longitude != 0.0 }?.latitude
            ?: mv.mapCenter.latitude
        val queryLon = btsQueryCenter?.second
            ?: focusedBts?.second
            ?: replayRecords?.firstOrNull { it.latitude != 0.0 || it.longitude != 0.0 }?.longitude
            ?: mv.mapCenter.longitude

        val nearby = runCatching { loadNearbyBts(queryLat, queryLon) }.getOrDefault(emptyList())
        val dedupedMasts = nearby
            .distinctBy { "${it.operatorPlmn}:${it.enodebId}:${it.locationName}" }
            .filter { "${it.operatorPlmn}:${it.enodebId}:${it.locationName}" !in servingCoords }
            .take(220)

        if (isClusteredZoom && dedupedMasts.isNotEmpty()) {
            val gridDeg = 0.045
            val clusters = dedupedMasts.filter { it.latitude != null && it.longitude != null }
                .groupBy { ((it.latitude!! / gridDeg).toInt()) to ((it.longitude!! / gridDeg).toInt()) }
            for ((_, group) in clusters) {
                if (group.size >= 2) {
                    val avgLat = group.mapNotNull { it.latitude }.average()
                    val avgLon = group.mapNotNull { it.longitude }.average()
                    val cMarker = Marker(mv).apply {
                        position = GeoPoint(avgLat, avgLon)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = createBtsMarkerDrawableCached(
                            context = context,
                            cache = btsDrawableCache,
                            fillArgb = CyanSecondary.toArgb(),
                            strokeArgb = AndroidColor.WHITE,
                            label = "${group.size}",
                            isServing = true
                        )
                        setOnMarkerClickListener { _, _ ->
                            autoFollow = false
                            mv.controller.animateTo(GeoPoint(avgLat, avgLon))
                            mv.controller.setZoom((mv.zoomLevelDouble + 2.5).coerceAtLeast(13.0))
                            true
                        }
                    }
                    btsFolder.add(cMarker)
                    continue
                }
                val tower = group.first()
                val tLat = tower.latitude ?: continue
                val tLon = tower.longitude ?: continue
                val shortOp = when (tower.operatorPlmn) {
                    "23001" -> "TM"
                    "23002" -> "O2"
                    "23003" -> "VF"
                    else -> "CZ"
                }
                val opLabel = shortMapOperatorName(BtsGeoUtils.operatorDisplayName(tower.operatorPlmn))
                val marker = Marker(mv).apply {
                    position = displayPointFanned(tLat, tLon)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = createBtsMarkerDrawableCached(
                        context = context,
                        cache = btsDrawableCache,
                        fillArgb = operatorMarkerArgb(tower.operatorPlmn),
                        strokeArgb = DarkSlate900.toArgb(),
                        label = shortOp,
                        isServing = false
                    )
                    setOnMarkerClickListener { _, _ ->
                        selectedReplayPoint = null
                        val initial = SelectedBtsSite(
                            plmn = tower.operatorPlmn,
                            operatorName = opLabel,
                            locationName = tower.locationName,
                            enodebId = tower.enodebId,
                            primaryCellId = tower.cellId,
                            primaryBand = tower.band,
                            primaryPci = tower.pci,
                            primaryTac = tower.tac,
                            latitude = tLat,
                            longitude = tLon,
                            coordSource = tower.coordSource,
                            districtCode = tower.districtCode,
                            updatedDate = tower.updatedDate,
                            bandsSummary = listOfNotNull(tower.band.takeIf { it.isNotBlank() }),
                            isServingSlot = null,
                            isLoadingCells = true
                        )
                        selectedBtsSite = initial
                        coroutineScope.launch {
                            val cells = runCatching {
                                loadSiteCells(tower.operatorPlmn, tower.enodebId, tower.cellId)
                            }.getOrDefault(emptyList())
                            val cur = selectedBtsSite
                            if (cur != null && cur.plmn == tower.operatorPlmn &&
                                cur.enodebId == tower.enodebId && cur.primaryCellId == tower.cellId
                            ) {
                                val collectedBands = cells.mapNotNull { it.band.takeIf { b -> b.isNotBlank() } }.distinct()
                                selectedBtsSite = initial.copy(
                                    siteCells = cells,
                                    bandsSummary = collectedBands.ifEmpty { initial.bandsSummary },
                                    isLoadingCells = false
                                )
                            }
                        }
                        true
                    }
                }
                btsFolder.add(marker)
            }
        } else {
            for (tower in dedupedMasts) {
                val tLat = tower.latitude ?: continue
                val tLon = tower.longitude ?: continue
                val shortOp = when (tower.operatorPlmn) {
                    "23001" -> "TM"
                    "23002" -> "O2"
                    "23003" -> "VF"
                    else -> "CZ"
                }
                val opLabel = shortMapOperatorName(BtsGeoUtils.operatorDisplayName(tower.operatorPlmn))
                val marker = Marker(mv).apply {
                    position = displayPointFanned(tLat, tLon)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = createBtsMarkerDrawableCached(
                        context = context,
                        cache = btsDrawableCache,
                        fillArgb = operatorMarkerArgb(tower.operatorPlmn),
                        strokeArgb = DarkSlate900.toArgb(),
                        label = shortOp,
                        isServing = false
                    )
                    setOnMarkerClickListener { _, _ ->
                        selectedReplayPoint = null
                        val initial = SelectedBtsSite(
                            plmn = tower.operatorPlmn,
                            operatorName = opLabel,
                            locationName = tower.locationName,
                            enodebId = tower.enodebId,
                            primaryCellId = tower.cellId,
                            primaryBand = tower.band,
                            primaryPci = tower.pci,
                            primaryTac = tower.tac,
                            latitude = tLat,
                            longitude = tLon,
                            coordSource = tower.coordSource,
                            districtCode = tower.districtCode,
                            updatedDate = tower.updatedDate,
                            bandsSummary = listOfNotNull(tower.band.takeIf { it.isNotBlank() }),
                            isServingSlot = null,
                            isLoadingCells = true
                        )
                        selectedBtsSite = initial
                        coroutineScope.launch {
                            val cells = runCatching {
                                loadSiteCells(tower.operatorPlmn, tower.enodebId, tower.cellId)
                            }.getOrDefault(emptyList())
                            val cur = selectedBtsSite
                            if (cur != null && cur.plmn == tower.operatorPlmn &&
                                cur.enodebId == tower.enodebId && cur.primaryCellId == tower.cellId
                            ) {
                                val collectedBands = cells.mapNotNull { it.band.takeIf { b -> b.isNotBlank() } }.distinct()
                                selectedBtsSite = initial.copy(
                                    siteCells = cells,
                                    bandsSummary = collectedBands.ifEmpty { initial.bandsSummary },
                                    isLoadingCells = false
                                )
                            }
                        }
                        true
                    }
                }
                btsFolder.add(marker)
            }
        }
        mv.invalidate()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize().testTag("map_view_container"),
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
                    controller.setZoom(16.5)

                    val initPos = when {
                        focusedReplayPoint != null && (focusedReplayPoint.latitude != 0.0 || focusedReplayPoint.longitude != 0.0) ->
                            GeoPoint(focusedReplayPoint.latitude, focusedReplayPoint.longitude)
                        gnss.latitude != 0.0 || gnss.longitude != 0.0 ->
                            GeoPoint(gnss.latitude, gnss.longitude)
                        liveTrail.isNotEmpty() ->
                            GeoPoint(liveTrail.last().latitude, liveTrail.last().longitude)
                        else -> GeoPoint(49.2266, 16.5746)
                    }
                    controller.setCenter(initPos)

                    // Bottom overlay (index 0): detect taps on historical replay polyline points
                    val tapEventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                            if (p == null) return false
                            val recs = latestReplayRecords
                            if (recs != null && recs.isNotEmpty() && latestActiveMode != MapVisualizationMode.BTS_ONLY) {
                                val proj = projection
                                val tapPx = proj.toPixels(p, Point())
                                val maxTapDistPx = 44f * latestContext.resources.displayMetrics.density
                                val candPx = Point()
                                var bestRecord: TelemetryRecord? = null
                                var bestDistPx = Double.MAX_VALUE
                                for (r in recs) {
                                    if (r.latitude == 0.0 && r.longitude == 0.0) continue
                                    proj.toPixels(GeoPoint(r.latitude, r.longitude), candPx)
                                    val d = hypot(
                                        (candPx.x - tapPx.x).toDouble(),
                                        (candPx.y - tapPx.y).toDouble()
                                    )
                                    if (d < bestDistPx) {
                                        bestDistPx = d
                                        bestRecord = r
                                    }
                                }
                                if (bestRecord != null && bestDistPx <= maxTapDistPx) {
                                    selectedBtsSite = null
                                    selectedReplayPoint = bestRecord
                                    return true
                                }
                            }
                            if (selectedBtsSite != null || selectedReplayPoint != null) {
                                selectedBtsSite = null
                                selectedReplayPoint = null
                                return true
                            }
                            return false
                        }

                        override fun longPressHelper(p: GeoPoint?): Boolean = false
                    })
                    val cOverlay = CopyrightOverlay(ctx).apply {
                        setAlignRight(false)
                        setAlignBottom(true)
                        setTextSize(10)
                        setTextColor(
                            if (darkMapMode) AndroidColor.argb(230, 226, 232, 240)
                            else AndroidColor.argb(230, 15, 23, 42)
                        )
                    }
                    copyrightOverlay = cOverlay

                    overlays.add(0, tapEventsOverlay)
                    overlays.add(1, coverageFolder)
                    overlays.add(2, accuracyFolder)
                    overlays.add(3, routeFolder)
                    overlays.add(4, btsFolder)
                    overlays.add(5, markersFolder)
                    overlays.add(6, cOverlay)

                    val marker = Marker(this).apply {
                        position = initPos
                        title = if (isCs) "Aktuální pozice" else "Current position"
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    }
                    markersFolder.add(marker)
                    locationMarker = marker
                    addMapListener(DelayedMapListener(object : MapListener {
                        override fun onScroll(event: ScrollEvent?): Boolean {
                            val c = mapCenter
                            mapViewportCenter = c.latitude to c.longitude
                            return false
                        }
                        override fun onZoom(event: ZoomEvent?): Boolean {
                            val c = mapCenter
                            mapViewportCenter = c.latitude to c.longitude
                            mapZoomLevel = zoomLevelDouble
                            return false
                        }
                    }, 350L))
                    onResume()

                    mapViewInstance = this
                }
            },
            onRelease = { mv ->
                if (mapViewInstance === mv) {
                    mapViewInstance = null
                }
                copyrightOverlay = null
                locationMarker = null
                selectedPointMarker = null
                replayCursorMarker = null
                accuracyCircleOverlay = null
                sim1LinkPolyline = null
                sim2LinkPolyline = null
                coverageFolder.items?.clear()
                accuracyFolder.items?.clear()
                routeFolder.items?.clear()
                btsFolder.items?.clear()
                markersFolder.items?.clear()
                btsDrawableCache.clear()
                mv.onPause()
                mv.overlays.clear()
                mv.onDetach()
            }
        )

        // Top Switcher Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Card(
                modifier = Modifier.weight(1f, fill = false),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSlate800.copy(alpha = 0.95f))
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(4.dp)
                ) {
                    ModeButton(
                        label = "RSRP",
                        selected = activeMode == MapVisualizationMode.RSRP_SIGNAL,
                        onClick = { activeMode = MapVisualizationMode.RSRP_SIGNAL }
                    )
                    ModeButton(
                        label = "S1−S2 Δ",
                        selected = activeMode == MapVisualizationMode.DELTA_S1_S2,
                        modifier = Modifier.testTag("map_mode_delta_button"),
                        onClick = { activeMode = MapVisualizationMode.DELTA_S1_S2 }
                    )
                    ModeButton(
                        label = if (isCs) "Pokrytí" else "Coverage",
                        selected = activeMode == MapVisualizationMode.COVERAGE,
                        modifier = Modifier.testTag("map_mode_coverage_button"),
                        onClick = { activeMode = MapVisualizationMode.COVERAGE }
                    )
                    ModeButton(
                        label = if (isCs) "Rychlost" else "Speed",
                        selected = activeMode == MapVisualizationMode.SPEED,
                        onClick = { activeMode = MapVisualizationMode.SPEED }
                    )
                    ModeButton(
                        label = if (isCs) "Satelity" else "Sats",
                        selected = activeMode == MapVisualizationMode.SATELLITES,
                        onClick = { activeMode = MapVisualizationMode.SATELLITES }
                    )
                    ModeButton(
                        label = "PDOP",
                        selected = activeMode == MapVisualizationMode.PDOP,
                        onClick = { activeMode = MapVisualizationMode.PDOP }
                    )
                    ModeButton(
                        label = if (isCs) "Přesnost" else "Accuracy",
                        selected = activeMode == MapVisualizationMode.ACCURACY,
                        modifier = Modifier.testTag("map_mode_accuracy_button"),
                        onClick = { activeMode = MapVisualizationMode.ACCURACY }
                    )
                    ModeButton(
                        label = if (isCs) "Datový tok" else "Throughput",
                        selected = activeMode == MapVisualizationMode.THROUGHPUT,
                        modifier = Modifier.testTag("map_mode_throughput_button"),
                        onClick = { activeMode = MapVisualizationMode.THROUGHPUT }
                    )
                    ModeButton(
                        label = if (isCs) "Jen BTS" else "BTS Only",
                        selected = activeMode == MapVisualizationMode.BTS_ONLY,
                        onClick = {
                            activeMode = MapVisualizationMode.BTS_ONLY
                            showBtsLayer = true
                            autoFollow = false
                            mapViewInstance?.let { mv ->
                                mapViewportCenter = mv.mapCenter.latitude to mv.mapCenter.longitude
                            }
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Top-right quick toggles: Offline Tiles + BTS Layer + Dark/Light map
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSlate800.copy(alpha = 0.95f))
                ) {
                    IconButton(
                        onClick = { showOfflineDownloadDialog = true },
                        modifier = Modifier.size(48.dp).testTag("download_offline_area_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = if (isCs) "Offline mapy a cache" else "Offline Maps & Cache",
                            tint = if (offlineMapOnly || importedMbtilesPath.isNotBlank()) EmeraldSignal else CyanTertiary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (showBtsLayer) CyanTertiary.copy(alpha = 0.24f) else DarkSlate800.copy(alpha = 0.95f)
                    )
                ) {
                    IconButton(
                        onClick = {
                            val next = !showBtsLayer
                            showBtsLayer = next
                            if (!next && activeMode == MapVisualizationMode.BTS_ONLY) {
                                activeMode = MapVisualizationMode.RSRP_SIGNAL
                            }
                        },
                        modifier = Modifier.size(48.dp).testTag("toggle_bts_layer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CellTower,
                            contentDescription = if (isCs) "Zobrazit/Skrýt vrstvu BTS" else "Toggle BTS Layer",
                            tint = if (showBtsLayer) CyanTertiary else TextSecondaryDark,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSlate800.copy(alpha = 0.95f))
                ) {
                    IconButton(
                        onClick = { onToggleDarkMap(!darkMapMode) },
                        modifier = Modifier.size(48.dp).testTag("toggle_dark_map_button")
                    ) {
                        Icon(
                            imageVector = if (darkMapMode) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = if (isCs) "Přepnout režim mapy" else "Toggle Dark Map",
                            tint = if (darkMapMode) AmberWarning else CyanTertiary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Floating Legend Box in Top-Left
        Card(
            modifier = Modifier
                .padding(start = 12.dp, top = 66.dp)
                .align(Alignment.TopStart),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSlate800.copy(alpha = 0.92f))
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                when (activeMode) {
                    MapVisualizationMode.RSRP_SIGNAL -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(text = if (isCs) "LEGENDA RSRP" else "RSRP LEGEND", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                            FilterChip(
                                selected = mapRsrpSimSlot == 1,
                                onClick = { mapRsrpSimSlot = 1 },
                                label = { Text("S1", fontSize = 9.sp) },
                                modifier = Modifier.height(22.dp)
                            )
                            FilterChip(
                                selected = mapRsrpSimSlot == 2,
                                onClick = { mapRsrpSimSlot = 2 },
                                label = { Text("S2", fontSize = 9.sp) },
                                modifier = Modifier.height(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LegendRow(color = EmeraldSignal, text = if (isCs) "> -80 dBm (Výborný)" else "> -80 dBm (Excellent)")
                        LegendRow(color = Color(0xFF84CC16), text = if (isCs) "-80 až -90 dBm" else "-80 to -90 dBm")
                        LegendRow(color = AmberWarning, text = if (isCs) "-90 až -105 dBm" else "-90 to -105 dBm")
                        LegendRow(color = RoseCritical, text = if (isCs) "< -105 dBm (Slabý)" else "< -105 dBm (Poor)")
                    }
                    MapVisualizationMode.DELTA_S1_S2 -> {
                        Text(text = if (isCs) "ROZDÍL SIM 1 − SIM 2" else "SIM 1 − SIM 2 DELTA", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                        Spacer(modifier = Modifier.height(6.dp))
                        LegendRow(color = EmeraldSignal, text = if (isCs) "SIM 1 silnější (> +5 dB)" else "SIM 1 stronger (> +5 dB)")
                        LegendRow(color = CyanTertiary, text = if (isCs) "Vyrovnané (−5 až +5 dB)" else "Balanced (−5 to +5 dB)")
                        LegendRow(color = Color(0xFFEC4899), text = if (isCs) "SIM 2 silnější (< −5 dB)" else "SIM 2 stronger (< −5 dB)")
                    }
                    MapVisualizationMode.COVERAGE -> {
                        Text(text = if (isCs) "MAPA POKRYTÍ (50m MŘÍŽKA)" else "COVERAGE GRID (50m CELLS)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = CyanTertiary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(
                                selected = covSimFilter == 1,
                                onClick = { covSimFilter = 1 },
                                label = { Text("S1", fontSize = 9.sp) },
                                modifier = Modifier.height(24.dp)
                            )
                            FilterChip(
                                selected = covSimFilter == 2,
                                onClick = { covSimFilter = 2 },
                                label = { Text("S2", fontSize = 9.sp) },
                                modifier = Modifier.height(24.dp)
                            )
                        }
                        val plmns = remember(coverageCells) { coverageCells.map { it.plmn }.distinct().sorted() }
                        if (plmns.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.widthIn(max = 200.dp).horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = covPlmnFilter == null,
                                    onClick = { covPlmnFilter = null },
                                    label = { Text(if (isCs) "Vše" else "All", fontSize = 9.sp) },
                                    modifier = Modifier.height(24.dp)
                                )
                                plmns.forEach { p ->
                                    FilterChip(
                                        selected = covPlmnFilter == p,
                                        onClick = { covPlmnFilter = if (covPlmnFilter == p) null else p },
                                        label = { Text(p, fontSize = 9.sp) },
                                        modifier = Modifier.height(24.dp)
                                    )
                                }
                            }
                        }
                        val rats = remember(coverageCells) { coverageCells.map { it.rat }.distinct().sorted() }
                        if (rats.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.widthIn(max = 200.dp).horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = covRatFilter == null,
                                    onClick = { covRatFilter = null },
                                    label = { Text(if (isCs) "Vše RAT" else "All RAT", fontSize = 9.sp) },
                                    modifier = Modifier.height(24.dp)
                                )
                                rats.forEach { rat ->
                                    FilterChip(
                                        selected = covRatFilter == rat,
                                        onClick = { covRatFilter = if (covRatFilter == rat) null else rat },
                                        label = { Text(rat, fontSize = 9.sp) },
                                        modifier = Modifier.height(24.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isCs) "Buňky ≥3 vzorky: ${coverageCells.count { it.sampleCount >= 3 }}" else "Cells ≥3 pts: ${coverageCells.count { it.sampleCount >= 3 }}",
                            fontSize = 9.sp,
                            color = TextSecondaryDark
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedButton(
                                onClick = onRebuildCoverage,
                                enabled = !isRebuildingCoverage,
                                modifier = Modifier.heightIn(min = 36.dp).testTag("rebuild_coverage_button"),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (isRebuildingCoverage) "$coverageScanProgress" else if (isCs) "Přepočítat" else "Rebuild",
                                    fontSize = 10.sp
                                )
                            }
                            OutlinedButton(
                                onClick = onExportCoverageGeoJson,
                                enabled = coverageCells.any { it.sampleCount >= 3 },
                                modifier = Modifier.heightIn(min = 36.dp).testTag("export_coverage_geojson_button"),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(text = "GeoJSON", fontSize = 10.sp)
                            }
                        }
                    }
                    MapVisualizationMode.SPEED -> {
                        Text(text = if (isCs) "LEGENDA RYCHLOST" else "SPEED LEGEND", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                        Spacer(modifier = Modifier.height(6.dp))
                        LegendRow(color = BlueSatellite, text = if (isCs) "< 10 km/h (Pěšky)" else "< 10 km/h (Walk)")
                        LegendRow(color = CyanTertiary, text = if (isCs) "10 až 50 km/h (Město)" else "10 to 50 km/h (Urban)")
                        LegendRow(color = EmeraldSignal, text = if (isCs) "50 až 90 km/h (Silnice)" else "50 to 90 km/h (Road)")
                        LegendRow(color = RoseCritical, text = if (isCs) "> 90 km/h (Dálnice)" else "> 90 km/h (Highway)")
                    }
                    MapVisualizationMode.THROUGHPUT -> {
                        Text(text = if (isCs) "LEGENDA DATOVÝ TOK" else "THROUGHPUT LEGEND", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                        Spacer(modifier = Modifier.height(6.dp))
                        LegendRow(color = EmeraldSignal, text = if (isCs) "≥ 90 % cíle" else "≥ 90% of target")
                        LegendRow(color = AmberWarning, text = if (isCs) "50–90 % cíle" else "50–90% of target")
                        LegendRow(color = RoseCritical, text = if (isCs) "< 50 % nebo výpadek > 2 s" else "< 50% or stall > 2s")
                    }
                    MapVisualizationMode.SATELLITES -> {
                        Text(text = if (isCs) "LEGENDA SATELITY (POUŽITÉ)" else "SATELLITES LEGEND (USED)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                        Spacer(modifier = Modifier.height(6.dp))
                        LegendRow(color = RoseCritical, text = if (isCs) "< 5 satelitů (Slabý fix)" else "< 5 sats (Poor fix)")
                        LegendRow(color = Color(0xFFF97316), text = if (isCs) "5 až 20 satelitů" else "5 to 20 sats")
                        LegendRow(color = Color(0xFFEAB308), text = if (isCs) "21 až 30 satelitů" else "21 to 30 sats")
                        LegendRow(color = EmeraldSignal, text = if (isCs) "31 až 50 satelitů" else "31 to 50 sats")
                        LegendRow(color = Purple5G, text = if (isCs) "> 50 satelitů (Nejlepší)" else "> 50 sats (Best)")
                    }
                    MapVisualizationMode.PDOP -> {
                        Text(text = if (isCs) "LEGENDA PDOP" else "PDOP LEGEND", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
                        Spacer(modifier = Modifier.height(6.dp))
                        LegendRow(color = EmeraldSignal, text = if (isCs) "< 0.7 (Nejlepší)" else "< 0.7 (Best)")
                        LegendRow(color = Color(0xFFEAB308), text = if (isCs) "0.7 až 1.5 (Velmi dobrý)" else "0.7 to 1.5 (Very good)")
                        LegendRow(color = Color(0xFFF97316), text = if (isCs) "1.5 až 2.5 (Střední)" else "1.5 to 2.5 (Moderate)")
                        LegendRow(color = Purple5G, text = if (isCs) "2.5 až 3.5 (Zhoršený)" else "2.5 to 3.5 (Fair)")
                        LegendRow(color = RoseCritical, text = if (isCs) "> 3.5 (Nejhorší)" else "> 3.5 (Worst)")
                    }
                    MapVisualizationMode.ACCURACY -> {
                        Text(
                            text = if (isCs) "PŘESNOST GNSS (L1+L5)" else "GNSS ACCURACY (L1+L5)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextSecondaryDark
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LegendRow(color = EmeraldSignal, text = if (isCs) "≤ 2,0 m (L1+L5 Výborná)" else "≤ 2.0 m (L1+L5 High)")
                        LegendRow(color = Color(0xFFEAB308), text = if (isCs) "2,0 až 5,0 m (Velmi dobrá)" else "2.0 to 5.0 m (Very good)")
                        LegendRow(color = Color(0xFFF97316), text = if (isCs) "5,0 až 12,0 m (Střední)" else "5.0 to 12.0 m (Moderate)")
                        LegendRow(color = Purple5G, text = if (isCs) "12,0 až 25,0 m (Zhoršená)" else "12.0 to 25.0 m (Degraded)")
                        LegendRow(color = RoseCritical, text = if (isCs) "> 25,0 m (Slabá / Rušení)" else "> 25.0 m (Poor / Spoof)")
                        if (replayRecords == null && gnss.hasFix && gnss.horizontalAccuracyM > 0f) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = String.format(
                                    Locale.US,
                                    if (isCs) "Aktuálně: ±%.1f m (CEP68)" else "Live: ±%.1f m (CEP68)",
                                    gnss.horizontalAccuracyM
                                ),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                fontFamily = FontFamily.Monospace,
                                color = CyanTertiary
                            )
                        }
                    }
                    MapVisualizationMode.BTS_ONLY -> {
                        Text(text = if (isCs) "MAPA VYSÍLAČŮ BTS" else "BTS TOWER MAP", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = CyanTertiary)
                        Spacer(modifier = Modifier.height(6.dp))
                        LegendRow(color = TMobileMagenta, text = "TM • T-Mobile (23001)")
                        LegendRow(color = O2Blue, text = "O2 • O2 / CETIN (23002)")
                        LegendRow(color = VodafoneRed, text = "VF • Vodafone (23003)")
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isCs) "Posuňte mapu • klepněte na BTS pro detail" else "Pan map • tap any BTS for detail",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = TextSecondaryDark
                        )
                    }
                }
            }
        }

        val hasBottomBanner = activeMode != MapVisualizationMode.BTS_ONLY && (replayRecords != null || liveTrail.isNotEmpty())

        // Bottom-left status banner: Replay mode OR Live trail point count + Clear button (hidden in BTS_ONLY)
        if (activeMode != MapVisualizationMode.BTS_ONLY) {
            if (replayRecords != null) {
                Card(
                    modifier = Modifier
                        .padding(start = 12.dp, bottom = 24.dp, end = 76.dp)
                        .align(Alignment.BottomStart),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = CyanSecondary)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = if (isCs) "Záznam relace (${replayRecords.size} bodů)" else "Replay track (${replayRecords.size} pts)",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = if (isCs) "Klepnutím na trasu zobrazíte bod" else "Tap anywhere on track for point info",
                                color = Color.White.copy(alpha = 0.82f),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(onClick = {
                            selectedReplayPoint = null
                            onClearFocusedPoint()
                            onClearReplay()
                        }, modifier = Modifier.size(28.dp)) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = if (isCs) "Zrušit" else "Close", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            } else if (liveTrail.isNotEmpty()) {
                Card(
                    modifier = Modifier
                        .padding(start = 12.dp, bottom = 24.dp, end = 76.dp)
                        .align(Alignment.BottomStart),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSlate800.copy(alpha = 0.92f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isCs) "Živá trasa (od startu): ${liveTrail.size} b." else "Live trail (since start): ${liveTrail.size} pts",
                            color = CyanTertiary,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(onClick = onClearLiveTrail, modifier = Modifier.size(22.dp).testTag("clear_live_trail_button")) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = if (isCs) "Vymazat živou stopu" else "Clear live trail",
                                tint = TextSecondaryDark,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }

        // Rich Tapped BTS Site Detail Card (bottom sheet overlay)
        selectedBtsSite?.let { site ->
            val opColor = operatorComposeColor(site.plmn)
            val distFromUe = if (gnss.hasFix && (gnss.latitude != 0.0 || gnss.longitude != 0.0)) {
                BtsGeoUtils.haversineDistanceMeters(gnss.latitude, gnss.longitude, site.latitude, site.longitude)
            } else null
            val azFromUe = if (gnss.hasFix && (gnss.latitude != 0.0 || gnss.longitude != 0.0)) {
                BtsGeoUtils.bearingDegrees(gnss.latitude, gnss.longitude, site.latitude, site.longitude)
            } else null

            Card(
                modifier = Modifier
                    .padding(start = 12.dp, bottom = if (hasBottomBanner) 78.dp else 24.dp, end = 76.dp)
                    .align(Alignment.BottomStart)
                    .testTag("selected_bts_detail_card"),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSlate800.copy(alpha = 0.97f)),
                border = BorderStroke(1.2.dp, opColor.copy(alpha = 0.8f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = opColor
                            ) {
                                Text(
                                    text = "${site.operatorName} (${site.plmn})",
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                            site.isServingSlot?.let { slot ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = EmeraldSignal.copy(alpha = 0.22f)
                                ) {
                                    Text(
                                        text = if (isCs) "SLOUŽÍCÍ S$slot" else "SERVING S$slot",
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldSignal
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { selectedBtsSite = null },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = if (isCs) "Zavřít detail BTS" else "Close BTS detail",
                                tint = TextSecondaryDark,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = site.locationName.ifBlank { "eNodeB ${site.enodebId} • CI ${site.primaryCellId}" },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimaryDark,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    val isExactSite = BtsGeoUtils.isExactMastCoordSource(site.coordSource)
                    val metaLine = buildList {
                        if (site.enodebId > 0) add("eNB ${site.enodebId}") else add("CI ${site.primaryCellId}")
                        if (site.districtCode.isNotBlank()) add("${if (isCs) "Okres" else "Dist"} ${site.districtCode}")
                        if (site.updatedDate.isNotBlank()) add(site.updatedDate)
                        if (site.coordSource.isNotBlank()) {
                            val kindTag = if (isExactSite) {
                                if (isCs) "${site.coordSource} ✓ přesný" else "${site.coordSource} ✓ exact"
                            } else {
                                if (isCs) "${site.coordSource} ≈ hrubý centroid" else "${site.coordSource} ≈ coarse"
                            }
                            add(kindTag)
                        }
                    }.joinToString(" • ")
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                        color = TextSecondaryDark
                    )

                    Text(
                        text = buildString {
                            append(String.format(Locale.US, "GPS: %.5f, %.5f", site.latitude, site.longitude))
                            if (distFromUe != null && azFromUe != null) {
                                append(" • ${BtsGeoUtils.formatDistance(distFromUe)} (${azFromUe.toInt()}° ${BtsGeoUtils.bearingToCardinal(azFromUe, isCs)})")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                        fontFamily = FontFamily.Monospace,
                        color = CyanTertiary
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    if (site.isLoadingCells) {
                        Text(
                            text = if (isCs) "Načítám sektory a pásma stožáru..." else "Loading mast sectors & bands...",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = TextSecondaryDark
                        )
                    } else if (site.siteCells.isNotEmpty()) {
                        Text(
                            text = if (isCs) "Buňky na vysílači (${site.siteCells.size}):" else "Cells at mast (${site.siteCells.size}):",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = TextSecondaryDark
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 96.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            site.siteCells.take(12).forEach { cell ->
                                val bandTxt = if (cell.band.isNotBlank()) {
                                    if (cell.band.all { it.isDigit() }) "${cell.band} MHz" else cell.band
                                } else "—"
                                val pciTxt = if (cell.pci > 0) "PCI ${cell.pci}" else "PCI —"
                                val tacTxt = if (cell.tac > 0) "TAC ${cell.tac}" else "TAC —"
                                Text(
                                    text = "CI ${cell.cellId} • $bandTxt • $pciTxt • $tacTxt",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                    fontFamily = FontFamily.Monospace,
                                    color = TextPrimaryDark
                                )
                            }
                        }
                    } else {
                        val bandLabel = if (site.primaryBand.isNotBlank()) {
                            if (site.primaryBand.all { it.isDigit() }) "${site.primaryBand} MHz" else site.primaryBand
                        } else "—"
                        val pciLabel = if (site.primaryPci > 0) "PCI ${site.primaryPci}" else "PCI —"
                        val tacLabel = if (site.primaryTac > 0) "TAC ${site.primaryTac}" else "TAC —"
                        Text(
                            text = "CI ${site.primaryCellId} • $bandLabel • $pciLabel • $tacLabel",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            fontFamily = FontFamily.Monospace,
                            color = TextPrimaryDark
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val query = if (site.enodebId > 0) site.enodebId.toString() else site.primaryCellId.toString()
                                onInspectBtsInDb(query)
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 38.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Storage, contentDescription = null, tint = DarkSlate900, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isCs) "Detail / Upravit v DB" else "View / Edit in DB",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = DarkSlate900
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                autoFollow = false
                                mapViewInstance?.controller?.animateTo(GeoPoint(site.latitude, site.longitude))
                            },
                            modifier = Modifier.heightIn(min = 38.dp),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(imageVector = Icons.Default.MyLocation, contentDescription = if (isCs) "Vycentrovat" else "Center", modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }

        // Selected Replay Point Inspector Card (from tapping any point on track, marker, or deep-linking from History)
        if (selectedBtsSite == null) {
            selectedReplayPoint?.let { pt ->
                val tf = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
                Card(
                    modifier = Modifier
                        .padding(start = 12.dp, bottom = 78.dp, end = 76.dp)
                        .align(Alignment.BottomStart)
                        .testTag("selected_replay_point_card"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSlate800.copy(alpha = 0.97f)),
                    border = BorderStroke(1.2.dp, CyanTertiary)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val ptNumber = (replayRecords?.indexOfFirst { it.id == pt.id } ?: -1).let { if (it >= 0) it + 1 else pt.id }
                            val ptLabel = if (isCs) "Bod" else "Point"
                            val cleanNote = pt.waypointNote?.takeIf { it.isNotBlank() }
                            Text(
                                text = cleanNote?.let { "★ $it ($ptLabel #$ptNumber • ${tf.format(Date(pt.timestampMs))})" }
                                    ?: "$ptLabel #$ptNumber (${tf.format(Date(pt.timestampMs))})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = CyanTertiary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = {
                                selectedReplayPoint = null
                                onClearFocusedPoint()
                            }, modifier = Modifier.size(36.dp)) {
                                Icon(imageVector = Icons.Default.Close, contentDescription = if (isCs) "Zavřít" else "Close", tint = TextSecondaryDark, modifier = Modifier.size(16.dp))
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        val s1Op = shortMapOperatorName(pt.sim1Operator)
                        val s1Sinr = pt.sim1Sinr?.let { String.format(Locale.US, " SINR %.0fdB", it) } ?: ""
                        Text(
                            text = "S1 $s1Op (${pt.sim1NetworkGen} ${pt.sim1Band}): ${pt.sim1Rsrp ?: "N/A"} dBm$s1Sinr • PCI ${if (pt.sim1Pci >= 0) pt.sim1Pci else "—"}",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            fontFamily = FontFamily.Monospace,
                            color = TextPrimaryDark
                        )
                        val hasSim2Row = pt.sim2Rsrp != null || (
                            pt.sim2Operator.isNotBlank() &&
                                !pt.sim2Operator.equals("No SIM", ignoreCase = true) &&
                                !pt.sim2Operator.equals("Žádná SIM", ignoreCase = true) &&
                                !pt.sim2Operator.equals("N/A", ignoreCase = true)
                            )
                        if (hasSim2Row) {
                            val s2Op = shortMapOperatorName(pt.sim2Operator.ifBlank { "SIM 2" })
                            val s2Sinr = pt.sim2Sinr?.let { String.format(Locale.US, " SINR %.0fdB", it) } ?: ""
                            Text(
                                text = "S2 $s2Op (${pt.sim2NetworkGen} ${pt.sim2Band}): ${pt.sim2Rsrp ?: "N/A"} dBm$s2Sinr • PCI ${if (pt.sim2Pci >= 0) pt.sim2Pci else "—"}",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                fontFamily = FontFamily.Monospace,
                                color = TextPrimaryDark
                            )
                        }

                        val btsInfo = listOfNotNull(
                            pt.sim1BtsLocation?.let { loc ->
                                val d = pt.sim1BtsDistanceM?.let { " (${BtsGeoUtils.formatDistance(it)})" } ?: ""
                                "S1 BTS: $loc$d"
                            },
                            pt.sim2BtsLocation?.let { loc ->
                                val d = pt.sim2BtsDistanceM?.let { " (${BtsGeoUtils.formatDistance(it)})" } ?: ""
                                "S2 BTS: $loc$d"
                            }
                        )
                        if (btsInfo.isNotEmpty()) {
                            Text(
                                text = btsInfo.joinToString(" | "),
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                color = EmeraldSignal,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.height(3.dp))
                        val hasValidPdop = pt.satellitesUsedInFix >= 4 && pt.pdop > 0f && pt.pdop < 9.0f
                        val pdopText = if (hasValidPdop) String.format(Locale.US, "%.2f", pt.pdop) else "—"
                        Text(
                            text = String.format(
                                Locale.US,
                                "%.5f, %.5f • ±%.1fm • %.1f km/h • Sat %d/%d • PDOP %s • %dm",
                                pt.latitude,
                                pt.longitude,
                                pt.horizontalAccuracyM,
                                pt.speedKmh,
                                pt.satellitesUsedInFix,
                                pt.satellitesInView,
                                pdopText,
                                pt.altitudeMsl.toInt()
                            ),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = TextSecondaryDark
                        )
                    }
                }
            }
        }

        // Bottom Right Floating Map Controls (+ / -, Auto-follow, Recenter)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (replayRecords == null && activeMode != MapVisualizationMode.BTS_ONLY) {
                SmallFloatingActionButton(
                    onClick = { autoFollow = !autoFollow },
                    containerColor = if (autoFollow) EmeraldSignal else DarkSlate800,
                    contentColor = if (autoFollow) DarkSlate900 else TextSecondaryDark,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = if (autoFollow) Icons.Default.GpsFixed else Icons.Default.GpsNotFixed,
                        contentDescription = if (isCs) "Automatické sledování polohy" else "Auto-Follow Position",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSlate800.copy(alpha = 0.95f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { mapViewInstance?.controller?.zoomIn() },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = "Zoom In", tint = TextPrimaryDark, modifier = Modifier.size(20.dp))
                    }
                    HorizontalDivider(color = DarkSlate700, modifier = Modifier.width(36.dp))
                    IconButton(
                        onClick = { mapViewInstance?.controller?.zoomOut() },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Remove, contentDescription = "Zoom Out", tint = TextPrimaryDark, modifier = Modifier.size(20.dp))
                    }
                }
            }

            FloatingActionButton(
                onClick = {
                    val target = when {
                        focusedReplayPoint != null && (focusedReplayPoint.latitude != 0.0 || focusedReplayPoint.longitude != 0.0) ->
                            GeoPoint(focusedReplayPoint.latitude, focusedReplayPoint.longitude)
                        replayRecords != null && replayRecords.isNotEmpty() ->
                            replayRecords.firstOrNull { it.latitude != 0.0 || it.longitude != 0.0 }?.let { GeoPoint(it.latitude, it.longitude) }
                        gnss.latitude != 0.0 || gnss.longitude != 0.0 ->
                            GeoPoint(gnss.latitude, gnss.longitude)
                        liveTrail.isNotEmpty() ->
                            GeoPoint(liveTrail.last().latitude, liveTrail.last().longitude)
                        else -> null
                    }
                    target?.let { mapViewInstance?.controller?.animateTo(it) }
                },
                modifier = Modifier
                    .size(44.dp)
                    .testTag("recenter_map_button"),
                containerColor = CyanTertiary,
                contentColor = DarkSlate900,
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(imageVector = Icons.Default.MyLocation, contentDescription = if (isCs) "Vycentrovat" else "Recenter", modifier = Modifier.size(20.dp))
            }
        }

        if (focusedIncident != null && selectedBtsSite == null && selectedReplayPoint == null) {
            Card(
                modifier = Modifier
                    .padding(start = 12.dp, bottom = if (hasBottomBanner) 78.dp else 24.dp, end = 76.dp)
                    .align(Alignment.BottomStart)
                    .testTag("focused_incident_card"),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSlate800.copy(alpha = 0.96f)),
                border = BorderStroke(1.2.dp, RoseCritical)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = if (isCs) focusedIncident.titleCs else focusedIncident.titleEn,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = RoseCritical
                        )
                        Text(
                            text = if (isCs) focusedIncident.detailCs else focusedIncident.detailEn,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = TextSecondaryDark,
                            maxLines = 2
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(onClick = onClearFocusedIncident, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = if (isCs) "Zavřít" else "Close", tint = TextSecondaryDark)
                    }
                }
            }
        }

        if (handoverMarkers.isNotEmpty() && selectedBtsSite == null && selectedReplayPoint == null && focusedIncident == null) {
            Card(
                modifier = Modifier
                    .padding(start = 12.dp, bottom = if (hasBottomBanner) 78.dp else 24.dp, end = 76.dp)
                    .align(Alignment.BottomStart),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSlate800.copy(alpha = 0.96f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isCs) "Piny předání (HO): ${handoverMarkers.size}" else "Handover pins: ${handoverMarkers.size}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = Purple5G
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(onClick = onClearHandoverMarkers, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = TextSecondaryDark)
                    }
                }
            }
        }

        if (focusedBts != null && selectedBtsSite == null && selectedReplayPoint == null && focusedIncident == null && handoverMarkers.isEmpty()) {
            Card(
                modifier = Modifier
                    .padding(start = 12.dp, bottom = if (hasBottomBanner) 78.dp else 24.dp, end = 76.dp)
                    .align(Alignment.BottomStart)
                    .testTag("focused_bts_card"),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSlate800.copy(alpha = 0.96f)),
                border = BorderStroke(1.dp, CyanTertiary)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(imageVector = Icons.Default.CellTower, contentDescription = null, tint = CyanTertiary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = focusedBts.third,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimaryDark,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(onClick = onClearFocusedBts, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = if (isCs) "Zavřít" else "Close", tint = TextSecondaryDark)
                    }
                }
            }
        }

        // F10: Synced Session Replay Player overlay at bottom
        if (replayState != null && replayState.records.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 12.dp, end = 72.dp, bottom = 16.dp)
            ) {
                SessionReplayPlayerBar(
                    state = replayState,
                    isCs = isCs,
                    onTogglePlay = onToggleReplayPlay,
                    onSeek = onSeekReplay,
                    onCycleSpeed = onCycleReplaySpeed,
                    onClose = onCloseReplay
                )
            }
        }
    }

    // A7: OSM-policy-compliant Offline Maps & Tile Cache Dialog (replaces bulk download)
    if (showOfflineDownloadDialog) {
        val cacheSizeMb = OfflineMapManager.getTotalCacheSizeBytes(context) / (1024.0 * 1024.0)
        AlertDialog(
            onDismissRequest = { showOfflineDownloadDialog = false },
            containerColor = DarkSlate800,
            title = {
                Text(
                    text = if (isCs) "Offline mapy & cache" else "Offline Maps & Cache",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isCs) "Pouze offline mapa" else "Offline map only",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimaryDark
                            )
                            Text(
                                text = if (isCs) "Nestahovat nové dlaždice ze sítě" else "Do not fetch new online map tiles",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondaryDark
                            )
                        }
                        Switch(
                            checked = offlineMapOnly,
                            onCheckedChange = onToggleOfflineMapOnly,
                            modifier = Modifier.testTag("map_dialog_offline_only_switch")
                        )
                    }

                    HorizontalDivider(color = DarkSlate700)

                    Text(
                        text = if (isCs) "Ukládat prohlížené dlaždice (max velikost)" else "Cache viewed tiles (max size)",
                        style = MaterialTheme.typography.labelLarge,
                        color = CyanTertiary
                    )
                    Text(
                        text = if (isCs) {
                            String.format(Locale.US, "Obsazeno v cache: %.1f MB / %d MB", cacheSizeMb, offlineTileCacheMaxMb)
                        } else {
                            String.format(Locale.US, "Cache used: %.1f MB / %d MB", cacheSizeMb, offlineTileCacheMaxMb)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryDark
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(200, 500, 1000).forEach { mb ->
                            FilterChip(
                                selected = offlineTileCacheMaxMb == mb,
                                onClick = { onSelectTileCacheMaxMb(mb) },
                                label = { Text("${mb} MB") }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { onClearOfflineCache() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isCs) "Vyčistit cache dlaždic" else "Clear Tile Cache")
                    }

                    HorizontalDivider(color = DarkSlate700)

                    Text(
                        text = if (isCs) "Importovaná offline mapa (.mbtiles / .sqlite)" else "Imported Offline Map (.mbtiles / .sqlite)",
                        style = MaterialTheme.typography.labelLarge,
                        color = CyanTertiary
                    )
                    if (importedMbtilesPath.isNotBlank()) {
                        Text(
                            text = if (isCs) "Aktivní: ${importedMbtilesName.ifBlank { importedMbtilesPath }}" else "Active: ${importedMbtilesName.ifBlank { importedMbtilesPath }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldSignal
                        )
                        OutlinedButton(
                            onClick = { onClearMbtiles() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (isCs) "Odebrat importovanou mapu" else "Remove Imported Map", color = RoseCritical)
                        }
                    } else {
                        Text(
                            text = if (isCs) "Žádná lokální MBTiles/SQLite mapa není načtena." else "No local MBTiles/SQLite archive loaded.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondaryDark
                        )
                    }
                    Button(
                        onClick = {
                            showOfflineDownloadDialog = false
                            onImportMbtiles()
                        },
                        modifier = Modifier.fillMaxWidth().testTag("map_dialog_import_mbtiles_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary, contentColor = DarkSlate900)
                    ) {
                        Text(
                            text = if (isCs) "Importovat offline mapu (.mbtiles/.sqlite)" else "Import Offline Map (.mbtiles/.sqlite)",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = if (isCs) {
                            "Hromadné stahování dlaždic ze serverů OpenStreetMap porušuje pravidla provozu OSM. Pro plně offline provoz importujte legální MBTiles archiv (MapTiler, Protomaps, BBBike, Geofabrik nebo vlastní export z QGIS/MOBAC)."
                        } else {
                            "Bulk tile scraping from OpenStreetMap servers violates the OSM Tile Usage Policy. For full offline operation, import a legal MBTiles archive (MapTiler, Protomaps, BBBike, Geofabrik, or QGIS/MOBAC)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryDark
                    )
                    TextButton(
                        onClick = { uriHandler.openUri("https://operations.osmfoundation.org/policies/tiles/") },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            text = if (isCs) "Pravidla používání dlaždic OSM (operations.osmfoundation.org)" else "OSM Tile Usage Policy (operations.osmfoundation.org)",
                            style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.Underline),
                            color = CyanTertiary
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showOfflineDownloadDialog = false }) {
                    Text(if (isCs) "Zavřít" else "Close")
                }
            }
        )
    }
}

@Composable
private fun ModeButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) BlueSatellite else Color.Transparent,
            contentColor = if (selected) Color.White else TextSecondaryDark
        ),
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun LegendRow(color: Color, text: String) {
    Row(
        modifier = Modifier.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, RoundedCornerShape(4.dp))
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = text, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = TextPrimaryDark)
    }
}
