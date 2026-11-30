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
        CoverageGridEntity::class
    ],
    version = 9,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun telemetryDao(): TelemetryDao
    abstract fun btsDao(): BtsDao
    abstract fun cellObservationDao(): CellObservationDao
    abstract fun securityIncidentDao(): SecurityIncidentDao
    abstract fun coverageGridDao(): CoverageGridDao

    fun checkpointWal() {
        try {
            openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { c ->
                c.moveToFirst()
            }
        } catch (_: Exception) {
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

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

        const val CURRENT_DB_VERSION = 9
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

        fun closeInstance() {
            synchronized(this) {
                try {
                    INSTANCE?.checkpointWal()
                    INSTANCE?.close()
                } catch (_: Exception) {
                } finally {
                    INSTANCE = null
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

        private fun tryBuildEncryptedFactory(context: Context, dbFile: File): androidx.sqlite.db.SupportSQLiteOpenHelper.Factory? {
            return try {
                val prefs = context.getSharedPreferences("signal_logger_prefs", Context.MODE_PRIVATE)
                val wantEncryption = prefs.getBoolean("local_encryption_enabled", false)
                val fileIsEncrypted = isSqlCipherHeader(dbFile)
                if (!wantEncryption && !fileIsEncrypted) return null

                System.loadLibrary("sqlcipher")
                val passphrase = CryptoVaultManager.getOrCreateDbPassphrase(context) ?: return null
                // If an existing unencrypted DB exists and encryption was newly toggled on, keep using plain until migrated via helper,
                // OR if DB doesn't exist / is already encrypted, open with SQLCipher.
                if (dbFile.exists() && !fileIsEncrypted) {
                    migratePlainToEncrypted(context, dbFile, passphrase)
                }
                net.zetetic.database.sqlcipher.SupportOpenHelperFactory(passphrase)
            } catch (_: Throwable) {
                null
            }
        }

        private fun migratePlainToEncrypted(context: Context, dbFile: File, passphrase: ByteArray) {
            try {
                val encTemp = File(dbFile.parentFile, "${DB_NAME}.enc.tmp")
                if (encTemp.exists()) encTemp.delete()
                val passStr = String(passphrase, Charsets.UTF_8).replace("'", "''")
                val plainDb = net.zetetic.database.sqlcipher.SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    null,
                    net.zetetic.database.sqlcipher.SQLiteDatabase.OPEN_READWRITE,
                    null
                )
                plainDb.use { db ->
                    val userVer = db.version
                    db.execSQL("ATTACH DATABASE '${encTemp.absolutePath}' AS encrypted KEY '$passStr';")
                    db.rawExecSQL("SELECT sqlcipher_export('encrypted');")
                    db.execSQL("PRAGMA encrypted.user_version = $userVer;")
                    db.execSQL("DETACH DATABASE encrypted;")
                }
                if (encTemp.exists() && encTemp.length() > 0L) {
                    File("${dbFile.absolutePath}-wal").delete()
                    File("${dbFile.absolutePath}-shm").delete()
                    dbFile.delete()
                    encTemp.renameTo(dbFile)
                }
            } catch (_: Throwable) {
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: run {
                    val appCtx = context.applicationContext
                    val dbFile = appCtx.getDatabasePath(DB_NAME)
                    val cipherFactory = tryBuildEncryptedFactory(appCtx, dbFile)
                    if (cipherFactory == null) {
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
                            MIGRATION_8_9
                        )
                        .fallbackToDestructiveMigrationFrom(1)
                    if (cipherFactory != null) {
                        builder.openHelperFactory(cipherFactory)
                    }
                    val instance = builder.build()
                    INSTANCE = instance
                    instance
                }
            }
        }
    }
}
