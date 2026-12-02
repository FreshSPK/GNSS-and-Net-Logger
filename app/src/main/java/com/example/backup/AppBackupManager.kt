package com.example.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.example.SignalLoggerApp
import com.example.data.db.AppDatabase
import com.example.data.db.LogSession
import com.example.data.db.TelemetryDao
import com.example.data.db.TelemetryRecord
import com.example.security.CryptoVaultManager
import com.example.service.TelemetryLoggingService
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * F15 + v1.11 (A1/A2/A14): Streaming full backup (decrypted DB copy + whitelisted prefs ZIP,
 * chunked AES-256-GCM PBKDF2-600k encryption) + atomic validated restore + CSV import.
 */
object AppBackupManager {

    private val PREFS_WHITELIST = setOf(
        "signal_logger_prefs.xml",
        "signal_logger_ta_cal.xml",
        "signal_logger_offline_regions.xml"
    )
    private const val MAX_ZIP_ENTRY_BYTES = 2L * 1024L * 1024L * 1024L // 2 GiB safety cap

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
        val sp = appCtx.getSharedPreferences("signal_logger_prefs", Context.MODE_PRIVATE)
        val localEncEnabled = sp.getBoolean("local_encryption_enabled", false)
        val dbFile = appCtx.getDatabasePath(AppDatabase.DB_NAME)
        val isEncryptedOnDisk = AppDatabase.isSqlCipherHeader(dbFile)

        if ((localEncEnabled || isEncryptedOnDisk) && password.isNullOrBlank()) {
            throw IllegalArgumentException(
                "Je zapnuté lokální šifrování DB – pro přenosnou zálohu musíte zadat heslo (min. ${CryptoVaultManager.MIN_BACKUP_PASSWORD_LEN} znaků)."
            )
        }
        if (!password.isNullOrBlank() && password.length < CryptoVaultManager.MIN_BACKUP_PASSWORD_LEN) {
            throw IllegalArgumentException(
                "Heslo zálohy musí mít alespoň ${CryptoVaultManager.MIN_BACKUP_PASSWORD_LEN} znaků."
            )
        }

        val db = AppDatabase.getInstance(appCtx)
        db.checkpointWal()

        val tmpDir = File(appCtx.cacheDir, "backup_tmp_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val plainDbCopy = File(tmpDir, AppDatabase.DB_NAME)
            if (dbFile.exists()) {
                val exported = AppDatabase.exportPlainCopy(appCtx, plainDbCopy)
                if (!exported) {
                    throw IllegalStateException("Nepodařilo se připravit nešifrovanou kopii databáze pro zálohu.")
                }
            }

            val plainZipFile = File(tmpDir, "backup_plain.zip")
            ZipOutputStream(BufferedOutputStream(FileOutputStream(plainZipFile), 64 * 1024)).use { zos ->
                val meta = JSONObject().apply {
                    put("appVersion", SignalLoggerApp.getAppVersionName(appCtx))
                    put("dbVersion", AppDatabase.CURRENT_DB_VERSION)
                    put("exportedAtMs", System.currentTimeMillis())
                    put("isEncryptedDb", false)
                }.toString()
                zos.putNextEntry(ZipEntry("meta.json"))
                zos.write(meta.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()

                if (plainDbCopy.exists()) {
                    zos.putNextEntry(ZipEntry(AppDatabase.DB_NAME))
                    FileInputStream(plainDbCopy).use { it.copyTo(zos, 64 * 1024) }
                    zos.closeEntry()
                }

                val prefsDir = File(appCtx.applicationInfo.dataDir, "shared_prefs")
                PREFS_WHITELIST.forEach { prefFileName ->
                    val f = File(prefsDir, prefFileName)
                    if (f.exists()) {
                        zos.putNextEntry(ZipEntry("shared_prefs/$prefFileName"))
                        FileInputStream(f).use { it.copyTo(zos, 64 * 1024) }
                        zos.closeEntry()
                    }
                }
            }

            FileInputStream(plainZipFile).use { fis ->
                CryptoVaultManager.writeArchiveStreamAuto(fis, password, outputStream)
            }
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    fun restoreFullBackupZip(
        context: Context,
        inputStream: InputStream,
        password: String? = null
    ): RestoreResult {
        if (TelemetryLoggingService.isLogging.value) {
            return RestoreResult.Error("Nejdřív ukončete probíhající záznam / Stop active recording before restoring.")
        }

        val appCtx = context.applicationContext
        val tmpDir = File(appCtx.cacheDir, "restore_tmp_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val plainZipFile = File(tmpDir, "archive.zip")
            try {
                CryptoVaultManager.readArchiveToFile(inputStream, plainZipFile, password)
            } catch (se: SecurityException) {
                if (se.message == "ENCRYPTED_BACKUP_NEEDS_PASSWORD") {
                    return RestoreResult.NeedsPassword
                }
                return RestoreResult.Error(se.message ?: "Decryption failed")
            } catch (t: Throwable) {
                return RestoreResult.Error(t.message ?: "Invalid or corrupt archive")
            }

            val stagedRoot = File(tmpDir, "extracted").apply { mkdirs() }
            var metaFile: File? = null
            var stagedDbFile: File? = null
            var stagedWalFile: File? = null
            val stagedPrefs = LinkedHashMap<String, File>()

            try {
                val buf = ByteArray(64 * 1024)
                var totalExtracted = 0L
                ZipInputStream(BufferedInputStream(FileInputStream(plainZipFile), 64 * 1024)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val name = entry.name
                            if (name.contains("..") || name.startsWith("/")) {
                                return RestoreResult.Error("Unsafe ZIP entry path: $name")
                            }
                            val target: File? = when {
                                name == "meta.json" -> File(stagedRoot, "meta.json").also { metaFile = it }
                                name == AppDatabase.DB_NAME -> File(stagedRoot, AppDatabase.DB_NAME).also { stagedDbFile = it }
                                name == "${AppDatabase.DB_NAME}-wal" -> File(stagedRoot, "${AppDatabase.DB_NAME}-wal").also { stagedWalFile = it }
                                name.startsWith("shared_prefs/") && name.endsWith(".xml") -> {
                                    val prefName = name.removePrefix("shared_prefs/").substringAfterLast('/')
                                    if (prefName in PREFS_WHITELIST) {
                                        File(stagedRoot, "pref_$prefName").also { stagedPrefs[prefName] = it }
                                    } else null
                                }
                                else -> null
                            }

                            if (target != null) {
                                var entryBytes = 0L
                                FileOutputStream(target).use { fos ->
                                    while (true) {
                                        val n = zis.read(buf)
                                        if (n < 0) break
                                        entryBytes += n
                                        totalExtracted += n
                                        if (entryBytes > MAX_ZIP_ENTRY_BYTES || totalExtracted > MAX_ZIP_ENTRY_BYTES * 2) {
                                            return RestoreResult.Error("Backup archive exceeds safety size limit")
                                        }
                                        fos.write(buf, 0, n)
                                    }
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } catch (t: Throwable) {
                return RestoreResult.Error(t.message ?: "Not a valid ZIP backup")
            }

            val meta = metaFile ?: return RestoreResult.Error("Missing meta.json in backup")
            val candidateDb = stagedDbFile ?: return RestoreResult.Error("Missing database file in backup")
            val metaJson = try {
                JSONObject(meta.readText(StandardCharsets.UTF_8))
            } catch (_: Exception) {
                return RestoreResult.Error("Corrupt meta.json in backup")
            }

            if (metaJson.optBoolean("isEncryptedDb", false)) {
                return RestoreResult.Error(
                    "Záloha obsahuje DB šifrovanou klíčem jiného zařízení a nelze ji obnovit."
                )
            }

            val dbVersion = metaJson.optInt("dbVersion", -1)
            if (dbVersion <= 0 || dbVersion > AppDatabase.CURRENT_DB_VERSION) {
                return RestoreResult.Error("Incompatible DB version ($dbVersion > ${AppDatabase.CURRENT_DB_VERSION})")
            }

            // Validate SQLite header, integrity_check, and user_version BEFORE touching live DB or engines
            if (!hasValidSqliteHeader(candidateDb)) {
                return RestoreResult.Error("Database file in backup is not a plain SQLite 3 database")
            }
            val integrityError = validateSqliteFile(candidateDb, stagedWalFile)
            if (integrityError != null) {
                return RestoreResult.Error(integrityError)
            }

            // Stop all live engines and close DB only after full validation passes
            (appCtx as? SignalLoggerApp)?.shutdownApp()
            AppDatabase.closeInstance()

            val dbFile = appCtx.getDatabasePath(AppDatabase.DB_NAME)
            val safetyDir = File(appCtx.filesDir, "pre_restore_backup").apply { mkdirs() }
            if (dbFile.exists()) {
                val safeFile = File(safetyDir, "${AppDatabase.DB_NAME}_${System.currentTimeMillis()}.bak")
                dbFile.copyTo(safeFile, overwrite = true)
                // Keep at most 2 safety pre-restore files
                val oldSafeties = safetyDir.listFiles { f -> f.isFile && f.name.endsWith(".bak") }
                    ?.sortedByDescending { it.lastModified() }
                    ?: emptyList()
                oldSafeties.drop(2).forEach { it.delete() }
            }

            dbFile.parentFile?.mkdirs()
            val stagedDestDb = File(dbFile.parentFile, "${AppDatabase.DB_NAME}.restore.tmp")
            candidateDb.copyTo(stagedDestDb, overwrite = true)
            File("${dbFile.absolutePath}-wal").delete()
            File("${dbFile.absolutePath}-shm").delete()
            dbFile.delete()
            if (!stagedDestDb.renameTo(dbFile)) {
                stagedDestDb.copyTo(dbFile, overwrite = true)
                stagedDestDb.delete()
            }

            val prefsDir = File(appCtx.applicationInfo.dataDir, "shared_prefs").apply { mkdirs() }
            for ((targetName, stagedPref) in stagedPrefs) {
                val tmpPref = File(prefsDir, "$targetName.restore.tmp")
                stagedPref.copyTo(tmpPref, overwrite = true)
                val destPref = File(prefsDir, targetName)
                if (!tmpPref.renameTo(destPref)) {
                    tmpPref.copyTo(destPref, overwrite = true)
                    tmpPref.delete()
                }
            }

            // If restored settings want local encryption, re-encrypt plain DB with this device's Keystore key
            val restoredMainPrefs = File(prefsDir, "signal_logger_prefs.xml")
            val wantsLocalEnc = restoredMainPrefs.exists() && runCatching {
                val xml = restoredMainPrefs.readText(StandardCharsets.UTF_8)
                xml.contains("""name="local_encryption_enabled" value="true"""")
            }.getOrDefault(false)
            if (wantsLocalEnc) {
                val encOk = AppDatabase.migratePlainToEncryptedAfterRestore(appCtx, dbFile)
                if (!encOk) {
                    // Leave restored DB readable and disable encryption flag on restored XML
                    runCatching {
                        val updatedXml = restoredMainPrefs.readText(StandardCharsets.UTF_8)
                            .replace("""name="local_encryption_enabled" value="true"""", """name="local_encryption_enabled" value="false"""")
                        restoredMainPrefs.writeText(updatedXml, StandardCharsets.UTF_8)
                    }
                }
            }

            return RestoreResult.Success(dbVersion)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    private fun hasValidSqliteHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 100L) return false
        return try {
            val header = ByteArray(16)
            RandomAccessFile(file, "r").use { it.readFully(header) }
            String(header, StandardCharsets.US_ASCII).startsWith("SQLite format 3")
        } catch (_: Exception) {
            false
        }
    }

    private fun validateSqliteFile(dbFile: File, walFile: File?): String? {
        return try {
            val openFlags = if (walFile != null && walFile.exists()) {
                SQLiteDatabase.OPEN_READWRITE
            } else {
                SQLiteDatabase.OPEN_READONLY
            }
            val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, openFlags)
            db.use { sqlite ->
                if (walFile != null && walFile.exists()) {
                    sqlite.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
                }
                val ver = sqlite.version
                if (ver !in 1..AppDatabase.CURRENT_DB_VERSION) {
                    return "Invalid SQLite user_version: $ver"
                }
                val integrity = sqlite.rawQuery("PRAGMA integrity_check", null).use { c ->
                    if (c.moveToFirst()) c.getString(0) else "failed"
                }
                if (!integrity.equals("ok", ignoreCase = true)) {
                    return "SQLite integrity_check failed: $integrity"
                }
            }
            null
        } catch (t: Throwable) {
            "Invalid SQLite database: ${t.message}"
        }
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
