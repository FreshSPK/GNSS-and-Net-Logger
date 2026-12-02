package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class LearnedCellStats(
    val totalObservations: Int = 0,
    val uniqueCellCount: Int = 0,
    val areaCount: Int = 0
)

@Dao
interface CellObservationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatch(items: List<CellObservationEntity>)

    @Query(
        "SELECT * FROM cell_observations " +
            "WHERE plmn = :plmn AND rat = :rat AND ci = :ci AND pci = :pci AND tac = :tac AND arfcn = :arfcn AND gridId = :gridId " +
            "LIMIT 1"
    )
    suspend fun findExact(
        plmn: String,
        rat: String,
        ci: Long,
        pci: Int,
        tac: Int,
        arfcn: Int,
        gridId: String
    ): CellObservationEntity?

    @Transaction
    suspend fun upsertObservations(items: List<CellObservationEntity>) {
        if (items.isEmpty()) return
        val merged = mutableListOf<CellObservationEntity>()
        for (item in items) {
            val prev = findExact(item.plmn, item.rat, item.ci, item.pci, item.tac, item.arfcn, item.gridId)
            if (prev == null) {
                val itemDay = if (item.lastSeenDay > 0L) item.lastSeenDay else (item.lastSeenMs / 86_400_000L)
                merged.add(item.copy(seenDays = item.seenDays.coerceAtLeast(1), lastSeenDay = itemDay))
            } else {
                val bestRsrp = when {
                    prev.maxRsrp == null -> item.maxRsrp
                    item.maxRsrp == null -> prev.maxRsrp
                    else -> maxOf(prev.maxRsrp, item.maxRsrp)
                }
                val prevDay = if (prev.lastSeenDay > 0L) prev.lastSeenDay else (prev.lastSeenMs / 86_400_000L)
                val itemDay = if (item.lastSeenDay > 0L) item.lastSeenDay else (item.lastSeenMs / 86_400_000L)
                val nextDays = if (itemDay != prevDay) prev.seenDays + 1 else prev.seenDays.coerceAtLeast(1)
                merged.add(
                    prev.copy(
                        firstSeenMs = minOf(prev.firstSeenMs, item.firstSeenMs),
                        lastSeenMs = maxOf(prev.lastSeenMs, item.lastSeenMs),
                        seenCount = prev.seenCount + item.seenCount,
                        maxRsrp = bestRsrp,
                        seenDays = nextDays,
                        lastSeenDay = maxOf(prevDay, itemDay)
                    )
                )
            }
        }
        insertBatch(merged)
    }

    @Query("SELECT * FROM cell_observations WHERE plmn = :plmn AND gridId IN (:gridIds)")
    suspend fun findByPlmnInGrids(plmn: String, gridIds: List<String>): List<CellObservationEntity>

    @Query("SELECT * FROM cell_observations WHERE gridId IN (:gridIds)")
    suspend fun findAllInGrids(gridIds: List<String>): List<CellObservationEntity>

    @Query("SELECT * FROM cell_observations WHERE plmn = :plmn AND ci = :ci AND ci > 0")
    suspend fun findByPlmnAndCi(plmn: String, ci: Long): List<CellObservationEntity>

    @Query(
        "SELECT COUNT(*) AS totalObservations, " +
            "COUNT(DISTINCT plmn || '|' || ci || '|' || pci || '|' || arfcn) AS uniqueCellCount, " +
            "COUNT(DISTINCT gridId) AS areaCount " +
            "FROM cell_observations"
    )
    fun observeStats(): Flow<LearnedCellStats>

    @Query(
        "SELECT COUNT(*) AS totalObservations, " +
            "COUNT(DISTINCT plmn || '|' || ci || '|' || pci || '|' || arfcn) AS uniqueCellCount, " +
            "COUNT(DISTINCT gridId) AS areaCount " +
            "FROM cell_observations"
    )
    suspend fun getStats(): LearnedCellStats

    @Query("DELETE FROM cell_observations WHERE lastSeenMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long): Int

    @Query("DELETE FROM cell_observations")
    suspend fun deleteAll()
}
