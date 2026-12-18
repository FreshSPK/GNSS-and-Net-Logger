package com.example.export

import com.example.analytics.SessionAnalytics
import com.example.data.db.CoverageGridEntity
import com.example.data.db.LogSession
import com.example.data.db.SecurityIncidentEntity
import com.example.data.db.TelemetryDao
import com.example.data.db.TelemetryRecord
import com.example.model.SecurityCheckCatalog
import com.example.model.ThreatSeverity
import com.example.security.SecurityInputSerializer
import java.io.BufferedWriter
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.*

object Exporter {
    private const val PAGE_SIZE = 1000

    private fun createIsoFormat(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    private fun safeNum(v: Double?): Double? = if (v != null && v.isFinite()) v else null

    private fun safeNum(v: Float?): Float? = if (v != null && v.isFinite()) v else null

    private fun cleanHeaderTitle(title: String): String =
        title.replace("\r", "").replace("\n", " ")

    private suspend inline fun forEachPagedRecord(
        telemetryDao: TelemetryDao,
        sessionId: Long,
        crossinline block: (TelemetryRecord) -> Unit
    ) {
        var afterId = 0L
        while (true) {
            val page = telemetryDao.getRecordsPage(sessionId, afterId, PAGE_SIZE)
            if (page.isEmpty()) break
            for (r in page) {
                block(r)
            }
            afterId = page.last().id
            if (page.size < PAGE_SIZE) break
        }
    }

    /**
     * Paged streaming CSV writer (reads 1000 rows per query to prevent OOM on 50k+ point sessions).
     */
    suspend fun writeCsvToStream(session: LogSession, telemetryDao: TelemetryDao, outputStream: OutputStream) {
        val isoFormat = createIsoFormat()
        val writer = BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8), 32 * 1024)
        writer.apply {
            writeCsvHeader(this, session, isoFormat)
            forEachPagedRecord(telemetryDao, session.id) { r ->
                writeCsvRow(this, r, isoFormat)
            }
            flush()
        }
    }

    /**
     * Streaming CSV writer for in-memory record lists.
     */
    fun writeCsvToStream(session: LogSession, records: List<TelemetryRecord>, outputStream: OutputStream) {
        val isoFormat = createIsoFormat()
        val writer = BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8), 32 * 1024)
        writer.apply {
            writeCsvHeader(this, session, isoFormat)
            for (r in records) {
                writeCsvRow(this, r, isoFormat)
            }
            flush()
        }
    }

    private fun writeCsvHeader(writer: BufferedWriter, session: LogSession, isoFormat: SimpleDateFormat) {
        writer.append("# Signal & GNSS Field Logger - Session Export (v1.12)\n")
        writer.append("# Author: Ing. Jan Kufa, Ph.D. (VUT FEKT UREL)\n")
        writer.append("# Session: ${cleanHeaderTitle(session.title)} (ID: ${session.id})\n")
        writer.append("# Start: ${isoFormat.format(Date(session.startTimeMs))}\n")
        writer.append(
            "TimestampIso,TimestampMs,WaypointNote,WaypointType,Latitude,Longitude,AltMsl_m,AltWgs84_m,Speed_kmh,Speed_ms,Bearing_deg,HAcc_m,VAcc_m," +
                "SatsInView,SatsUsed,PDOP,HDOP,VDOP,DualFreqPct,AgcScore,Constellations,RawDoppler_Hz," +
                "Sim1Operator,Sim1PLMN,Sim1Tech,Sim1TAC,Sim1CellId,Sim1eNodeB_gNodeB,Sim1Sector,Sim1PCI,Sim1ARFCN,Sim1Band," +
                "Sim1RSRP_dBm,Sim1RSRQ_dB,Sim1RSSI_dBm,Sim1SINR_dB,Sim1SS_RSRP,Sim1SS_SINR,Sim1TA,Sim1EstDist_m," +
                "Sim2Operator,Sim2PLMN,Sim2Tech,Sim2TAC,Sim2CellId,Sim2eNodeB_gNodeB,Sim2Sector,Sim2PCI,Sim2ARFCN,Sim2Band," +
                "Sim2RSRP_dBm,Sim2RSRQ_dB,Sim2RSSI_dBm,Sim2SINR_dB,Sim2TA,Sim2EstDist_m," +
                "BestNeighborRSRP,NeighborDelta_dB,Pressure_hPa,SeaLevelPressure_hPa,BaroAlt_m,BatteryTemp_C,BatteryLevel_pct,Ping_ms,NmeaSentence," +
                "UniqueSatsInView,UniqueSatsUsed,UsedSatellites,VisibleSatellites,Sim1CA,Sim2CA," +
                "Sim1BtsLocation,Sim1BtsDistance_m,Sim1BtsAzimuth_deg,Sim2BtsLocation,Sim2BtsDistance_m,Sim2BtsAzimuth_deg," +
                "SecurityRiskScore,SecurityStatus,GnssRiskScore,RfRiskScore,TimeRiskScore,GnssMinusNtpMs,Sim1TaVsBtsDelta_m,Sim1RsrpResidual_dB,Sim1RssiRsrpGap_dB,SecurityAlertsSummary"
        )
        for (chk in SecurityCheckCatalog.ALL) {
            writer.append(",sec_${chk.id}")
        }
        writer.append(",tput_dl_kbps,tput_ul_kbps,tput_target_kbps,tput_rtt_loaded_ms,tput_stall_ms,mobile_rx_kbps,mobile_tx_kbps,link_dl_est_kbps,tput_mode")
        writer.append("\n")
    }

    private fun writeCsvRow(writer: BufferedWriter, r: TelemetryRecord, isoFormat: SimpleDateFormat) {
        val hasDop = r.satellitesUsedInFix >= 4 && r.pdop > 0f && r.pdop < 9.0f
        writer.append("${isoFormat.format(Date(r.timestampMs))},")
        writer.append("${r.timestampMs},")
        writer.append("\"${escapeCsv(r.waypointNote ?: "")}\",")
        writer.append("\"${escapeCsv(r.waypointType)}\",")
        writer.append("${safeNum(r.latitude) ?: ""},")
        writer.append("${safeNum(r.longitude) ?: ""},")
        writer.append("${safeNum(r.altitudeMsl) ?: ""},")
        writer.append("${safeNum(r.altitudeWgs84) ?: ""},")
        writer.append("${safeNum(r.speedKmh) ?: ""},")
        writer.append("${safeNum(r.speedMs) ?: ""},")
        writer.append("${safeNum(r.bearingDeg) ?: ""},")
        writer.append("${safeNum(r.horizontalAccuracyM) ?: ""},")
        writer.append("${safeNum(r.verticalAccuracyM) ?: ""},")
        writer.append("${r.satellitesInView},")
        writer.append("${r.satellitesUsedInFix},")
        writer.append("${if (hasDop) safeNum(r.pdop) ?: "-" else "-"},")
        writer.append("${if (hasDop && r.hdop > 0f) safeNum(r.hdop) ?: "-" else "-"},")
        writer.append("${if (hasDop && r.vdop > 0f) safeNum(r.vdop) ?: "-" else "-"},")
        writer.append("${safeNum(r.dualFrequencyRatioPct) ?: ""},")
        writer.append("${safeNum(r.agcInterferenceScore) ?: ""},")
        writer.append("\"${escapeCsv(r.constellationBreakdown)}\",")
        writer.append("${safeNum(r.rawDopplerHz) ?: ""},")
        writer.append("\"${escapeCsv(r.sim1Operator)}\",")
        writer.append("\"${escapeCsv(r.sim1Plmn)}\",")
        writer.append("\"${escapeCsv(r.sim1NetworkGen)}\",")
        writer.append("\"${escapeCsv(r.sim1TacLac)}\",")
        writer.append("\"${escapeCsv(r.sim1CellId)}\",")
        writer.append("\"${escapeCsv(r.sim1EnbOrGnb)}\",")
        writer.append("\"${escapeCsv(r.sim1SectorId)}\",")
        writer.append("${r.sim1Pci},")
        writer.append("${r.sim1Arfcn},")
        writer.append("\"${escapeCsv(r.sim1Band)}\",")
        writer.append("${r.sim1Rsrp ?: ""},")
        writer.append("${r.sim1Rsrq ?: ""},")
        writer.append("${r.sim1Rssi ?: ""},")
        writer.append("${safeNum(r.sim1Sinr) ?: ""},")
        writer.append("${r.sim1SsRsrp ?: ""},")
        writer.append("${safeNum(r.sim1SsSinr) ?: ""},")
        writer.append("${r.sim1TimingAdvance ?: ""},")
        writer.append("${safeNum(r.sim1EstimatedDistanceM) ?: ""},")
        writer.append("\"${escapeCsv(r.sim2Operator)}\",")
        writer.append("\"${escapeCsv(r.sim2Plmn)}\",")
        writer.append("\"${escapeCsv(r.sim2NetworkGen)}\",")
        writer.append("\"${escapeCsv(r.sim2TacLac)}\",")
        writer.append("\"${escapeCsv(r.sim2CellId)}\",")
        writer.append("\"${escapeCsv(r.sim2EnbOrGnb)}\",")
        writer.append("\"${escapeCsv(r.sim2SectorId)}\",")
        writer.append("${r.sim2Pci},")
        writer.append("${r.sim2Arfcn},")
        writer.append("\"${escapeCsv(r.sim2Band)}\",")
        writer.append("${r.sim2Rsrp ?: ""},")
        writer.append("${r.sim2Rsrq ?: ""},")
        writer.append("${r.sim2Rssi ?: ""},")
        writer.append("${safeNum(r.sim2Sinr) ?: ""},")
        writer.append("${r.sim2TimingAdvance ?: ""},")
        writer.append("${safeNum(r.sim2EstimatedDistanceM) ?: ""},")
        writer.append("${r.bestNeighborRsrp ?: ""},")
        writer.append("${r.neighborServingDeltaDb ?: ""},")
        writer.append("${safeNum(r.pressureHpa) ?: ""},")
        writer.append("${safeNum(r.seaLevelPressureHpa) ?: ""},")
        writer.append("${safeNum(r.baroRelativeAltM) ?: ""},")
        writer.append("${safeNum(r.batteryTempC) ?: ""},")
        writer.append("${r.batteryLevelPct ?: ""},")
        writer.append("${r.pingRttMs ?: ""},")
        writer.append("\"${escapeCsv(r.nmeaSentence ?: "")}\",")
        writer.append("${r.uniqueSatellitesInView},")
        writer.append("${r.uniqueSatellitesUsed},")
        writer.append("\"${escapeCsv(r.usedSatellitesDetail)}\",")
        writer.append("\"${escapeCsv(r.visibleSatellitesDetail)}\",")
        writer.append("\"${escapeCsv(r.sim1CaSummary)}\",")
        writer.append("\"${escapeCsv(r.sim2CaSummary)}\",")
        writer.append("\"${escapeCsv(r.sim1BtsLocation)}\",")
        writer.append("${safeNum(r.sim1BtsDistanceM) ?: ""},")
        writer.append("${safeNum(r.sim1BtsAzimuthDeg) ?: ""},")
        writer.append("\"${escapeCsv(r.sim2BtsLocation)}\",")
        writer.append("${safeNum(r.sim2BtsDistanceM) ?: ""},")
        writer.append("${safeNum(r.sim2BtsAzimuthDeg) ?: ""},")
        writer.append("${r.securityRiskScore ?: ""},")
        writer.append("\"${escapeCsv(r.securityStatus)}\",")
        writer.append("${r.securityGnssRisk ?: ""},")
        writer.append("${r.securityRfRisk ?: ""},")
        writer.append("${r.securityTimeRisk ?: ""},")
        writer.append("${r.gnssMinusNtpMs ?: ""},")
        writer.append("${safeNum(r.sim1TaVsBtsDeltaM) ?: ""},")
        writer.append("${r.sim1RsrpResidualDb ?: ""},")
        writer.append("${r.sim1RssiRsrpGapDb ?: ""},")
        writer.append("\"${escapeCsv(r.securityAlertsSummary)}\"")

        val checkSevMap = SecurityInputSerializer.parseCheckSeverities(r.securityInputsJson)
        val fallbackAlertMap = if (checkSevMap.isEmpty() && r.securityAlertsSummary.isNotBlank()) {
            parseAlertSummarySeverities(r.securityAlertsSummary)
        } else {
            emptyMap()
        }
        val effectiveMap = if (checkSevMap.isNotEmpty()) checkSevMap else fallbackAlertMap
        for (chk in SecurityCheckCatalog.ALL) {
            val sevStr = effectiveMap[chk.id]?.name ?: ""
            writer.append(",$sevStr")
        }
        writer.append(",${safeNum(r.tputDlKbps) ?: ""}")
        writer.append(",${safeNum(r.tputUlKbps) ?: ""}")
        writer.append(",${r.tputTargetKbps ?: ""}")
        writer.append(",${r.tputRttLoadedMs ?: ""}")
        writer.append(",${r.tputStallMs ?: ""}")
        writer.append(",${safeNum(r.mobileRxKbps) ?: ""}")
        writer.append(",${safeNum(r.mobileTxKbps) ?: ""}")
        writer.append(",${r.linkDlEstKbps ?: ""}")
        writer.append(",\"${escapeCsv(r.tputMode.orEmpty())}\"")
        writer.append("\n")
    }

    private fun parseAlertSummarySeverities(summary: String): Map<String, ThreatSeverity> {
        val map = HashMap<String, ThreatSeverity>()
        for (token in summary.split(";")) {
            val trimmed = token.trim()
            if (trimmed.isBlank()) continue
            val colonIdx = trimmed.indexOf(':')
            if (colonIdx > 0) {
                val id = trimmed.substring(0, colonIdx).trim()
                val sev = runCatching { ThreatSeverity.valueOf(trimmed.substring(colonIdx + 1).trim()) }.getOrNull()
                if (id.isNotBlank() && sev != null) map[id] = sev
            }
        }
        return map
    }

    private fun isValidExportCoord(r: TelemetryRecord): Boolean {
        val lat = safeNum(r.latitude) ?: return false
        val lon = safeNum(r.longitude) ?: return false
        return lat != 0.0 || lon != 0.0
    }

    /**
     * Paged streaming Multi-Color RSRP KML writer + Waypoint pins for Google Earth.
     */
    suspend fun writeKmlToStream(session: LogSession, telemetryDao: TelemetryDao, outputStream: OutputStream) {
        val isoFormat = createIsoFormat()
        val writer = BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8), 32 * 1024)
        writer.apply {
            writeKmlHeader(this, session)
            var firstPoint: TelemetryRecord? = null
            var validCount = 0
            var currentStyle: String? = null
            var segIdx = 1

            forEachPagedRecord(telemetryDao, session.id) { r ->
                if (!isValidExportCoord(r)) return@forEachPagedRecord
                validCount++
                val alt = safeNum(r.altitudeMsl) ?: 0.0
                if (firstPoint == null) {
                    firstPoint = r
                } else {
                    if (currentStyle == null) {
                        val fp = firstPoint!!
                        val fpAlt = safeNum(fp.altitudeMsl) ?: 0.0
                        val startStyle = rsrpStyleId(fp.sim1Rsrp)
                        append("    <Placemark>\n")
                        append("      <name>RF Segment #$segIdx</name>\n")
                        append("      <styleUrl>#$startStyle</styleUrl>\n")
                        append("      <LineString><tessellate>1</tessellate><altitudeMode>clampToGround</altitudeMode><coordinates>\n")
                        append("        ${fp.longitude},${fp.latitude},$fpAlt\n")
                        currentStyle = startStyle
                    }
                    append("        ${r.longitude},${r.latitude},$alt\n")
                    val nextStyle = rsrpStyleId(r.sim1Rsrp)
                    if (nextStyle != currentStyle) {
                        append("      </coordinates></LineString>\n")
                        append("    </Placemark>\n")
                        segIdx++
                        append("    <Placemark>\n")
                        append("      <name>RF Segment #$segIdx</name>\n")
                        append("      <styleUrl>#$nextStyle</styleUrl>\n")
                        append("      <LineString><tessellate>1</tessellate><altitudeMode>clampToGround</altitudeMode><coordinates>\n")
                        append("        ${r.longitude},${r.latitude},$alt\n")
                        currentStyle = nextStyle
                    }
                }
            }

            if (currentStyle != null) {
                append("      </coordinates></LineString>\n")
                append("    </Placemark>\n")
            } else if (validCount == 1 && firstPoint != null) {
                val fp = firstPoint!!
                val fpAlt = safeNum(fp.altitudeMsl) ?: 0.0
                append("    <Placemark><name>Start</name><Point><coordinates>${fp.longitude},${fp.latitude},$fpAlt</coordinates></Point></Placemark>\n")
            }

            forEachPagedRecord(telemetryDao, session.id) { r ->
                if (isValidExportCoord(r) && !r.waypointNote.isNullOrBlank()) {
                    val alt = safeNum(r.altitudeMsl) ?: 0.0
                    val wpTypeLabel = r.waypointType.takeIf { it.isNotBlank() } ?: "MANUAL"
                    append("    <Placemark>\n")
                    append("      <name>${escapeXml(r.waypointNote)}</name>\n")
                    append(
                        "      <description>${escapeXml("Type: $wpTypeLabel | Time: ${isoFormat.format(Date(r.timestampMs))} | SIM1 RSRP: ${r.sim1Rsrp ?: "N/A"} dBm | SIM2 RSRP: ${r.sim2Rsrp ?: "N/A"} dBm")}</description>\n"
                    )
                    append("      <Point><coordinates>${r.longitude},${r.latitude},$alt</coordinates></Point>\n")
                    append("    </Placemark>\n")
                }
            }

            append("  </Document>\n</kml>\n")
            flush()
        }
    }

    /**
     * Streaming Multi-Color RSRP KML writer + Waypoint pins for Google Earth.
     */
    fun writeKmlToStream(session: LogSession, records: List<TelemetryRecord>, outputStream: OutputStream) {
        val isoFormat = createIsoFormat()
        val writer = BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8), 32 * 1024)
        writer.apply {
            writeKmlHeader(this, session)
            val validRecords = records.filter(::isValidExportCoord)
            if (validRecords.size >= 2) {
                var currentStyle = rsrpStyleId(validRecords[0].sim1Rsrp)
                var segPoints = mutableListOf(validRecords[0])
                var segIdx = 1

                for (i in 1 until validRecords.size) {
                    val rec = validRecords[i]
                    val nextStyle = rsrpStyleId(rec.sim1Rsrp)
                    segPoints.add(rec)
                    if (nextStyle != currentStyle || i == validRecords.lastIndex) {
                        append("    <Placemark>\n")
                        append("      <name>RF Segment #$segIdx</name>\n")
                        append("      <styleUrl>#$currentStyle</styleUrl>\n")
                        append("      <LineString><tessellate>1</tessellate><altitudeMode>clampToGround</altitudeMode><coordinates>\n")
                        for (pt in segPoints) {
                            val alt = safeNum(pt.altitudeMsl) ?: 0.0
                            append("        ${pt.longitude},${pt.latitude},$alt\n")
                        }
                        append("      </coordinates></LineString>\n")
                        append("    </Placemark>\n")
                        segIdx++
                        currentStyle = nextStyle
                        segPoints = mutableListOf(rec)
                    }
                }
            } else if (validRecords.size == 1) {
                val r = validRecords[0]
                val alt = safeNum(r.altitudeMsl) ?: 0.0
                append("    <Placemark><name>Start</name><Point><coordinates>${r.longitude},${r.latitude},$alt</coordinates></Point></Placemark>\n")
            }

            for (r in validRecords) {
                if (!r.waypointNote.isNullOrBlank()) {
                    val alt = safeNum(r.altitudeMsl) ?: 0.0
                    val wpTypeLabel = r.waypointType.takeIf { it.isNotBlank() } ?: "MANUAL"
                    append("    <Placemark>\n")
                    append("      <name>${escapeXml(r.waypointNote)}</name>\n")
                    append(
                        "      <description>${escapeXml("Type: $wpTypeLabel | Time: ${isoFormat.format(Date(r.timestampMs))} | SIM1 RSRP: ${r.sim1Rsrp ?: "N/A"} dBm | SIM2 RSRP: ${r.sim2Rsrp ?: "N/A"} dBm")}</description>\n"
                    )
                    append("      <Point><coordinates>${r.longitude},${r.latitude},$alt</coordinates></Point>\n")
                    append("    </Placemark>\n")
                }
            }

            append("  </Document>\n</kml>\n")
            flush()
        }
    }

    private fun writeKmlHeader(writer: BufferedWriter, session: LogSession) {
        writer.append(
            """<?xml version="1.0" encoding="UTF-8"?>
<kml xmlns="http://www.opengis.net/kml/2.2">
  <Document>
    <name>${escapeXml(session.title)}</name>
    <description>Recorded by GNSS &amp; Net Logger v1.12 (Ing. Jan Kufa, Ph.D. - VUT Brno FEKT UREL)</description>
    <Style id="rsrpStrong"><LineStyle><color>ff81b910</color><width>5</width></LineStyle></Style>
    <Style id="rsrpGood"><LineStyle><color>ff16cc84</color><width>5</width></LineStyle></Style>
    <Style id="rsrpFair"><LineStyle><color>ff0b9ef5</color><width>5</width></LineStyle></Style>
    <Style id="rsrpWeak"><LineStyle><color>ff5e3ff4</color><width>5</width></LineStyle></Style>
    <Style id="rsrpUnknown"><LineStyle><color>ffffe506</color><width>4</width></LineStyle></Style>
"""
        )
    }

    /**
     * Paged streaming GPX 1.1 writer with RF telemetry extensions & Waypoints.
     */
    suspend fun writeGpxToStream(session: LogSession, telemetryDao: TelemetryDao, outputStream: OutputStream) {
        val isoFormat = createIsoFormat()
        val writer = BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8), 32 * 1024)
        writer.apply {
            writeGpxHeader(this, session, isoFormat)
            forEachPagedRecord(telemetryDao, session.id) { r ->
                if (isValidExportCoord(r) && !r.waypointNote.isNullOrBlank()) {
                    writeGpxWaypoint(this, r, isoFormat)
                }
            }
            append("  <trk>\n    <name>${escapeXml(session.title)}</name>\n    <trkseg>\n")
            forEachPagedRecord(telemetryDao, session.id) { r ->
                if (isValidExportCoord(r)) {
                    writeGpxTrackpoint(this, r, isoFormat)
                }
            }
            append("    </trkseg>\n  </trk>\n</gpx>\n")
            flush()
        }
    }

    /**
     * Streaming GPX 1.1 writer with RF telemetry extensions & Waypoints.
     */
    fun writeGpxToStream(session: LogSession, records: List<TelemetryRecord>, outputStream: OutputStream) {
        val isoFormat = createIsoFormat()
        val writer = BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8), 32 * 1024)
        writer.apply {
            writeGpxHeader(this, session, isoFormat)
            val validRecords = records.filter(::isValidExportCoord)
            for (r in validRecords) {
                if (!r.waypointNote.isNullOrBlank()) {
                    writeGpxWaypoint(this, r, isoFormat)
                }
            }
            append("  <trk>\n    <name>${escapeXml(session.title)}</name>\n    <trkseg>\n")
            for (r in validRecords) {
                writeGpxTrackpoint(this, r, isoFormat)
            }
            append("    </trkseg>\n  </trk>\n</gpx>\n")
            flush()
        }
    }

    private fun writeGpxHeader(writer: BufferedWriter, session: LogSession, isoFormat: SimpleDateFormat) {
        writer.append(
            """<?xml version="1.0" encoding="UTF-8"?>
<gpx version="1.1" creator="GNSS &amp; Net Logger v1.12 - VUT FEKT UREL" xmlns="http://www.topografix.com/GPX/1/1">
  <metadata>
    <name>${escapeXml(session.title)}</name>
    <time>${isoFormat.format(Date(session.startTimeMs))}</time>
  </metadata>
"""
        )
    }

    private fun writeGpxWaypoint(writer: BufferedWriter, r: TelemetryRecord, isoFormat: SimpleDateFormat) {
        val alt = safeNum(r.altitudeMsl) ?: 0.0
        val wpTypeLabel = r.waypointType.takeIf { it.isNotBlank() } ?: "MANUAL"
        writer.append("  <wpt lat=\"${r.latitude}\" lon=\"${r.longitude}\">\n")
        writer.append("    <ele>$alt</ele>\n")
        writer.append("    <time>${isoFormat.format(Date(r.timestampMs))}</time>\n")
        writer.append("    <name>${escapeXml(r.waypointNote.orEmpty())}</name>\n")
        writer.append("    <type>${escapeXml(wpTypeLabel)}</type>\n")
        writer.append("    <desc>${escapeXml("[$wpTypeLabel] SIM1: ${r.sim1Rsrp ?: "N/A"} dBm (${r.sim1Band}) | SIM2: ${r.sim2Rsrp ?: "N/A"} dBm")}</desc>\n")
        writer.append("  </wpt>\n")
    }

    private fun writeGpxTrackpoint(writer: BufferedWriter, r: TelemetryRecord, isoFormat: SimpleDateFormat) {
        val alt = safeNum(r.altitudeMsl) ?: 0.0
        writer.append("      <trkpt lat=\"${r.latitude}\" lon=\"${r.longitude}\">\n")
        writer.append("        <ele>$alt</ele>\n")
        writer.append("        <time>${isoFormat.format(Date(r.timestampMs))}</time>\n")
        writer.append("        <sat>${r.satellitesUsedInFix}</sat>\n")
        if (r.satellitesUsedInFix >= 4 && r.hdop > 0f && r.hdop < 9f) safeNum(r.hdop)?.let { writer.append("        <hdop>$it</hdop>\n") }
        if (r.satellitesUsedInFix >= 4 && r.vdop > 0f && r.vdop < 9f) safeNum(r.vdop)?.let { writer.append("        <vdop>$it</vdop>\n") }
        if (r.satellitesUsedInFix >= 4 && r.pdop > 0f && r.pdop < 9f) safeNum(r.pdop)?.let { writer.append("        <pdop>$it</pdop>\n") }
        writer.append("        <extensions>\n")
        writer.append("          <sats_used>${r.satellitesUsedInFix}</sats_used>\n")
        writer.append("          <sats_in_view>${r.satellitesInView}</sats_in_view>\n")
        writer.append("          <unique_sats_used>${r.uniqueSatellitesUsed}</unique_sats_used>\n")
        writer.append("          <unique_sats_in_view>${r.uniqueSatellitesInView}</unique_sats_in_view>\n")
        if (r.usedSatellitesDetail.isNotBlank()) writer.append("          <used_satellites>${escapeXml(r.usedSatellitesDetail)}</used_satellites>\n")
        if (r.visibleSatellitesDetail.isNotBlank()) writer.append("          <visible_satellites>${escapeXml(r.visibleSatellitesDetail)}</visible_satellites>\n")
        safeNum(r.speedKmh)?.let { writer.append("          <speed_kmh>$it</speed_kmh>\n") }
        r.sim1Rsrp?.let { writer.append("          <sim1_rsrp>$it</sim1_rsrp>\n") }
        if (r.sim1Band.isNotBlank()) writer.append("          <sim1_band>${escapeXml(r.sim1Band)}</sim1_band>\n")
        if (r.sim1BtsLocation.isNotBlank()) writer.append("          <sim1_bts_location>${escapeXml(r.sim1BtsLocation)}</sim1_bts_location>\n")
        safeNum(r.sim1BtsDistanceM)?.let { writer.append("          <sim1_bts_distance_m>$it</sim1_bts_distance_m>\n") }
        safeNum(r.sim1BtsAzimuthDeg)?.let { writer.append("          <sim1_bts_azimuth_deg>$it</sim1_bts_azimuth_deg>\n") }
        r.sim2Rsrp?.let { writer.append("          <sim2_rsrp>$it</sim2_rsrp>\n") }
        if (r.sim2BtsLocation.isNotBlank()) writer.append("          <sim2_bts_location>${escapeXml(r.sim2BtsLocation)}</sim2_bts_location>\n")
        safeNum(r.sim2BtsDistanceM)?.let { writer.append("          <sim2_bts_distance_m>$it</sim2_bts_distance_m>\n") }
        safeNum(r.sim2BtsAzimuthDeg)?.let { writer.append("          <sim2_bts_azimuth_deg>$it</sim2_bts_azimuth_deg>\n") }
        r.securityRiskScore?.let { writer.append("          <security_risk_score>$it</security_risk_score>\n") }
        if (r.securityStatus.isNotBlank()) writer.append("          <security_status>${escapeXml(r.securityStatus)}</security_status>\n")
        r.gnssMinusNtpMs?.let { writer.append("          <gnss_minus_ntp_ms>$it</gnss_minus_ntp_ms>\n") }
        safeNum(r.sim1TaVsBtsDeltaM)?.let { writer.append("          <sim1_ta_vs_bts_delta_m>$it</sim1_ta_vs_bts_delta_m>\n") }
        r.sim1RsrpResidualDb?.let { writer.append("          <sim1_rsrp_residual_db>$it</sim1_rsrp_residual_db>\n") }
        if (r.securityAlertsSummary.isNotBlank()) writer.append("          <security_alerts_summary>${escapeXml(r.securityAlertsSummary)}</security_alerts_summary>\n")
        safeNum(r.tputDlKbps)?.let { writer.append("          <tput_dl_kbps>$it</tput_dl_kbps>\n") }
        safeNum(r.tputUlKbps)?.let { writer.append("          <tput_ul_kbps>$it</tput_ul_kbps>\n") }
        r.tputTargetKbps?.let { writer.append("          <tput_target_kbps>$it</tput_target_kbps>\n") }
        r.tputRttLoadedMs?.let { writer.append("          <tput_rtt_loaded_ms>$it</tput_rtt_loaded_ms>\n") }
        r.tputStallMs?.let { writer.append("          <tput_stall_ms>$it</tput_stall_ms>\n") }
        safeNum(r.mobileRxKbps)?.let { writer.append("          <mobile_rx_kbps>$it</mobile_rx_kbps>\n") }
        safeNum(r.mobileTxKbps)?.let { writer.append("          <mobile_tx_kbps>$it</mobile_tx_kbps>\n") }
        r.linkDlEstKbps?.let { writer.append("          <link_dl_est_kbps>$it</link_dl_est_kbps>\n") }
        if (!r.tputMode.isNullOrBlank()) writer.append("          <tput_mode>${escapeXml(r.tputMode)}</tput_mode>\n")
        writer.append("        </extensions>\n")
        writer.append("      </trkpt>\n")
    }

    /**
     * Paged streaming GeoJSON FeatureCollection writer for QGIS / ArcGIS.
     */
    suspend fun writeGeoJsonToStream(session: LogSession, telemetryDao: TelemetryDao, outputStream: OutputStream) {
        val writer = BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8), 32 * 1024)
        writer.apply {
            writeGeoJsonHeader(this, session)
            var isFirst = true
            forEachPagedRecord(telemetryDao, session.id) { r ->
                if (isValidExportCoord(r)) {
                    if (!isFirst) append(",\n") else isFirst = false
                    writeGeoJsonFeature(this, r)
                }
            }
            if (!isFirst) append("\n")
            append("  ]\n")
            append("}\n")
            flush()
        }
    }

    /**
     * Streaming GeoJSON FeatureCollection writer for QGIS / ArcGIS.
     */
    fun writeGeoJsonToStream(session: LogSession, records: List<TelemetryRecord>, outputStream: OutputStream) {
        val writer = BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8), 32 * 1024)
        writer.apply {
            writeGeoJsonHeader(this, session)
            var isFirst = true
            for (r in records) {
                if (isValidExportCoord(r)) {
                    if (!isFirst) append(",\n") else isFirst = false
                    writeGeoJsonFeature(this, r)
                }
            }
            if (!isFirst) append("\n")
            append("  ]\n")
            append("}\n")
            flush()
        }
    }

    private fun writeGeoJsonHeader(writer: BufferedWriter, session: LogSession) {
        writer.append("{\n")
        writer.append("  \"type\": \"FeatureCollection\",\n")
        writer.append("  \"properties\": {\n")
        writer.append("    \"sessionId\": ${session.id},\n")
        writer.append("    \"title\": \"${escapeJson(session.title)}\",\n")
        writer.append("    \"author\": \"Ing. Jan Kufa, Ph.D. (VUT FEKT UREL)\"\n")
        writer.append("  },\n")
        writer.append("  \"features\": [\n")
    }

    private fun writeGeoJsonFeature(writer: BufferedWriter, r: TelemetryRecord) {
        val alt = safeNum(r.altitudeMsl) ?: 0.0
        writer.append("    {\n")
        writer.append("      \"type\": \"Feature\",\n")
        writer.append("      \"geometry\": {\n")
        writer.append("        \"type\": \"Point\",\n")
        writer.append("        \"coordinates\": [${r.longitude}, ${r.latitude}, $alt]\n")
        writer.append("      },\n")
        writer.append("      \"properties\": {\n")
        writer.append("        \"timestampMs\": ${r.timestampMs},\n")
        writer.append("        \"waypointNote\": ${if (r.waypointNote != null) "\"${escapeJson(r.waypointNote)}\"" else "null"},\n")
        writer.append("        \"waypointType\": \"${escapeJson(r.waypointType)}\",\n")
        writer.append("        \"speedKmh\": ${safeNum(r.speedKmh) ?: "null"},\n")
        writer.append("        \"bearingDeg\": ${safeNum(r.bearingDeg) ?: "null"},\n")
        writer.append("        \"satellitesUsed\": ${r.satellitesUsedInFix},\n")
        writer.append("        \"satellitesInView\": ${r.satellitesInView},\n")
        writer.append("        \"uniqueSatellitesUsed\": ${r.uniqueSatellitesUsed},\n")
        writer.append("        \"uniqueSatellitesInView\": ${r.uniqueSatellitesInView},\n")
        writer.append("        \"usedSatellites\": \"${escapeJson(r.usedSatellitesDetail)}\",\n")
        writer.append("        \"visibleSatellites\": \"${escapeJson(r.visibleSatellitesDetail)}\",\n")
        writer.append("        \"pdop\": ${if (r.satellitesUsedInFix >= 4 && r.pdop > 0f && r.pdop < 9f) safeNum(r.pdop) ?: "null" else "null"},\n")
        writer.append("        \"dualFrequencyRatioPct\": ${safeNum(r.dualFrequencyRatioPct) ?: "null"},\n")
        writer.append("        \"agcScore\": ${safeNum(r.agcInterferenceScore) ?: "null"},\n")
        writer.append("        \"sim1Operator\": \"${escapeJson(r.sim1Operator)}\",\n")
        writer.append("        \"sim1NetworkGen\": \"${escapeJson(r.sim1NetworkGen)}\",\n")
        writer.append("        \"sim1Band\": \"${escapeJson(r.sim1Band)}\",\n")
        writer.append("        \"sim1CaSummary\": \"${escapeJson(r.sim1CaSummary)}\",\n")
        writer.append("        \"sim1Pci\": ${r.sim1Pci},\n")
        writer.append("        \"sim1Rsrp\": ${r.sim1Rsrp ?: "null"},\n")
        writer.append("        \"sim1Sinr\": ${safeNum(r.sim1Sinr) ?: "null"},\n")
        writer.append("        \"sim1BtsLocation\": \"${escapeJson(r.sim1BtsLocation)}\",\n")
        writer.append("        \"sim1BtsDistanceM\": ${safeNum(r.sim1BtsDistanceM) ?: "null"},\n")
        writer.append("        \"sim1BtsAzimuthDeg\": ${safeNum(r.sim1BtsAzimuthDeg) ?: "null"},\n")
        writer.append("        \"sim2Operator\": \"${escapeJson(r.sim2Operator)}\",\n")
        writer.append("        \"sim2NetworkGen\": \"${escapeJson(r.sim2NetworkGen)}\",\n")
        writer.append("        \"sim2Band\": \"${escapeJson(r.sim2Band)}\",\n")
        writer.append("        \"sim2CaSummary\": \"${escapeJson(r.sim2CaSummary)}\",\n")
        writer.append("        \"sim2Pci\": ${r.sim2Pci},\n")
        writer.append("        \"sim2Rsrp\": ${r.sim2Rsrp ?: "null"},\n")
        writer.append("        \"sim2Sinr\": ${safeNum(r.sim2Sinr) ?: "null"},\n")
        writer.append("        \"sim2BtsLocation\": \"${escapeJson(r.sim2BtsLocation)}\",\n")
        writer.append("        \"sim2BtsDistanceM\": ${safeNum(r.sim2BtsDistanceM) ?: "null"},\n")
        writer.append("        \"sim2BtsAzimuthDeg\": ${safeNum(r.sim2BtsAzimuthDeg) ?: "null"},\n")
        writer.append("        \"pingRttMs\": ${r.pingRttMs ?: "null"},\n")
        writer.append("        \"securityRiskScore\": ${r.securityRiskScore ?: "null"},\n")
        writer.append("        \"securityStatus\": \"${escapeJson(r.securityStatus)}\",\n")
        writer.append("        \"gnssRiskScore\": ${r.securityGnssRisk ?: "null"},\n")
        writer.append("        \"rfRiskScore\": ${r.securityRfRisk ?: "null"},\n")
        writer.append("        \"timeRiskScore\": ${r.securityTimeRisk ?: "null"},\n")
        writer.append("        \"gnssMinusNtpMs\": ${r.gnssMinusNtpMs ?: "null"},\n")
        writer.append("        \"sim1TaVsBtsDeltaM\": ${safeNum(r.sim1TaVsBtsDeltaM) ?: "null"},\n")
        writer.append("        \"sim1RsrpResidualDb\": ${r.sim1RsrpResidualDb ?: "null"},\n")
        writer.append("        \"sim1RssiRsrpGapDb\": ${r.sim1RssiRsrpGapDb ?: "null"},\n")
        writer.append("        \"securityAlertsSummary\": \"${escapeJson(r.securityAlertsSummary)}\",\n")
        writer.append("        \"tputDlKbps\": ${safeNum(r.tputDlKbps) ?: "null"},\n")
        writer.append("        \"tputUlKbps\": ${safeNum(r.tputUlKbps) ?: "null"},\n")
        writer.append("        \"tputTargetKbps\": ${r.tputTargetKbps ?: "null"},\n")
        writer.append("        \"tputRttLoadedMs\": ${r.tputRttLoadedMs ?: "null"},\n")
        writer.append("        \"tputStallMs\": ${r.tputStallMs ?: "null"},\n")
        writer.append("        \"mobileRxKbps\": ${safeNum(r.mobileRxKbps) ?: "null"},\n")
        writer.append("        \"mobileTxKbps\": ${safeNum(r.mobileTxKbps) ?: "null"},\n")
        writer.append("        \"linkDlEstKbps\": ${r.linkDlEstKbps ?: "null"},\n")
        writer.append("        \"tputMode\": ${if (!r.tputMode.isNullOrBlank()) "\"${escapeJson(r.tputMode)}\"" else "null"}\n")
        writer.append("      }\n")
        writer.append("    }")
    }

    private fun rsrpStyleId(rsrp: Int?): String {
        return when {
            rsrp == null -> "rsrpUnknown"
            rsrp >= -85 -> "rsrpStrong"
            rsrp >= -100 -> "rsrpGood"
            rsrp >= -110 -> "rsrpFair"
            else -> "rsrpWeak"
        }
    }

    // Convenience wrappers (for small exports / unit tests)
    fun exportToCsv(session: LogSession, records: List<TelemetryRecord>): String =
        ByteArrayOutputStream().also { writeCsvToStream(session, records, it) }.toString("UTF-8")

    fun exportToKml(session: LogSession, records: List<TelemetryRecord>): String =
        ByteArrayOutputStream().also { writeKmlToStream(session, records, it) }.toString("UTF-8")

    fun exportToGpx(session: LogSession, records: List<TelemetryRecord>): String =
        ByteArrayOutputStream().also { writeGpxToStream(session, records, it) }.toString("UTF-8")

    fun exportToGeoJson(session: LogSession, records: List<TelemetryRecord>): String =
        ByteArrayOutputStream().also { writeGeoJsonToStream(session, records, it) }.toString("UTF-8")

    // =========================================================================
    // F3: Security Incidents Export (CSV + GeoJSON)
    // =========================================================================

    fun writeIncidentsCsvToStream(incidents: List<SecurityIncidentEntity>, outputStream: OutputStream) {
        val isoFormat = createIsoFormat()
        val writer = BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8), 32 * 1024)
        writer.apply {
            append("# GNSS & Net Logger v1.12 - Security Incidents Export\n")
            append("Id,TimestampMs,TimestampIso,SessionId,CheckId,Category,Severity,TitleCs,TitleEn,DetailCs,Latitude,Longitude,UserVerdict,UserNote\n")
            for (inc in incidents) {
                append("${inc.id},")
                append("${inc.timestampMs},")
                append("${isoFormat.format(Date(inc.timestampMs))},")
                append("${inc.sessionId ?: ""},")
                append("\"${escapeCsv(inc.checkId)}\",")
                append("\"${escapeCsv(inc.category)}\",")
                append("\"${escapeCsv(inc.severity)}\",")
                append("\"${escapeCsv(inc.titleCs)}\",")
                append("\"${escapeCsv(inc.titleEn)}\",")
                append("\"${escapeCsv(inc.detailCs)}\",")
                append("${safeNum(inc.latitude) ?: ""},")
                append("${safeNum(inc.longitude) ?: ""},")
                append("\"${escapeCsv(inc.userVerdict)}\",")
                append("\"${escapeCsv(inc.userNote)}\"\n")
            }
            flush()
        }
    }

    fun writeIncidentsGeoJsonToStream(incidents: List<SecurityIncidentEntity>, outputStream: OutputStream) {
        val isoFormat = createIsoFormat()
        val writer = BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8), 32 * 1024)
        writer.apply {
            append("{\n  \"type\": \"FeatureCollection\",\n  \"features\": [\n")
            var first = true
            for (inc in incidents) {
                val lat = safeNum(inc.latitude) ?: continue
                val lon = safeNum(inc.longitude) ?: continue
                if (lat == 0.0 && lon == 0.0) continue
                if (!first) append(",\n") else first = false
                append("    {\n")
                append("      \"type\": \"Feature\",\n")
                append("      \"geometry\": { \"type\": \"Point\", \"coordinates\": [$lon, $lat] },\n")
                append("      \"properties\": {\n")
                append("        \"id\": ${inc.id},\n")
                append("        \"timestampMs\": ${inc.timestampMs},\n")
                append("        \"isoTime\": \"${isoFormat.format(Date(inc.timestampMs))}\",\n")
                append("        \"sessionId\": ${inc.sessionId ?: "null"},\n")
                append("        \"checkId\": \"${escapeJson(inc.checkId)}\",\n")
                append("        \"category\": \"${escapeJson(inc.category)}\",\n")
                append("        \"severity\": \"${escapeJson(inc.severity)}\",\n")
                append("        \"titleCs\": \"${escapeJson(inc.titleCs)}\",\n")
                append("        \"titleEn\": \"${escapeJson(inc.titleEn)}\",\n")
                append("        \"detailCs\": \"${escapeJson(inc.detailCs)}\",\n")
                append("        \"userVerdict\": \"${escapeJson(inc.userVerdict)}\",\n")
                append("        \"userNote\": \"${escapeJson(inc.userNote)}\"\n")
                append("      }\n")
                append("    }")
            }
            if (!first) append("\n")
            append("  ]\n}\n")
            flush()
        }
    }

    // =========================================================================
    // F7: Coverage Grid 50 m Polygons GeoJSON Export
    // =========================================================================

    fun writeCoverageGeoJsonToStream(cells: List<CoverageGridEntity>, outputStream: OutputStream) {
        val writer = BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8), 32 * 1024)
        writer.apply {
            append("{\n  \"type\": \"FeatureCollection\",\n  \"features\": [\n")
            var first = true
            for (c in cells) {
                if (c.sampleCount < 3) continue
                if (!first) append(",\n") else first = false
                append("    {\n")
                append("      \"type\": \"Feature\",\n")
                append("      \"geometry\": {\n")
                append("        \"type\": \"Polygon\",\n")
                append("        \"coordinates\": [[[${c.minLon}, ${c.minLat}], [${c.maxLon}, ${c.minLat}], [${c.maxLon}, ${c.maxLat}], [${c.minLon}, ${c.maxLat}], [${c.minLon}, ${c.minLat}]]]\n")
                append("      },\n")
                append("      \"properties\": {\n")
                append("        \"gridKey\": \"${escapeJson(c.gridKey)}\",\n")
                append("        \"simSlot\": ${c.simSlot},\n")
                append("        \"plmn\": \"${escapeJson(c.plmn)}\",\n")
                append("        \"rat\": \"${escapeJson(c.rat)}\",\n")
                append("        \"medianRsrp\": ${safeNum(c.medianRsrp) ?: "null"},\n")
                append("        \"medianSinr\": ${safeNum(c.medianSinr) ?: "null"},\n")
                append("        \"sampleCount\": ${c.sampleCount}\n")
                append("      }\n")
                append("    }")
            }
            if (!first) append("\n")
            append("  ]\n}\n")
            flush()
        }
    }

    // =========================================================================
    // F8: Session Analytics 1-row-per-session CSV Export
    // =========================================================================

    fun writeSessionSummariesCsvToStream(
        rows: List<SessionAnalytics.SessionAnalyticsSummary>,
        outputStream: OutputStream
    ) {
        val isoFormat = createIsoFormat()
        val writer = BufferedWriter(OutputStreamWriter(outputStream, StandardCharsets.UTF_8), 32 * 1024)
        writer.apply {
            append("# GNSS & Net Logger v1.12 - Session Analytics Summary Export\n")
            append("SessionId,Title,StartIso,StartMs,DurationSec,DistanceKm,PointCount,Sim1_5GSA_pct,Sim1_5GNSA_pct,Sim1_4G_pct,Sim1_3G_pct,Sim1_2G_pct,Sim1_NoService_pct,Sim2_TechShares,Sim1Handovers,Sim2Handovers,LongestNoServiceSim1Sec,LongestNoServiceSim2Sec,AvgGnssHAcc_m,WorstGnssHAcc_m,BatteryDrain_pct_h,MaxRiskScore,AlertsCount,TputPctAtTarget90,TputOutagesGt2s\n")
            for (s in rows) {
                fun sim1Pct(tech: String): String {
                    val v = s.sim1TechShares.firstOrNull { it.tech == tech }?.sharePct ?: 0f
                    return String.format(Locale.US, "%.1f", v)
                }
                val sim2Summary = s.sim2TechShares.joinToString("; ") {
                    "${it.tech}:${String.format(Locale.US, "%.1f", it.sharePct)}%"
                }
                append("${s.sessionId},")
                append("\"${escapeCsv(s.sessionTitle)}\",")
                append("${isoFormat.format(Date(s.startTimeMs))},")
                append("${s.startTimeMs},")
                append("${String.format(Locale.US, "%.1f", s.durationSec)},")
                append("${String.format(Locale.US, "%.3f", s.distanceMeters / 1000.0)},")
                append("${s.pointCount},")
                append("${sim1Pct("5G SA")},")
                append("${sim1Pct("5G NSA")},")
                append("${sim1Pct("4G")},")
                append("${sim1Pct("3G")},")
                append("${sim1Pct("2G")},")
                append("${sim1Pct("No Service")},")
                append("\"${escapeCsv(sim2Summary)}\",")
                append("${s.sim1Handovers},")
                append("${s.sim2Handovers},")
                append("${String.format(Locale.US, "%.1f", s.longestNoServiceSim1Sec)},")
                append("${String.format(Locale.US, "%.1f", s.longestNoServiceSim2Sec)},")
                append("${safeNum(s.avgGnssHAccM)?.let { String.format(Locale.US, "%.2f", it) } ?: ""},")
                append("${safeNum(s.worstGnssHAccM)?.let { String.format(Locale.US, "%.2f", it) } ?: ""},")
                append("${safeNum(s.batteryDrainPctPerHour)?.let { String.format(Locale.US, "%.2f", it) } ?: ""},")
                append("${s.maxRiskScore ?: ""},")
                append("${s.alertsCount},")
                append("${safeNum(s.tputPctAtTarget90)?.let { String.format(Locale.US, "%.1f", it) } ?: ""},")
                append("${s.tputOutagesGt2s}\n")
            }
            flush()
        }
    }

    private fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val code = ch.code
            val validXmlChar = code == 0x09 || code == 0x0A || code == 0x0D ||
                (code in 0x20..0xD7FF) || (code in 0xE000..0xFFFD)
            if (!validXmlChar) continue
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun escapeJson(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when {
                ch == '\\' -> sb.append("\\\\")
                ch == '"' -> sb.append("\\\"")
                ch == '\n' -> sb.append("\\n")
                ch == '\r' -> sb.append("\\r")
                ch == '\t' -> sb.append("\\t")
                ch.code < 0x20 -> sb.append(String.format(Locale.US, "\\u%04x", ch.code))
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun escapeCsv(input: String): String {
        val cleaned = input.replace("\r", "").replace("\n", " ")
        val formulaSafe = if (cleaned.isNotEmpty() && cleaned[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$cleaned"
        } else {
            cleaned
        }
        return formulaSafe.replace("\"", "\"\"")
    }
}

