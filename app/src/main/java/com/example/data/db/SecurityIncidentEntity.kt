package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "security_incidents",
    indices = [
        Index(value = ["timestampMs"]),
        Index(value = ["checkId"]),
        Index(value = ["sessionId"])
    ]
)
data class SecurityIncidentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestampMs: Long,
    val sessionId: Long? = null,
    val checkId: String,
    val category: String,
    val severity: String,
    val titleCs: String,
    val titleEn: String,
    val detailCs: String,
    val detailEn: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val inputsJson: String = "",
    val userNote: String = "",
    val userVerdict: String = "" // "", "TRUE_POSITIVE", "FALSE_POSITIVE", "UNKNOWN"
)
