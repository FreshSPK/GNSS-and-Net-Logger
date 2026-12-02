package com.example.map

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.OfflineRegionMetadata
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.config.Configuration
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/**
 * F14 / A7: Offline map cache management & legal SAF import of local .mbtiles / .sqlite archives.
 * Bulk downloading from tile.openstreetmap.org via CacheManager was removed in v1.11 to comply
 * with the OpenStreetMap Tile Usage Policy.
 */
object OfflineMapManager {
    const val MAX_TILES_PER_REGION = 20_000
    const val OFFLINE_MIN_ZOOM = 10
    const val OFFLINE_MAX_ZOOM = 16
    private const val PREFS_NAME = "signal_logger_offline_regions"
    private const val KEY_REGIONS = "regions_json_v1"
    private const val AVG_TILE_BYTES = 22_000L
    private const val OFFLINE_MAPS_DIR = "offline_maps"
    private const val MAX_MBTILES_BYTES = 4L * 1024L * 1024L * 1024L // 4 GiB cap

    data class TileEstimate(
        val tileCount: Int,
        val estimatedBytes: Long,
        val exceedsLimit: Boolean
    )

    data class ImportedMbtilesInfo(
        val path: String,
        val name: String,
        val minZoom: Int,
        val maxZoom: Int,
        val format: String,
        val tileCount: Int,
        val providerName: String? = null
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

    /**
     * A7: Copies a user-selected .mbtiles or .sqlite tile archive via SAF into filesDir/offline_maps/,
     * validates SQLite header + tiles table, and returns parsed metadata.
     */
    fun importMbtilesFromUri(context: Context, uri: Uri): Result<ImportedMbtilesInfo> {
        val mapsDir = File(context.filesDir, OFFLINE_MAPS_DIR).apply { mkdirs() }
        val displayName = resolveDisplayName(context, uri)
        val ext = when {
            displayName.endsWith(".sqlite", ignoreCase = true) -> ".sqlite"
            else -> ".mbtiles"
        }
        val safeBase = displayName
            .substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(48)
            .ifBlank { "offline_map" }
        val destFile = File(mapsDir, "${safeBase}_${System.currentTimeMillis()}$ext")

        return try {
            context.contentResolver.openInputStream(uri)?.use { ins ->
                FileOutputStream(destFile).use { fos ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = ins.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_MBTILES_BYTES) {
                            throw IllegalArgumentException("Offline map archive exceeds 4 GB limit.")
                        }
                        fos.write(buf, 0, read)
                    }
                    fos.fd.sync()
                }
            } ?: return Result.failure(IllegalStateException("Cannot open selected map file."))

            if (!hasSqliteHeader(destFile)) {
                destFile.delete()
                return Result.failure(IllegalArgumentException("File is not a valid SQLite / MBTiles archive."))
            }

            val info = readMbtilesInfo(destFile)
            if (info == null || info.tileCount <= 0) {
                destFile.delete()
                return Result.failure(IllegalArgumentException("Archive contains no tiles table or zero tiles."))
            }

            // Remove older stale archives so offline_maps stays compact
            mapsDir.listFiles()?.forEach { old ->
                if (old.absolutePath != destFile.absolutePath) {
                    runCatching { old.delete() }
                }
            }

            Result.success(info)
        } catch (t: Throwable) {
            runCatching { destFile.delete() }
            Result.failure(t)
        }
    }

    fun readMbtilesInfo(file: File): ImportedMbtilesInfo? {
        if (!file.exists() || !file.isFile || !hasSqliteHeader(file)) return null
        var db: SQLiteDatabase? = null
        return try {
            db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            val cols = mutableSetOf<String>()
            db.rawQuery("PRAGMA table_info(tiles)", null).use { c ->
                val nameIdx = c.getColumnIndex("name")
                while (c.moveToNext()) {
                    if (nameIdx >= 0) cols.add(c.getString(nameIdx).lowercase())
                }
            }
            if (cols.isEmpty()) return null

            var tileCount = 0
            db.rawQuery("SELECT COUNT(*) FROM tiles", null).use { c ->
                if (c.moveToFirst()) tileCount = c.getInt(0)
            }

            var metaName = file.nameWithoutExtension
            var minZoom = 0
            var maxZoom = 18
            var format = "png"
            var providerName: String? = null

            val hasMetadata = db.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='metadata'",
                null
            ).use { it.moveToFirst() }
            if (hasMetadata) {
                db.rawQuery("SELECT name, value FROM metadata", null).use { c ->
                    while (c.moveToNext()) {
                        val k = c.getString(0)?.lowercase() ?: continue
                        val v = c.getString(1) ?: continue
                        when (k) {
                            "name" -> if (v.isNotBlank()) metaName = v.trim()
                            "minzoom" -> v.toIntOrNull()?.let { minZoom = it.coerceIn(0, 22) }
                            "maxzoom" -> v.toIntOrNull()?.let { maxZoom = it.coerceIn(0, 22) }
                            "format" -> if (v.isNotBlank()) format = v.trim().lowercase()
                        }
                    }
                }
            } else if ("provider" in cols) {
                db.rawQuery("SELECT provider FROM tiles LIMIT 1", null).use { c ->
                    if (c.moveToFirst()) {
                        providerName = c.getString(0)?.takeIf { it.isNotBlank() }
                        if (!providerName.isNullOrBlank()) metaName = providerName!!
                    }
                }
            }

            if (maxZoom < minZoom) maxZoom = minZoom
            ImportedMbtilesInfo(
                path = file.absolutePath,
                name = metaName,
                minZoom = minZoom,
                maxZoom = maxZoom,
                format = format,
                tileCount = tileCount,
                providerName = providerName
            )
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { db?.close() }
        }
    }

    fun deleteImportedMbtiles(path: String) {
        if (path.isBlank()) return
        try {
            val f = File(path)
            if (f.exists()) f.delete()
        } catch (_: Exception) {}
    }

    private fun hasSqliteHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 16L) return false
        return try {
            val header = ByteArray(16)
            file.inputStream().use { ins ->
                if (ins.read(header) < 16) return false
            }
            String(header, 0, 15, Charsets.US_ASCII) == "SQLite format 3"
        } catch (_: Exception) {
            false
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) {
                        val name = c.getString(0)
                        if (!name.isNullOrBlank()) return name
                    }
                }
        } catch (_: Exception) {}
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "offline_map.mbtiles"
    }
}
