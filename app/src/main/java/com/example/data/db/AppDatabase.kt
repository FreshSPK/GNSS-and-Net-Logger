package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.security.CryptoVaultManager
import java.io.File
import java.io.RandomAccessFile

@Database(
    entities = [
        LogSession::class,
        TelemetryRecord::class,
        BtsTowerEntity::class,
        CellObservationEntity::class,
        SecurityIncidentEntity::class,
        CoverageGridEntity::class,
        LearnedBtsPositionEntity::class
    ],
    version = 11,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun telemetryDao(): TelemetryDao
    abstract fun btsDao(): BtsDao
    abstract fun cellObservationDao(): CellObservationDao
    abstract fun securityIncidentDao(): SecurityIncidentDao
    abstract fun coverageGridDao(): CoverageGridDao
    abstract fun learnedBtsPositionDao(): LearnedBtsPositionDao

    fun checkpointWal() {
        try {
            openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { c ->
                c.moveToFirst()
            }
        } catch (_: Exception) {
        }
    }

    enum class DbOpenState {
        UNINITIALIZED,
        READY,
        KEY_UNAVAILABLE
    }

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val _dbOpenState = kotlinx.coroutines.flow.MutableStateFlow(DbOpenState.UNINITIALIZED)
        val dbOpenState: kotlinx.coroutines.flow.StateFlow<DbOpenState> = _dbOpenState

        private val _encryptionStatusMessage = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
        val encryptionStatusMessage: kotlinx.coroutines.flow.StateFlow<String?> = _encryptionStatusMessage

        fun clearEncryptionStatusMessage() {
            _encryptionStatusMessage.value = null
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim2TacLac TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim2CellId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim2EnbOrGnb TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim2SectorId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim2Pci INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim2Arfcn INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim2Rsrq INTEGER")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim2Rssi INTEGER")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim2TimingAdvance INTEGER")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim2EstimatedDistanceM REAL")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN waypointNote TEXT")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN uniqueSatellitesInView INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN uniqueSatellitesUsed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN usedSatellitesDetail TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN visibleSatellitesDetail TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim1CaSummary TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim2CaSummary TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bts_towers` (
                        `operatorPlmn` TEXT NOT NULL,
                        `cellId` INTEGER NOT NULL,
                        `enodebId` INTEGER NOT NULL,
                        `sectorId` INTEGER NOT NULL,
                        `pci` INTEGER NOT NULL,
                        `tac` INTEGER NOT NULL,
                        `band` TEXT NOT NULL,
                        `gsmCid` TEXT NOT NULL,
                        `updatedDate` TEXT NOT NULL,
                        `districtCode` TEXT NOT NULL,
                        `locationName` TEXT NOT NULL,
                        `latitude` REAL,
                        `longitude` REAL,
                        `coordSource` TEXT NOT NULL,
                        `importedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`operatorPlmn`, `cellId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bts_towers_cellId` ON `bts_towers` (`cellId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bts_towers_operatorPlmn_enodebId` ON `bts_towers` (`operatorPlmn`, `enodebId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bts_towers_operatorPlmn_pci_tac` ON `bts_towers` (`operatorPlmn`, `pci`, `tac`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bts_towers_districtCode` ON `bts_towers` (`districtCode`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bts_towers_latitude_longitude` ON `bts_towers` (`latitude`, `longitude`)")

                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim1BtsLocation TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim1BtsDistanceM REAL")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim1BtsAzimuthDeg REAL")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim2BtsLocation TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim2BtsDistanceM REAL")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim2BtsAzimuthDeg REAL")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN securityRiskScore INTEGER")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN securityStatus TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN securityGnssRisk INTEGER")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN securityRfRisk INTEGER")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN securityTimeRisk INTEGER")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN gnssMinusNtpMs INTEGER")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim1TaVsBtsDeltaM REAL")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim1RsrpResidualDb INTEGER")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN sim1RssiRsrpGapDb INTEGER")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN securityAlertsSummary TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bts_towers_operatorPlmn_locationName` ON `bts_towers` (`operatorPlmn`, `locationName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bts_towers_locationName` ON `bts_towers` (`locationName`)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_telemetry_records_sessionId_timestampMs` ON `telemetry_records` (`sessionId`, `timestampMs`)")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN securityInputsJson TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN waypointType TEXT NOT NULL DEFAULT ''")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cell_observations` (
                        `plmn` TEXT NOT NULL,
                        `rat` TEXT NOT NULL,
                        `ci` INTEGER NOT NULL,
                        `pci` INTEGER NOT NULL,
                        `tac` INTEGER NOT NULL,
                        `arfcn` INTEGER NOT NULL,
                        `gridId` TEXT NOT NULL,
                        `firstSeenMs` INTEGER NOT NULL,
                        `lastSeenMs` INTEGER NOT NULL,
                        `seenCount` INTEGER NOT NULL,
                        `maxRsrp` INTEGER,
                        PRIMARY KEY(`plmn`, `rat`, `ci`, `pci`, `tac`, `arfcn`, `gridId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cell_observations_gridId_plmn` ON `cell_observations` (`gridId`, `plmn`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cell_observations_plmn_ci` ON `cell_observations` (`plmn`, `ci`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `security_incidents` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `timestampMs` INTEGER NOT NULL,
                        `sessionId` INTEGER,
                        `checkId` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `severity` TEXT NOT NULL,
                        `titleCs` TEXT NOT NULL,
                        `titleEn` TEXT NOT NULL,
                        `detailCs` TEXT NOT NULL,
                        `detailEn` TEXT NOT NULL,
                        `latitude` REAL,
                        `longitude` REAL,
                        `inputsJson` TEXT NOT NULL,
                        `userNote` TEXT NOT NULL,
                        `userVerdict` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_security_incidents_timestampMs` ON `security_incidents` (`timestampMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_security_incidents_checkId` ON `security_incidents` (`checkId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_security_incidents_sessionId` ON `security_incidents` (`sessionId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `coverage_grid` (
                        `gridKey` TEXT NOT NULL,
                        `simSlot` INTEGER NOT NULL,
                        `plmn` TEXT NOT NULL,
                        `rat` TEXT NOT NULL,
                        `minLat` REAL NOT NULL,
                        `maxLat` REAL NOT NULL,
                        `minLon` REAL NOT NULL,
                        `maxLon` REAL NOT NULL,
                        `centerLat` REAL NOT NULL,
                        `centerLon` REAL NOT NULL,
                        `medianRsrp` REAL NOT NULL,
                        `medianSinr` REAL,
                        `sampleCount` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`gridKey`, `simSlot`, `plmn`, `rat`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_coverage_grid_simSlot_plmn_rat` ON `coverage_grid` (`simSlot`, `plmn`, `rat`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_coverage_grid_centerLat_centerLon` ON `coverage_grid` (`centerLat`, `centerLon`)")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cell_observations ADD COLUMN seenDays INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE cell_observations ADD COLUMN lastSeenDay INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE cell_observations SET lastSeenDay = CAST(lastSeenMs / 86400000 AS INTEGER) WHERE lastSeenDay = 0 AND lastSeenMs > 0")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN tputDlKbps REAL")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN tputUlKbps REAL")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN tputTargetKbps REAL")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN tputRttLoadedMs INTEGER")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN tputStallMs INTEGER")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN mobileRxKbps REAL")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN mobileTxKbps REAL")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN linkDlEstKbps REAL")
                db.execSQL("ALTER TABLE telemetry_records ADD COLUMN tputMode TEXT")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `learned_bts_positions` (
                        `plmn` TEXT NOT NULL,
                        `rat` TEXT NOT NULL,
                        `ci` INTEGER NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `rmsErrorM` REAL NOT NULL,
                        `sampleCount` INTEGER NOT NULL,
                        `distinctSiteCount` INTEGER NOT NULL,
                        `angularSpreadDeg` REAL NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`plmn`, `rat`, `ci`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_learned_bts_positions_plmn_ci` ON `learned_bts_positions` (`plmn`, `ci`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_learned_bts_positions_latitude_longitude` ON `learned_bts_positions` (`latitude`, `longitude`)")
            }
        }

        const val CURRENT_DB_VERSION = 11
        const val DB_NAME = "signal_gnss_logger.db"

        private fun readSqliteUserVersion(dbFile: File): Int? {
            if (!dbFile.exists() || dbFile.length() < 64L) return null
            return try {
                RandomAccessFile(dbFile, "r").use { raf ->
                    raf.seek(60L)
                    raf.readInt()
                }
            } catch (_: Exception) {
                null
            }
        }

        private fun backupDatabaseIfNeeded(context: Context) {
            val dbFile = context.getDatabasePath(DB_NAME)
            val userVersion = readSqliteUserVersion(dbFile) ?: return
            if (userVersion !in 1 until CURRENT_DB_VERSION) return
            try {
                val backupDir = File(context.filesDir, "db_backup").apply { mkdirs() }
                val ts = System.currentTimeMillis()
                val backupFile = File(backupDir, "${DB_NAME}_v${userVersion}_$ts.bak")
                dbFile.copyTo(backupFile, overwrite = true)
                val walFile = File("${dbFile.absolutePath}-wal")
                if (walFile.exists()) {
                    walFile.copyTo(File("${backupFile.absolutePath}-wal"), overwrite = true)
                }
                val existing = backupDir.listFiles { f -> f.isFile && f.name.endsWith(".bak") }
                    ?.sortedByDescending { it.lastModified() }
                    ?: emptyList()
                existing.drop(2).forEach { old ->
                    old.delete()
                    File("${old.absolutePath}-wal").delete()
                }
            } catch (_: Exception) {
            }
        }

        private fun cleanupUnencryptedDbBackups(context: Context) {
            try {
                File(context.filesDir, "db_backup").deleteRecursively()
                File(context.filesDir, "pre_restore_backup").deleteRecursively()
            } catch (_: Exception) {
            }
        }

        fun closeInstance() {
            synchronized(this) {
                try {
                    if (_dbOpenState.value == DbOpenState.READY) {
                        INSTANCE?.checkpointWal()
                    }
                    INSTANCE?.close()
                } catch (_: Exception) {
                } finally {
                    INSTANCE = null
                    _dbOpenState.value = DbOpenState.UNINITIALIZED
                }
            }
        }

        fun isSqlCipherHeader(dbFile: File): Boolean {
            if (!dbFile.exists() || dbFile.length() < 16L) return false
            return try {
                val header = ByteArray(16)
                RandomAccessFile(dbFile, "r").use { it.readFully(header) }
                !String(header, Charsets.US_ASCII).startsWith("SQLite format 3")
            } catch (_: Exception) {
                false
            }
        }

        private data class FactoryAttempt(
            val factory: androidx.sqlite.db.SupportSQLiteOpenHelper.Factory?,
            val state: DbOpenState
        )

        private fun tryBuildEncryptedFactory(context: Context, dbFile: File): FactoryAttempt {
            val prefs = context.getSharedPreferences("signal_logger_prefs", Context.MODE_PRIVATE)
            val wantEncryption = prefs.getBoolean("local_encryption_enabled", false)
            val fileIsEncrypted = isSqlCipherHeader(dbFile)

            if (!wantEncryption && !fileIsEncrypted) {
                return FactoryAttempt(factory = null, state = DbOpenState.READY)
            }

            return try {
                System.loadLibrary("sqlcipher")

                if (fileIsEncrypted) {
                    val existingPass = CryptoVaultManager.getExistingDbPassphrase(context)
                        ?: return FactoryAttempt(factory = null, state = DbOpenState.KEY_UNAVAILABLE)

                    // Probe decryption before Room touches the file
                    val probeOk = try {
                        net.zetetic.database.sqlcipher.SQLiteDatabase.openDatabase(
                            dbFile.absolutePath,
                            existingPass,
                            null,
                            net.zetetic.database.sqlcipher.SQLiteDatabase.OPEN_READONLY,
                            null
                        ).use { probeDb ->
                            probeDb.rawQuery("SELECT count(*) FROM sqlite_master", null).use { c ->
                                c.moveToFirst()
                            }
                        }
                        true
                    } catch (_: Throwable) {
                        false
                    }
                    if (!probeOk) {
                        return FactoryAttempt(factory = null, state = DbOpenState.KEY_UNAVAILABLE)
                    }
                    cleanupUnencryptedDbBackups(context)
                    FactoryAttempt(
                        factory = net.zetetic.database.sqlcipher.SupportOpenHelperFactory(existingPass),
                        state = DbOpenState.READY
                    )
                } else {
                    // Unencrypted (or new) DB while local_encryption_enabled == true
                    val passphrase = CryptoVaultManager.getOrCreateDbPassphrase(context)
                    if (passphrase == null) {
                        prefs.edit().putBoolean("local_encryption_enabled", false).apply()
                        _encryptionStatusMessage.value =
                            "SQLCipher encryption unavailable (Keystore error). Database stays unencrypted."
                        return FactoryAttempt(factory = null, state = DbOpenState.READY)
                    }
                    if (dbFile.exists() && dbFile.length() >= 16L) {
                        val ok = migratePlainToEncrypted(context, dbFile, passphrase)
                        if (!ok) {
                            prefs.edit().putBoolean("local_encryption_enabled", false).apply()
                            _encryptionStatusMessage.value =
                                "Database encryption migration failed. Original unencrypted database kept intact."
                            return FactoryAttempt(factory = null, state = DbOpenState.READY)
                        }
                    }
                    cleanupUnencryptedDbBackups(context)
                    FactoryAttempt(
                        factory = net.zetetic.database.sqlcipher.SupportOpenHelperFactory(passphrase),
                        state = DbOpenState.READY
                    )
                }
            } catch (t: Throwable) {
                if (fileIsEncrypted) {
                    FactoryAttempt(factory = null, state = DbOpenState.KEY_UNAVAILABLE)
                } else {
                    prefs.edit().putBoolean("local_encryption_enabled", false).apply()
                    _encryptionStatusMessage.value =
                        "SQLCipher library load failed (${t.message}). Database stays unencrypted."
                    FactoryAttempt(factory = null, state = DbOpenState.READY)
                }
            }
        }

        private fun querySingleLong(
            db: net.zetetic.database.sqlcipher.SQLiteDatabase,
            sql: String
        ): Long? {
            return try {
                db.rawQuery(sql, null).use { c ->
                    if (c.moveToFirst()) c.getLong(0) else null
                }
            } catch (_: Throwable) {
                null
            }
        }

        private fun migratePlainToEncrypted(context: Context, dbFile: File, passphrase: ByteArray): Boolean {
            val encTemp = File(dbFile.parentFile, "${DB_NAME}.enc.tmp")
            return try {
                if (encTemp.exists()) encTemp.delete()
                val passStr = String(passphrase, Charsets.UTF_8).replace("'", "''")
                var srcSessions: Long? = null
                var srcRecords: Long? = null

                val plainDb = net.zetetic.database.sqlcipher.SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    null,
                    net.zetetic.database.sqlcipher.SQLiteDatabase.OPEN_READWRITE,
                    null
                )
                plainDb.use { db ->
                    val userVer = db.version
                    srcSessions = querySingleLong(db, "SELECT count(*) FROM log_sessions")
                    srcRecords = querySingleLong(db, "SELECT count(*) FROM telemetry_records")
                    db.execSQL("ATTACH DATABASE '${encTemp.absolutePath}' AS encrypted KEY '$passStr';")
                    db.rawExecSQL("SELECT sqlcipher_export('encrypted');")
                    db.execSQL("PRAGMA encrypted.user_version = $userVer;")
                    db.execSQL("DETACH DATABASE encrypted;")
                }

                if (!encTemp.exists() || encTemp.length() < 16L) {
                    encTemp.delete()
                    return false
                }

                // Verify encrypted DB by opening it with the key and matching row counts
                val verified = net.zetetic.database.sqlcipher.SQLiteDatabase.openDatabase(
                    encTemp.absolutePath,
                    passphrase,
                    null,
                    net.zetetic.database.sqlcipher.SQLiteDatabase.OPEN_READONLY,
                    null
                ).use { encDb ->
                    val dstSessions = querySingleLong(encDb, "SELECT count(*) FROM log_sessions")
                    val dstRecords = querySingleLong(encDb, "SELECT count(*) FROM telemetry_records")
                    (srcSessions == null || dstSessions == srcSessions) &&
                        (srcRecords == null || dstRecords == srcRecords)
                }
                if (!verified) {
                    encTemp.delete()
                    return false
                }

                File("${dbFile.absolutePath}-wal").delete()
                File("${dbFile.absolutePath}-shm").delete()
                dbFile.delete()
                if (!encTemp.renameTo(dbFile)) {
                    encTemp.copyTo(dbFile, overwrite = true)
                    encTemp.delete()
                }
                cleanupUnencryptedDbBackups(context)
                true
            } catch (_: Throwable) {
                encTemp.delete()
                false
            }
        }

        fun migratePlainToEncryptedAfterRestore(context: Context, dbFile: File): Boolean {
            return try {
                if (!dbFile.exists() || isSqlCipherHeader(dbFile)) return false
                System.loadLibrary("sqlcipher")
                val passphrase = CryptoVaultManager.getOrCreateDbPassphrase(context) ?: return false
                migratePlainToEncrypted(context, dbFile, passphrase)
            } catch (_: Throwable) {
                false
            }
        }

        fun exportPlainCopy(context: Context, destFile: File): Boolean {
            val appCtx = context.applicationContext
            val dbFile = appCtx.getDatabasePath(DB_NAME)
            if (!dbFile.exists()) return false
            getInstance(appCtx).checkpointWal()

            if (!isSqlCipherHeader(dbFile)) {
                dbFile.copyTo(destFile, overwrite = true)
                return destFile.exists() && !isSqlCipherHeader(destFile)
            }

            return try {
                System.loadLibrary("sqlcipher")
                val passphrase = CryptoVaultManager.getExistingDbPassphrase(appCtx) ?: return false
                if (destFile.exists()) destFile.delete()
                val encDb = net.zetetic.database.sqlcipher.SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    passphrase,
                    null,
                    net.zetetic.database.sqlcipher.SQLiteDatabase.OPEN_READONLY,
                    null
                )
                encDb.use { db ->
                    val userVer = db.version
                    val escapedPath = destFile.absolutePath.replace("'", "''")
                    db.execSQL("ATTACH DATABASE '$escapedPath' AS plain KEY '';")
                    db.rawExecSQL("SELECT sqlcipher_export('plain');")
                    db.execSQL("PRAGMA plain.user_version = $userVer;")
                    db.execSQL("DETACH DATABASE plain;")
                }
                destFile.exists() && destFile.length() >= 16L && !isSqlCipherHeader(destFile)
            } catch (_: Throwable) {
                destFile.delete()
                false
            }
        }

        fun retryOpen(context: Context): AppDatabase {
            synchronized(this) {
                closeInstance()
                return getInstance(context)
            }
        }

        fun deleteLocalDatabaseAndReset(context: Context): AppDatabase {
            val appCtx = context.applicationContext
            synchronized(this) {
                closeInstance()
                val dbFile = appCtx.getDatabasePath(DB_NAME)
                File("${dbFile.absolutePath}-wal").delete()
                File("${dbFile.absolutePath}-shm").delete()
                dbFile.delete()
                cleanupUnencryptedDbBackups(appCtx)
                CryptoVaultManager.clearDbPassphrase(appCtx)
                appCtx.getSharedPreferences("signal_logger_prefs", Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean("local_encryption_enabled", false)
                    .apply()
                return getInstance(appCtx)
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: run {
                    val appCtx = context.applicationContext
                    val dbFile = appCtx.getDatabasePath(DB_NAME)
                    val attempt = tryBuildEncryptedFactory(appCtx, dbFile)
                    _dbOpenState.value = attempt.state

                    if (attempt.state == DbOpenState.KEY_UNAVAILABLE) {
                        // Return safe in-memory stub without touching the encrypted DB file on disk
                        val stub = Room.inMemoryDatabaseBuilder(appCtx, AppDatabase::class.java)
                            .allowMainThreadQueries()
                            .build()
                        INSTANCE = stub
                        return@run stub
                    }

                    if (attempt.factory == null) {
                        backupDatabaseIfNeeded(appCtx)
                    }
                    val builder = Room.databaseBuilder(
                        appCtx,
                        AppDatabase::class.java,
                        DB_NAME
                    )
                        .addMigrations(
                            MIGRATION_2_3,
                            MIGRATION_3_4,
                            MIGRATION_4_5,
                            MIGRATION_5_6,
                            MIGRATION_6_7,
                            MIGRATION_7_8,
                            MIGRATION_8_9,
                            MIGRATION_9_10,
                            MIGRATION_10_11
                        )
                        .fallbackToDestructiveMigrationFrom(1)
                    if (attempt.factory != null) {
                        builder.openHelperFactory(attempt.factory)
                    }
                    val instance = builder.build()
                    INSTANCE = instance
                    instance
                }
            }
        }
    }
}
