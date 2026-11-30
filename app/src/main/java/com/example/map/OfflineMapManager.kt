package com.example.map

import android.content.Context
import com.example.model.OfflineRegionMetadata
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.cachemanager.CacheManager
import org.osmdroid.util.BoundingBox
import org.osmdroid.views.MapView
import java.io.File
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/**
 * F14: Offline map tile estimation, download via OSMDroid CacheManager (limit 20,000 tiles/region),
 * and downloaded region metadata management in SharedPreferences.
 */
object OfflineMapManager {
    const val MAX_TILES_PER_REGION = 20_000
    const val OFFLINE_MIN_ZOOM = 10
    const val OFFLINE_MAX_ZOOM = 16
    private const val PREFS_NAME = "signal_logger_offline_regions"
    private const val KEY_REGIONS = "regions_json_v1"
    private const val AVG_TILE_BYTES = 22_000L

    data class TileEstimate(
        val tileCount: Int,
        val estimatedBytes: Long,
        val exceedsLimit: Boolean
    )

    fun estimateTileCount(
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
        minZoom: Int = OFFLINE_MIN_ZOOM,
        maxZoom: Int = OFFLINE_MAX_ZOOM
    ): TileEstimate {
        val loLat = minOf(minLat, maxLat).coerceIn(-85.0511, 85.0511)
        val hiLat = maxOf(minLat, maxLat).coerceIn(-85.0511, 85.0511)
        val loLon = minOf(minLon, maxLon).coerceIn(-180.0, 180.0)
        val hiLon = maxOf(minLon, maxLon).coerceIn(-180.0, 180.0)
        var total = 0L
        for (z in minZoom.coerceIn(0, 19)..maxZoom.coerceIn(minZoom, 19)) {
            val xMin = lonToTileX(loLon, z)
            val xMax = lonToTileX(hiLon, z)
            val yMin = latToTileY(hiLat, z)
            val yMax = latToTileY(loLat, z)
            val cols = (xMax - xMin + 1).coerceAtLeast(1)
            val rows = (yMax - yMin + 1).coerceAtLeast(1)
            total += cols.toLong() * rows.toLong()
            if (total > 1_000_000L) break
        }
        val clamped = total.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        return TileEstimate(
            tileCount = clamped,
            estimatedBytes = clamped.toLong() * AVG_TILE_BYTES,
            exceedsLimit = clamped > MAX_TILES_PER_REGION
        )
    }

    private fun lonToTileX(lon: Double, zoom: Int): Int {
        val n = 1 shl zoom
        return floor((lon + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)
    }

    private fun latToTileY(lat: Double, zoom: Int): Int {
        val latRad = Math.toRadians(lat)
        val n = 1 shl zoom
        val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
        return floor(y).toInt().coerceIn(0, n - 1)
    }

    fun getSavedRegions(context: Context): List<OfflineRegionMetadata> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_REGIONS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                OfflineRegionMetadata(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    minLat = o.optDouble("minLat"),
                    maxLat = o.optDouble("maxLat"),
                    minLon = o.optDouble("minLon"),
                    maxLon = o.optDouble("maxLon"),
                    minZoom = o.optInt("minZoom", OFFLINE_MIN_ZOOM),
                    maxZoom = o.optInt("maxZoom", OFFLINE_MAX_ZOOM),
                    tileCount = o.optInt("tileCount", 0),
                    sizeBytes = o.optLong("sizeBytes", 0L),
                    downloadedAtMs = o.optLong("downloadedAtMs", 0L)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveRegions(context: Context, regions: List<OfflineRegionMetadata>) {
        val arr = JSONArray()
        for (r in regions) {
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("name", r.name)
                    put("minLat", r.minLat)
                    put("maxLat", r.maxLat)
                    put("minLon", r.minLon)
                    put("maxLon", r.maxLon)
                    put("minZoom", r.minZoom)
                    put("maxZoom", r.maxZoom)
                    put("tileCount", r.tileCount)
                    put("sizeBytes", r.sizeBytes)
                    put("downloadedAtMs", r.downloadedAtMs)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_REGIONS, arr.toString())
            .apply()
    }

    fun deleteRegion(context: Context, regionId: String) {
        val remaining = getSavedRegions(context).filterNot { it.id == regionId }
        saveRegions(context, remaining)
    }

    fun getTotalCacheSizeBytes(context: Context): Long {
        val tileDir = Configuration.getInstance().osmdroidTileCache
            ?: File(File(context.cacheDir, "osmdroid"), "tiles")
        return folderSize(tileDir)
    }

    fun clearAllTileCache(context: Context) {
        val tileDir = Configuration.getInstance().osmdroidTileCache
            ?: File(File(context.cacheDir, "osmdroid"), "tiles")
        try {
            tileDir.deleteRecursively()
            tileDir.mkdirs()
        } catch (_: Exception) {}
        saveRegions(context, emptyList())
    }

    private fun folderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { folderSize(it) } ?: 0L
    }

    fun downloadBoundingBox(
        context: Context,
        mapView: MapView,
        regionName: String,
        bbox: BoundingBox,
        minZoom: Int = OFFLINE_MIN_ZOOM,
        maxZoom: Int = OFFLINE_MAX_ZOOM,
        onProgress: (downloaded: Int, total: Int) -> Unit,
        onComplete: (Result<OfflineRegionMetadata>) -> Unit
    ) {
        val est = estimateTileCount(bbox.latSouth, bbox.latNorth, bbox.lonWest, bbox.lonEast, minZoom, maxZoom)
        if (est.exceedsLimit) {
            onComplete(Result.failure(IllegalArgumentException("Region exceeds $MAX_TILES_PER_REGION tile limit (${est.tileCount})")))
            return
        }
        try {
            val cacheBefore = getTotalCacheSizeBytes(context)
            val cacheManager = CacheManager(mapView)
            cacheManager.downloadAreaAsync(
                context,
                bbox,
                minZoom,
                maxZoom,
                object : CacheManager.CacheManagerCallback {
                    override fun onTaskComplete() {
                        val cacheAfter = getTotalCacheSizeBytes(context)
                        val deltaBytes = (cacheAfter - cacheBefore).coerceAtLeast(est.estimatedBytes)
                        val meta = OfflineRegionMetadata(
                            id = UUID.randomUUID().toString(),
                            name = regionName,
                            minLat = bbox.latSouth,
                            maxLat = bbox.latNorth,
                            minLon = bbox.lonWest,
                            maxLon = bbox.lonEast,
                            minZoom = minZoom,
                            maxZoom = maxZoom,
                            tileCount = est.tileCount,
                            sizeBytes = deltaBytes,
                            downloadedAtMs = System.currentTimeMillis()
                        )
                        val updated = getSavedRegions(context) + meta
                        saveRegions(context, updated)
                        onComplete(Result.success(meta))
                    }

                    override fun updateProgress(progress: Int, currentZoomLevel: Int, zoomMin: Int, zoomMax: Int) {
                        onProgress(progress, est.tileCount)
                    }

                    override fun downloadStarted() {
                        onProgress(0, est.tileCount)
                    }

                    override fun setPossibleTilesInArea(total: Int) {
                        onProgress(0, total)
                    }

                    override fun onTaskFailed(errors: Int) {
                        onComplete(Result.failure(IllegalStateException("Tile download errors: $errors")))
                    }
                }
            )
        } catch (t: Throwable) {
            onComplete(Result.failure(t))
        }
    }
}
