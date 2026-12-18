package com.example.security

import com.example.bts.BtsGeoUtils
import com.example.data.db.TelemetryRecord
import com.example.model.*
import org.json.JSONObject

data class ReEvaluationCheckChange(
    val checkId: String,
    val titleCs: String,
    val titleEn: String,
    val oldSeverity: ThreatSeverity,
    val newSeverity: ThreatSeverity
)

data class SessionReEvaluationSummary(
    val evaluatedRecords: Int,
    val addedAlarmsCount: Int,
    val removedAlarmsCount: Int,
    val unchangedAlarmsCount: Int,
    val addedByCheck: Map<String, Int>,
    val removedByCheck: Map<String, Int>,
    val checkTitles: Map<String, Pair<String, String>>,
    val legacySnapshotCount: Int = 0
)

/**
 * F2 & F3: Serializes/deserializes the security check input snapshot + per-check severities
 * to compact JSON for TelemetryRecord.securityInputsJson and SecurityIncidentEntity.inputsJson.
 */
object SecurityInputSerializer {

    fun serialize(
        gnss: GnssState,
        cellular: CellularState,
        timeDiag: TimeSyncDiagnostics,
        ctx: SecurityContextSnapshot,
        result: SecurityAnalysisState
    ): String {
        return try {
            val root = JSONObject()
            root.put("profile", result.resolvedProfile.name)
            root.put("risk", result.overallRiskScore)
            root.put("status", result.overallStatus.name)

            val gObj = JSONObject().apply {
                put("hasFix", gnss.hasFix)
                put("lat", gnss.latitude)
                put("lon", gnss.longitude)
                put("speedKmh", gnss.speedKmh.toDouble())
                put("hAcc", gnss.horizontalAccuracyM.toDouble())
                put("hdop", gnss.hdop.toDouble())
                put("satUsed", gnss.satellitesUsedInFix)
                put("satView", gnss.satellitesInView)
                result.gnssMetrics.avgCn0DbHz?.let { put("avgCn0", it.toDouble()) }
                result.gnssMetrics.cn0StdDev?.let { put("cn0Std", it.toDouble()) }
                result.gnssMetrics.highElevAvgCn0?.let { put("highElCn0", it.toDouble()) }
                result.gnssMetrics.lowElevAvgCn0?.let { put("lowElCn0", it.toDouble()) }
                gnss.dopplerSpreadMps?.let { put("dopplerSpread", it.toDouble()) }
                put("agcScore", gnss.agcInterferenceScore.toDouble())
                put("jamAlert", gnss.jammingAlert)
                put("agcWarm", gnss.agcWarmedUp)
                put("agcCnt", gnss.agcSamplesCount)
                gnss.avgAgcDb?.let { put("avgAgc", it) }
                gnss.agcBaselineDb?.let { put("agcBase", it) }
                gnss.avgAgcL5Db?.let { put("avgAgcL5", it) }
                gnss.agcL5BaselineDb?.let { put("agcBaseL5", it) }
                gnss.nmeaVsLocationDistM?.let { put("nmeaDist", it) }
                put("l1", gnss.l1Count)
                put("l5View", gnss.l5InViewCount)
                put("hasDual", gnss.hasEverSeenDualFreq)
                put("hasMulti", gnss.hasEverSeenMultiConstellation)
                put("adrValid", gnss.adrValidCount)
                put("hasAdr", gnss.hasEverSeenValidAdr)
                put("fullTrk", gnss.fullTrackingEnabled)
                gnss.cn0BaselineDbHz?.let { put("cn0Base", it.toDouble()) }
                put("isMock", gnss.isMockLocation)
                put("jumps120", gnss.jumpsLast120s)
                put("jumpsTotal", gnss.jumpEventsCount)
                put("imuStat", ctx.isImuStationaryNow)
                put("imuStatSec", ctx.imuStationarySeconds)
                ctx.gnssSpeedDeltaWindowMps?.let { put("gnssDv", it.toDouble()) }
                ctx.baroAltDelta5sM?.let { put("baroDa", it.toDouble()) }
                ctx.gnssAltDelta5sM?.let { put("gnssDa", it.toDouble()) }
                ctx.gnssBearingDelta4sDeg?.let { put("bearD", it.toDouble()) }
                ctx.gyroYawDelta4sDeg?.let { put("yawD", it.toDouble()) }
                ctx.magneticFieldUt?.let { put("magUt", it.toDouble()) }
                put("steps6s", ctx.stepsLast6s)
                put("walking", ctx.isWalkingDetected)
                ctx.cn0TakeoverJumpDb?.let { put("cn0Jump", it.toDouble()) }
                put("oppDop", ctx.dopplerElevationMismatchCount)
                put("frozenSky", ctx.frozenConstellationDetected)
                put("frozenAcc", ctx.frozenAccuracyWithHighHdop)
                result.gnssMetrics.nmeaVsLocationDistM?.let { put("nmeaDist", it) }
                ctx.externalGnssDistM?.let { put("extGnssDist", it) }
                ctx.externalGnssTimeDiffMs?.let { put("extGnssTimeDiff", it) }
                put("l1only10s", ctx.l1OnlySustained10s)
                put("cdrop10s", ctx.constellationDropSustained10s)
                put("adr15s", ctx.adrMissingSustained15s)
                put("ext3", ctx.externalGnssMismatchSustained3Epochs)
                put("extTime3", ctx.externalGnssTimeSkewSustained3Epochs)
                ctx.nmeaMismatchConsecutiveEpochs?.let { put("nmeaEp", it) }
            }
            root.put("gnss", gObj)

            val tObj = JSONObject().apply {
                timeDiag.gnssMinusNtpMs?.let { put("gnssNtp", it) }
                result.timeDiagnostics.gnssMinusNtpMs?.let { put("gnssNtp", it) }
                result.timeDiagnostics.systemMinusNtpMs?.let { put("sysNtp", it) }
                result.timeDiagnostics.gnssMinusSystemMs?.let { put("gnssSys", it) }
                result.timeDiagnostics.ntpSpreadMs?.let { put("ntpSpread", it) }
                put("clockDiscDelta", ctx.inFixClockDiscontinuityJumps ?: 0)
                gnss.clockDriftNanosPerSec?.let { put("drift", it) }
                put("hasClock", gnss.hasGnssClockData)
                put("autoTime", ctx.isAutoTimeEnabled)
            }
            root.put("time", tObj)

            fun simJson(
                sim: SimCellInfo,
                rf: SimRfSecurityMetrics,
                tac2m: Int,
                taDrop: Boolean,
                fspl5s: Boolean,
                jam5s: Boolean,
                denseUnk: Boolean,
                tac5km: Boolean
            ): JSONObject =
                JSONObject().apply {
                    put("serving", sim.isServing)
                    put("op", sim.operatorAlpha)
                    put("plmn", sim.plmn)
                    put("gen", sim.networkGen)
                    put("tac", sim.tac)
                    put("ci", sim.ci)
                    put("pci", sim.pci)
                    put("arfcn", sim.earfcnOrArfcn)
                    sim.rsrp?.let { put("rsrp", it) }
                    sim.rsrq?.let { put("rsrq", it) }
                    sim.rssi?.let { put("rssi", it) }
                    sim.sinr?.let { put("sinr", it.toDouble()) }
                    sim.cqi?.let { put("cqi", it) }
                    sim.channelBandwidthKhz?.let { put("bwKhz", it) }
                    sim.dlFreqMhz?.let { put("dlFreq", it) }
                    sim.timingAdvance?.let { put("ta", it) }
                    sim.estimatedDistanceM?.let { put("taDist", it) }
                    sim.btsMatch?.distanceMeters?.let { put("btsDist", it) }
                    sim.btsMatch?.fsplDb?.let { put("fsplDb", it) }
                    sim.btsMatch?.coordSource?.let { put("btsSrc", it) }
                    sim.btsMatch?.matchType?.let { put("btsMatchType", it) }
                    sim.btsMatch?.updatedDate?.takeIf { it.isNotBlank() }?.let { put("btsUpd", it) }
                    sim.btsMatch?.importedAtMs?.takeIf { it > 0L }?.let { put("btsImpMs", it) }
                    put("hasMatch", sim.btsMatch != null)
                    put("pciMis", sim.btsMatch?.pciMismatch == true)
                    put("tacMis", sim.btsMatch?.tacMismatch == true)
                    put("neigh", sim.neighbors.size)
                    put("tac2m", tac2m)
                    put("taDrop", taDrop)
                    put("fspl5s", fspl5s)
                    put("jam5s", jam5s)
                    put("dense", denseUnk)
                    put("tac5km", tac5km)
                    put("rssiGap", rf.rssiMinusRsrpGapDb ?: JSONObject.NULL)
                }

            root.put(
                "sim1",
                simJson(
                    cellular.sim1,
                    result.sim1RfMetrics,
                    ctx.sim1TacChanges2Min,
                    ctx.stationaryTaDropDetectedSim1,
                    ctx.sim1PowerVsTaFsplSustained5s,
                    ctx.sim1RfJamCriticalSustained5s,
                    ctx.sim1UnknownInDenseDb,
                    ctx.sim1TacNotInDbNear5km
                )
            )
            root.put(
                "sim2",
                simJson(
                    cellular.sim2,
                    result.sim2RfMetrics,
                    ctx.sim2TacChanges2Min,
                    ctx.stationaryTaDropDetectedSim2,
                    ctx.sim2PowerVsTaFsplSustained5s,
                    ctx.sim2RfJamCriticalSustained5s,
                    ctx.sim2UnknownInDenseDb,
                    ctx.sim2TacNotInDbNear5km
                )
            )
            root.put("s1Unk", ctx.sim1LearnedUnknown)
            root.put("s1Conf", ctx.sim1LearnedConflict)
            root.put("s2Unk", ctx.sim2LearnedUnknown)
            root.put("s2Conf", ctx.sim2LearnedConflict)
            root.put("sites2km", ctx.btsSitesWithin2km)
            root.put("djam10s", ctx.dualSimJamSustained10s)
            root.put("dnsChg", ctx.dnsChangedWithinPlmn)
            root.put("validated", ctx.hasValidatedInternet)
            root.put("pingEval", ctx.pingEvaluated)
            root.put("vSnap", 11)

            val sevObj = JSONObject()
            for (c in result.checks) {
                sevObj.put(c.id, c.severity.name)
            }
            root.put("sev", sevObj)
            root.toString()
        } catch (_: Exception) {
            ""
        }
    }

    fun parseCheckSeverities(json: String): Map<String, ThreatSeverity> {
        if (json.isBlank()) return emptyMap()
        return try {
            val sevObj = JSONObject(json).optJSONObject("sev") ?: return emptyMap()
            val map = LinkedHashMap<String, ThreatSeverity>()
            val keys = sevObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = sevObj.optString(k, "")
                val sev = runCatching { ThreatSeverity.valueOf(v) }.getOrNull()
                if (sev != null) map[k] = sev
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    /**
     * F2: Reconstructs inputs from TelemetryRecord (using securityInputsJson if present, else DB columns)
     * and runs SecurityAnalyzer.evaluate() with the given EnvironmentProfile & disabled checks.
     */
    fun reEvaluateRecord(
        record: TelemetryRecord,
        profile: EnvironmentProfile,
        disabledCheckIds: Set<String>
    ): Pair<Map<String, ThreatSeverity>, SecurityAnalysisState> {
        val oldSevs = parseCheckSeverities(record.securityInputsJson)
        val root = runCatching {
            if (record.securityInputsJson.isNotBlank()) JSONObject(record.securityInputsJson) else null
        }.getOrNull()

        val gObj = root?.optJSONObject("gnss")
        val tObj = root?.optJSONObject("time")
        val s1Obj = root?.optJSONObject("sim1")
        val s2Obj = root?.optJSONObject("sim2")

        val avgCn0 = gObj?.optDouble("avgCn0", Double.NaN)?.takeIf { it.isFinite() }?.toFloat()
        val cn0Std = gObj?.optDouble("cn0Std", Double.NaN)?.takeIf { it.isFinite() }?.toFloat()
        val highEl = gObj?.optDouble("highElCn0", Double.NaN)?.takeIf { it.isFinite() }?.toFloat()
        val lowEl = gObj?.optDouble("lowElCn0", Double.NaN)?.takeIf { it.isFinite() }?.toFloat()

        // Synthesize representative satellites when JSON holds aggregate C/N0 stats
        val satCount = (gObj?.optInt("satView", record.satellitesInView) ?: record.satellitesInView).coerceAtLeast(0)
        val synthSats = if (satCount >= 4 && avgCn0 != null) {
            val std = cn0Std ?: 3.5f
            val hVal = highEl ?: (avgCn0 + 2f)
            val lVal = lowEl ?: (avgCn0 - 3f)
            (0 until satCount).map { i ->
                val isHigh = i < satCount / 2
                val constType = if (i % 2 == 0) 1 else 3
                val el = if (isHigh) 55f + (i % 4) * 5f else 12f + (i % 4) * 2f
                val baseCn0 = if (isHigh) hVal else lVal
                val jitter = if (i % 2 == 0) std * 0.5f else -std * 0.5f
                SatelliteInfo(
                    svid = i + 1,
                    constellationType = constType,
                    constellationName = if (constType == 1) "GPS" else "GALILEO",
                    cn0DbHz = (baseCn0 + jitter).coerceIn(10f, 55f),
                    elevationDegrees = el,
                    azimuthDegrees = ((i * 45) % 360).toFloat(),
                    hasCarrierFrequency = true,
                    carrierFrequencyHz = 1575420000f,
                    bandLabel = "L1",
                    usedInFix = i < (gObj?.optInt("satUsed", record.satellitesUsedInFix) ?: record.satellitesUsedInFix)
                )
            }
        } else {
            emptyList()
        }

        val hasFix = gObj?.optBoolean("hasFix", record.latitude != 0.0 || record.longitude != 0.0)
            ?: (record.latitude != 0.0 || record.longitude != 0.0)
        val agcScore = gObj?.optDouble("agcScore", record.agcInterferenceScore.toDouble())?.toFloat()
            ?: record.agcInterferenceScore

        val gnss = GnssState(
            hasFix = hasFix,
            latitude = record.latitude,
            longitude = record.longitude,
            altitudeMsl = record.altitudeMsl,
            altitudeWgs84 = record.altitudeWgs84,
            speedKmh = record.speedKmh,
            speedMs = record.speedMs,
            bearingDeg = record.bearingDeg,
            horizontalAccuracyM = record.horizontalAccuracyM,
            verticalAccuracyM = record.verticalAccuracyM,
            satellitesInView = satCount,
            satellitesUsedInFix = gObj?.optInt("satUsed", record.satellitesUsedInFix) ?: record.satellitesUsedInFix,
            satellites = synthSats,
            agcInterferenceScore = agcScore,
            jammingAlert = gObj?.optBoolean("jamAlert", false) == true,
            l1Count = gObj?.optInt("l1", satCount) ?: satCount,
            l5InViewCount = gObj?.optInt("l5View", 0) ?: 0,
            hasEverSeenDualFreq = gObj?.optBoolean("hasDual", false) == true,
            hasEverSeenMultiConstellation = gObj?.optBoolean("hasMulti", false) == true,
            adrValidCount = gObj?.optInt("adrValid", 0) ?: 0,
            hasEverSeenValidAdr = gObj?.optBoolean("hasAdr", false) == true,
            isMockLocation = gObj?.optBoolean("isMock", false) == true,
            jumpsLast120s = gObj?.optInt("jumps120", 0) ?: 0,
            jumpEventsCount = gObj?.optInt("jumpsTotal", 0) ?: 0,
            avgAgcDb = gObj?.optDouble("avgAgc", Double.NaN)?.takeIf { it.isFinite() },
            agcBaselineDb = gObj?.optDouble("agcBase", Double.NaN)?.takeIf { it.isFinite() },
            avgAgcL5Db = gObj?.optDouble("avgAgcL5", Double.NaN)?.takeIf { it.isFinite() },
            agcL5BaselineDb = gObj?.optDouble("agcBaseL5", Double.NaN)?.takeIf { it.isFinite() },
            agcWarmedUp = gObj?.optBoolean("agcWarm", false) == true,
            agcSamplesCount = gObj?.optInt("agcCnt", 0) ?: 0,
            dopplerSpreadMps = gObj?.optDouble("dopplerSpread", Double.NaN)?.takeIf { it.isFinite() }?.toFloat() ?: record.rawDopplerHz,
            nmeaVsLocationDistM = gObj?.optDouble("nmeaDist", Double.NaN)?.takeIf { it.isFinite() },
            hasGnssClockData = tObj?.optBoolean("hasClock", false) == true,
            clockDriftNanosPerSec = tObj?.optDouble("drift", Double.NaN)?.takeIf { it.isFinite() },
            hdop = record.hdop,
            pdop = record.pdop,
            fullTrackingEnabled = gObj?.optBoolean("fullTrk", true) ?: true,
            cn0BaselineDbHz = gObj?.optDouble("cn0Base", Double.NaN)?.takeIf { it.isFinite() }?.toFloat()
        )

        val gnssNtp = tObj?.optLong("gnssNtp", Long.MIN_VALUE)?.takeIf { it != Long.MIN_VALUE } ?: record.gnssMinusNtpMs
        val sysNtp = tObj?.optLong("sysNtp", Long.MIN_VALUE)?.takeIf { it != Long.MIN_VALUE } ?: 0L
        val ntpSpread = tObj?.optLong("ntpSpread", Long.MIN_VALUE)?.takeIf { it != Long.MIN_VALUE }
        val timeBase = 1_700_000_000_000L
        val timeDiag = if (gnssNtp != null) {
            TimeSyncDiagnostics(
                ntpTimeMs = timeBase,
                systemTimeMs = timeBase + sysNtp,
                gnssFixTimeMs = timeBase + gnssNtp,
                gnssHardwareUtcMs = timeBase + gnssNtp,
                ntpSpreadMs = ntpSpread
            )
        } else {
            TimeSyncDiagnostics(ntpTimeMs = null, systemTimeMs = timeBase, ntpSpreadMs = ntpSpread)
        }

        fun buildSim(slot: Int, obj: JSONObject?): Pair<SimCellInfo, Int?> {
            val isS1 = slot == 0
            val op = obj?.optString("op") ?: if (isS1) record.sim1Operator else record.sim2Operator
            val gen = obj?.optString("gen") ?: if (isS1) record.sim1NetworkGen else record.sim2NetworkGen
            val plmn = obj?.optString("plmn") ?: if (isS1) record.sim1Plmn else record.sim2Plmn
            val tac = obj?.optString("tac") ?: if (isS1) record.sim1TacLac else record.sim2TacLac
            val ci = obj?.optString("ci") ?: if (isS1) record.sim1CellId else record.sim2CellId
            val pci = obj?.optInt("pci") ?: if (isS1) record.sim1Pci else record.sim2Pci
            val arfcn = obj?.optInt("arfcn") ?: if (isS1) record.sim1Arfcn else record.sim2Arfcn
            val rsrp = obj?.optNullableInt("rsrp") ?: if (isS1) record.sim1Rsrp else record.sim2Rsrp
            val rsrq = obj?.optNullableInt("rsrq") ?: if (isS1) record.sim1Rsrq else record.sim2Rsrq
            val rssi = obj?.optNullableInt("rssi") ?: if (isS1) record.sim1Rssi else record.sim2Rssi
            val sinr = obj?.optDouble("sinr", Double.NaN)?.takeIf { it.isFinite() }?.toFloat()
                ?: if (isS1) record.sim1Sinr else record.sim2Sinr
            val cqi = obj?.optNullableInt("cqi")
            val bwKhz = obj?.optNullableInt("bwKhz")
            val ta = obj?.optNullableInt("ta") ?: if (isS1) record.sim1TimingAdvance else record.sim2TimingAdvance
            val taDist = obj?.optDouble("taDist", Double.NaN)?.takeIf { it.isFinite() }
                ?: if (isS1) record.sim1EstimatedDistanceM else record.sim2EstimatedDistanceM
            val btsDist = obj?.optDouble("btsDist", Double.NaN)?.takeIf { it.isFinite() }
                ?: if (isS1) record.sim1BtsDistanceM else record.sim2BtsDistanceM
            val fsplDb = obj?.optDouble("fsplDb", Double.NaN)?.takeIf { it.isFinite() }
            val btsSrc = obj?.optString("btsSrc", "").orEmpty()
            val matchType = obj?.optString("btsMatchType", "CI").orEmpty().ifBlank { "CI" }
            val hasMatch = obj?.optBoolean("hasMatch", btsDist != null) ?: (btsDist != null)
            val hasNeighKey = obj?.has("neigh") == true && !obj.isNull("neigh")
            val neighCnt = if (hasNeighKey) obj?.optInt("neigh", 0) else null
            val serving = obj?.optBoolean("serving", gen.isNotBlank() && gen != "Searching" && gen != "No Service")
                ?: (gen.isNotBlank() && gen != "Searching" && gen != "No Service")

            val btsMatch = if (hasMatch) {
                BtsMatchInfo(
                    operatorPlmn = plmn,
                    operatorName = op,
                    cellId = ci.toLongOrNull() ?: 0L,
                    enodebId = 0L,
                    sectorId = 0,
                    dbPci = pci,
                    dbTac = tac.toIntOrNull() ?: 0,
                    dbBand = if (isS1) record.sim1Band else record.sim2Band,
                    updatedDate = obj?.optString("btsUpd", "").orEmpty(),
                    locationName = if (isS1) record.sim1BtsLocation else record.sim2BtsLocation,
                    coordSource = btsSrc,
                    distanceMeters = btsDist,
                    fsplDb = fsplDb,
                    matchType = matchType,
                    pciMismatch = obj?.optBoolean("pciMis", false) == true,
                    tacMismatch = obj?.optBoolean("tacMis", false) == true,
                    importedAtMs = obj?.optLong("btsImpMs", 0L) ?: 0L
                )
            } else null

            return SimCellInfo(
                slotIndex = slot,
                isServing = serving,
                operatorAlpha = op,
                plmn = plmn,
                networkGen = gen,
                tac = tac,
                ci = ci,
                pci = pci,
                earfcnOrArfcn = arfcn,
                band = if (isS1) record.sim1Band else record.sim2Band,
                rsrp = rsrp,
                rsrq = rsrq,
                rssi = rssi,
                sinr = sinr,
                cqi = cqi,
                channelBandwidthKhz = bwKhz,
                dlFreqMhz = obj?.optDouble("dlFreq", Double.NaN)?.takeIf { it.isFinite() },
                timingAdvance = ta,
                estimatedDistanceM = taDist,
                neighbors = emptyList(),
                btsMatch = btsMatch
            ) to neighCnt
        }

        val (sim1Info, neighCount1) = buildSim(0, s1Obj)
        val (sim2Info, neighCount2) = buildSim(1, s2Obj)

        val cellular = CellularState(
            sim1 = sim1Info,
            sim2 = sim2Info,
            pingRttMs = record.pingRttMs,
            pingPacketLoss = record.pingPacketLoss
        )

        val ctx = SecurityContextSnapshot(
            isImuStationaryNow = gObj?.optBoolean("imuStat", false) == true,
            imuStationarySeconds = gObj?.optInt("imuStatSec", 0) ?: 0,
            gnssSpeedDeltaWindowMps = gObj?.optDouble("gnssDv", 0.0)?.toFloat() ?: 0f,
            baroAltDelta5sM = gObj?.optDouble("baroDa", Double.NaN)?.takeIf { it.isFinite() }?.toFloat(),
            gnssAltDelta5sM = gObj?.optDouble("gnssDa", Double.NaN)?.takeIf { it.isFinite() }?.toFloat(),
            gnssBearingDelta4sDeg = gObj?.optDouble("bearD", Double.NaN)?.takeIf { it.isFinite() }?.toFloat(),
            gyroYawDelta4sDeg = gObj?.optDouble("yawD", Double.NaN)?.takeIf { it.isFinite() }?.toFloat(),
            magneticFieldUt = gObj?.optDouble("magUt", Double.NaN)?.takeIf { it.isFinite() }?.toFloat(),
            stepsLast6s = gObj?.optInt("steps6s", 0) ?: 0,
            isWalkingDetected = gObj?.optBoolean("walking", false) == true,
            cn0TakeoverJumpDb = gObj?.optDouble("cn0Jump", Double.NaN)?.takeIf { it.isFinite() }?.toFloat(),
            dopplerElevationMismatchCount = gObj?.optInt("oppDop", 0) ?: 0,
            frozenConstellationDetected = gObj?.optBoolean("frozenSky", false) == true,
            frozenAccuracyWithHighHdop = gObj?.optBoolean("frozenAcc", false) == true,
            inFixClockDiscontinuityJumps = tObj?.optInt("clockDiscDelta", 0),
            isAutoTimeEnabled = tObj?.optBoolean("autoTime", true) ?: true,
            sim1TacChanges2Min = s1Obj?.optInt("tac2m", 0) ?: 0,
            sim2TacChanges2Min = s2Obj?.optInt("tac2m", 0) ?: 0,
            stationaryTaDropDetectedSim1 = s1Obj?.optBoolean("taDrop", false) == true,
            stationaryTaDropDetectedSim2 = s2Obj?.optBoolean("taDrop", false) == true,
            externalGnssDistM = gObj?.optDouble("extGnssDist", Double.NaN)?.takeIf { it.isFinite() },
            externalGnssTimeDiffMs = gObj?.optLong("extGnssTimeDiff", Long.MIN_VALUE)?.takeIf { it != Long.MIN_VALUE },
            nmeaMismatchConsecutiveEpochs = gObj?.optNullableInt("nmeaEp") ?: 0,
            l1OnlySustained10s = gObj?.optBoolean("l1only10s", false) == true,
            constellationDropSustained10s = gObj?.optBoolean("cdrop10s", false) == true,
            adrMissingSustained15s = gObj?.optBoolean("adr15s", false) == true,
            sim1PowerVsTaFsplSustained5s = s1Obj?.optBoolean("fspl5s", false) == true,
            sim2PowerVsTaFsplSustained5s = s2Obj?.optBoolean("fspl5s", false) == true,
            sim1RfJamCriticalSustained5s = s1Obj?.optBoolean("jam5s", false) == true,
            sim2RfJamCriticalSustained5s = s2Obj?.optBoolean("jam5s", false) == true,
            dualSimJamSustained10s = root?.optBoolean("djam10s", false) == true,
            sim1UnknownInDenseDb = s1Obj?.optBoolean("dense", false) == true,
            sim2UnknownInDenseDb = s2Obj?.optBoolean("dense", false) == true,
            sim1TacNotInDbNear5km = s1Obj?.optBoolean("tac5km", false) == true,
            sim2TacNotInDbNear5km = s2Obj?.optBoolean("tac5km", false) == true,
            dnsChangedWithinPlmn = root?.optBoolean("dnsChg", false) == true,
            hasValidatedInternet = root?.optBoolean("validated", true) ?: true,
            externalGnssMismatchSustained3Epochs = gObj?.optBoolean("ext3", false) == true,
            externalGnssTimeSkewSustained3Epochs = gObj?.optBoolean("extTime3", false) == true,
            pingEvaluated = root?.optBoolean("pingEval", true) ?: true,
            sim1LearnedUnknown = root?.optBoolean("s1Unk", false) == true,
            sim1LearnedConflict = root?.optBoolean("s1Conf", false) == true,
            sim2LearnedUnknown = root?.optBoolean("s2Unk", false) == true,
            sim2LearnedConflict = root?.optBoolean("s2Conf", false) == true,
            btsSitesWithin2km = root?.optInt("sites2km", 0) ?: 0,
            neighborCountOverride1 = neighCount1,
            neighborCountOverride2 = neighCount2,
            sim1BtsCoverage = root?.optString("cov1", "").takeIf { !it.isNullOrBlank() }
                ?.let { runCatching { BtsCoverage.valueOf(it) }.getOrNull() } ?: BtsCoverage.OK,
            sim2BtsCoverage = root?.optString("cov2", "").takeIf { !it.isNullOrBlank() }
                ?.let { runCatching { BtsCoverage.valueOf(it) }.getOrNull() } ?: BtsCoverage.OK
        )

        val reEvaluated = SecurityAnalyzer.evaluate(
            gnssInput = gnss,
            cellularInput = cellular,
            timeDiagInput = timeDiag,
            ctx = ctx,
            simulatedAttack = SimulatedAttackType.NONE,
            environmentProfile = profile,
            disabledCheckIds = disabledCheckIds
        )
        return oldSevs to reEvaluated
    }

    fun reEvaluateSession(
        records: List<TelemetryRecord>,
        profile: EnvironmentProfile,
        disabledCheckIds: Set<String>
    ): SessionReEvaluationSummary {
        var evaluated = 0
        var added = 0
        var removed = 0
        var unchanged = 0
        var legacyCount = 0
        val addedByCheck = LinkedHashMap<String, Int>()
        val removedByCheck = LinkedHashMap<String, Int>()
        val titles = LinkedHashMap<String, Pair<String, String>>()

        for (rec in records) {
            if (rec.securityInputsJson.isBlank() && rec.securityRiskScore == null) continue
            evaluated++
            if (!rec.securityInputsJson.contains("\"vSnap\"")) {
                legacyCount++
            }
            val (oldSevs, newState) = reEvaluateRecord(rec, profile, disabledCheckIds)
            for (chk in newState.checks) {
                titles[chk.id] = chk.titleCs to chk.titleEn
                val wasAlert = oldSevs[chk.id] in setOf(ThreatSeverity.WARNING, ThreatSeverity.CRITICAL)
                val isAlert = chk.severity in setOf(ThreatSeverity.WARNING, ThreatSeverity.CRITICAL)
                if (!wasAlert && isAlert) {
                    added++
                    addedByCheck[chk.id] = (addedByCheck[chk.id] ?: 0) + 1
                } else if (wasAlert && !isAlert) {
                    removed++
                    removedByCheck[chk.id] = (removedByCheck[chk.id] ?: 0) + 1
                } else if (wasAlert && isAlert) {
                    unchanged++
                }
            }
        }
        return SessionReEvaluationSummary(
            evaluatedRecords = evaluated,
            addedAlarmsCount = added,
            removedAlarmsCount = removed,
            unchangedAlarmsCount = unchanged,
            addedByCheck = addedByCheck,
            removedByCheck = removedByCheck,
            checkTitles = titles,
            legacySnapshotCount = legacyCount
        )
    }

    private fun JSONObject.optNullableInt(key: String): Int? =
        if (has(key) && !isNull(key)) optInt(key) else null
}
