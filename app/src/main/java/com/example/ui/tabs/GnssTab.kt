package com.example.ui.tabs

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.GnssState
import com.example.ui.components.SkyPlotView
import com.example.ui.theme.*
import java.util.Locale

enum class GnssSubTab {
    SKYPLOT_RADAR,
    SIGNALY_CN0,
    PODROBNA_TABULKA
}

@Composable
fun GnssTab(
    gnss: GnssState,
    lang: String,
    onResetAgcBaseline: () -> Unit = {}
) {
    val isCs = lang != "EN"
    var selectedFilter by remember { mutableStateOf("ALL") }
    var activeSubTab by remember { mutableStateOf(GnssSubTab.SKYPLOT_RADAR) }
    var showDopInfoDialog by remember { mutableStateOf(false) }

    val filteredSatellites = remember(gnss.satellites, selectedFilter) {
        when (selectedFilter) {
            "L5" -> gnss.satellites.filter { it.bandLabel.contains("L5") || it.bandLabel.contains("E5") || it.bandLabel.contains("B2") }
            "GPS" -> gnss.satellites.filter { it.constellationName.equals("GPS", ignoreCase = true) }
            "GALILEO" -> gnss.satellites.filter { it.constellationName.equals("Galileo", ignoreCase = true) }
            "GLONASS" -> gnss.satellites.filter { it.constellationName.equals("GLONASS", ignoreCase = true) }
            "BEIDOU" -> gnss.satellites.filter { it.constellationName.equals("BeiDou", ignoreCase = true) }
            else -> gnss.satellites
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // Top Header with TTFF badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (isCs) "GNSS SATELITY A PÁSMA" else "GNSS SATELLITES & BANDS",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = TextSecondaryDark,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "${gnss.satellitesUsedInFix} ",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = CyanTertiary,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = if (isCs) "/ ${gnss.satellitesInView} signálů" else "/ ${gnss.satellitesInView} signals",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimaryDark
                    )
                }
                if (gnss.uniqueSatellitesInView > 0) {
                    Text(
                        text = if (isCs) {
                            "Satelity (unikátní): ${gnss.uniqueSatellitesUsedInFix} / ${gnss.uniqueSatellitesInView}"
                        } else {
                            "Unique Satellites: ${gnss.uniqueSatellitesUsedInFix} / ${gnss.uniqueSatellitesInView}"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = TextSecondaryDark,
                        fontFamily = FontFamily.Monospace
                    )
                }
                val ttffText = gnss.ttffSeconds?.let { "TTFF: ${String.format(Locale.US, "%.1f s", it)}" }
                    ?: if (isCs) "TTFF: čeká na první fix..." else "TTFF: waiting for first fix..."
                Text(
                    text = ttffText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = if (gnss.ttffSeconds != null) EmeraldSignal else TextSecondaryDark,
                    fontFamily = FontFamily.Monospace
                )
            }

            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = EmeraldSignal.copy(alpha = 0.15f)),
                border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(EmeraldSignal))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "DUAL-BAND L1+L5/E5a",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldSignal
                    )
                    Text(
                        text = "Base: ${gnss.l1Count} | L5/E5a/B2a: ${gnss.l5Count}",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                        color = TextPrimaryDark,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        val gpsCount = gnss.constellationCountMap["GPS"]?.second ?: 0
        val galCount = gnss.constellationCountMap["Galileo"]?.second ?: 0
        val gloCount = gnss.constellationCountMap["GLONASS"]?.second ?: 0
        val bdsCount = gnss.constellationCountMap["BeiDou"]?.second ?: 0

        // Constellation / Band Filter Pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedFilter == "ALL",
                onClick = { selectedFilter = "ALL" },
                label = { Text(if (isCs) "Všechny (${gnss.satellitesInView})" else "All (${gnss.satellitesInView})") }
            )
            FilterChip(
                selected = selectedFilter == "L5",
                onClick = { selectedFilter = "L5" },
                label = { Text("L5 / E5a / B2a (${gnss.l5InViewCount})") }
            )
            FilterChip(
                selected = selectedFilter == "GPS",
                onClick = { selectedFilter = "GPS" },
                label = { Text("GPS ($gpsCount)") }
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedFilter == "GALILEO",
                onClick = { selectedFilter = "GALILEO" },
                label = { Text("Galileo ($galCount)") }
            )
            FilterChip(
                selected = selectedFilter == "GLONASS",
                onClick = { selectedFilter = "GLONASS" },
                label = { Text("GLONASS ($gloCount)") }
            )
            FilterChip(
                selected = selectedFilter == "BEIDOU",
                onClick = { selectedFilter = "BEIDOU" },
                label = { Text("BeiDou ($bdsCount)") }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        TabRow(
            selectedTabIndex = activeSubTab.ordinal,
            containerColor = DarkSlate800,
            contentColor = CyanTertiary
        ) {
            Tab(
                selected = activeSubTab == GnssSubTab.SKYPLOT_RADAR,
                onClick = { activeSubTab = GnssSubTab.SKYPLOT_RADAR },
                text = { Text("Skyplot Radar", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
            )
            Tab(
                selected = activeSubTab == GnssSubTab.SIGNALY_CN0,
                onClick = { activeSubTab = GnssSubTab.SIGNALY_CN0 },
                text = { Text(if (isCs) "Signály C/N0" else "C/N0 Signals", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
            )
            Tab(
                selected = activeSubTab == GnssSubTab.PODROBNA_TABULKA,
                onClick = { activeSubTab = GnssSubTab.PODROBNA_TABULKA },
                text = { Text(if (isCs) "Podrobná tabulka" else "Detailed Table", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (activeSubTab) {
            GnssSubTab.SKYPLOT_RADAR -> {
                SkyPlotView(
                    satellites = filteredSatellites,
                    lang = lang
                )
            }
            GnssSubTab.SIGNALY_CN0 -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSlate800)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(text = if (isCs) "Úrovně signálu C/N0 (dB-Hz)" else "Signal Levels C/N0 (dB-Hz)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        filteredSatellites.forEach { sat ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${sat.constellationName} #${sat.svid}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.width(96.dp),
                                    fontWeight = FontWeight.Bold,
                                    color = if (sat.usedInFix) TextPrimaryDark else Color.Gray
                                )
                                LinearProgressIndicator(
                                    progress = { (sat.cn0DbHz / 50f).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(8.dp),
                                    color = if (sat.cn0DbHz >= 35f) EmeraldSignal else if (sat.cn0DbHz >= 25f) CyanTertiary else AmberWarning,
                                    trackColor = DarkSlate700
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = String.format(Locale.US, "%.0f dB", sat.cn0DbHz),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.width(46.dp),
                                    color = TextPrimaryDark
                                )
                            }
                        }
                    }
                }
            }
            GnssSubTab.PODROBNA_TABULKA -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSlate800)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(text = "SVID", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), color = CyanTertiary, fontWeight = FontWeight.Bold)
                            Text(text = if (isCs) "Konstelace" else "Constell.", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.5f), color = CyanTertiary, fontWeight = FontWeight.Bold)
                            Text(text = if (isCs) "Pásmo" else "Band", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.2f), color = CyanTertiary, fontWeight = FontWeight.Bold)
                            Text(text = "C/N0", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), color = CyanTertiary, fontWeight = FontWeight.Bold)
                            Text(text = "El/Az", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.2f), color = CyanTertiary, fontWeight = FontWeight.Bold)
                            Text(text = "Fix", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.8f), color = CyanTertiary, fontWeight = FontWeight.Bold)
                        }
                        HorizontalDivider(color = DarkSlate700, modifier = Modifier.padding(vertical = 6.dp))

                        filteredSatellites.forEach { sat ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = "#${sat.svid}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                                Text(text = sat.constellationName, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.5f))
                                Text(text = sat.bandLabel, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.2f), color = if (sat.bandLabel.contains("L5") || sat.bandLabel.contains("E5") || sat.bandLabel.contains("B2")) EmeraldSignal else TextPrimaryDark)
                                Text(text = String.format(Locale.US, "%.0f", sat.cn0DbHz), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), fontFamily = FontFamily.Monospace)
                                Text(text = "${sat.elevationDegrees.toInt()}°/${sat.azimuthDegrees.toInt()}°", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.2f))
                                Text(
                                    text = if (sat.usedInFix) (if (isCs) "ANO" else "YES") else (if (isCs) "NE" else "NO"),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(0.8f),
                                    fontWeight = FontWeight.Bold,
                                    color = if (sat.usedInFix) EmeraldSignal else Color.Gray
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // DOP & Vertical Reference (MSL vs WGS84 + Geoid Separation)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSlate800)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isCs) "Faktory degradace přesnosti (DOP)" else "Dilution of Precision (DOP)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = { showDopInfoDialog = true }) {
                        Icon(imageVector = Icons.Default.Info, contentDescription = "DOP Info", tint = CyanTertiary)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                val hasValidDop = gnss.hasFix && gnss.satellitesUsedInFix >= 4 && gnss.pdop > 0f && gnss.pdop < 9.0f
                val dopColor: (Float) -> Color = { v ->
                    when {
                        !hasValidDop || v <= 0f -> TextSecondaryDark
                        v < 0.7f -> EmeraldSignal
                        v < 1.5f -> CyanTertiary
                        v < 2.5f -> AmberWarning
                        v <= 3.5f -> Color(0xFFF97316)
                        else -> RoseCritical
                    }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "HDOP", style = MaterialTheme.typography.labelSmall, color = TextSecondaryDark)
                        Text(
                            text = if (hasValidDop && gnss.hdop > 0f) String.format(Locale.US, "%.2f", gnss.hdop) else "—",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = dopColor(gnss.hdop)
                        )
                        Text(text = if (isCs) "Horizontální" else "Horizontal", style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextSecondaryDark)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "VDOP", style = MaterialTheme.typography.labelSmall, color = TextSecondaryDark)
                        Text(
                            text = if (hasValidDop && gnss.vdop > 0f) String.format(Locale.US, "%.2f", gnss.vdop) else "—",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = dopColor(gnss.vdop)
                        )
                        Text(text = if (isCs) "Vertikální" else "Vertical", style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextSecondaryDark)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "PDOP", style = MaterialTheme.typography.labelSmall, color = TextSecondaryDark)
                        Text(
                            text = if (hasValidDop) String.format(Locale.US, "%.2f", gnss.pdop) else "—",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = dopColor(gnss.pdop)
                        )
                        Text(text = if (isCs) "Prostorový 3D" else "Spatial 3D", style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextSecondaryDark)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = DarkSlate700)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (gnss.hasFix && gnss.altitudeMsl != null) {
                            "MSL: ${String.format(Locale.US, "%.1f m", gnss.altitudeMsl)}"
                        } else {
                            "MSL: —"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        fontFamily = FontFamily.Monospace,
                        color = TextPrimaryDark
                    )
                    Text(
                        text = if (gnss.hasFix) "WGS84: ${String.format(Locale.US, "%.1f m", gnss.altitudeWgs84)}" else "WGS84: —",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        fontFamily = FontFamily.Monospace,
                        color = CyanTertiary
                    )
                    Text(
                        text = gnss.geoidSeparationM?.let { "Geoid N: ${String.format(Locale.US, "%+.1f m", it)}" } ?: "Geoid N: —",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        fontFamily = FontFamily.Monospace,
                        color = TextSecondaryDark
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // AGC JAMMING & INTERFERENCE MONITOR with Baseline Reset Button
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (gnss.jammingAlert) RoseCritical.copy(alpha = 0.22f) else DarkSlate800
            ),
            border = if (gnss.jammingAlert) CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(RoseCritical)) else null
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (gnss.jammingAlert) {
                            Icon(imageVector = Icons.Default.Warning, contentDescription = "Jamming Alert", tint = RoseCritical, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = if (isCs) "DETEKCE RUŠENÍ & AGC MONITOR" else "AGC JAMMING & INTERFERENCE MONITOR",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (gnss.jammingAlert) RoseCritical else AmberWarning
                        )
                    }
                    TextButton(
                        onClick = onResetAgcBaseline,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp), tint = CyanTertiary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = if (isCs) "Kalibrovat" else "Reset AGC", fontSize = 11.sp, color = CyanTertiary)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (gnss.jammingAlert) {
                        if (isCs) "VAROVÁNÍ: Detekován prudký propad AGC / potenciální RF rušení (Jamming)!" else "WARNING: Sudden AGC drop / potential RF jamming detected!"
                    } else {
                        if (isCs) "Úroveň AGC nominální • Čisté radiofrekvenční prostředí bez anomálií" else "AGC baseline nominal • Clean RF environment without gain anomalies"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (gnss.jammingAlert) RoseCritical else EmeraldSignal
                )
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (gnss.agcInterferenceScore / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = if (gnss.jammingAlert) RoseCritical else CyanTertiary,
                    trackColor = DarkSlate700
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isCs) "Interferenční index: ${String.format(Locale.US, "%.1f", gnss.agcInterferenceScore)}%" else "Interference index: ${String.format(Locale.US, "%.1f", gnss.agcInterferenceScore)}%",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                        color = TextSecondaryDark
                    )
                    Text(
                        text = if (isCs) "Zdroj: GnssMeasurements AGC Level" else "Source: GnssMeasurements AGC Level",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                        color = TextSecondaryDark
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // RAW GNSS MEASUREMENTS & NMEA STREAM
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSlate800)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = if (isCs) "SUROVÁ MĚŘENÍ GNSS & NMEA TOK" else "RAW GNSS MEASUREMENTS & NMEA STREAM",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CyanTertiary
                )
                Text(
                    text = if (isCs) "Fáze nosné (ADR), Dopplerův posuv a NMEA věty" else "Carrier Phase (ADR), Doppler shift and NMEA stream",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryDark
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = if (isCs) "Dopplerův posuv" else "Doppler Shift", style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = TextSecondaryDark)
                        Text(
                            text = gnss.rawDopplerHz?.let { "${String.format(Locale.US, "%.1f", it)} Hz" } ?: "N/A",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = EmeraldSignal
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = if (isCs) "ADR fázový stav" else "ADR Phase Fixes", style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = TextSecondaryDark)
                        Text(
                            text = if (isCs) "${gnss.adrValidCount} satelitů" else "${gnss.adrValidCount} sats",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = CyanTertiary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = if (isCs) "Poslední NMEA věta:" else "Latest NMEA sentence:",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = TextSecondaryDark
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DarkSlate900, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = gnss.latestNmeaSentence ?: (if (isCs) "Čekání na NMEA větu (\$GNGGA / \$GNRMC)..." else "Waiting for NMEA sentence (\$GNGGA / \$GNRMC)..."),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                        fontFamily = FontFamily.Monospace,
                        color = if (gnss.latestNmeaSentence != null) EmeraldSignal else TextSecondaryDark
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_vut_logo),
                contentDescription = "VUT FEKT Brno Logo",
                modifier = Modifier
                    .height(28.dp)
                    .width(90.dp)
            )
        }
    }

    if (showDopInfoDialog) {
        AlertDialog(
            onDismissRequest = { showDopInfoDialog = false },
            title = { Text(text = if (isCs) "Vysvětlení hodnot DOP (Dilution of Precision)" else "Dilution of Precision (DOP) Explained", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        text = if (isCs) "Faktory DOP vyjadřují geometrické uspořádání viditelných satelitů vůči přijímači:" else "DOP factors express the geometric distribution of satellites relative to the receiver:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(text = if (isCs) "• < 0.7 (Nejlepší): Mimořádná přesnost, satelity rovnoměrně rozprostřeny po celé obloze." else "• < 0.7 (Best): Ideal accuracy, satellites evenly distributed across the sky.", style = MaterialTheme.typography.bodySmall)
                    Text(text = if (isCs) "• 0.7 – 1.5 (Velmi dobrý): Výborná geometrie pro přesné terénní měření." else "• 0.7 – 1.5 (Very good): Excellent geometry for accurate field surveying.", style = MaterialTheme.typography.bodySmall)
                    Text(text = if (isCs) "• 1.5 – 2.5 (Střední): Dobrá až přijatelná kvalita (částečné stínění)." else "• 1.5 – 2.5 (Moderate): Acceptable quality with minor obstructions.", style = MaterialTheme.typography.bodySmall)
                    Text(text = if (isCs) "• 2.5 – 3.5 (Zhoršený): Znatelné stínění zástavbou nebo stromy." else "• 2.5 – 3.5 (Degraded): Noticeable shielding by buildings or canopy.", style = MaterialTheme.typography.bodySmall)
                    Text(text = if (isCs) "• > 3.5 (Nejhorší): Silně zhoršená geometrie satelitů nebo hluboký kaňon." else "• > 3.5 (Worst): Severely degraded satellite geometry or urban canyon.", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (isCs) "HDOP = horizontální poloha (zeměpisná šířka a délka)\nVDOP = vertikální poloha (nadmořská výška)\nPDOP = celkový 3D polohový rozptyl (sqrt(HDOP² + VDOP²))" else "HDOP = Horizontal position (Lat/Lon)\nVDOP = Vertical position (Altitude)\nPDOP = 3D Spatial position dispersion (sqrt(HDOP² + VDOP²))",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = CyanSecondary
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showDopInfoDialog = false }) {
                    Text(if (isCs) "Rozumím" else "OK")
                }
            }
        )
    }
}
