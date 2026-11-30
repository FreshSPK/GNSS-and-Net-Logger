package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.analytics.SessionAnalytics
import com.example.ui.theme.*
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionAnalyticsPanel(
    summary: SessionAnalytics.SessionAnalyticsSummary,
    isCs: Boolean,
    onShowHandoversOnMap: (List<SessionAnalytics.HandoverPoint>) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("session_analytics_panel"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSlate900),
        border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Analytics,
                    contentDescription = null,
                    tint = CyanTertiary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isCs) "Podrobná analytika relace" else "Session Deep Analytics",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CyanTertiary
                )
            }

            if (summary.sim1TechShares.isNotEmpty()) {
                TechShareBarSection(
                    title = if (isCs) "Zastoupení technologií SIM 1" else "SIM 1 Tech Breakdown",
                    shares = summary.sim1TechShares
                )
            }
            if (summary.sim2TechShares.isNotEmpty()) {
                TechShareBarSection(
                    title = if (isCs) "Zastoupení technologií SIM 2" else "SIM 2 Tech Breakdown",
                    shares = summary.sim2TechShares
                )
            }

            if (summary.rsrpHistogramSim1.any { it.count > 0 }) {
                HistogramSection(
                    title = if (isCs) "Histogram RSRP SIM 1 (krok 5 dB)" else "SIM 1 RSRP Histogram (5 dB bins)",
                    bins = summary.rsrpHistogramSim1,
                    barColor = CyanPrimary
                )
            }
            if (summary.sinrHistogramSim1.any { it.count > 0 }) {
                HistogramSection(
                    title = if (isCs) "Histogram SINR SIM 1 (dB)" else "SIM 1 SINR Histogram (dB)",
                    bins = summary.sinrHistogramSim1,
                    barColor = EmeraldSignal
                )
            }

            HorizontalDivider(color = DarkSlate700)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StatChip(
                    label = if (isCs) "Předání (HO)" else "Handovers",
                    value = "S1: ${summary.sim1Handovers} • S2: ${summary.sim2Handovers}",
                    color = CyanTertiary
                )
                StatChip(
                    label = if (isCs) "Max výpadek sítě" else "Longest Outage",
                    value = String.format(Locale.US, "S1: %.0fs • S2: %.0fs", summary.longestNoServiceSim1Sec, summary.longestNoServiceSim2Sec),
                    color = if (summary.longestNoServiceSim1Sec > 30) AmberWarning else TextPrimaryDark
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StatChip(
                    label = if (isCs) "Přesnost GNSS (Prům/Max)" else "GNSS hAcc (Avg/Worst)",
                    value = "${summary.avgGnssHAccM?.let { String.format(Locale.US, "%.1fm", it) } ?: "—"} / ${summary.worstGnssHAccM?.let { String.format(Locale.US, "%.1fm", it) } ?: "—"}",
                    color = EmeraldSignal
                )
                StatChip(
                    label = if (isCs) "Spotřeba • Max riziko" else "Drain • Max Risk",
                    value = "${summary.batteryDrainPctPerHour?.let { String.format(Locale.US, "%.1f%%/h", it) } ?: "—"} • ${summary.maxRiskScore?.let { "$it%" } ?: "—"} (${summary.alertsCount})",
                    color = if ((summary.maxRiskScore ?: 0) >= 60) RoseCritical else TextPrimaryDark
                )
            }

            if (summary.handoverPoints.isNotEmpty()) {
                OutlinedButton(
                    onClick = { onShowHandoversOnMap(summary.handoverPoints) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("show_handovers_on_map_button")
                ) {
                    Icon(imageVector = Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isCs) "Zobrazit předání (${summary.handoverPoints.size}) na mapě" else "Show Handovers (${summary.handoverPoints.size}) on Map",
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TechShareBarSection(
    title: String,
    shares: List<SessionAnalytics.TechShareEntry>
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .background(DarkSlate700, RoundedCornerShape(5.dp))
        ) {
            shares.filter { it.sharePct > 0f }.forEach { s ->
                Box(
                    modifier = Modifier
                        .weight(s.sharePct.coerceAtLeast(1f))
                        .fillMaxHeight()
                        .background(techColorFor(s.tech))
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            shares.forEach { s ->
                Text(
                    text = "${s.tech}: ${String.format(Locale.US, "%.0f%%", s.sharePct)}",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = techColorFor(s.tech)
                )
            }
        }
    }
}

@Composable
private fun HistogramSection(
    title: String,
    bins: List<SessionAnalytics.HistogramBin>,
    barColor: Color
) {
    val maxPct = bins.maxOfOrNull { it.pct }?.coerceAtLeast(1f) ?: 1f
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondaryDark)
        bins.filter { it.count > 0 }.forEach { b ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = b.label,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TextSecondaryDark,
                    modifier = Modifier.width(66.dp)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .background(DarkSlate700, RoundedCornerShape(4.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((b.pct / maxPct).coerceIn(0.04f, 1f))
                            .background(barColor, RoundedCornerShape(4.dp))
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${b.count} (${String.format(Locale.US, "%.0f%%", b.pct)})",
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TextPrimaryDark,
                    modifier = Modifier.width(62.dp)
                )
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, color: Color) {
    Column {
        Text(text = label, fontSize = 9.sp, color = TextSecondaryDark)
        Text(text = value, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = color)
    }
}

private fun techColorFor(tech: String): Color = when (tech) {
    "5G SA" -> Color(0xFFA855F7)
    "5G NSA" -> Purple5G
    "4G" -> EmeraldSignal
    "3G" -> AmberWarning
    "2G" -> RoseCritical
    else -> TextSecondaryDark
}
