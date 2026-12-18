package com.example.model

enum class ThreatSeverity {
    OK,
    INFO,
    WARNING,
    CRITICAL,
    NOT_EVALUATED
}

fun ThreatSeverity.rank(): Int = when (this) {
    ThreatSeverity.CRITICAL -> 3
    ThreatSeverity.WARNING -> 2
    ThreatSeverity.INFO -> 1
    ThreatSeverity.OK -> 0
    ThreatSeverity.NOT_EVALUATED -> -1
}

enum class BtsCoverage {
    NONE,
    SPARSE,
    OK
}

enum class ThreatCategory {
    GNSS_SPOOFING,
    GNSS_JAMMING,
    TIME_ANOMALY,
    CELLULAR_SPOOFING,
    CELLULAR_JAMMING,
    INTEGRITY
}

enum class SimulatedAttackType {
    NONE,
    GNSS_SPOOFING,
    GNSS_JAMMING,
    IMSI_CATCHER_2G,
    TA_POWER_SPOOF,
    TIME_DRIFT_ATTACK
}

data class SecurityCheckResult(
    val id: String,
    val category: ThreatCategory,
    val severity: ThreatSeverity,
    val titleCs: String,
    val titleEn: String,
    val summaryCs: String,
    val summaryEn: String,
    val measuredValue: String,
    val expectedRange: String,
    val scoreImpact: Int = 0
)

data class TimeSyncDiagnostics(
    val ntpTimeMs: Long? = null,
    val ntpServer: String = "—",
    val ntpRttMs: Long? = null,
    val ntpStratum: Int? = null,
    val ntpError: String? = null,
    val lastNtpSyncEpochMs: Long? = null,
    val isNtpSyncing: Boolean = false,
    val systemTimeMs: Long = System.currentTimeMillis(),
    val gnssFixTimeMs: Long? = null,
    val gnssHardwareUtcMs: Long? = null,
    val gnssMinusNtpMs: Long? = null,
    val systemMinusNtpMs: Long? = null,
    val gnssMinusSystemMs: Long? = null,
    val clockDiscontinuityCount: Int = 0,
    val clockDriftNanosPerSec: Double? = null,
    val clockBiasUncertaintyNanos: Double? = null,
    val ntpValidServersCount: Int = 0,
    val lastNtpSyncElapsedMs: Long? = null,
    val ntpSpreadMs: Long? = null
)

data class GnssSecurityMetrics(
    val isMockLocation: Boolean = false,
    val devOptionsEnabled: Boolean = false,
    val adbEnabled: Boolean = false,
    val avgCn0DbHz: Float? = null,
    val cn0StdDev: Float? = null,
    val highElevAvgCn0: Float? = null,
    val lowElevAvgCn0: Float? = null,
    val elevationCn0Inversion: Boolean = false,
    val dopplerSpreadMps: Float? = null,
    val multipathCount: Int = 0,
    val avgAgcDb: Double? = null,
    val agcBaselineDb: Double? = null,
    val agcDropDb: Double? = null,
    val agcInterferenceScore: Float = 0f,
    val l1OnlySuspicion: Boolean = false,
    val gnssVsImuMismatch: Boolean = false,
    val imuStationarySeconds: Int = 0,
    val gnssVsBaroAltJumpM: Float? = null,
    val gnssVsBtsDistanceM: Double? = null,
    val gnssVsBtsMismatch: Boolean = false,
    val jumpEventsCount: Int = 0,
    // v1.7 extended metrics
    val nonGpsSatCount: Int = 0,
    val constellationDrop: Boolean = false,
    val nmeaVsLocationDistM: Double? = null,
    val adrValidRatioPct: Float? = null,
    val frozenConstellation: Boolean = false,
    val dopplerElevMismatchCount: Int = 0,
    val cn0TakeoverJumpDb: Float? = null,
    val gnssBearingDeltaDeg: Float? = null,
    val gyroYawDeltaDeg: Float? = null,
    val gyroTurnMismatch: Boolean = false,
    val magneticFieldUt: Float? = null,
    val stepsLast6s: Int = 0,
    val walkingVsGnssMismatch: Boolean = false,
    // v1.9 rolling 120s jumps
    val jumpsLast120s: Int = 0,
    // v1.12 B4/B5/B6: AGC warm-up, L5/E5a baseline, AGC+C/N0 combo, sky geometry
    val agcWarmedUp: Boolean = false,
    val agcSamplesCount: Int = 0,
    val avgAgcL5Db: Double? = null,
    val agcL5BaselineDb: Double? = null,
    val agcL5DropDb: Double? = null,
    val cn0BaselineDbHz: Float? = null,
    val agcCn0ComboState: String = "",
    val skyElevMismatchCount: Int = 0,
    val skyBelowHorizonUsedCount: Int = 0
)

data class SimRfSecurityMetrics(
    val slotIndex: Int = 0,
    val operatorName: String = "SIM 1",
    val isServing: Boolean = false,
    val networkGen: String = "Searching",
    val timingAdvance: Int? = null,
    val taDistanceM: Double? = null,
    val btsDistanceM: Double? = null,
    val taVsBtsDeltaM: Double? = null,
    val taAnomaly: Boolean = false,
    val measuredRsrpDbm: Int? = null,
    val expectedRsrpFromTaDbm: Int? = null,
    val rsrpVsTaResidualDb: Int? = null,
    val powerVsTaAnomalyType: String? = null, // "OVERPOWER_NEAR_BTS", "IMPOSSIBLE_STRONG_FAR_TA", "SEVERE_PATH_ATTENUATION"
    val rssiDbm: Int? = null,
    val rssiMinusRsrpGapDb: Int? = null,
    val widebandJammingDetected: Boolean = false,
    val sinrDb: Float? = null,
    val tacChangesCount: Int = 0,
    val is2gDowngrade: Boolean = false,
    val isIsolatedNoNeighbors: Boolean = false,
    val dbMismatch: Boolean = false,
    val pingLossWithStrongRf: Boolean = false,
    // v1.7 extended RF metrics
    val fsplMaxExpectedDbm: Int? = null,
    val fsplExcessDb: Int? = null,
    val suspiciousCellOrBwIssue: String? = null,
    val cqiPoorWithStrongRf: Boolean = false,
    val stationaryTaDrop: Boolean = false,
    // v1.9 RF / IMSI Catcher scoring fields
    val imsiCatcherScore: Int = 0,
    val isExactBtsPin: Boolean = false,
    val btsMatchType: String = "",
    val unknownCellInDenseDb: Boolean = false,
    val tacNotInDbNear5km: Boolean = false,
    val pingEvaluated: Boolean = true
)

enum class EnvironmentProfile(val labelCs: String, val labelEn: String) {
    AUTO("AUTO", "AUTO"),
    CITY("MĚSTO", "CITY"),
    RURAL("VENKOV", "RURAL"),
    HIGHWAY("DÁLNICE", "HIGHWAY"),
    TRAIN("VLAK", "TRAIN"),
    INDOOR("BUDOVA", "INDOOR")
}

enum class AlertSoundMode(val labelCs: String, val labelEn: String) {
    SOUND("Zvuk", "Sound"),
    VIBRATE("Vibrace", "Vibrate"),
    SILENT("Tichý", "Silent")
}

enum class IncidentVerdict(val code: String, val labelCs: String, val labelEn: String) {
    NONE("", "Bez verdiktu", "Unreviewed"),
    TRUE_POSITIVE("TRUE_POSITIVE", "Skutečný", "True Positive"),
    FALSE_POSITIVE("FALSE_POSITIVE", "Falešný poplach", "False Positive"),
    UNKNOWN("UNKNOWN", "Nevím", "Uncertain");

    companion object {
        fun fromCode(code: String?): IncidentVerdict =
            entries.firstOrNull { it.code == code } ?: NONE
    }
}

data class ExternalGnssState(
    val isEnabled: Boolean = false,
    val isConnected: Boolean = false,
    val deviceName: String = "",
    val deviceAddress: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val utcMs: Long? = null,
    val hdop: Float? = null,
    val satellitesUsed: Int = 0,
    val lastUpdateElapsedMs: Long = 0L,
    val lastError: String? = null
)

data class TaCalibrationStats(
    val sampleCount: Int = 0,
    val distinctCellCount: Int = 0,
    val medianRatio: Double? = null,
    val p05Ratio: Double? = null,
    val p95Ratio: Double? = null,
    val suggestMode2: Boolean = false
)

data class OfflineRegionMetadata(
    val id: String,
    val name: String,
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double,
    val minZoom: Int,
    val maxZoom: Int,
    val tileCount: Int,
    val sizeBytes: Long,
    val downloadedAtMs: Long
)

data class SecurityCheckDescriptor(
    val id: String,
    val titleCs: String,
    val titleEn: String
)

object SecurityCheckCatalog {
    val ALL: List<SecurityCheckDescriptor> = listOf(
        SecurityCheckDescriptor("gnss_mock", "Mock Location / Fake GPS", "Mock Location / Fake GPS"),
        SecurityCheckDescriptor("gnss_agc_jam", "GNSS AGC Zarušení pásma", "GNSS AGC Jamming"),
        SecurityCheckDescriptor("gnss_agc_cn0_combo", "Kombinace AGC + C/N0 (Spoofer vs. Jammer)", "AGC + C/N0 Combo (Spoofer vs. Jammer)"),
        SecurityCheckDescriptor("gnss_sky_geometry", "Geometrie oblohy vs. almanach", "Sky Geometry vs. Almanac"),
        SecurityCheckDescriptor("gnss_cn0_profile", "Profil C/N0 & Inverze elevace", "C/N0 Profile & Elevation Inversion"),
        SecurityCheckDescriptor("gnss_doppler", "Orbitální Dopplerův rozptyl", "Orbital Doppler Spread"),
        SecurityCheckDescriptor("gnss_dual_band", "Konzistence L1 vs. L5/E5a", "L1 vs. L5/E5a Consistency"),
        SecurityCheckDescriptor("gnss_imu_kinematics", "GNSS vs. IMU & Barometr", "GNSS vs. IMU & Barometer"),
        SecurityCheckDescriptor("gnss_vs_bts_geo", "Prostorová kontrola GNSS vs. BTS", "Spatial GNSS vs. BTS"),
        SecurityCheckDescriptor("gnss_constellation_drop", "Výpadek vícekonstelačního příjmu", "Multi-Constellation Drop"),
        SecurityCheckDescriptor("gnss_nmea_vs_location", "NMEA vs. Location API", "NMEA vs. Location API"),
        SecurityCheckDescriptor("gnss_adr_doppler_freeze", "ADR, opačný Doppler & zamrzlé nebe", "ADR, Opposite Doppler & Sky Freeze"),
        SecurityCheckDescriptor("gnss_gyro_heading", "Gyroskop vs. kurz & Magnetometr", "Gyro Yaw vs. Bearing & Mag"),
        SecurityCheckDescriptor("imu_step_speed", "Krokoměr vs. rychlost GNSS", "Step Cadence vs. GNSS Speed"),
        SecurityCheckDescriptor("gnss_external_ref", "Externí BT GNSS reference", "External BT GNSS Reference"),
        SecurityCheckDescriptor("time_triple_sync", "Čas GNSS vs. OS/NITZ vs. NTP", "Clock Skew: GNSS vs. OS/NITZ vs. NTP"),
        SecurityCheckDescriptor("gnss_hw_clock", "Stabilita hodin GnssClock", "GNSS Hardware Clock Stability"),
        SecurityCheckDescriptor("sim1_ta_vs_bts", "SIM 1: TA vs. poloha BTS", "SIM 1: TA vs. BTS Distance"),
        SecurityCheckDescriptor("sim1_power_vs_ta", "SIM 1: Výkon RSRP vs. TA", "SIM 1: RSRP Power vs. TA"),
        SecurityCheckDescriptor("sim1_rf_jamming", "SIM 1: RF Rušení (RSSI−RSRP)", "SIM 1: RF Jamming (RSSI−RSRP)"),
        SecurityCheckDescriptor("sim1_imsi_catcher", "SIM 1: IMSI Catcher & 2G", "SIM 1: IMSI Catcher & 2G"),
        SecurityCheckDescriptor("sim1_unknown_cell", "SIM 1: Naučená mapa buněk", "SIM 1: Learned Cell Map"),
        SecurityCheckDescriptor("sim1_fspl_and_cqi", "SIM 1: FSPL, CQI & Test ID", "SIM 1: FSPL, CQI & Test IDs"),
        SecurityCheckDescriptor("sim1_imu_ta_drop", "SIM 1: Pokles TA v klidu", "SIM 1: Stationary TA Drop"),
        SecurityCheckDescriptor("sim2_ta_vs_bts", "SIM 2: TA vs. poloha BTS", "SIM 2: TA vs. BTS Distance"),
        SecurityCheckDescriptor("sim2_power_vs_ta", "SIM 2: Výkon RSRP vs. TA", "SIM 2: RSRP Power vs. TA"),
        SecurityCheckDescriptor("sim2_rf_jamming", "SIM 2: RF Rušení (RSSI−RSRP)", "SIM 2: RF Jamming (RSSI−RSRP)"),
        SecurityCheckDescriptor("sim2_imsi_catcher", "SIM 2: IMSI Catcher & 2G", "SIM 2: IMSI Catcher & 2G"),
        SecurityCheckDescriptor("sim2_unknown_cell", "SIM 2: Naučená mapa buněk", "SIM 2: Learned Cell Map"),
        SecurityCheckDescriptor("sim2_fspl_and_cqi", "SIM 2: FSPL, CQI & Test ID", "SIM 2: FSPL, CQI & Test IDs"),
        SecurityCheckDescriptor("sim2_imu_ta_drop", "SIM 2: Pokles TA v klidu", "SIM 2: Stationary TA Drop"),
        SecurityCheckDescriptor("dual_sim_cross_check", "Křížová korelace Dual-SIM", "Dual-SIM Cross-Check"),
        SecurityCheckDescriptor("net_integrity", "Integrita dat, DNS & VPN", "Network, DNS & VPN Integrity")
    )
}

data class SecurityIncident(
    val id: Long,
    val timestampMs: Long,
    val category: ThreatCategory,
    val severity: ThreatSeverity,
    val titleCs: String,
    val titleEn: String,
    val detailCs: String,
    val detailEn: String,
    val sessionId: Long? = null,
    val checkId: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val inputsJson: String = "",
    val userNote: String = "",
    val userVerdict: String = ""
)

data class SecurityAnalysisState(
    val overallRiskScore: Int = 0,
    val overallStatus: ThreatSeverity = ThreatSeverity.OK,
    val gnssRiskScore: Int = 0,
    val rfRiskScore: Int = 0,
    val timeRiskScore: Int = 0,
    val checks: List<SecurityCheckResult> = emptyList(),
    val timeDiagnostics: TimeSyncDiagnostics = TimeSyncDiagnostics(),
    val gnssMetrics: GnssSecurityMetrics = GnssSecurityMetrics(),
    val sim1RfMetrics: SimRfSecurityMetrics = SimRfSecurityMetrics(slotIndex = 0, operatorName = "SIM 1"),
    val sim2RfMetrics: SimRfSecurityMetrics = SimRfSecurityMetrics(slotIndex = 1, operatorName = "SIM 2"),
    val hasVpnActive: Boolean = false,
    val hasValidatedInternet: Boolean = true,
    val recentIncidents: List<SecurityIncident> = emptyList(),
    val activeSimulatedAttack: SimulatedAttackType = SimulatedAttackType.NONE,
    val lastEvaluatedMs: Long = System.currentTimeMillis(),
    val isDeepScanning: Boolean = false,
    val lastDeepScanTimeMs: Long? = null,
    // v1.10 additions
    val configuredProfile: EnvironmentProfile = EnvironmentProfile.AUTO,
    val resolvedProfile: EnvironmentProfile = EnvironmentProfile.CITY,
    val externalGnss: ExternalGnssState = ExternalGnssState(),
    // v1.12 N1/N2 additions
    val sim1BtsCoverage: BtsCoverage = BtsCoverage.OK,
    val sim2BtsCoverage: BtsCoverage = BtsCoverage.OK,
    val evaluatedChecksCount: Int = 0,
    val totalChecksCount: Int = 0
)
