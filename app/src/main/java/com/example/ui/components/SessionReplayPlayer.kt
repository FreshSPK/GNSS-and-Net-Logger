package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.TelemetryRecord
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SessionReplayState(
    val sessionId: Long = 0L,
    val sessionTitle: String = "",
    val records: List<TelemetryRecord> = emptyList(),
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val speedMultiplier: Int = 1
)

@Composable
fun SessionReplayPlayerBar(
    state: SessionReplayState,
    isCs: Boolean,
    onTogglePlay: () -> Unit,
    onSeek: (Int) -> Unit,
    onCycleSpeed: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.records.isEmpty()) return
    val idx = state.currentIndex.coerceIn(0, state.records.lastIndex)
    val rec = state.records[idx]
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("session_replay_bar"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSlate800.copy(alpha = 0.96f)),
        border = BorderStroke(1.2.dp, CyanPrimary.copy(alpha = 0.65f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${if (isCs) "Přehrávání" else "Replay"}: ${state.sessionTitle}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = CyanTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${idx + 1}/${state.records.size} • ${fmt.format(Date(rec.timestampMs))}",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TextPrimaryDark
                )
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("replay_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = if (isCs) "Ukončit přehrávání" else "Close replay",
                        tint = TextSecondaryDark
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("replay_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = CyanTertiary
                    )
                }

                Slider(
                    value = idx.toFloat(),
                    onValueChange = { onSeek(it.toInt().coerceIn(0, state.records.lastIndex)) },
                    valueRange = 0f..state.records.lastIndex.coerceAtLeast(1).toFloat(),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                        .testTag("replay_seek_slider")
                )

                FilterChip(
                    selected = true,
                    onClick = onCycleSpeed,
                    modifier = Modifier.testTag("replay_speed_button"),
                    label = {
                        Text(
                            text = "${state.speedMultiplier}×",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val s1 = "S1: ${rec.sim1NetworkGen} ${rec.sim1Rsrp ?: "—"} dBm (PCI ${rec.sim1Pci})"
                val sats = "GNSS: ${rec.satellitesUsedInFix}/${rec.satellitesInView}"
                Text(
                    text = s1,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = TextSecondaryDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = sats,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = EmeraldSignal
                )
            }

            if (!rec.securityAlertsSummary.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "⚠ ${rec.securityAlertsSummary}",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (rec.securityStatus == "CRITICAL") RoseCritical else AmberWarning,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
