package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface CoverageGridDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatch(items: List<CoverageGridEntity>)

    @Query("DELETE FROM coverage_grid")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(items: List<CoverageGridEntity>) {
        deleteAll()
        if (items.isNotEmpty()) {
            for (chunk in items.chunked(500)) {
                insertBatch(chunk)
            }
        }
    }

    @Query("SELECT * FROM coverage_grid ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<CoverageGridEntity>>

    @Query("SELECT * FROM coverage_grid")
    suspend fun getAll(): List<CoverageGridEntity>

    @Query(
        "SELECT * FROM coverage_grid " +
            "WHERE (:simSlot = 0 OR simSlot = :simSlot) " +
            "AND (:plmn = '' OR plmn = :plmn) " +
            "AND (:rat = '' OR rat = :rat)"
    )
    suspend fun getFiltered(simSlot: Int, plmn: String, rat: String): List<CoverageGridEntity>
}
