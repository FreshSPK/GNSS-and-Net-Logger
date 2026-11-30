package com.example.backup

import android.content.Context
import com.example.data.db.AppDatabase
import com.example.data.db.LogSession
import com.example.data.db.TelemetryDao
import com.example.data.db.TelemetryRecord
import com.example.security.CryptoVaultManager
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * F15: Full backup (DB + SharedPreferences ZIP after PRAGMA wal_checkpoint(FULL), optional F18 AES-256)
 * + validated restore + single-session CSV import back into History.
 */
object AppBackupManager {

    sealed class RestoreResult {
        data class Success(val sourceDbVersion: Int) : RestoreResult()
        data object NeedsPassword : RestoreResult()
        data class Error(val message: String) : RestoreResult()
    }

    fun exportFullBackupZip(
        context: Context,
        outputStream: OutputStream,
        password: String? = null
    ) {
        val appCtx = context.applicationContext
        val db = AppDatabase.getInstance(appCtx)
        db.checkpointWal()

        val dbFile = appCtx.getDatabasePath(AppDatabase.DB_NAME)
        val zipOutBytes = ByteArrayOutputStream()
        ZipOutputStream(zipOutBytes).use { zos ->
            val meta = JSONObject().apply {
                put("appVersion", "1.10")
                put("dbVersion", AppDatabase.CURRENT_DB_VERSION)
                put("exportedAtMs", System.currentTimeMillis())
                put("isEncryptedDb", AppDatabase.isSqlCipherHeader(dbFile))
            }.toString()
            zos.putNextEntry(ZipEntry("meta.json"))
            zos.write(meta.toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()

            if (dbFile.exists()) {
                zos.putNextEntry(ZipEntry(AppDatabase.DB_NAME))
                dbFile.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
            val walFile = File("${dbFile.absolutePath}-wal")
            if (walFile.exists() && walFile.length() > 0L) {
                zos.putNextEntry(ZipEntry("${AppDatabase.DB_NAME}-wal"))
                walFile.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }

            val prefsDir = File(appCtx.applicationInfo.dataDir, "shared_prefs")
            listOf(
                "signal_logger_prefs.xml",
                "signal_logger_ta_cal.xml",
                "signal_logger_offline_regions.xml"
            ).forEach { prefFileName ->
                val f = File(prefsDir, prefFileName)
                if (f.exists()) {
                    zos.putNextEntry(ZipEntry("shared_prefs/$prefFileName"))
                    f.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }

        CryptoVaultManager.writeArchiveAuto(zipOutBytes.toByteArray(), password, outputStream)
    }

    fun restoreFullBackupZip(
        context: Context,
        inputStream: InputStream,
        password: String? = null
    ): RestoreResult {
        val appCtx = context.applicationContext
        val plainZipBytes = try {
            CryptoVaultManager.readArchiveBytes(inputStream, password)
        } catch (se: SecurityException) {
            if (se.message == "ENCRYPTED_BACKUP_NEEDS_PASSWORD") {
                return RestoreResult.NeedsPassword
            }
            return RestoreResult.Error(se.message ?: "Decryption failed")
        } catch (t: Throwable) {
            return RestoreResult.Error(t.message ?: "Invalid or corrupt archive")
        }

        val entries = LinkedHashMap<String, ByteArray>()
        try {
            ZipInputStream(ByteArrayInputStream(plainZipBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val name = entry.name
                        if (!name.contains("..")) {
                            entries[name] = zis.readBytes()
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } catch (t: Throwable) {
            return RestoreResult.Error(t.message ?: "Not a valid ZIP backup")
        }

        val metaBytes = entries["meta.json"] ?: return RestoreResult.Error("Missing meta.json in backup")
        val dbBytes = entries[AppDatabase.DB_NAME] ?: return RestoreResult.Error("Missing database file in backup")
        val dbVersion = try {
            JSONObject(String(metaBytes, StandardCharsets.UTF_8)).optInt("dbVersion", -1)
        } catch (_: Exception) {
            -1
        }
        if (dbVersion <= 0 || dbVersion > AppDatabase.CURRENT_DB_VERSION) {
            return RestoreResult.Error("Incompatible DB version ($dbVersion > ${AppDatabase.CURRENT_DB_VERSION})")
        }

        // Create safety pre-restore backup before touching live DB
        AppDatabase.closeInstance()
        val dbFile = appCtx.getDatabasePath(AppDatabase.DB_NAME)
        val safetyDir = File(appCtx.filesDir, "pre_restore_backup").apply { mkdirs() }
        if (dbFile.exists()) {
            val safeFile = File(safetyDir, "${AppDatabase.DB_NAME}_${System.currentTimeMillis()}.bak")
            dbFile.copyTo(safeFile, overwrite = true)
        }

        // Clean existing WAL/SHM and write restored DB
        dbFile.parentFile?.mkdirs()
        File("${dbFile.absolutePath}-wal").delete()
        File("${dbFile.absolutePath}-shm").delete()
        dbFile.writeBytes(dbBytes)
        entries["${AppDatabase.DB_NAME}-wal"]?.let { walBytes ->
            File("${dbFile.absolutePath}-wal").writeBytes(walBytes)
        }

        val prefsDir = File(appCtx.applicationInfo.dataDir, "shared_prefs").apply { mkdirs() }
        for ((name, bytes) in entries) {
            if (name.startsWith("shared_prefs/") && name.endsWith(".xml")) {
                val targetName = name.removePrefix("shared_prefs/").substringAfterLast('/')
                if (targetName.isNotBlank()) {
                    File(prefsDir, targetName).writeBytes(bytes)
                }
            }
        }
        return RestoreResult.Success(dbVersion)
    }

    /**
     * F15: Imports a single CSV session exported by Exporter back into Room DB.
     */
    suspend fun importSessionFromCsv(
        inputStream: InputStream,
        defaultTitle: String,
        telemetryDao: TelemetryDao
    ): Result<Long> {
        return try {
            val reader = BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8))
            var sessionTitle = defaultTitle
            var headerCols: List<String>? = null
            val colIndex = HashMap<String, Int>()
            val parsedRecords = mutableListOf<TelemetryRecord>()

            reader.useLines { lines ->
                for (rawLine in lines) {
                    val line = rawLine.trimEnd('\r', '\n')
                    if (line.isBlank()) continue
                    if (line.startsWith("#")) {
                        val marker = "# Session:"
                        val idx = line.indexOf(marker)
                        if (idx >= 0) {
                            val rawTitle = line.substring(idx + marker.length).trim()
                            val clean = rawTitle.replace(Regex("""\s*\(ID:\s*\d+\)\s*$"""), "").trim()
                            if (clean.isNotBlank()) sessionTitle = "$clean (Import)"
                        }
                        continue
                    }
                    val fields = parseCsvRow(line)
                    if (headerCols == null) {
                        headerCols = fields
                        fields.forEachIndexed { index, col -> colIndex[col.trim()] = index }
                        if (!colIndex.containsKey("TimestampMs") && !colIndex.containsKey("TimestampIso")) {
                            return Result.failure(IllegalArgumentException("Unrecognized CSV header"))
                        }
                        continue
                    }
                    fun str(name: String): String =
                        colIndex[name]?.let { fields.getOrNull(it) }?.let(::unescapeImportedCell).orEmpty()
                    fun dbl(name: String): Double? = str(name).toDoubleOrNull()?.takeIf { it.isFinite() }
                    fun flt(name: String): Float? = str(name).toFloatOrNull()?.takeIf { it.isFinite() }
                    fun intVal(name: String): Int? = str(name).toIntOrNull()
                    fun lngVal(name: String): Long? = str(name).toLongOrNull()

                    val tsMs = lngVal("TimestampMs") ?: parseIsoMs(str("TimestampIso")) ?: continue
                    val wpNote = str("WaypointNote").takeIf { it.isNotBlank() }
                    val wpType = str("WaypointType").ifBlank { if (wpNote != null) "MANUAL" else "" }

                    parsedRecords.add(
                        TelemetryRecord(
                            sessionId = 0L,
                            timestampMs = tsMs,
                            latitude = dbl("Latitude") ?: 0.0,
                            longitude = dbl("Longitude") ?: 0.0,
                            altitudeMsl = dbl("AltMsl_m") ?: 0.0,
                            altitudeWgs84 = dbl("AltWgs84_m") ?: 0.0,
                            speedKmh = flt("Speed_kmh") ?: 0f,
                            speedMs = flt("Speed_ms") ?: 0f,
                            bearingDeg = flt("Bearing_deg") ?: 0f,
                            horizontalAccuracyM = flt("HAcc_m") ?: 0f,
                            verticalAccuracyM = flt("VAcc_m") ?: 0f,
                            satellitesInView = intVal("SatsInView") ?: 0,
                            satellitesUsedInFix = intVal("SatsUsed") ?: 0,
                            pdop = flt("PDOP") ?: 0f,
                            hdop = flt("HDOP") ?: 0f,
                            vdop = flt("VDOP") ?: 0f,
                            dualFrequencyRatioPct = flt("DualFreqPct") ?: 0f,
                            agcInterferenceScore = flt("AgcScore") ?: 0f,
                            constellationBreakdown = str("Constellations"),
                            rawDopplerHz = flt("RawDoppler_Hz"),
                            sim1Operator = str("Sim1Operator"),
                            sim1Plmn = str("Sim1PLMN").ifBlank { "N/A" },
                            sim1NetworkGen = str("Sim1Tech"),
                            sim1TacLac = str("Sim1TAC"),
                            sim1CellId = str("Sim1CellId"),
                            sim1EnbOrGnb = str("Sim1eNodeB_gNodeB"),
                            sim1SectorId = str("Sim1Sector"),
                            sim1Pci = intVal("Sim1PCI") ?: 0,
                            sim1Arfcn = intVal("Sim1ARFCN") ?: 0,
                            sim1Band = str("Sim1Band"),
                            sim1Rsrp = intVal("Sim1RSRP_dBm"),
                            sim1Rsrq = intVal("Sim1RSRQ_dB"),
                            sim1Rssi = intVal("Sim1RSSI_dBm"),
                            sim1Sinr = flt("Sim1SINR_dB"),
                            sim1SsRsrp = intVal("Sim1SS_RSRP"),
                            sim1SsRsrq = null,
                            sim1SsSinr = flt("Sim1SS_SINR"),
                            sim1CsiRsrp = null,
                            sim1CsiRsrq = null,
                            sim1CsiSinr = null,
                            sim1TimingAdvance = intVal("Sim1TA"),
                            sim1EstimatedDistanceM = dbl("Sim1EstDist_m"),
                            sim2Operator = str("Sim2Operator"),
                            sim2Plmn = str("Sim2PLMN").ifBlank { "N/A" },
                            sim2NetworkGen = str("Sim2Tech"),
                            sim2TacLac = str("Sim2TAC"),
                            sim2CellId = str("Sim2CellId"),
                            sim2EnbOrGnb = str("Sim2eNodeB_gNodeB"),
                            sim2SectorId = str("Sim2Sector"),
                            sim2Pci = intVal("Sim2PCI") ?: 0,
                            sim2Arfcn = intVal("Sim2ARFCN") ?: 0,
                            sim2Band = str("Sim2Band"),
                            sim2Rsrp = intVal("Sim2RSRP_dBm"),
                            sim2Rsrq = intVal("Sim2RSRQ_dB"),
                            sim2Rssi = intVal("Sim2RSSI_dBm"),
                            sim2Sinr = flt("Sim2SINR_dB"),
                            sim2TimingAdvance = intVal("Sim2TA"),
                            sim2EstimatedDistanceM = dbl("Sim2EstDist_m"),
                            bestNeighborRsrp = intVal("BestNeighborRSRP"),
                            neighborServingDeltaDb = intVal("NeighborDelta_dB"),
                            pressureHpa = flt("Pressure_hPa"),
                            seaLevelPressureHpa = flt("SeaLevelPressure_hPa"),
                            baroRelativeAltM = flt("BaroAlt_m"),
                            batteryTempC = flt("BatteryTemp_C"),
                            batteryLevelPct = intVal("BatteryLevel_pct"),
                            pingRttMs = lngVal("Ping_ms"),
                            pingPacketLoss = false,
                            nmeaSentence = str("NmeaSentence").takeIf { it.isNotBlank() },
                            waypointNote = wpNote,
                            waypointType = wpType,
                            uniqueSatellitesInView = intVal("UniqueSatsInView") ?: 0,
                            uniqueSatellitesUsed = intVal("UniqueSatsUsed") ?: 0,
                            usedSatellitesDetail = str("UsedSatellites"),
                            visibleSatellitesDetail = str("VisibleSatellites"),
                            sim1CaSummary = str("Sim1CA"),
                            sim2CaSummary = str("Sim2CA"),
                            sim1BtsLocation = str("Sim1BtsLocation"),
                            sim1BtsDistanceM = dbl("Sim1BtsDistance_m"),
                            sim1BtsAzimuthDeg = flt("Sim1BtsAzimuth_deg"),
                            sim2BtsLocation = str("Sim2BtsLocation"),
                            sim2BtsDistanceM = dbl("Sim2BtsDistance_m"),
                            sim2BtsAzimuthDeg = flt("Sim2BtsAzimuth_deg"),
                            securityRiskScore = intVal("SecurityRiskScore"),
                            securityStatus = str("SecurityStatus"),
                            securityGnssRisk = intVal("GnssRiskScore"),
                            securityRfRisk = intVal("RfRiskScore"),
                            securityTimeRisk = intVal("TimeRiskScore"),
                            gnssMinusNtpMs = lngVal("GnssMinusNtpMs"),
                            sim1TaVsBtsDeltaM = dbl("Sim1TaVsBtsDelta_m"),
                            sim1RsrpResidualDb = intVal("Sim1RsrpResidual_dB"),
                            sim1RssiRsrpGapDb = intVal("Sim1RssiRsrpGap_dB"),
                            securityAlertsSummary = str("SecurityAlertsSummary")
                        )
                    )
                }
            }

            if (parsedRecords.isEmpty()) {
                return Result.failure(IllegalArgumentException("CSV contains no telemetry rows"))
            }

            parsedRecords.sortBy { it.timestampMs }
            val startMs = parsedRecords.first().timestampMs
            val endMs = parsedRecords.last().timestampMs
            var distM = 0.0
            var prevValid: TelemetryRecord? = null
            for (r in parsedRecords) {
                if (r.latitude != 0.0 || r.longitude != 0.0) {
                    if (prevValid != null) {
                        val d = com.example.bts.BtsGeoUtils.haversineDistanceMeters(
                            prevValid.latitude, prevValid.longitude, r.latitude, r.longitude
                        )
                        if (d in 0.0..5000.0) distM += d
                    }
                    prevValid = r
                }
            }
            val rsrps = parsedRecords.mapNotNull { it.sim1Rsrp }
            val avgRsrp = if (rsrps.isNotEmpty()) rsrps.average() else null
            val maxSpd = parsedRecords.maxOfOrNull { it.speedKmh.toDouble() } ?: 0.0
            val op1 = parsedRecords.firstOrNull { it.sim1Operator.isNotBlank() }?.sim1Operator.orEmpty()
            val tech1 = parsedRecords.firstOrNull { it.sim1NetworkGen.isNotBlank() }?.sim1NetworkGen.orEmpty()
            val band1 = parsedRecords.firstOrNull { it.sim1Band.isNotBlank() }?.sim1Band.orEmpty()

            val newSessionId = telemetryDao.insertSession(
                LogSession(
                    title = sessionTitle,
                    startTimeMs = startMs,
                    endTimeMs = endMs,
                    pointCount = parsedRecords.size,
                    distanceMeters = distM,
                    maxSpeedKmh = maxSpd,
                    operatorSummary = op1,
                    primaryTech = tech1,
                    primaryBand = band1,
                    avgRsrp = avgRsrp
                )
            )
            for (chunk in parsedRecords.map { it.copy(sessionId = newSessionId) }.chunked(500)) {
                telemetryDao.insertRecords(chunk)
            }
            Result.success(newSessionId)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun parseCsvRow(line: String): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    cur.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        result.add(cur.toString())
                        cur.setLength(0)
                    }
                    else -> cur.append(ch)
                }
            }
            i++
        }
        result.add(cur.toString())
        return result
    }

    private fun unescapeImportedCell(cell: String): String {
        val s = cell.trim()
        return if (s.length >= 2 && s[0] == '\'' && s[1] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            s.substring(1)
        } else {
            s
        }
    }

    private fun parseIsoMs(iso: String): Long? {
        if (iso.isBlank()) return null
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            sdf.parse(iso)?.time
        } catch (_: Exception) {
            null
        }
    }
}
