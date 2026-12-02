package com.example.data.db

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "cell_observations",
    primaryKeys = ["plmn", "rat", "ci", "pci", "tac", "arfcn", "gridId"],
    indices = [
        Index(value = ["gridId", "plmn"]),
        Index(value = ["plmn", "ci"])
    ]
)
data class CellObservationEntity(
    val plmn: String,
    val rat: String,
    val ci: Long, // -1 for neighbor-only (pci + arfcn)
    val pci: Int,
    val tac: Int,
    val arfcn: Int,
    val gridId: String, // precision-6 geohash (~1.2 x 0.6 km)
    val firstSeenMs: Long,
    val lastSeenMs: Long,
    val seenCount: Int = 1,
    val maxRsrp: Int? = null,
    val seenDays: Int = 1,
    val lastSeenDay: Long = 0L
)
