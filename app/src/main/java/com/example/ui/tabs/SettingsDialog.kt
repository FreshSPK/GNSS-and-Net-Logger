package com.example.ui.tabs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.CheckVerdictStatRow
import com.example.data.db.LearnedCellStats
import com.example.model.AlertSoundMode
import com.example.model.EnvironmentProfile
import com.example.model.LogTriggerMode
import com.example.model.LoggingSettings
import com.example.model.OfflineRegionMetadata
import com.example.model.SecurityCheckCatalog
import com.example.model.TaCalibrationStats
import com.example.telemetry.PairedBluetoothDeviceInfo
import com.example.ui.theme.*
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsDialog(
    settings: LoggingSettings,
    lang: String,
    onDismiss: () -> Unit,
    onOpenBatterySettings: () -> Unit = {},
    onOpenBtsDatabase: () -> Unit = {},
    learnedCellStats: LearnedCellStats? = null,
    onClearLearnedCells: () -> Unit = {},
    taCalStats: TaCalibrationStats? = null,
    onClearTaCal: () -> Unit = {},
    verdictStats: List<CheckVerdictStatRow> = emptyList(),
    offlineRegions: List<OfflineRegionMetadata> = emptyList(),
    offlineCacheBytes: Long = 0L,
    onDeleteOfflineRegion: (String) -> Unit = {},
    onClearOfflineCache: () -> Unit = {},
    pairedBtDevices: List<PairedBluetoothDeviceInfo> = emptyList(),
    hasBtPermission: Boolean = true,
    onRequestBtPermission: () -> Unit = {},
    onExportBackupZip: (String?) -> Unit = {},
    onRestoreBackupZip: () -> Unit = {},
    biometricAvailable: Boolean = true,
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

    // v1.10 local states
    var environmentProfile by remember { mutableStateOf(settings.environmentProfile) }
    var disabledSecurityChecks by remember { mutableStateOf(settings.disabledSecurityChecks) }
    var alertHysteresisSeconds by remember { mutableStateOf(settings.alertHysteresisSeconds) }
    var alertSoundMode by remember { mutableStateOf(settings.alertSoundMode) }
    var voiceAlertsEnabled by remember { mutableStateOf(settings.voiceAlertsEnabled) }
    var externalGnssEnabled by remember { mutableStateOf(settings.externalGnssEnabled) }
    var externalGnssDeviceAddress by remember { mutableStateOf(settings.externalGnssDeviceAddress) }
    var externalGnssDeviceName by remember { mutableStateOf(settings.externalGnssDeviceName) }
    var offlineMapOnly by remember { mutableStateOf(settings.offlineMapOnly) }
    var rawGnssRinexEnabled by remember { mutableStateOf(settings.rawGnssRinexEnabled) }
    var localEncryptionEnabled by remember { mutableStateOf(settings.localEncryptionEnabled) }
    var biometricLockEnabled by remember { mutableStateOf(settings.biometricLockEnabled) }

    var showSecurityChecksList by remember { mutableStateOf(false) }
    var showClearLearnedConfirm by remember { mutableStateOf(false) }
    var showBackupPasswordDialog by remember { mutableStateOf(false) }
    var backupPasswordText by remember { mutableStateOf("") }

    val effectiveIsCs = remember(selectedLang, lang) {
        if (selectedLang == "SYSTEM") {
            Locale.getDefault().language.equals("cs", ignoreCase = true)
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

                // F4 & F5 & F17: Security Profile, Hysteresis, Alerts & Voice
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Security, contentDescription = null, tint = CyanTertiary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (effectiveIsCs) "Bezpečnostní profil & Výstrahy (F4/F5/F17)" else "Security Profile & Alerts (F4/F5/F17)",
                        style = MaterialTheme.typography.titleSmall,
                        color = CyanTertiary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    EnvironmentProfile.entries.forEach { profile ->
                        FilterChip(
                            selected = environmentProfile == profile,
                            onClick = { environmentProfile = profile },
                            label = {
                                Text(
                                    text = if (effectiveIsCs) profile.labelCs else profile.labelEn,
                                    fontSize = 10.5.sp
                                )
                            },
                            modifier = Modifier.testTag("settings_profile_${profile.name.lowercase()}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (effectiveIsCs) "Hystereze oznámení (F5)" else "Alert Hysteresis (F5)",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${alertHysteresisSeconds} s",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = CyanTertiary
                    )
                }
                Slider(
                    value = alertHysteresisSeconds.coerceIn(0, 30).toFloat(),
                    onValueChange = { alertHysteresisSeconds = round(it).toInt().coerceIn(0, 30) },
                    valueRange = 0f..30f,
                    steps = 29,
                    modifier = Modifier.fillMaxWidth().testTag("settings_hysteresis_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = CyanTertiary,
                        activeTrackColor = CyanTertiary,
                        inactiveTrackColor = DarkSlate700
                    )
                )

                Text(
                    text = if (effectiveIsCs) "Režim upozornění (notifikace)" else "Alert Sound Mode",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AlertSoundMode.entries.forEach { mode ->
                        FilterChip(
                            selected = alertSoundMode == mode,
                            onClick = { alertSoundMode = mode },
                            label = { Text(if (effectiveIsCs) mode.labelCs else mode.labelEn, fontSize = 11.sp) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(imageVector = Icons.Default.VolumeUp, contentDescription = null, tint = CyanTertiary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = if (effectiveIsCs) "Hlasová hlášení TTS (F17)" else "TTS Voice Alerts (F17)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (effectiveIsCs) {
                                    "Oznámí GNSS ztrátu, návrat fixu a záznam přes Bluetooth handsfree/interkom"
                                } else {
                                    "Speaks GNSS loss, fix recovery & logging prompts via Bluetooth headset"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = voiceAlertsEnabled,
                        onCheckedChange = { voiceAlertsEnabled = it },
                        modifier = Modifier.testTag("settings_voice_alerts_switch")
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { showSecurityChecksList = !showSecurityChecksList },
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("toggle_security_checks_list_button")
                ) {
                    Icon(
                        imageVector = if (showSecurityChecksList) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    val enabledCnt = SecurityCheckCatalog.ALL.size - disabledSecurityChecks.size
                    Text(
                        text = if (effectiveIsCs) {
                            "Aktivní kontroly ($enabledCnt/${SecurityCheckCatalog.ALL.size}) & FP%"
                        } else {
                            "Enabled Checks ($enabledCnt/${SecurityCheckCatalog.ALL.size}) & FP%"
                        },
                        fontSize = 11.sp
                    )
                }

                if (showSecurityChecksList) {
                    Spacer(modifier = Modifier.height(6.dp))
                    val statById = remember(verdictStats) { verdictStats.associateBy { it.checkId } }
                    Surface(
                        color = DarkSlate900.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            SecurityCheckCatalog.ALL.forEach { desc ->
                                val isChecked = desc.id !in disabledSecurityChecks
                                val st = statById[desc.id]
                                val fpHint = if (st != null && st.totalAnnotated > 0) {
                                    val fpPct = (st.falsePositiveCount * 100) / st.totalAnnotated
                                    " (FP $fpPct%)"
                                } else ""
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = (if (effectiveIsCs) desc.titleCs else desc.titleEn) + fpHint,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                                        color = if (isChecked) TextPrimaryDark else TextSecondaryDark,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { enable ->
                                            disabledSecurityChecks = if (enable) {
                                                disabledSecurityChecks - desc.id
                                            } else {
                                                disabledSecurityChecks + desc.id
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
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
                            selected = abs(fontScaleMultiplier - scale) < 0.05f,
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

                // F6 & F11: External BT GNSS Receiver & Raw GNSS RINEX
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Bluetooth, contentDescription = null, tint = CyanTertiary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (effectiveIsCs) "Externí Bluetooth GNSS (F6) & Raw RINEX (F11)" else "External BT GNSS (F6) & Raw RINEX (F11)",
                        style = MaterialTheme.typography.titleSmall,
                        color = CyanTertiary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (effectiveIsCs) "Externí Bluetooth GNSS přijímač" else "External Bluetooth GNSS Receiver",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (effectiveIsCs) {
                                "Referenční NMEA (GGA/RMC) přes BT SPP pro nezávislou detekci spoofingu"
                            } else {
                                "Reference NMEA (GGA/RMC) over BT SPP to verify on-device GNSS"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = externalGnssEnabled,
                        onCheckedChange = { externalGnssEnabled = it },
                        modifier = Modifier.testTag("settings_external_gnss_switch")
                    )
                }
                if (externalGnssEnabled) {
                    Spacer(modifier = Modifier.height(6.dp))
                    if (!hasBtPermission) {
                        OutlinedButton(onClick = onRequestBtPermission, modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()) {
                            Text(if (effectiveIsCs) "Povolit Bluetooth (BLUETOOTH_CONNECT)" else "Grant Bluetooth Permission", fontSize = 11.sp)
                        }
                    } else if (pairedBtDevices.isEmpty()) {
                        Text(
                            text = if (effectiveIsCs) "Žádná spárovaná BT zařízení nenalezena." else "No paired Bluetooth devices found.",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                            color = TextSecondaryDark
                        )
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            pairedBtDevices.forEach { dev ->
                                FilterChip(
                                    selected = externalGnssDeviceAddress == dev.address,
                                    onClick = {
                                        externalGnssDeviceAddress = dev.address
                                        externalGnssDeviceName = dev.name
                                    },
                                    label = { Text("${dev.name} (${dev.address.takeLast(5)})", fontSize = 10.5.sp) }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (effectiveIsCs) "Zápis RINEX 3.03 (.obs) při Raw GNSS" else "Generate RINEX 3.03 (.obs) with Raw GNSS",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (effectiveIsCs) {
                                "Vytvoří soubor pro RTKLIB (L1 C1C/L1C/D1C/S1C) vedle Google GnssLogger .txt"
                            } else {
                                "Writes RTKLIB-ready .obs alongside Google GnssLogger CSV .txt"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = rawGnssRinexEnabled,
                        onCheckedChange = { rawGnssRinexEnabled = it },
                        modifier = Modifier.testTag("settings_rinex_switch")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = DarkSlate700)
                Spacer(modifier = Modifier.height(12.dp))

                // F1 & F13: Learned Cell Map + TA Calibration
                Text(
                    text = if (effectiveIsCs) "Naučená mapa buněk (F1) & Kalibrace TA (F13)" else "Learned Cell Map (F1) & TA Calibration (F13)",
                    style = MaterialTheme.typography.titleSmall,
                    color = CyanTertiary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = DarkSlate900.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val obsCnt = learnedCellStats?.totalObservations ?: 0
                        val cellCnt = learnedCellStats?.uniqueCellCount ?: 0
                        val areaCnt = learnedCellStats?.areaCount ?: 0
                        Text(
                            text = if (effectiveIsCs) {
                                "Naučené buňky: $obsCnt záznamů • $cellCnt unikátních buněk v $areaCnt oblastech"
                            } else {
                                "Learned cells: $obsCnt obs • $cellCnt unique cells in $areaCnt areas"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = TextPrimaryDark
                        )
                        OutlinedButton(
                            onClick = { showClearLearnedConfirm = true },
                            enabled = obsCnt > 0,
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("clear_learned_cells_button")
                        ) {
                            Icon(imageVector = Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(15.dp), tint = RoseCritical)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (effectiveIsCs) "Vymazat naučenou mapu buněk" else "Clear Learned Cell Map", fontSize = 11.sp, color = RoseCritical)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Timing Advance (TA) Distance Multiplier + F13 Calibration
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
                taCalStats?.takeIf { it.sampleCount > 0 }?.let { cal ->
                    val medTxt = cal.medianRatio?.let { String.format(Locale.US, "%.2f×", it) } ?: "—"
                    Text(
                        text = if (effectiveIsCs) {
                            "Autokalibrace TA: n=${cal.sampleCount} (${cal.distinctCellCount} buněk), medián=$medTxt"
                        } else {
                            "TA Auto-calibration: n=${cal.sampleCount} (${cal.distinctCellCount} cells), median=$medTxt"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                        color = if (cal.suggestMode2 && taMultiplier != 2) AmberWarning else CyanTertiary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (cal.suggestMode2 && taMultiplier != 2) {
                            AssistChip(
                                onClick = { taMultiplier = 2 },
                                label = { Text(if (effectiveIsCs) "Doporučeno 2×" else "Apply 2×", fontSize = 10.sp) }
                            )
                        }
                        TextButton(onClick = onClearTaCal) {
                            Text(if (effectiveIsCs) "Reset kalibrace" else "Reset cal", fontSize = 10.5.sp)
                        }
                    }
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

                // F14: Offline Map Mode & Region Cache
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Map, contentDescription = null, tint = CyanTertiary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (effectiveIsCs) "Offline mapové dlaždice (F14)" else "Offline Map Tiles (F14)",
                        style = MaterialTheme.typography.titleSmall,
                        color = CyanTertiary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (effectiveIsCs) "Pouze offline mapy" else "Offline-Only Map Mode",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (effectiveIsCs) {
                                "Zakáže stahování mapových dlaždic OSM z internetu"
                            } else {
                                "Blocks online OSM tile fetching and uses cached regions only"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = offlineMapOnly,
                        onCheckedChange = { offlineMapOnly = it },
                        modifier = Modifier.testTag("settings_offline_map_only_switch")
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                val cacheMb = offlineCacheBytes / (1024.0 * 1024.0)
                Text(
                    text = if (effectiveIsCs) {
                        "Cache OSM: ${String.format(Locale.US, "%.1f", cacheMb)} MB • Stažených oblastí: ${offlineRegions.size}"
                    } else {
                        "OSM Cache: ${String.format(Locale.US, "%.1f", cacheMb)} MB • Regions: ${offlineRegions.size}"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                    color = TextSecondaryDark
                )
                offlineRegions.forEach { reg ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${reg.name} (${reg.tileCount} d.)",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onDeleteOfflineRegion(reg.id) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete region", tint = TextSecondaryDark, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                if (offlineCacheBytes > 0L || offlineRegions.isNotEmpty()) {
                    OutlinedButton(onClick = onClearOfflineCache, modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()) {
                        Text(if (effectiveIsCs) "Vymazat cache map" else "Clear Map Cache", fontSize = 11.sp, color = RoseCritical)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = DarkSlate700)
                Spacer(modifier = Modifier.height(12.dp))

                // F15 & F18: Backup, Local DB Encryption & Biometrics
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Lock, contentDescription = null, tint = EmeraldSignal, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (effectiveIsCs) "Záloha ZIP (F15) & Šifrování/Biometrie (F18)" else "ZIP Backup (F15) & Encryption/Biometrics (F18)",
                        style = MaterialTheme.typography.titleSmall,
                        color = EmeraldSignal,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showBackupPasswordDialog = true },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("settings_backup_zip_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(imageVector = Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(15.dp), tint = CyanTertiary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (effectiveIsCs) "Záloha ZIP" else "Backup ZIP", fontSize = 11.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onRestoreBackupZip,
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("settings_restore_zip_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(15.dp), tint = AmberWarning)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (effectiveIsCs) "Obnovit ZIP" else "Restore ZIP", fontSize = 11.sp, maxLines = 1)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (effectiveIsCs) "Šifrovat lokální databázi (SQLCipher)" else "Encrypt Local Database (SQLCipher)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (effectiveIsCs) {
                                "AES-256 klíč chráněný v Android Keystore (pro změnu vyžaduje restart aplikace)"
                            } else {
                                "AES-256 key wrapped in Android Keystore (requires app restart to apply)"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = localEncryptionEnabled,
                        onCheckedChange = { localEncryptionEnabled = it },
                        modifier = Modifier.testTag("settings_db_encryption_switch")
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(imageVector = Icons.Default.Fingerprint, contentDescription = null, tint = EmeraldSignal, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = if (effectiveIsCs) "Zamknout aplikaci biometrií / PINem" else "Biometric / Device PIN Lock",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (!biometricAvailable) {
                                    if (effectiveIsCs) "Biometrie/PIN není v systému nastavena" else "No system biometrics/PIN configured"
                                } else if (effectiveIsCs) {
                                    "Ověří otisk prstu, obličej nebo PIN při spuštění aplikace"
                                } else {
                                    "Requires fingerprint, face, or device PIN on startup"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = biometricLockEnabled,
                        enabled = biometricAvailable || biometricLockEnabled,
                        onCheckedChange = { biometricLockEnabled = it },
                        modifier = Modifier.testTag("settings_biometric_lock_switch")
                    )
                }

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
                                color = CyanTertiary,
                                fontFamily = FontFamily.Monospace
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
                            interval = round(v).toInt().coerceIn(1, 60)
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
                            distThreshold = (round(v / 5f) * 5f).coerceIn(5f, 200f)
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
                            keepScreenOn = keepScreenOn,
                            environmentProfile = environmentProfile,
                            disabledSecurityChecks = disabledSecurityChecks,
                            alertHysteresisSeconds = alertHysteresisSeconds,
                            alertSoundMode = alertSoundMode,
                            voiceAlertsEnabled = voiceAlertsEnabled,
                            externalGnssEnabled = externalGnssEnabled,
                            externalGnssDeviceAddress = externalGnssDeviceAddress,
                            externalGnssDeviceName = externalGnssDeviceName,
                            offlineMapOnly = offlineMapOnly,
                            rawGnssRinexEnabled = rawGnssRinexEnabled,
                            localEncryptionEnabled = localEncryptionEnabled,
                            biometricLockEnabled = biometricLockEnabled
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

    if (showClearLearnedConfirm) {
        AlertDialog(
            onDismissRequest = { showClearLearnedConfirm = false },
            title = { Text(if (effectiveIsCs) "Vymazat naučenou mapu buněk?" else "Clear Learned Cell Map?") },
            text = {
                Text(
                    if (effectiveIsCs) {
                        "Odstraní všechna lokálně naučená pozorování buněk (F1). Databáze BTS operátorů zůstane nedotčena."
                    } else {
                        "Removes all locally learned cell observations (F1). The operator BTS database remains untouched."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearLearnedConfirm = false
                        onClearLearnedCells()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseCritical)
                ) {
                    Text(if (effectiveIsCs) "Vymazat" else "Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearLearnedConfirm = false }) {
                    Text(if (effectiveIsCs) "Zrušit" else "Cancel")
                }
            }
        )
    }

    if (showBackupPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showBackupPasswordDialog = false },
            title = { Text(if (effectiveIsCs) "Heslo pro zálohu ZIP (volitelné)" else "Backup ZIP Password (Optional)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (effectiveIsCs) {
                            "Zadejte heslo pro šifrování AES-256-GCM, nebo ponechte prázdné pro nezašifrovaný ZIP."
                        } else {
                            "Enter a password for AES-256-GCM encryption, or leave empty for an unencrypted ZIP."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = backupPasswordText,
                        onValueChange = { backupPasswordText = it },
                        label = { Text(if (effectiveIsCs) "Heslo (volitelné)" else "Password (optional)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val pwd = backupPasswordText.takeIf { it.isNotBlank() }
                        backupPasswordText = ""
                        showBackupPasswordDialog = false
                        onExportBackupZip(pwd)
                    }
                ) {
                    Text(if (effectiveIsCs) "Vybrat soubor ZIP" else "Choose ZIP File")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    backupPasswordText = ""
                    showBackupPasswordDialog = false
                }) {
                    Text(if (effectiveIsCs) "Zrušit" else "Cancel")
                }
            }
        )
    }
}
