package com.example.ui.tabs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.example.model.LogTriggerMode
import com.example.model.LoggingSettings
import com.example.ui.theme.*

import androidx.compose.material.icons.filled.Storage

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsDialog(
    settings: LoggingSettings,
    lang: String,
    onDismiss: () -> Unit,
    onOpenBatterySettings: () -> Unit = {},
    onOpenBtsDatabase: () -> Unit = {},
    onSaveSettings: (LoggingSettings) -> Unit
) {
    var isDemo by remember { mutableStateOf(settings.isDemoMode) }
    var selectedLang by remember { mutableStateOf(settings.language) }
    var triggerMode by remember { mutableStateOf(settings.triggerMode) }
    var interval by remember { mutableStateOf(settings.timeIntervalSeconds) }
    var distThreshold by remember { mutableStateOf(settings.distanceThresholdMeters) }
    var qnhText by remember { mutableStateOf(settings.qnhHpa.toString()) }
    var taMultiplier by remember { mutableStateOf(settings.taMultiplierMode) }
    var darkMap by remember { mutableStateOf(settings.darkMapMode) }
    var audioAlerts by remember { mutableStateOf(settings.audioAnomalyAlerts) }
    var autoGeocodeBts by remember { mutableStateOf(settings.autoGeocodeBts) }
    var smartStationary by remember { mutableStateOf(settings.smartStationaryFilter) }
    var pingIntervalMs by remember { mutableStateOf(settings.pingIntervalMs) }
    var nrGnbIdLenByPlmn by remember { mutableStateOf(settings.nrGnbIdLenByPlmn) }
    var drivingMode by remember { mutableStateOf(settings.drivingMode) }
    var highContrastMode by remember { mutableStateOf(settings.highContrastMode) }
    var fontScaleMultiplier by remember { mutableStateOf(settings.fontScaleMultiplier) }
    var keepScreenOn by remember { mutableStateOf(settings.keepScreenOn) }

    val effectiveIsCs = remember(selectedLang, lang) {
        if (selectedLang == "SYSTEM") {
            val defaultLang = java.util.Locale.getDefault().language
            defaultLang.equals("cs", ignoreCase = true)
        } else {
            selectedLang == "CS"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (effectiveIsCs) "Nastavení parametrů měření" else "Measurement Settings",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Quick Presets
                Text(
                    text = if (effectiveIsCs) "Rychlé profily měření" else "Quick Measurement Presets",
                    style = MaterialTheme.typography.titleSmall,
                    color = CyanTertiary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AssistChip(
                        onClick = {
                            triggerMode = LogTriggerMode.HYBRID
                            interval = 5
                            distThreshold = 10f
                            smartStationary = true
                        },
                        label = {
                            Text(
                                text = if (effectiveIsCs) "Pěší (5s/10m)" else "Walk (5s/10m)",
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                    AssistChip(
                        onClick = {
                            triggerMode = LogTriggerMode.HYBRID
                            interval = 10
                            distThreshold = 50f
                            smartStationary = true
                        },
                        label = {
                            Text(
                                text = if (effectiveIsCs) "Auto (10s/50m)" else "Drive (10s/50m)",
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                    AssistChip(
                        onClick = {
                            triggerMode = LogTriggerMode.TIME
                            interval = 10
                            smartStationary = false
                        },
                        label = {
                            Text(
                                text = if (effectiveIsCs) "Statické (10s)" else "Static (10s)",
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = DarkSlate700)
                Spacer(modifier = Modifier.height(12.dp))

                // Language Switch
                Text(
                    text = if (effectiveIsCs) "Jazyk aplikace" else "App Language",
                    style = MaterialTheme.typography.titleSmall,
                    color = CyanTertiary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedLang == "SYSTEM",
                        onClick = { selectedLang = "SYSTEM" },
                        label = { Text("Auto") }
                    )
                    FilterChip(
                        selected = selectedLang == "CS",
                        onClick = { selectedLang = "CS" },
                        label = { Text("Čeština") }
                    )
                    FilterChip(
                        selected = selectedLang == "EN",
                        onClick = { selectedLang = "EN" },
                        label = { Text("English") }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = DarkSlate700)
                Spacer(modifier = Modifier.height(12.dp))

                // U12 Field Readability & Driving Mode
                Text(
                    text = if (effectiveIsCs) "Čitelnost v terénu & Režim Jízda" else "Field Readability & Driving Mode",
                    style = MaterialTheme.typography.titleSmall,
                    color = CyanTertiary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (effectiveIsCs) "Režim „Jízda“ (velké dlaždice)" else "Driving Mode (Large HUD Tiles)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (effectiveIsCs) {
                                "6 velkých dlaždic (≥ 28 sp) a tlačítka pro ovládání v autě"
                            } else {
                                "6 high-visibility HUD tiles (≥ 28 sp) and quick car controls"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = drivingMode,
                        onCheckedChange = { drivingMode = it },
                        modifier = Modifier.testTag("settings_driving_mode_switch")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (effectiveIsCs) "Vysoký kontrast" else "High Contrast Mode",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (effectiveIsCs) {
                                "Černé pozadí a jasnější text pro čitelnost na přímém slunci"
                            } else {
                                "Pure black surfaces and brighter text for direct sunlight"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = highContrastMode,
                        onCheckedChange = { highContrastMode = it },
                        modifier = Modifier.testTag("settings_high_contrast_switch")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (effectiveIsCs) "Nezhasínat displej" else "Keep Screen On",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (effectiveIsCs) {
                                "Udrží obrazovku rozsvícenou, dokud je aplikace otevřená"
                            } else {
                                "Prevents screen timeout while app is visible"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = keepScreenOn,
                        onCheckedChange = { keepScreenOn = it },
                        modifier = Modifier.testTag("settings_keep_screen_on_switch")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (effectiveIsCs) "Velikost písma" else "Font Scale",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1.0f to "100 %", 1.25f to "125 %", 1.5f to "150 %").forEach { (scale, label) ->
                        FilterChip(
                            selected = kotlin.math.abs(fontScaleMultiplier - scale) < 0.05f,
                            onClick = { fontScaleMultiplier = scale },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = DarkSlate700)
                Spacer(modifier = Modifier.height(12.dp))

                // Simulation / Demo Mode Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (effectiveIsCs) "Simulační / Demo režim" else "Simulation / Demo Mode",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (effectiveIsCs) {
                                "Generuje syntetický pohyb kolem FEKT VUT pro testování bez chození venku"
                            } else {
                                "Generates synthetic GNSS track around BUT FEKT for indoor testing"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = isDemo, onCheckedChange = { isDemo = it })
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Dark Map Tiles Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (effectiveIsCs) "Tmavý styl mapy (Noční režim)" else "Dark Map Tiles (Night Mode)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (effectiveIsCs) {
                                "Barevně invertuje dlaždice OSM pro čitelnost v noci a v autě"
                            } else {
                                "Inverts OpenStreetMap tiles for night/cockpit readability"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = darkMap, onCheckedChange = { darkMap = it })
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Acoustic Anomaly Alerts Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (effectiveIsCs) "Akustické varování při anomálii" else "Audio Alert on Anomaly",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (effectiveIsCs) {
                                "Krátké pípnutí při GNSS jammingu nebo vynuceném 2G downgradu"
                            } else {
                                "Short beep during GNSS jamming or forced 2G downgrade"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = audioAlerts, onCheckedChange = { audioAlerts = it })
                }

                Spacer(modifier = Modifier.height(10.dp))

                // S20 Online Lookups Toggle (opt-in)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (effectiveIsCs) {
                                "Online dotazy (BeaconDB, Nominatim, Overpass, RÚIAN)"
                            } else {
                                "Online lookups (BeaconDB, Nominatim, Overpass, RUIAN)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (effectiveIsCs) {
                                "Odesílá souřadnice nebo ID obslužných buněk externím službám pro dohledání polohy BTS (výchozí: vypnuto)"
                            } else {
                                "Sends coordinates or serving cell IDs to external services to locate BTS masts (default: off)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = autoGeocodeBts, onCheckedChange = { autoGeocodeBts = it })
                }

                Spacer(modifier = Modifier.height(10.dp))

                // IMU Smart Stationary Filter Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (effectiveIsCs) "Chytrý IMU filtr stání" else "Smart IMU Stationary Filter",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (effectiveIsCs) {
                                "Akcelerometr, gyroskop a magnetometr potlačí opakované body i GPS drift při stání na místě"
                            } else {
                                "Uses accelerometer, gyroscope & magnetometer to suppress duplicate samples and GPS drift while stationary"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = smartStationary,
                        onCheckedChange = { smartStationary = it },
                        modifier = Modifier.testTag("smart_stationary_filter_switch")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = DarkSlate700)
                Spacer(modifier = Modifier.height(12.dp))

                // Timing Advance (TA) Distance Multiplier Setting (S5)
                Text(
                    text = if (effectiveIsCs) "Výpočet vzdálenosti z Timing Advance (TA)" else "Timing Advance (TA) Distance Calculation",
                    style = MaterialTheme.typography.titleSmall,
                    color = CyanTertiary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = taMultiplier == 1,
                        onClick = { taMultiplier = 1 },
                        label = { Text(if (effectiveIsCs) "1× (78 m — výchozí)" else "1× (78 m — default)") }
                    )
                    FilterChip(
                        selected = taMultiplier == 2,
                        onClick = { taMultiplier = 2 },
                        label = { Text(if (effectiveIsCs) "2× (156 m — ruční)" else "2× (156 m — manual)") }
                    )
                }
                Text(
                    text = if (effectiveIsCs) {
                        "Standard LTE TS = 78,12 m (1×); režim 2× použijte pouze pro výjimečné sítě"
                    } else {
                        "Standard LTE step = 78.12 m (1×); use 2× override only for legacy deployments"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = DarkSlate700)
                Spacer(modifier = Modifier.height(12.dp))

                // T13 Ping Interval Setting
                Text(
                    text = if (effectiveIsCs) "Interval síťové odezvy (Ping)" else "Network Latency (Ping) Interval",
                    style = MaterialTheme.typography.titleSmall,
                    color = CyanTertiary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2_500L to "2,5 s", 10_000L to "10 s", 30_000L to "30 s").forEach { (ms, label) ->
                        FilterChip(
                            selected = pingIntervalMs == ms,
                            onClick = { pingIntervalMs = ms },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = DarkSlate700)
                Spacer(modifier = Modifier.height(12.dp))

                // T10 NR gNB ID bit length per PLMN
                Text(
                    text = if (effectiveIsCs) "Délka gNB ID v 5G NR NCI (bity)" else "5G NR NCI gNB ID Bit Length",
                    style = MaterialTheme.typography.titleSmall,
                    color = CyanTertiary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (effectiveIsCs) {
                        "Výchozí 24 bitů (gnbId = NCI >>> (36 − bity), rozsah 22–32)"
                    } else {
                        "Default 24 bits (gnbId = NCI >>> (36 − bits), range 22–32)"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                listOf("23001" to "T-Mobile (23001)", "23002" to "O2 CZ (23002)", "23003" to "Vodafone (23003)").forEach { (plmn, name) ->
                    val currentLen = (nrGnbIdLenByPlmn[plmn] ?: 24).coerceIn(22, 32)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val next = (currentLen - 1).coerceAtLeast(22)
                                    nrGnbIdLenByPlmn = nrGnbIdLenByPlmn + (plmn to next)
                                },
                                enabled = currentLen > 22,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("−")
                            }
                            Text(
                                text = "$currentLen b",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = CyanTertiary
                            )
                            OutlinedButton(
                                onClick = {
                                    val next = (currentLen + 1).coerceAtMost(32)
                                    nrGnbIdLenByPlmn = nrGnbIdLenByPlmn + (plmn to next)
                                },
                                enabled = currentLen < 32,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("+")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = DarkSlate700)
                Spacer(modifier = Modifier.height(12.dp))

                // Log Trigger Mode
                Text(
                    text = if (effectiveIsCs) "Kritérium ukládání vzorků" else "Log Trigger Criterion",
                    style = MaterialTheme.typography.titleSmall,
                    color = CyanTertiary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = triggerMode == LogTriggerMode.TIME,
                        onClick = { triggerMode = LogTriggerMode.TIME },
                        label = { Text(if (effectiveIsCs) "Čas" else "Time") }
                    )
                    FilterChip(
                        selected = triggerMode == LogTriggerMode.DISTANCE,
                        onClick = { triggerMode = LogTriggerMode.DISTANCE },
                        label = { Text(if (effectiveIsCs) "Vzdálenost" else "Distance") }
                    )
                    FilterChip(
                        selected = triggerMode == LogTriggerMode.HYBRID,
                        onClick = { triggerMode = LogTriggerMode.HYBRID },
                        label = { Text(if (effectiveIsCs) "Hybridní" else "Hybrid") }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (triggerMode != LogTriggerMode.DISTANCE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (effectiveIsCs) "Časový interval" else "Time interval",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = CyanSecondary.copy(alpha = 0.25f)
                        ) {
                            Text(
                                text = "${interval}s",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = CyanTertiary
                            )
                        }
                    }
                    Slider(
                        value = interval.coerceIn(1, 60).toFloat(),
                        onValueChange = { v ->
                            interval = kotlin.math.round(v).toInt().coerceIn(1, 60)
                        },
                        valueRange = 1f..60f,
                        steps = 58,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("time_interval_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = CyanTertiary,
                            activeTrackColor = CyanTertiary,
                            inactiveTrackColor = DarkSlate700
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("1s", style = MaterialTheme.typography.labelSmall, color = TextSecondaryDark)
                        Text("15s", style = MaterialTheme.typography.labelSmall, color = TextSecondaryDark)
                        Text("30s", style = MaterialTheme.typography.labelSmall, color = TextSecondaryDark)
                        Text("60s", style = MaterialTheme.typography.labelSmall, color = TextSecondaryDark)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                if (triggerMode != LogTriggerMode.TIME) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (effectiveIsCs) "Vzdálenostní krok" else "Distance step",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = CyanSecondary.copy(alpha = 0.25f)
                        ) {
                            Text(
                                text = "${distThreshold.toInt()}m",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = CyanTertiary
                            )
                        }
                    }
                    Slider(
                        value = distThreshold.coerceIn(5f, 200f),
                        onValueChange = { v ->
                            distThreshold = (kotlin.math.round(v / 5f) * 5f).coerceIn(5f, 200f)
                        },
                        valueRange = 5f..200f,
                        steps = 38,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("distance_step_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = CyanTertiary,
                            activeTrackColor = CyanTertiary,
                            inactiveTrackColor = DarkSlate700
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("5m", style = MaterialTheme.typography.labelSmall, color = TextSecondaryDark)
                        Text("50m", style = MaterialTheme.typography.labelSmall, color = TextSecondaryDark)
                        Text("100m", style = MaterialTheme.typography.labelSmall, color = TextSecondaryDark)
                        Text("200m", style = MaterialTheme.typography.labelSmall, color = TextSecondaryDark)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = qnhText,
                    onValueChange = { qnhText = it },
                    label = { Text(if (effectiveIsCs) "Základní referenční tlak QNH (hPa)" else "Base QNH Reference Pressure (hPa)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenBtsDatabase()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(imageVector = Icons.Default.Storage, contentDescription = null, modifier = Modifier.size(16.dp), tint = CyanTertiary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (effectiveIsCs) "Spravovat databázi BTS ČR (T-Mobile / O2 / Vodafone)" else "Manage CZ BTS Database (T-Mobile / O2 / Vodafone)",
                        fontSize = 11.sp
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = onOpenBatterySettings,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(imageVector = Icons.Default.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(16.dp), tint = AmberWarning)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (effectiveIsCs) "Nastavení optimalizace baterie (dlouhý běh)" else "Battery Optimization Settings (Background Run)",
                        fontSize = 11.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qnh = qnhText.toFloatOrNull() ?: 1013.25f
                    onSaveSettings(
                        settings.copy(
                            isDemoMode = isDemo,
                            language = selectedLang,
                            triggerMode = triggerMode,
                            timeIntervalSeconds = interval,
                            distanceThresholdMeters = distThreshold,
                            qnhHpa = qnh,
                            taMultiplierMode = taMultiplier,
                            darkMapMode = darkMap,
                            audioAnomalyAlerts = audioAlerts,
                            autoGeocodeBts = autoGeocodeBts,
                            smartStationaryFilter = smartStationary,
                            pingIntervalMs = pingIntervalMs,
                            nrGnbIdLenByPlmn = nrGnbIdLenByPlmn,
                            drivingMode = drivingMode,
                            highContrastMode = highContrastMode,
                            fontScaleMultiplier = fontScaleMultiplier,
                            keepScreenOn = keepScreenOn
                        )
                    )
                    onDismiss()
                }
            ) {
                Text(if (effectiveIsCs) "Uložit" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (effectiveIsCs) "Zrušit" else "Cancel")
            }
        }
    )
}
