package com.example.data.db

import androidx.room.Entity
import androidx.room.Index

/**
 * N4: Locally estimated BTS tower coordinates learned via TA multilateration
 * when no external BTS database entry exists.
 */
@Entity(
    tableName = "learned_bts_positions",
    primaryKeys = ["plmn", "rat", "ci"],
    indices = [
        Index(value = ["plmn", "ci"]),
        Index(value = ["latitude", "longitude"])
    ]
)
data class LearnedBtsPositionEntity(
    val plmn: String,
    val rat: String,
    val ci: Long,
    val latitude: Double,
    val longitude: Double,
    val rmsErrorM: Double,
    val sampleCount: Int,
    val distinctSiteCount: Int,
    val angularSpreadDeg: Double,
    val updatedAtMs: Long
)
