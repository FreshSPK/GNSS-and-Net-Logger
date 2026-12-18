package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LearnedBtsPositionDao {
    @Query("SELECT * FROM learned_bts_positions WHERE plmn = :plmn AND rat = :rat AND ci = :ci LIMIT 1")
    suspend fun getPosition(plmn: String, rat: String, ci: Long): LearnedBtsPositionEntity?

    @Query("SELECT * FROM learned_bts_positions WHERE plmn = :plmn AND ci = :ci ORDER BY updatedAtMs DESC LIMIT 1")
    suspend fun getPositionAnyRat(plmn: String, ci: Long): LearnedBtsPositionEntity?

    @Query("SELECT * FROM learned_bts_positions ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<LearnedBtsPositionEntity>>

    @Query("SELECT * FROM learned_bts_positions ORDER BY updatedAtMs DESC")
    suspend fun getAll(): List<LearnedBtsPositionEntity>

    @Query("SELECT * FROM learned_bts_positions WHERE latitude BETWEEN :minLat AND :maxLat AND longitude BETWEEN :minLon AND :maxLon")
    suspend fun getInBounds(minLat: Double, maxLat: Double, minLon: Double, maxLon: Double): List<LearnedBtsPositionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LearnedBtsPositionEntity)

    @Query("DELETE FROM learned_bts_positions")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM learned_bts_positions")
    suspend fun count(): Int
}
