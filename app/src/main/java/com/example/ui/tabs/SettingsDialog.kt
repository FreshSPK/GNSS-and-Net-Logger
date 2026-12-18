package com.example.ui.tabs

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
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
import com.example.security.CryptoVaultManager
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
    onClearOldLearnedCells: () -> Unit = {},
    taCalStats: TaCalibrationStats? = null,
    onClearTaCal: () -> Unit = {},
    verdictStats: List<CheckVerdictStatRow> = emptyList(),
    offlineRegions: List<OfflineRegionMetadata> = emptyList(),
    offlineCacheBytes: Long = 0L,
    onDeleteOfflineRegion: (String) -> Unit = {},
    onClearOfflineCache: () -> Unit = {},
    onImportMbtiles: () -> Unit = {},
    onClearMbtiles: () -> Unit = {},
    pairedBtDevices: List<PairedBluetoothDeviceInfo> = emptyList(),
    hasBtPermission: Boolean = true,
    onRequestBtPermission: () -> Unit = {},
    onExportBackupZip: (String?) -> Unit = {},
    onRestoreBackupZip: () -> Unit = {},
    biometricAvailable: Boolean = true,
    isSqlCipherActive: Boolean = settings.localEncryptionEnabled,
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

    // v1.10 & v1.11 local states
    var environmentProfile by remember { mutableStateOf(settings.environmentProfile) }
    var disabledSecurityChecks by remember { mutableStateOf(settings.disabledSecurityChecks) }
    var alertHysteresisSeconds by remember { mutableStateOf(settings.alertHysteresisSeconds) }
    var alertSoundMode by remember { mutableStateOf(settings.alertSoundMode) }
    var voiceAlertsEnabled by remember { mutableStateOf(settings.voiceAlertsEnabled) }
    var externalGnssEnabled by remember { mutableStateOf(settings.externalGnssEnabled) }
    var externalGnssDeviceAddress by remember { mutableStateOf(settings.externalGnssDeviceAddress) }
    var externalGnssDeviceName by remember { mutableStateOf(settings.externalGnssDeviceName) }
    var offlineMapOnly by remember { mutableStateOf(settings.offlineMapOnly) }
    var offlineTileCacheMaxMb by remember { mutableStateOf(settings.offlineTileCacheMaxMb) }
    var rawGnssRinexEnabled by remember { mutableStateOf(settings.rawGnssRinexEnabled) }
    var localEncryptionEnabled by remember { mutableStateOf(settings.localEncryptionEnabled) }
    var biometricLockEnabled by remember { mutableStateOf(settings.biometricLockEnabled) }
    var lockTimeoutSeconds by remember { mutableStateOf(settings.lockTimeoutSeconds) }
    var hideInRecents by remember { mutableStateOf(settings.hideInRecents) }
    var pingEnabled by remember { mutableStateOf(settings.pingEnabled) }
    var pingHost by remember { mutableStateOf(settings.pingHost) }
    var customPingHostMode by remember {
        mutableStateOf(settings.pingHost !in setOf("8.8.8.8", "1.1.1.1"))
    }
    var sntpEnabled by remember { mutableStateOf(settings.sntpEnabled) }
    var no3gPlmnText by remember { mutableStateOf(settings.no3gPlmnPrefixes.joinToString(", ")) }
    var gnssFullTrackingMode by remember { mutableStateOf(settings.gnssFullTrackingMode) }
    var almanacCheckEnabled by remember { mutableStateOf(settings.almanacCheckEnabled) }
    var btsCoverageMode by remember { mutableStateOf(settings.btsCoverageMode) }
    var taLearningEnabled by remember { mutableStateOf(settings.taLearningEnabled) }
    var audioCellChangeBeep by remember { mutableStateOf(settings.audioCellChangeBeep) }
    var tputServerUrl by remember { mutableStateOf(settings.throughputServerUrl) }
    var tputBackupUrl by remember { mutableStateOf(settings.throughputBackupUrl) }
    var tputTargetKbpsText by remember { mutableStateOf(settings.throughputTargetKbps.toString()) }
    var tputLimitMbText by remember { mutableStateOf(settings.throughputDataLimitMb.toString()) }
    var tputConfirmRoaming by remember { mutableStateOf(settings.throughputConfirmRoaming) }
    var iperfHost by remember { mutableStateOf(settings.iperfServerHost) }
    var iperfPortText by remember { mutableStateOf(settings.iperfServerPort.toString()) }
    var iperfUseUdp by remember { mutableStateOf(settings.iperfUseUdp) }

    var showSecurityChecksList by remember { mutableStateOf(false) }
    var showClearLearnedConfirm by remember { mutableStateOf(false) }
    var showClearOldLearnedConfirm by remember { mutableStateOf(false) }
    var showBackupPasswordDialog by remember { mutableStateOf(false) }
    var backupPasswordText by remember { mutableStateOf("") }
    var showNetworkTargetsDetails by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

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
                            val dbCheckIds = remember {
                                SecurityCheckCatalog.ALL.map { it.id }.filter {
                                    it.endsWith("_ta_vs_bts") || it.endsWith("_power_vs_ta") ||
                                        it.endsWith("_imsi_catcher") || it.endsWith("_unknown_cell")
                                }.toSet()
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { disabledSecurityChecks = disabledSecurityChecks + dbCheckIds },
                                    modifier = Modifier.weight(1f).testTag("settings_disable_db_checks_btn"),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(if (effectiveIsCs) "Vypnout DB kontroly" else "Disable DB checks", fontSize = 10.sp)
                                }
                                OutlinedButton(
                                    onClick = { disabledSecurityChecks = disabledSecurityChecks - dbCheckIds },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(if (effectiveIsCs) "Zapnout DB kontroly" else "Enable DB checks", fontSize = 10.sp)
                                }
                            }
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

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = no3gPlmnText,
                    onValueChange = { no3gPlmnText = it },
                    label = { Text(if (effectiveIsCs) "PLMN prefixy bez 3G (např. 230)" else "No-3G PLMN prefixes (e.g. 230)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("settings_no3g_plmn_input"),
                    supportingText = {
                        Text(
                            text = if (effectiveIsCs) "3G buňka v těchto sítích přidá +2 b. do IMSI skóre" else "3G serving cell in these networks adds +2 IMSI score pts",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                )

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

                // A16: Network Communication, Ping, SNTP & Online BTS Lookups
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Public, contentDescription = null, tint = CyanTertiary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (effectiveIsCs) "Síťová komunikace (Ping, SNTP, Online dotazy)" else "Network Communication (Ping, SNTP, Online Lookups)",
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
                            text = if (effectiveIsCs) "Periodický síťový Ping (TCP :53)" else "Periodic Network Ping (TCP :53)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (effectiveIsCs) {
                                "Bez pingu se kontrola ztráty paketů při silném RF (pingLossWithStrongRf) nevyhodnocuje"
                            } else {
                                "When disabled, pingLossWithStrongRf stays NOT_EVALUATED"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = pingEnabled,
                        onCheckedChange = { pingEnabled = it },
                        modifier = Modifier.testTag("settings_ping_enabled_switch")
                    )
                }
                if (pingEnabled) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = !customPingHostMode && pingHost == "8.8.8.8",
                            onClick = { customPingHostMode = false; pingHost = "8.8.8.8" },
                            label = { Text("8.8.8.8", fontSize = 10.5.sp) }
                        )
                        FilterChip(
                            selected = !customPingHostMode && pingHost == "1.1.1.1",
                            onClick = { customPingHostMode = false; pingHost = "1.1.1.1" },
                            label = { Text("1.1.1.1", fontSize = 10.5.sp) }
                        )
                        FilterChip(
                            selected = customPingHostMode,
                            onClick = { customPingHostMode = true },
                            label = { Text(if (effectiveIsCs) "Vlastní IP" else "Custom IP", fontSize = 10.5.sp) }
                        )
                    }
                    if (customPingHostMode) {
                        OutlinedTextField(
                            value = pingHost,
                            onValueChange = { pingHost = it.trim() },
                            label = { Text(if (effectiveIsCs) "Cíl pingu (host[:port], výchozí :53)" else "Ping target (host[:port], default :53)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (effectiveIsCs) "SNTP časová referenční kontrola" else "SNTP Network Time Reference",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (effectiveIsCs) {
                                "Porovnává GNSS a systémový čas proti CESNET / Cloudflare / cz.pool.ntp.org (UDP :123)"
                            } else {
                                "Cross-checks GNSS & system time against CESNET / Cloudflare / cz.pool.ntp.org (UDP :123)"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = sntpEnabled,
                        onCheckedChange = { sntpEnabled = it },
                        modifier = Modifier.testTag("settings_sntp_enabled_switch")
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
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
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (effectiveIsCs) {
                                "Odesílá souřadnice nebo ID obslužných buněk externím službám pro dohledání polohy BTS (výchozí: vypnuto)"
                            } else {
                                "Sends coordinates or serving cell IDs to external services to locate BTS masts (default: off)"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = autoGeocodeBts, onCheckedChange = { autoGeocodeBts = it })
                }

                Spacer(modifier = Modifier.height(4.dp))
                TextButton(
                    onClick = { showNetworkTargetsDetails = !showNetworkTargetsDetails },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (effectiveIsCs) {
                            if (showNetworkTargetsDetails) "Skrýt seznam síťových cílů ▲" else "Zobrazit všechny síťové cíle aplikace ▼"
                        } else {
                            if (showNetworkTargetsDetails) "Hide network endpoints ▲" else "View all app network endpoints ▼"
                        },
                        fontSize = 10.5.sp,
                        color = CyanTertiary
                    )
                }
                if (showNetworkTargetsDetails) {
                    Surface(
                        color = DarkSlate900.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            val items = if (effectiveIsCs) {
                                listOf(
                                    "• Mapové dlaždice: tile.openstreetmap.org (vypínatelné přes Pouze offline mapy)",
                                    "• NTP čas (SNTP): tik.cesnet.cz, tak.cesnet.cz, time.cloudflare.com, cz.pool.ntp.org",
                                    "• Ping odezva (TCP host[:port], výchozí :53): ${pingHost.ifBlank { "8.8.8.8" }} (lze vypnout výše)",
                                    "• Geokódování BTS (opt-in): nominatim.openstreetmap.org, overpass-api.de, ags.cuzk.cz (ČÚZK RÚIAN)",
                                    "• BeaconDB BTS lookup (opt-in): api.beacondb.net",
                                    "• GNSS almanach (1× denně, opt-in): celestrak.org, navcen.uscg.gov, gsc-europa.eu",
                                    "• Datový test (pouze mobilní síť, na vyžádání): speed.cloudflare.com, t0–t3.speed.cloudflare.com, volitelný iperf3"
                                )
                            } else {
                                listOf(
                                    "• Map tiles: tile.openstreetmap.org (disabled in Offline-Only mode)",
                                    "• NTP time (SNTP): tik.cesnet.cz, tak.cesnet.cz, time.cloudflare.com, cz.pool.ntp.org",
                                    "• Latency ping (TCP host[:port], default :53): ${pingHost.ifBlank { "8.8.8.8" }} (toggleable above)",
                                    "• BTS geocoding (opt-in): nominatim.openstreetmap.org, overpass-api.de, ags.cuzk.cz (ČÚZK RÚIAN)",
                                    "• BeaconDB cell lookup (opt-in): api.beacondb.net",
                                    "• GNSS almanac (daily, opt-in): celestrak.org, navcen.uscg.gov, gsc-europa.eu",
                                    "• Throughput test (cellular-only, on demand): speed.cloudflare.com, t0–t3.speed.cloudflare.com, optional iperf3"
                                )
                            }
                            items.forEach { line ->
                                Text(text = line, style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = TextSecondaryDark)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = DarkSlate700)
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = if (effectiveIsCs) "Pokročilé v1.12 (GNSS, BTS režim, Datový test)" else "Advanced v1.12 (GNSS, BTS mode, Data test)",
                    style = MaterialTheme.typography.titleSmall,
                    color = CyanTertiary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (effectiveIsCs) "Plné sledování GNSS (Full Tracking, vyšší spotřeba)" else "GNSS Full Tracking (higher battery use)",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ON_LOGGING" to (if (effectiveIsCs) "Při záznamu" else "On log"), "ALWAYS" to (if (effectiveIsCs) "Vždy" else "Always"), "OFF" to (if (effectiveIsCs) "Vypnuto" else "Off")).forEach { (code, lbl) ->
                        FilterChip(
                            selected = gnssFullTrackingMode == code,
                            onClick = { gnssFullTrackingMode = code },
                            label = { Text(lbl, fontSize = 10.sp) }
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (effectiveIsCs) "Kontrola geometrie oblohy (almanach)" else "Sky geometry check (almanac)", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = almanacCheckEnabled, onCheckedChange = { almanacCheckEnabled = it })
                }

                Text(
                    text = if (effectiveIsCs) "Režim databáze BTS" else "BTS database mode",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("AUTO" to "Auto", "ALWAYS_NO_DB" to (if (effectiveIsCs) "Bez DB" else "No DB"), "ALWAYS_WITH_DB" to (if (effectiveIsCs) "S DB" else "With DB")).forEach { (code, lbl) ->
                        FilterChip(
                            selected = btsCoverageMode == code,
                            onClick = { btsCoverageMode = code },
                            label = { Text(lbl, fontSize = 10.sp) }
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (effectiveIsCs) "Učení poloh BTS z Timing Advance" else "Learn BTS positions from TA", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = taLearningEnabled, onCheckedChange = { taLearningEnabled = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (effectiveIsCs) "Krátké pípnutí při změně pásma / 4G→2G" else "Short beep on band change / 4G→2G", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = audioCellChangeBeep, onCheckedChange = { audioCellChangeBeep = it })
                }

                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = tputServerUrl,
                    onValueChange = { tputServerUrl = it.trim() },
                    label = { Text(if (effectiveIsCs) "Datový test URL (Cloudflare default)" else "Throughput server URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = tputBackupUrl,
                    onValueChange = { tputBackupUrl = it.trim() },
                    label = { Text(if (effectiveIsCs) "Záložní URL (volitelné)" else "Backup server URL (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tputTargetKbpsText,
                        onValueChange = { tputTargetKbpsText = it.filter { ch -> ch.isDigit() } },
                        label = { Text(if (effectiveIsCs) "Cíl (kb/s)" else "Target (kbps)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = tputLimitMbText,
                        onValueChange = { tputLimitMbText = it.filter { ch -> ch.isDigit() } },
                        label = { Text(if (effectiveIsCs) "Limit (MB)" else "Cap (MB)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (effectiveIsCs) "Potvrzovat datový test v roamingu" else "Confirm data test while roaming", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = tputConfirmRoaming, onCheckedChange = { tputConfirmRoaming = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = iperfHost,
                        onValueChange = { iperfHost = it.trim() },
                        label = { Text("iperf3 host") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                    OutlinedTextField(
                        value = iperfPortText,
                        onValueChange = { iperfPortText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (effectiveIsCs) "iperf3 režim UDP (jinak TCP)" else "iperf3 UDP mode (else TCP)", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Switch(checked = iperfUseUdp, onCheckedChange = { iperfUseUdp = it })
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
                        OutlinedButton(
                            onClick = { showClearOldLearnedConfirm = true },
                            enabled = obsCnt > 0,
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("clear_old_learned_cells_button")
                        ) {
                            Text(if (effectiveIsCs) "Vymazat buňky starší než 1 rok" else "Delete Cells Older Than 1 Year", fontSize = 11.sp, color = AmberWarning)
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
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (effectiveIsCs) "Ukládat prohlížené dlaždice (limit mezipaměti)" else "Cache Viewed Tiles (Disk Limit)",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(200 to "200 MB", 500 to "500 MB", 1000 to "1000 MB").forEach { (mb, label) ->
                        FilterChip(
                            selected = offlineTileCacheMaxMb == mb,
                            onClick = { offlineTileCacheMaxMb = mb },
                            label = { Text(label, fontSize = 10.5.sp) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                val cacheMb = offlineCacheBytes / (1024.0 * 1024.0)
                Text(
                    text = if (effectiveIsCs) {
                        "Využito mezipaměti OSM: ${String.format(Locale.US, "%.1f", cacheMb)} MB / $offlineTileCacheMaxMb MB"
                    } else {
                        "OSM Cache Used: ${String.format(Locale.US, "%.1f", cacheMb)} MB / $offlineTileCacheMaxMb MB"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                    color = TextSecondaryDark
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onImportMbtiles,
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("import_mbtiles_button")
                ) {
                    Icon(imageVector = Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp), tint = CyanTertiary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (effectiveIsCs) "Importovat offline mapu (.mbtiles/.sqlite)" else "Import Offline Map (.mbtiles/.sqlite)", fontSize = 11.sp)
                }
                if (settings.importedMbtilesName.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (effectiveIsCs) "Aktivní MBTiles: ${settings.importedMbtilesName}" else "Active MBTiles: ${settings.importedMbtilesName}",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                            color = EmeraldSignal,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearMbtiles, modifier = Modifier.minimumInteractiveComponentSize()) {
                            Icon(imageVector = Icons.Default.Delete, contentDescription = "Remove MBTiles", tint = RoseCritical, modifier = Modifier.size(16.dp))
                        }
                    }
                }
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
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = DarkSlate900.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (effectiveIsCs) {
                                "Podmínky OpenStreetMap zakazují hromadné stahování dlaždic ze serverů tile.openstreetmap.org. Prohlížené dlaždice se automaticky ukládají do mezipaměti výše. Pro celé oblasti použijte legální balíček .mbtiles/.sqlite (např. OpenMapTiles, MapTiler nebo vlastní export v QGIS/MOBAC)."
                            } else {
                                "OpenStreetMap tile usage policy prohibits bulk downloading from tile.openstreetmap.org. Viewed tiles are cached automatically up to the limit above. For full offline regions, import a legal .mbtiles/.sqlite package (e.g. OpenMapTiles, MapTiler, or QGIS/MOBAC export)."
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = TextSecondaryDark
                        )
                        TextButton(
                            onClick = { uriHandler.openUri("https://operations.osmfoundation.org/policies/tiles/") },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text(
                                text = if (effectiveIsCs) "Pravidla OSM Tile Usage Policy ↗" else "OSM Tile Usage Policy ↗",
                                fontSize = 10.5.sp,
                                color = CyanTertiary
                            )
                        }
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
                                    "Ověří otisk prstu, obličej nebo PIN při startu i po návratu z pozadí"
                                } else {
                                    "Requires fingerprint, face, or device PIN on startup and resume"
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

                if (biometricLockEnabled) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (effectiveIsCs) "Zamknout po odchodu na pozadí" else "Lock Timeout After Background",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            0 to (if (effectiveIsCs) "Ihned" else "Immediately"),
                            60 to "1 min",
                            300 to "5 min"
                        ).forEach { (sec, label) ->
                            FilterChip(
                                selected = lockTimeoutSeconds == sec,
                                onClick = { lockTimeoutSeconds = sec },
                                label = { Text(label, fontSize = 10.5.sp) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(imageVector = Icons.Default.VisibilityOff, contentDescription = null, tint = CyanTertiary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = if (effectiveIsCs) "Skrýt obsah v přehledu aplikací" else "Hide Content in App Switcher",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (effectiveIsCs) {
                                    "Nastaví FLAG_SECURE proti snímkům obrazovky a náhledu v přehledu úloh"
                                } else {
                                    "Applies FLAG_SECURE to block screenshots and recents preview"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = hideInRecents,
                        onCheckedChange = { hideInRecents = it },
                        modifier = Modifier.testTag("settings_hide_in_recents_switch")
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
                            offlineTileCacheMaxMb = offlineTileCacheMaxMb,
                            rawGnssRinexEnabled = rawGnssRinexEnabled,
                            localEncryptionEnabled = localEncryptionEnabled,
                            biometricLockEnabled = biometricLockEnabled,
                            lockTimeoutSeconds = lockTimeoutSeconds,
                            hideInRecents = hideInRecents,
                            pingEnabled = pingEnabled,
                            pingHost = pingHost.ifBlank { "8.8.8.8" },
                            sntpEnabled = sntpEnabled,
                            no3gPlmnPrefixes = no3gPlmnText.split(",")
                                .map { it.filter { ch -> ch.isDigit() } }
                                .filter { it.isNotEmpty() }
                                .toSet(),
                            gnssFullTrackingMode = gnssFullTrackingMode,
                            almanacCheckEnabled = almanacCheckEnabled,
                            btsCoverageMode = btsCoverageMode,
                            taLearningEnabled = taLearningEnabled,
                            audioCellChangeBeep = audioCellChangeBeep,
                            throughputServerUrl = tputServerUrl.ifBlank { com.example.telemetry.ThroughputEngine.DEFAULT_SERVER },
                            throughputBackupUrl = tputBackupUrl,
                            throughputTargetKbps = tputTargetKbpsText.toIntOrNull()?.coerceIn(64, 50_000) ?: 1000,
                            throughputDataLimitMb = tputLimitMbText.toIntOrNull()?.coerceIn(10, 10_000) ?: 500,
                            throughputConfirmRoaming = tputConfirmRoaming,
                            iperfServerHost = iperfHost,
                            iperfServerPort = iperfPortText.toIntOrNull()?.coerceIn(1, 65535) ?: 5201,
                            iperfUseUdp = iperfUseUdp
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

    if (showClearOldLearnedConfirm) {
        AlertDialog(
            onDismissRequest = { showClearOldLearnedConfirm = false },
            title = { Text(if (effectiveIsCs) "Vymazat stará pozorování buněk?" else "Delete Old Learned Cells?") },
            text = {
                Text(
                    if (effectiveIsCs) {
                        "Odstraní naučené buňky (F1), které nebyly viděny déle než 1 rok (365 dní)."
                    } else {
                        "Removes learned cell observations (F1) last seen more than 1 year (365 days) ago."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearOldLearnedConfirm = false
                        onClearOldLearnedCells()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberWarning, contentColor = DarkSlate900)
                ) {
                    Text(if (effectiveIsCs) "Vymazat staré" else "Delete Old")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearOldLearnedConfirm = false }) {
                    Text(if (effectiveIsCs) "Zrušit" else "Cancel")
                }
            }
        )
    }

    if (showBackupPasswordDialog) {
        val encryptionRequired = localEncryptionEnabled || isSqlCipherActive
        val strength = CryptoVaultManager.evaluatePasswordStrength(backupPasswordText)
        val isPasswordValid = if (encryptionRequired) {
            backupPasswordText.length >= CryptoVaultManager.MIN_BACKUP_PASSWORD_LEN
        } else {
            backupPasswordText.isEmpty() || backupPasswordText.length >= CryptoVaultManager.MIN_BACKUP_PASSWORD_LEN
        }
        val strengthLabel = when (strength) {
            CryptoVaultManager.PasswordStrength.EMPTY -> ""
            CryptoVaultManager.PasswordStrength.TOO_SHORT -> if (effectiveIsCs) "Příliš krátké (min. 8 znaků)" else "Too short (min 8 chars)"
            CryptoVaultManager.PasswordStrength.WEAK -> if (effectiveIsCs) "Slabé" else "Weak"
            CryptoVaultManager.PasswordStrength.MEDIUM -> if (effectiveIsCs) "Střední" else "Medium"
            CryptoVaultManager.PasswordStrength.STRONG -> if (effectiveIsCs) "Silné" else "Strong"
        }
        val strengthColor = when (strength) {
            CryptoVaultManager.PasswordStrength.STRONG -> EmeraldSignal
            CryptoVaultManager.PasswordStrength.MEDIUM -> AmberWarning
            CryptoVaultManager.PasswordStrength.WEAK,
            CryptoVaultManager.PasswordStrength.TOO_SHORT -> RoseCritical
            CryptoVaultManager.PasswordStrength.EMPTY -> TextSecondaryDark
        }

        AlertDialog(
            onDismissRequest = { showBackupPasswordDialog = false },
            title = {
                Text(
                    if (encryptionRequired) {
                        if (effectiveIsCs) "Heslo pro šifrovanou zálohu ZIP (povinné)" else "Encrypted Backup Password (Required)"
                    } else {
                        if (effectiveIsCs) "Heslo pro zálohu ZIP (volitelné)" else "Backup ZIP Password (Optional)"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (encryptionRequired) {
                            if (effectiveIsCs) {
                                "Lokální šifrování databáze je zapnuté. Pro export zálohy na jiné zařízení zadejte heslo (min. ${CryptoVaultManager.MIN_BACKUP_PASSWORD_LEN} znaků) — použije se AES-256-GCM (PBKDF2 600k)."
                            } else {
                                "Local database encryption is enabled. Enter a password (min ${CryptoVaultManager.MIN_BACKUP_PASSWORD_LEN} chars) for AES-256-GCM (PBKDF2 600k) portable backup."
                            }
                        } else {
                            if (effectiveIsCs) {
                                "Zadejte heslo (min. ${CryptoVaultManager.MIN_BACKUP_PASSWORD_LEN} znaků) pro AES-256-GCM (PBKDF2 600k), nebo ponechte prázdné pro nezašifrovaný ZIP."
                            } else {
                                "Enter a password (min ${CryptoVaultManager.MIN_BACKUP_PASSWORD_LEN} chars) for AES-256-GCM encryption, or leave empty for an unencrypted ZIP."
                            }
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = backupPasswordText,
                        onValueChange = { backupPasswordText = it },
                        label = {
                            Text(
                                if (encryptionRequired) {
                                    if (effectiveIsCs) "Heslo (min. 8 znaků)" else "Password (min 8 chars)"
                                } else {
                                    if (effectiveIsCs) "Heslo (volitelné)" else "Password (optional)"
                                }
                            )
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("backup_password_input")
                    )
                    if (strength != CryptoVaultManager.PasswordStrength.EMPTY) {
                        Text(
                            text = (if (effectiveIsCs) "Síla hesla: " else "Password strength: ") + strengthLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = strengthColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = isPasswordValid,
                    onClick = {
                        val pwd = backupPasswordText.takeIf { it.isNotEmpty() }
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
