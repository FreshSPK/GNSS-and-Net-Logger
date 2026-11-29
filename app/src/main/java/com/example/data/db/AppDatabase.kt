package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File
import java.io.RandomAccessFile

@Database(
    entities = [LogSession::class, TelemetryRecord::class, BtsTowerEntity::class],
    version = 8,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun telemetryDao(): TelemetryDao
    abstract fun btsDao(): BtsDao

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

        private const val CURRENT_DB_VERSION = 8
        private const val DB_NAME = "signal_gnss_logger.db"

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

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: run {
                    val appCtx = context.applicationContext
                    backupDatabaseIfNeeded(appCtx)
                    val instance = Room.databaseBuilder(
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
                            MIGRATION_7_8
                        )
                        .fallbackToDestructiveMigrationFrom(1)
                        .build()
                    INSTANCE = instance
                    instance
                }
            }
        }
    }
}
