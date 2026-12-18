package com.example.model

data class SatelliteInfo(
    val svid: Int,
    val constellationType: Int, // GnssStatus.CONSTELLATION_*
    val constellationName: String,
    val cn0DbHz: Float,
    val elevationDegrees: Float,
    val azimuthDegrees: Float,
    val hasCarrierFrequency: Boolean,
    val carrierFrequencyHz: Float,
    val bandLabel: String, // "L1/E1", "L5/E5a", "L2", etc.
    val usedInFix: Boolean,
    val pseudorangeRateMps: Float? = null, // Doppler velocity
    val adrState: String? = null // Carrier Phase / ADR status
)

data class GnssState(
    val hasFix: Boolean = false,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val altitudeMsl: Double? = null,
    val altitudeWgs84: Double = 0.0,
    val speedKmh: Float = 0f,
    val speedMs: Float = 0f,
    val bearingDeg: Float = 0f,
    val horizontalAccuracyM: Float = 0f,
    val verticalAccuracyM: Float = 0f,
    val satellitesInView: Int = 0,
    val satellitesUsedInFix: Int = 0,
    val uniqueSatellitesInView: Int = 0,
    val uniqueSatellitesUsedInFix: Int = 0,
    val pdop: Float = 0f,
    val hdop: Float = 0f,
    val vdop: Float = 0f,
    val dualFrequencyRatioPct: Float = 0f,
    val satellites: List<SatelliteInfo> = emptyList(),
    val agcInterferenceScore: Float = 0f, // 0 = normal/clear, >50 = elevated interference risk
    val jammingAlert: Boolean = false,
    val constellationCountMap: Map<String, Pair<Int, Int>> = emptyMap(), // Constellation -> (used, total)
    val l1Count: Int = 0,
    val l5Count: Int = 0,
    val l5InViewCount: Int = 0,
    val latestNmeaSentence: String? = null,
    val rawDopplerHz: Float? = null,
    val adrValidCount: Int = 0,
    val speedAccuracyKmh: Float? = null,
    val geoidSeparationM: Double? = null,
    val ttffSeconds: Float? = null,
    // v1.6 Anti-Spoofing & Clock Forensics fields
    val isMockLocation: Boolean = false,
    val fixTimestampMs: Long? = null,
    val gnssHardwareUtcMs: Long? = null,
    val clockDiscontinuityCount: Int = 0,
    val clockDriftNanosPerSec: Double? = null,
    val clockBiasUncertaintyNanos: Double? = null,
    val avgAgcDb: Double? = null,
    val agcBaselineDb: Double? = null,
    val multipathCount: Int = 0,
    val dopplerSpreadMps: Float? = null,
    val hasEverSeenDualFreq: Boolean = false,
    val jumpEventsCount: Int = 0,
    val lastJumpSpeedMs: Float? = null,
    // v1.7 Advanced GNSS & Sensor-Fusion Anti-Spoofing fields
    val hasEverSeenMultiConstellation: Boolean = false,
    val hasEverSeenValidAdr: Boolean = false,
    val nmeaLat: Double? = null,
    val nmeaLon: Double? = null,
    val nmeaVsLocationDistM: Double? = null,
    // v1.8 Clock latency alignment & HAL measurement presence
    val fixElapsedMs: Long? = null,
    val gnssHardwareUtcElapsedMs: Long? = null,
    val hasGnssClockData: Boolean = false,
    // v1.9 Rolling jump window (last 120s)
    val jumpsLast120s: Int = 0,
    // v1.12 B4: AGC warm-up state & separate L5/E5a baseline
    val agcWarmedUp: Boolean = false,
    val agcSamplesCount: Int = 0,
    val avgAgcL5Db: Double? = null,
    val agcL5BaselineDb: Double? = null,
    // v1.12 B5/B7: full tracking state & 5-min rolling C/N0 baseline
    val fullTrackingEnabled: Boolean = false,
    val cn0BaselineDbHz: Float? = null
)

data class CellNeighbor(
    val tech: String,
    val pci: Int,
    val earfcn: Int,
    val band: String,
    val rsrp: Int,
    val deltaFromServingDb: Int,
    val dlFreqMhz: Double? = null,
    val ulFreqMhz: Double? = null
)

enum class AnomalySeverity {
    INFO,
    WARNING,
    CRITICAL
}

enum class AnomalyType {
    ROGUE_BTS_ISOLATED,      // Isolated strong cell with no neighbors
    DOWNGRADE_ATTACK_2G,     // Insecure 2G GSM downgrade without mutual auth
    TAC_INCONSISTENCY,       // Sudden TAC change or invalid area code
    RF_INTERFERENCE_JAMMING, // Strong RSRP but collapsed SINR
    INVALID_CELL_ID,         // Invalid eNodeB or zero sector ID
    BTS_DB_MISMATCH          // Serving PCI/TAC differs from known operator BTS DB
}

data class CellularAnomaly(
    val type: AnomalyType,
    val severity: AnomalySeverity,
    val title: String,
    val description: String
)

data class BtsMatchInfo(
    val operatorPlmn: String,
    val operatorName: String,
    val cellId: Long,
    val enodebId: Long,
    val sectorId: Int,
    val dbPci: Int,
    val dbTac: Int,
    val dbBand: String,
    val gsmCid: String = "",
    val updatedDate: String = "",
    val importedAtMs: Long = 0L,
    val districtCode: String = "",
    val locationName: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val coordSource: String = "",
    val distanceMeters: Double? = null,
    val azimuthDeg: Float? = null,
    val taDeltaMeters: Double? = null,
    val fsplDb: Double? = null,
    val coLocatedBands: List<String> = emptyList(),
    val coLocatedCount: Int = 1,
    val matchType: String = "CI", // "CI", "PCI+TAC", "MOCN"
    val isMocnShared: Boolean = false,
    val pciMismatch: Boolean = false,
    val tacMismatch: Boolean = false
)

data class SimCellInfo(
    val slotIndex: Int = 0,
    val subscriptionId: Int = -1,
    val displayName: String = "SIM 1",
    val operatorAlpha: String = "No Service",
    val networkGen: String = "Searching", // 2G, 3G, 4G, 5G NSA, 5G SA
    val isServing: Boolean = false,
    val isDataActive: Boolean = false,
    val plmn: String = "N/A", // e.g. "230-01" or "23001"
    val tac: String = "N/A",
    val ci: String = "N/A",
    val enbOrGnbId: String = "N/A",
    val sectorId: String = "N/A",
    val pci: Int = 0,
    val earfcnOrArfcn: Int = 0,
    val band: String = "N/A",
    val channelBandwidthKhz: Int? = null, // e.g. 10000, 15000, 20000 kHz
    val dlFreqMhz: Double? = null,
    val ulFreqMhz: Double? = null,
    val rsrp: Int? = null,
    val rsrq: Int? = null,
    val rssi: Int? = null,
    val sinr: Float? = null,
    val cqi: Int? = null,
    val ssRsrp: Int? = null,
    val ssRsrq: Int? = null,
    val ssSinr: Float? = null,
    val csiRsrp: Int? = null,
    val csiRsrq: Int? = null,
    val csiSinr: Float? = null,
    val timingAdvance: Int? = null,
    val estimatedDistanceM: Double? = null,
    val neighbors: List<CellNeighbor> = emptyList(),
    val anomalies: List<CellularAnomaly> = emptyList(),
    val carrierAggregationSummary: String? = null,
    val totalAggregatedBandwidthKhz: Int? = null,
    val aggregatedCarriers: List<String> = emptyList(),
    val nrStateLabel: String? = null,
    val nrBand: String? = null,
    val nrArfcn: Int? = null,
    val nrPci: Int? = null,
    val nrDlFreqMhz: Double? = null,
    val btsMatch: BtsMatchInfo? = null,
    // v1.12 B1/B2/B8/V2: 3G WCDMA RSCP, 2G GSM BSIC, 5G NR TA µs, freshness timestamps
    val rscp: Int? = null,
    val bsic: Int? = null,
    val timingAdvanceMicros: Int? = null,
    val taUpdatedElapsedMs: Long? = null,
    val cqiUpdatedElapsedMs: Long? = null,
    val neighborsUpdatedElapsedMs: Long? = null
)

data class CellularState(
    val sim1: SimCellInfo = SimCellInfo(slotIndex = 0, displayName = "SIM 1"),
    val sim2: SimCellInfo = SimCellInfo(slotIndex = 1, displayName = "SIM 2"),
    val activeSimSlot: Int = 0,
    val pingRttMs: Long? = null,
    val pingPacketLoss: Boolean = false,
    val pingLossPct: Float? = null,
    val pingSampleCount: Int = 0,
    val lastUpdateEpochMs: Long = System.currentTimeMillis()
)

data class MotionSensorState(
    val accelX: Float = 0f,
    val accelY: Float = 0f,
    val accelZ: Float = 0f,
    val accelMagnitude: Float = 9.81f,
    val gyroX: Float = 0f,
    val gyroY: Float = 0f,
    val gyroZ: Float = 0f,
    val compassAzimuthDeg: Float = 0f,
    val verticalYawRadPerSec: Float = 0f,
    val magneticFieldUt: Float? = null,
    val stepsLast6s: Int = 0,
    val isWalkingDetected: Boolean = false,
    val isStationary: Boolean = false,
    val stationaryDurationSec: Int = 0,
    val hasSensors: Boolean = true
)

data class BatteryState(
    val temperatureC: Float? = null,
    val levelPct: Int? = null,
    val voltageMv: Int? = null,
    val isCharging: Boolean = false
)

data class EnvironmentState(
    val pressureHpa: Float? = null,
    val baseQnhHpa: Float = 1013.25f,
    val relativeAltitudeM: Float? = null,
    val seaLevelPressureHpa: Float? = null,
    val motion: MotionSensorState = MotionSensorState(),
    val battery: BatteryState = BatteryState()
)

data class ChartPoint(
    val timestampMs: Long,
    val rsrp: Float?,
    val rsrpSim2: Float? = null,
    val speedKmh: Float,
    val satCount: Int,
    val satInViewCount: Int = 0,
    val pingMs: Float?,
    val accelMagnitude: Float = 9.81f,
    val gyroZ: Float = 0f,
    val compassAzimuth: Float = 0f,
    val batteryTempC: Float? = null,
    val sim1Operator: String = "SIM 1",
    val sim2Operator: String = "SIM 2",
    val sinrSim1: Float? = null,
    val sinrSim2: Float? = null,
    val pdop: Float? = null,
    val agcScore: Float = 0f,
    val tputDlKbps: Float? = null,
    val tputUlKbps: Float? = null,
    val tputTargetKbps: Float? = null,
    val mobileRxKbps: Float? = null,
    val mobileTxKbps: Float? = null
)

data class MapTrailPoint(
    val latitude: Double,
    val longitude: Double,
    val sim1Rsrp: Int?,
    val sim2Rsrp: Int?,
    val speedKmh: Float,
    val satellitesUsed: Int,
    val satellitesInView: Int = 0,
    val pdop: Float,
    val timestampMs: Long,
    val horizontalAccuracyM: Float = 0f,
    val tputDlKbps: Float? = null,
    val tputTargetKbps: Float? = null,
    val tputStallMs: Long? = null
)

enum class LogTriggerMode {
    TIME,
    DISTANCE,
    HYBRID
}

enum class WaypointType(val code: String, val labelCs: String, val labelEn: String) {
    MANUAL("MANUAL", "Ruční značka", "Manual Waypoint"),
    AUTO_NO_SERVICE("AUTO_NO_SERVICE", "Ztráta služby >10s", "No Service >10s"),
    AUTO_2G("AUTO_2G", "Pád na 2G", "2G Downgrade"),
    AUTO_GNSS_LOSS("AUTO_GNSS_LOSS", "Ztráta GNSS >10s", "GNSS Loss >10s"),
    AUTO_ALARM("AUTO_ALARM", "CRITICAL alarm", "CRITICAL Alarm"),
    AUTO_TAC("AUTO_TAC", "Handover + TAC", "Handover + TAC"),
    SPEEDTEST("SPEEDTEST", "Speedtest", "Speedtest");

    companion object {
        fun fromCode(code: String?): WaypointType? = entries.firstOrNull { it.code == code }
    }
}

data class LoggedFieldsSelection(
    val logGnss: Boolean = true,
    val logCellularRf: Boolean = true,
    val logSensors: Boolean = true,
    val logPing: Boolean = true,
    val logNeighbors: Boolean = true,
    val logBattery: Boolean = true,
    val logNmea: Boolean = true,
    val logSpoofing: Boolean = true,
    val logRawGnssFile: Boolean = false
)

data class LoggingSettings(
    val triggerMode: LogTriggerMode = LogTriggerMode.TIME,
    val timeIntervalSeconds: Int = 1,
    val distanceThresholdMeters: Float = 5f,
    val isDemoMode: Boolean = false,
    val language: String = "SYSTEM", // "SYSTEM", "EN", "CS"
    val isDarkMode: Boolean? = null, // null = system default
    val qnhHpa: Float = 1013.25f,
    val fieldsSelection: LoggedFieldsSelection = LoggedFieldsSelection(),
    val taMultiplierMode: Int = 1, // 1 = standard 78.12m, 2 = 156.24m (manual override)
    val darkMapMode: Boolean = true,
    val audioAnomalyAlerts: Boolean = false,
    val autoGeocodeBts: Boolean = false,
    val smartStationaryFilter: Boolean = true,
    // v1.9 New Settings
    val pingIntervalMs: Long = 10_000L, // 2500L, 10_000L, 30_000L
    val nrGnbIdLenByPlmn: Map<String, Int> = emptyMap(), // e.g. "23001" -> 24
    val drivingMode: Boolean = false,
    val highContrastMode: Boolean = false,
    val fontScaleMultiplier: Float = 1.0f, // 1.0f, 1.25f, 1.5f
    val keepScreenOn: Boolean = false,
    // v1.10 New Settings (F4, F5, F6, F11, F14, F17, F18)
    val environmentProfile: EnvironmentProfile = EnvironmentProfile.AUTO,
    val disabledSecurityChecks: Set<String> = emptySet(),
    val alertHysteresisSeconds: Int = 5,
    val alertSoundMode: AlertSoundMode = AlertSoundMode.VIBRATE,
    val externalGnssEnabled: Boolean = false,
    val externalGnssDeviceAddress: String = "",
    val externalGnssDeviceName: String = "",
    val offlineMapOnly: Boolean = false,
    val voiceAlertsEnabled: Boolean = false,
    val rawGnssRinexEnabled: Boolean = false,
    val localEncryptionEnabled: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    // v1.11 New Settings (A7, A12, A16)
    val offlineTileCacheMaxMb: Int = 500, // 200, 500, 1000
    val importedMbtilesPath: String = "",
    val importedMbtilesName: String = "",
    val lockTimeoutSeconds: Int = 0, // 0 = immediate, 60 = 1 min, 300 = 5 min
    val hideInRecents: Boolean = false, // FLAG_SECURE
    val pingEnabled: Boolean = true,
    val pingHost: String = "8.8.8.8",
    val sntpEnabled: Boolean = true,
    // v1.12 B3/B6/B7/N3/N4/T1-T7/V3 settings
    val no3gPlmnPrefixes: Set<String> = setOf("230"),
    val gnssFullTrackingMode: String = "ON_LOGGING", // "OFF", "ON_LOGGING", "ALWAYS"
    val almanacCheckEnabled: Boolean = true,
    val btsCoverageMode: String = "AUTO", // "AUTO", "ALWAYS_NO_DB", "ALWAYS_WITH_DB"
    val taLearningEnabled: Boolean = false,
    val audioCellChangeBeep: Boolean = false,
    val throughputServerUrl: String = "https://speed.cloudflare.com",
    val throughputBackupUrl: String = "",
    val throughputTargetKbps: Int = 1000,
    val throughputDataLimitMb: Int = 500,
    val throughputConfirmRoaming: Boolean = true,
    val iperfServerHost: String = "",
    val iperfServerPort: Int = 5201,
    val iperfUseUdp: Boolean = false
)
