package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class CheckVerdictStatRow(
    val checkId: String,
    val totalAnnotated: Int,
    val falsePositiveCount: Int,
    val truePositiveCount: Int
)

@Dao
interface SecurityIncidentDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIncident(incident: SecurityIncidentEntity): Long

    @Query("SELECT * FROM security_incidents ORDER BY timestampMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 500): Flow<List<SecurityIncidentEntity>>

    @Query("SELECT * FROM security_incidents ORDER BY timestampMs DESC")
    suspend fun getAllList(): List<SecurityIncidentEntity>

    @Query("UPDATE security_incidents SET userNote = :note, userVerdict = :verdict WHERE id = :id")
    suspend fun updateAnnotation(id: Long, note: String, verdict: String)

    @Query(
        "SELECT checkId, " +
            "COUNT(*) AS totalAnnotated, " +
            "SUM(CASE WHEN userVerdict = 'FALSE_POSITIVE' THEN 1 ELSE 0 END) AS falsePositiveCount, " +
            "SUM(CASE WHEN userVerdict = 'TRUE_POSITIVE' THEN 1 ELSE 0 END) AS truePositiveCount " +
            "FROM security_incidents " +
            "WHERE userVerdict != '' " +
            "GROUP BY checkId " +
            "ORDER BY falsePositiveCount DESC"
    )
    fun observeVerdictStats(): Flow<List<CheckVerdictStatRow>>

    @Query("DELETE FROM security_incidents")
    suspend fun deleteAll()
}
