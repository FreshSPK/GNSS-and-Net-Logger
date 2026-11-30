package com.example.data.db

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "coverage_grid",
    primaryKeys = ["gridKey", "simSlot", "plmn", "rat"],
    indices = [
        Index(value = ["simSlot", "plmn", "rat"]),
        Index(value = ["centerLat", "centerLon"])
    ]
)
data class CoverageGridEntity(
    val gridKey: String,
    val simSlot: Int, // 0 = combined, 1 = SIM1, 2 = SIM2
    val plmn: String,
    val rat: String,
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val centerLat: Double,
    val centerLon: Double,
    val medianRsrp: Float,
    val medianSinr: Float? = null,
    val sampleCount: Int,
    val updatedAtMs: Long
)
