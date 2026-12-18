package com.example.ui.tabs

import android.content.Context
import android.os.PowerManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import com.example.bts.BtsGeoUtils
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.*
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun OverviewTab(
    gnss: GnssState,
    cellular: CellularState,
    env: EnvironmentState,
    isLogging: Boolean,
    isPaused: Boolean,
    isStationaryHold: Boolean = false,
    loggedPoints: Int,
    sessionStartTimeMs: Long? = null,
    sessionDistanceMeters: Double = 0.0,
    handoverCount: Int = 0,
    handoverCountSim1: Int = 0,
    handoverCountSim2: Int = 0,
    fieldsSelection: LoggedFieldsSelection,
    lang: String,
    onStartLogging: () -> Unit,
    onPauseLogging: () -> Unit,
    onResumeLogging: () -> Unit,
    onStopLogging: () -> Unit,
    onAddWaypoint: (String) -> Unit = {},
    onOpenBatterySettings: () -> Unit = {},
    onUpdateFieldsSelection: (LoggedFieldsSelection) -> Unit,
    onOpenBtsDatabase: () -> Unit = {},
    drivingMode: Boolean = false,
    securityScore: Int? = null,
    securityStatus: ThreatSeverity = ThreatSeverity.OK,
    onToggleDrivingMode: ((Boolean) -> Unit)? = null
) {
    val isCs = lang != "EN"
    val context = LocalContext.current
    var showFieldsDialog by remember { mutableStateOf(false) }
    var showWaypointDialog by remember { mutableStateOf(false) }
    var waypointNoteInput by remember { mutableStateOf("") }

    // Live session chronometer
    var elapsedSec by remember { mutableStateOf(0L) }
    LaunchedEffect(isLogging, sessionStartTimeMs) {
        if (isLogging && sessionStartTimeMs != null) {
            while (true) {
                elapsedSec = ((System.currentTimeMillis() - sessionStartTimeMs) / 1000L).coerceAtLeast(0L)
                delay(1000L)
            }
        } else {
            elapsedSec = 0L
        }
    }

    val isBatteryOptIgnored = remember {
        try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(context.packageName) ?: true
        } catch (_: Exception) {
            true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // Logging Control Banner (Start, Pause, Resume, Stop, Waypoint + Chronometer)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = when {
                    isLogging && !isPaused -> EmeraldSignal.copy(alpha = 0.15f)
                    isLogging && isPaused -> AmberWarning.copy(alpha = 0.15f)
                    else -> DarkSlate800
                }
            ),
            border = when {
                isLogging && !isPaused -> CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(EmeraldSignal))
                isLogging && isPaused -> CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(AmberWarning))
                else -> null
            }
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .background(
                                        when {
                                            isLogging && !isPaused -> EmeraldSignal
                                            isLogging && isPaused -> AmberWarning
                                            else -> RoseCritical
                                        },
                                        RoundedCornerShape(5.dp)
                                    )
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = when {
                                    isLogging && !isPaused -> if (isCs) "ZÁZNAM AKTIVNÍ" else "LOGGING ACTIVE"
                                    isLogging && isPaused -> if (isCs) "ZÁZNAM POZASTAVEN" else "LOGGING PAUSED"
                                    else -> if (isCs) "ZÁZNAM NEAKTIVNÍ" else "LOGGING INACTIVE"
                                },
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    isLogging && !isPaused -> EmeraldSignal
                                    isLogging && isPaused -> AmberWarning
                                    else -> TextSecondaryDark
                                },
                                fontSize = 14.sp
                            )
                            if (isLogging && !isPaused && isStationaryHold) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = CyanTertiary.copy(alpha = 0.20f),
                                    modifier = Modifier.testTag("stationary_hold_badge")
                                ) {
                                    Text(
                                        text = if (isCs) "IMU KLID • Hold" else "IMU STILL • Hold",
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CyanTertiary
                                    )
                                }
                            }
                        }
                        if (isLogging) {
                            Spacer(modifier = Modifier.height(6.dp))
                            val hrs = elapsedSec / 3600
                            val mins = (elapsedSec % 3600) / 60
                            val secs = elapsedSec % 60
                            val timerStr = String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
                            val distStr = String.format(Locale.US, "%.2f km", sessionDistanceMeters / 1000.0)
                            Text(
                                text = if (isCs) {
                                    "$timerStr  •  Vzorků: $loggedPoints  •  $distStr\nHO SIM1: $handoverCountSim1  |  SIM2: $handoverCountSim2  (Celkem: $handoverCount)"
                                } else {
                                    "$timerStr  •  Samples: $loggedPoints  •  $distStr\nHO SIM1: $handoverCountSim1  |  SIM2: $handoverCountSim2  (Total: $handoverCount)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = TextPrimaryDark
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onToggleDrivingMode != null) {
                            FilterChip(
                                selected = drivingMode,
                                onClick = { onToggleDrivingMode(!drivingMode) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.DirectionsCar,
                                        contentDescription = if (isCs) "Režim Jízda" else "Driving Mode",
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (isCs) "Jízda" else "Drive",
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag("driving_mode_toggle_chip")
                            )
                        }
                        // Field selector button
                        OutlinedButton(
                            onClick = { showFieldsDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Checklist, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = if (isCs) "Položky" else "Fields", fontSize = 12.sp)
                        }
                    }
                }

                if (!isBatteryOptIgnored) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        onClick = onOpenBatterySettings,
                        modifier = Modifier.fillMaxWidth().testTag("battery_opt_button"),
                        shape = RoundedCornerShape(10.dp),
                        color = AmberWarning.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(imageVector = Icons.Default.BatteryAlert, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isCs) {
                                    "Optimalizace baterie může ukončit logování na pozadí • Klepněte pro povolení"
                                } else {
                                    "Battery optimization may kill background logging • Tap to allow unrestricted"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = AmberWarning,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Control Action Buttons
                if (!isLogging) {
                    Button(
                        onClick = onStartLogging,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = if (drivingMode) 56.dp else 40.dp)
                            .testTag("start_logging_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp), tint = DarkSlate900)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isCs) "ZAHÁJIT ZÁZNAM MĚŘENÍ" else "START FIELD LOGGING",
                            fontWeight = FontWeight.Bold,
                            color = DarkSlate900
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Pause / Resume
                        Button(
                            onClick = if (isPaused) onResumeLogging else onPauseLogging,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = if (drivingMode) 56.dp else 40.dp)
                                .testTag("pause_resume_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isPaused) EmeraldSignal else AmberWarning
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isPaused) (if (isCs) "Pokračovat" else "Resume") else (if (isCs) "Pozastavit" else "Pause"),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        // Waypoint Marker
                        FilledTonalButton(
                            onClick = {
                                waypointNoteInput = ""
                                showWaypointDialog = true
                            },
                            modifier = Modifier
                                .heightIn(min = if (drivingMode) 56.dp else 40.dp)
                                .testTag("add_waypoint_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(imageVector = Icons.Default.AddLocationAlt, contentDescription = if (isCs) "Přidat značku" else "Add Waypoint", tint = CyanTertiary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = if (isCs) "Značka" else "Mark", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        // Stop
                        Button(
                            onClick = onStopLogging,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = if (drivingMode) 56.dp else 40.dp)
                                .testTag("stop_logging_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = RoseCritical),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = if (isCs) "Zastavit" else "Stop", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (drivingMode) {
            DrivingModeHud(
                gnss = gnss,
                cellular = cellular,
                isLogging = isLogging,
                securityScore = securityScore,
                securityStatus = securityStatus,
                isCs = isCs,
                onAddWaypoint = onAddWaypoint,
                onOpenCustomWaypoint = {
                    waypointNoteInput = ""
                    showWaypointDialog = true
                }
            )
        } else {

        // GNSS POLOHA & RYCHLOST
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSlate800)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isCs) "GNSS POLOHA & RYCHLOST" else "GNSS POSITION & SPEED",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = CyanTertiary
                    )
                    val has3dFix = gnss.hasFix && gnss.satellitesUsedInFix >= 4
                    Text(
                        text = when {
                            has3dFix -> if (isCs) "3D GNSS Fix Aktivní" else "3D GNSS Fix Active"
                            gnss.hasFix -> if (isCs) "Omezený GNSS Fix" else "Limited GNSS Fix"
                            else -> if (isCs) "Bez GNSS Fixu (Vyhledávání...)" else "No GNSS Fix (Searching...)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = if (has3dFix) EmeraldSignal else AmberWarning
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = if (isCs) "ZEMĚPISNÁ ŠÍŘKA" else "LATITUDE", style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = TextSecondaryDark)
                        Text(
                            text = if (gnss.hasFix || gnss.latitude != 0.0) String.format(Locale.US, "%.6f°", gnss.latitude) else "—",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = TextPrimaryDark
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = if (isCs) "ZEMĚPISNÁ DÉLKA" else "LONGITUDE", style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = TextSecondaryDark)
                        Text(
                            text = if (gnss.hasFix || gnss.longitude != 0.0) String.format(Locale.US, "%.6f°", gnss.longitude) else "—",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = TextPrimaryDark
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = if (isCs) "RYCHLOST" else "SPEED", style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextSecondaryDark)
                        Text(
                            text = if (gnss.hasFix) "${String.format(Locale.US, "%.1f", gnss.speedKmh)} km/h" else "—",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = if (gnss.hasFix) CyanTertiary else TextSecondaryDark
                        )
                        val spdAccStr = if (gnss.hasFix) {
                            gnss.speedAccuracyKmh?.let { "±${String.format(Locale.US, "%.1f", it)} km/h" } ?: "—"
                        } else {
                            if (isCs) "Bez fixu" else "No fix"
                        }
                        Text(text = spdAccStr, style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextSecondaryDark)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = if (isCs) "HORIZ. PŘESNOST" else "HORIZ. ACCURACY", style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextSecondaryDark)
                        Text(
                            text = if (gnss.hasFix) "±${String.format(Locale.US, "%.1f", gnss.horizontalAccuracyM)} m" else "—",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = if (gnss.hasFix) EmeraldSignal else TextSecondaryDark
                        )
                        Text(text = "68% interval", style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextSecondaryDark)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = if (isCs) "VÝŠKA (MSL)" else "ALTITUDE (MSL)", style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextSecondaryDark)
                        Text(
                            text = if (gnss.hasFix) gnss.altitudeMsl?.let { "${String.format(Locale.US, "%.1f", it)} m" } ?: "—" else "—",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = TextPrimaryDark
                        )
                        Text(
                            text = if (gnss.hasFix && gnss.verticalAccuracyM > 0f) "±${String.format(Locale.US, "%.1f", gnss.verticalAccuracyM)} m" else "—",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                            color = TextSecondaryDark
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = if (isCs) "AZIMUT (SMĚR)" else "AZIMUTH", style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextSecondaryDark)
                        Text(
                            text = if (gnss.hasFix) "${String.format(Locale.US, "%.0f", gnss.bearingDeg)}°" else "—",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = if (gnss.hasFix) AmberWarning else TextSecondaryDark
                        )
                        Text(text = "T (BEARING)", style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextSecondaryDark)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // DOP PŘESNOST (DILUTION OF PRECISION)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSlate800)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = if (isCs) "DOP PŘESNOST (DILUTION OF PRECISION)" else "DILUTION OF PRECISION (DOP)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CyanTertiary
                )
                Text(
                    text = if (isCs) "Geometrie rozložení satelitů na obloze" else "Satellite constellation geometry distribution",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryDark
                )

                Spacer(modifier = Modifier.height(10.dp))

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
                        Text(text = if (isCs) "HDOP (Horizontální)" else "HDOP (Horizontal)", style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = TextSecondaryDark)
                        Text(
                            text = if (hasValidDop && gnss.hdop > 0f) String.format(Locale.US, "%.2f", gnss.hdop) else "—",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = dopColor(gnss.hdop)
                        )
                        Text(text = if (isCs) "Vliv na polohu X/Y" else "Impact on X/Y", style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextSecondaryDark)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = if (isCs) "VDOP (Vertikální)" else "VDOP (Vertical)", style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = TextSecondaryDark)
                        Text(
                            text = if (hasValidDop && gnss.vdop > 0f) String.format(Locale.US, "%.2f", gnss.vdop) else "—",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = dopColor(gnss.vdop)
                        )
                        Text(text = if (isCs) "Vliv na výšku Z" else "Impact on Altitude Z", style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextSecondaryDark)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = if (isCs) "PDOP (Prostorový 3D)" else "PDOP (Spatial 3D)", style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = TextSecondaryDark)
                        Text(
                            text = if (hasValidDop) String.format(Locale.US, "%.2f", gnss.pdop) else "—",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = dopColor(gnss.pdop)
                        )
                        Text(text = if (isCs) "Celková geometrie" else "Total geometry", style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextSecondaryDark)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // SATELITY & PÁSMA GNSS
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSlate800)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isCs) "SATELITY & PÁSMA GNSS" else "GNSS SATELLITES & BANDS",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = CyanTertiary
                    )
                    Text(
                        text = if (isCs) {
                            val uniq = if (gnss.uniqueSatellitesInView > 0) " (${gnss.uniqueSatellitesUsedInFix}/${gnss.uniqueSatellitesInView} sat.)" else ""
                            "${gnss.satellitesUsedInFix}/${gnss.satellitesInView} sig.$uniq"
                        } else {
                            val uniq = if (gnss.uniqueSatellitesInView > 0) " (${gnss.uniqueSatellitesUsedInFix}/${gnss.uniqueSatellitesInView} sats)" else ""
                            "${gnss.satellitesUsedInFix}/${gnss.satellitesInView} sig.$uniq"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldSignal
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (gnss.l5Count > 0) (if (isCs) "DVOUFREKVENČNÍ PŘÍJEM (L1+L5/E5a)" else "DUAL-BAND FIX (L1+L5/E5a)") else (if (isCs) "JEDNOFREKVENČNÍ PŘÍJEM" else "SINGLE-BAND FIX"),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = if (gnss.l5Count > 0) EmeraldSignal else TextSecondaryDark
                    )
                    Text(
                        text = "L1/E1/B1/G1: ${gnss.l1Count}  •  L5/E5a/B2a: ${gnss.l5Count}",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = TextPrimaryDark
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ConstellationMiniBox("GPS", "L1/L5", gnss.constellationCountMap["GPS"], modifier = Modifier.weight(1f))
                    ConstellationMiniBox("GLONASS", "G1/G2", gnss.constellationCountMap["GLONASS"], modifier = Modifier.weight(1f))
                    ConstellationMiniBox("BeiDou", "B1/B2a", gnss.constellationCountMap["BeiDou"], modifier = Modifier.weight(1f))
                    ConstellationMiniBox("Galileo", "E1/E5a", gnss.constellationCountMap["Galileo"], modifier = Modifier.weight(1f))
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // MOBILNÍ SÍŤ & OPERÁTOR (SIM 1 & SIM 2 with Bargraphs)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSlate800)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = if (isCs) "MOBILNÍ SÍŤ & OPERÁTOR" else "CELLULAR NETWORK & OPERATOR",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CyanTertiary
                )

                Spacer(modifier = Modifier.height(8.dp))

                SimCardRow(sim = cellular.sim1, lang = lang, onOpenBtsDatabase = onOpenBtsDatabase)
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = DarkSlate700)
                Spacer(modifier = Modifier.height(12.dp))
                SimCardRow(sim = cellular.sim2, lang = lang, onOpenBtsDatabase = onOpenBtsDatabase)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // SENZORY & HARDWAROVÁ TELEMETRIE
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSlate800)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = if (isCs) "SENZORY & TELEMETRIE ZAŘÍZENÍ" else "SENSORS & HARDWARE TELEMETRY",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CyanTertiary
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = if (isCs) "Barometr (QNH)" else "Baro (QNH)", style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = TextSecondaryDark)
                        Text(
                            text = env.pressureHpa?.let { "${String.format(Locale.US, "%.1f", it)} hPa" } ?: "—",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = TextPrimaryDark
                        )
                        Text(
                            text = env.seaLevelPressureHpa?.let { "MSL: ${String.format(Locale.US, "%.1f", it)} hPa" }
                                ?: (if (isCs) "Senzor nedostupný" else "Unavailable"),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                            color = TextSecondaryDark
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = if (isCs) "Baterie & Teplota" else "Battery & Thermal", style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = TextSecondaryDark)
                        val bTemp = env.battery.temperatureC
                        val bColor = when {
                            bTemp == null -> TextSecondaryDark
                            bTemp >= 38f -> AmberWarning
                            else -> EmeraldSignal
                        }
                        Text(
                            text = bTemp?.let { "${String.format(Locale.US, "%.1f", it)} °C" } ?: "—",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = bColor
                        )
                        val pctStr = env.battery.levelPct?.let { "$it%" } ?: "—"
                        val voltStr = env.battery.voltageMv?.let { "$it mV" } ?: "—"
                        Text(text = "$pctStr • $voltStr", style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextSecondaryDark)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = if (isCs) "Odezva (Ping)" else "Ping RTT (8.8.8.8)", style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = TextSecondaryDark)
                        val pingText = when {
                            !fieldsSelection.logPing -> if (isCs) "Vypnuto" else "Off"
                            cellular.pingRttMs != null -> "${cellular.pingRttMs} ms"
                            cellular.pingPacketLoss -> if (isCs) "ZTRÁTA" else "LOSS"
                            else -> "—"
                        }
                        Text(
                            text = pingText,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = when {
                                !fieldsSelection.logPing -> TextSecondaryDark
                                cellular.pingPacketLoss -> RoseCritical
                                cellular.pingRttMs != null -> EmeraldSignal
                                else -> TextSecondaryDark
                            }
                        )
                        Text(text = "Socket probe :53", style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp), color = TextSecondaryDark)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Small VUT Logo at the bottom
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
                    .height(30.dp)
                    .width(100.dp)
            )
        }
        } // end else (!drivingMode)
    }

    // Waypoint creation dialog
    if (showWaypointDialog) {
        val presets = if (isCs) {
            listOf("Ztráta signálu / Stín", "Tunel / Podjezd", "Věž BTS / Vysílač", "Rušení / Anomálie", "Kontrolní bod")
        } else {
            listOf("Signal Drop / Shadow", "Tunnel / Underpass", "BTS Tower", "RF Interference", "Checkpoint")
        }
        AlertDialog(
            onDismissRequest = { showWaypointDialog = false },
            title = { Text(text = if (isCs) "Vložit značku (Waypoint)" else "Insert Field Waypoint", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        text = if (isCs) "Zvolte rychlý štítek nebo napište vlastní poznámku k aktuálním souřadnicím:" else "Select a quick preset or type a custom note for the current point:",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryDark
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    presets.chunked(2).forEach { rowPresets ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowPresets.forEach { preset ->
                                AssistChip(
                                    onClick = { waypointNoteInput = preset },
                                    label = { Text(preset, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = waypointNoteInput,
                        onValueChange = { waypointNoteInput = it },
                        label = { Text(if (isCs) "Poznámka ke značce" else "Waypoint note") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAddWaypoint(waypointNoteInput.ifBlank { if (isCs) "Značka v terénu" else "Field Waypoint" })
                    showWaypointDialog = false
                }) {
                    Text(if (isCs) "Uložit značku" else "Save Mark")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWaypointDialog = false }) {
                    Text(if (isCs) "Zrušit" else "Cancel")
                }
            }
        )
    }

    // Modal bottom sheet / dialog for selective logging fields
    if (showFieldsDialog) {
        AlertDialog(
            onDismissRequest = { showFieldsDialog = false },
            title = { Text(text = if (isCs) "Výběr položek k logování" else "Select Logging Fields", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = if (isCs) "Zvolte parametry a telemetrická data, která se mají ukládat při každém kroku:" else "Select which telemetry data sets will be stored with each recorded point:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    FieldCheckbox(
                        label = if (isCs) "GNSS satelitní data & DOP" else "GNSS satellite data & DOP",
                        checked = fieldsSelection.logGnss,
                        onChecked = { onUpdateFieldsSelection(fieldsSelection.copy(logGnss = it)) }
                    )
                    FieldCheckbox(
                        label = if (isCs) "Mobilní RF parametry (RSRP, SINR, TA)" else "Cellular RF parameters (RSRP, SINR, TA)",
                        checked = fieldsSelection.logCellularRf,
                        onChecked = { onUpdateFieldsSelection(fieldsSelection.copy(logCellularRf = it)) }
                    )
                    FieldCheckbox(
                        label = if (isCs) "Sousední buňky & RF průzkum" else "Neighbor cells & RF survey",
                        checked = fieldsSelection.logNeighbors,
                        onChecked = { onUpdateFieldsSelection(fieldsSelection.copy(logNeighbors = it)) }
                    )
                    FieldCheckbox(
                        label = if (isCs) "Environmentální senzory (Barometr, IMU)" else "Environmental sensors (Barometer, IMU)",
                        checked = fieldsSelection.logSensors,
                        onChecked = { onUpdateFieldsSelection(fieldsSelection.copy(logSensors = it)) }
                    )
                    FieldCheckbox(
                        label = if (isCs) "Teplota a stav baterie zařízení" else "Device battery thermal & voltage",
                        checked = fieldsSelection.logBattery,
                        onChecked = { onUpdateFieldsSelection(fieldsSelection.copy(logBattery = it)) }
                    )
                    FieldCheckbox(
                        label = if (isCs) "Surový tok NMEA vět (\$GNGGA)" else "Raw NMEA sentence stream (\$GNGGA)",
                        checked = fieldsSelection.logNmea,
                        onChecked = { onUpdateFieldsSelection(fieldsSelection.copy(logNmea = it)) }
                    )
                    FieldCheckbox(
                        label = if (isCs) "Síťová latence (Socket Ping 8.8.8.8)" else "Network latency (Socket Ping 8.8.8.8)",
                        checked = fieldsSelection.logPing,
                        onChecked = { onUpdateFieldsSelection(fieldsSelection.copy(logPing = it)) }
                    )
                    FieldCheckbox(
                        label = if (isCs) "Detekce spoofingu & rušení (Riziko, ΔTA, Čas)" else "Spoofing & jamming telemetry (Risk, ΔTA, Time)",
                        checked = fieldsSelection.logSpoofing,
                        onChecked = { onUpdateFieldsSelection(fieldsSelection.copy(logSpoofing = it)) },
                        testTag = "field_checkbox_spoofing"
                    )
                    FieldCheckbox(
                        label = if (isCs) "Surový GNSS & RINEX 3 (.txt/.obs soubor)" else "Raw GNSS & RINEX 3 (.txt/.obs file)",
                        checked = fieldsSelection.logRawGnssFile,
                        onChecked = { onUpdateFieldsSelection(fieldsSelection.copy(logRawGnssFile = it)) },
                        testTag = "field_checkbox_raw_gnss"
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showFieldsDialog = false }) {
                    Text(if (isCs) "Hotovo" else "Done")
                }
            }
        )
    }
}

@Composable
private fun ConstellationMiniBox(name: String, bandCaption: String, counts: Pair<Int, Int>?, modifier: Modifier = Modifier) {
    val used = counts?.first ?: 0
    val total = counts?.second ?: 0
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSlate700.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = name, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = TextSecondaryDark)
            Text(
                text = "$used/$total",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = if (used > 0) EmeraldSignal else Color.Gray
            )
            Text(text = bandCaption, style = MaterialTheme.typography.bodySmall.copy(fontSize = 8.sp), color = TextSecondaryDark)
        }
    }
}

@Composable
private fun SimCardRow(sim: SimCellInfo, lang: String = "CS", onOpenBtsDatabase: () -> Unit = {}) {
    val isCs = lang != "EN"

    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f, fill = false),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .background(if (sim.slotIndex == 0) CyanSecondary else AmberWarning, RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "SIM ${sim.slotIndex + 1}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${sim.operatorAlpha} • ${sim.networkGen}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = if (sim.isDataActive) EmeraldSignal.copy(alpha = 0.15f) else DarkSlate700
            ) {
                Text(
                    text = if (sim.isDataActive) (if (isCs) "DATA AKTIVNÍ" else "DATA ACTIVE") else (if (isCs) "HLAS & SMS" else "VOICE & SMS"),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (sim.isDataActive) EmeraldSignal else TextSecondaryDark,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        val is2gOv = sim.networkGen.contains("2G", ignoreCase = true) || sim.networkGen.contains("GSM", ignoreCase = true)
        val is3gOv = sim.networkGen.contains("3G", ignoreCase = true) || sim.networkGen.contains("UMTS", ignoreCase = true)
        val ovSigValue = when {
            is2gOv -> sim.rssi ?: sim.rsrp
            is3gOv -> sim.rscp ?: sim.rsrp
            else -> sim.rsrp
        }
        val ovSigLabel = when {
            is2gOv -> "RSSI"
            is3gOv -> "RSCP"
            else -> "RSRP"
        }
        val sigDbm = ovSigValue ?: -120
        val normSignal = ((sigDbm - (-125f)) / ((-65f) - (-125f))).coerceIn(0f, 1f)
        val barColor = when {
            ovSigValue == null -> TextSecondaryDark
            sigDbm >= -85 -> EmeraldSignal
            sigDbm >= -100 -> AmberWarning
            else -> RoseCritical
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val bandDesc = buildString {
                append(sim.band)
                if (!sim.nrBand.isNullOrBlank()) {
                    append(" + ")
                    append(sim.nrBand.substringBefore(" "))
                }
                append(" (PCI ${if (sim.pci > 0) sim.pci else "N/A"})")
                if (!sim.nrStateLabel.isNullOrBlank()) {
                    append(" • ${sim.nrStateLabel}")
                }
            }
            Text(
                text = bandDesc,
                style = MaterialTheme.typography.bodySmall,
                color = if (sim.networkGen.contains("5G")) Purple5G else TextSecondaryDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = ovSigValue?.let { "$ovSigLabel $it dBm" } ?: "$ovSigLabel —",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = barColor
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        LinearProgressIndicator(
            progress = { if (ovSigValue != null) normSignal else 0f },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp),
            color = barColor,
            trackColor = DarkSlate700
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "SINR: ${sim.sinr?.let { String.format(Locale.US, "%.0f dB", it) } ?: "N/A"}",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                color = TextSecondaryDark
            )
            Text(
                text = if (isCs) {
                    "Vzdálenost: ${sim.estimatedDistanceM?.let { String.format(Locale.US, "%.0f m (TA %d)", it, sim.timingAdvance ?: 0) } ?: "N/A"}"
                } else {
                    "Distance: ${sim.estimatedDistanceM?.let { String.format(Locale.US, "%.0f m (TA %d)", it, sim.timingAdvance ?: 0) } ?: "N/A"}"
                },
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                color = TextSecondaryDark
            )
        }

        if (!sim.carrierAggregationSummary.isNullOrBlank() || sim.aggregatedCarriers.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            val caLine = if (sim.aggregatedCarriers.isNotEmpty()) {
                "CA: " + sim.aggregatedCarriers.joinToString(" + ")
            } else {
                "CA: ${sim.carrierAggregationSummary}"
            }
            Text(
                text = caLine,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                fontFamily = FontFamily.Monospace,
                color = Purple5G,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        sim.btsMatch?.let { match ->
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = EmeraldSignal.copy(alpha = 0.12f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenBtsDatabase() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CellTower,
                        contentDescription = null,
                        tint = if (match.pciMismatch || match.tacMismatch) AmberWarning else EmeraldSignal,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        val mocnTag = if (match.isMocnShared) " [MOCN]" else ""
                        Text(
                            text = "${match.locationName.ifBlank { "eNB ${match.enodebId}" }}$mocnTag",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimaryDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val distText = match.distanceMeters?.let { dist ->
                            val az = match.azimuthDeg?.let { deg ->
                                " • ${deg.toInt()}° ${BtsGeoUtils.bearingToCardinal(deg, isCs)}"
                            }.orEmpty()
                            if (isCs) "Skutečná BTS: ${BtsGeoUtils.formatDistance(dist)}$az"
                            else "Real BTS: ${BtsGeoUtils.formatDistance(dist)}$az"
                        } ?: if (isCs) {
                            "GPS BTS neznámá • klepněte pro správu DB"
                        } else {
                            "BTS GPS unknown • tap to manage DB"
                        }
                        Text(
                            text = distText,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            fontFamily = FontFamily.Monospace,
                            color = if (match.distanceMeters != null) EmeraldSignal else AmberWarning,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FieldCheckbox(
    label: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (testTag != null) it.testTag(testTag) else it }
            .clickable { onChecked(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onChecked)
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun DrivingModeHud(
    gnss: GnssState,
    cellular: CellularState,
    isLogging: Boolean,
    securityScore: Int?,
    securityStatus: ThreatSeverity,
    isCs: Boolean,
    onAddWaypoint: (String) -> Unit,
    onOpenCustomWaypoint: () -> Unit
) {
    val sim1 = cellular.sim1
    val sim2 = cellular.sim2
    val primarySim = if (sim2.isDataActive && sim2.isServing) sim2 else sim1

    val s1Is2g = sim1.networkGen.contains("2G", ignoreCase = true) || sim1.networkGen.contains("GSM", ignoreCase = true)
    val s1Is3g = sim1.networkGen.contains("3G", ignoreCase = true) || sim1.networkGen.contains("UMTS", ignoreCase = true)
    val s1Val = when { s1Is2g -> sim1.rssi ?: sim1.rsrp; s1Is3g -> sim1.rscp ?: sim1.rsrp; else -> sim1.rsrp }
    val s1Lbl = when { s1Is2g -> "SIM 1 RSSI"; s1Is3g -> "SIM 1 RSCP"; else -> "SIM 1 RSRP" }
    val s2Is2g = sim2.networkGen.contains("2G", ignoreCase = true) || sim2.networkGen.contains("GSM", ignoreCase = true)
    val s2Is3g = sim2.networkGen.contains("3G", ignoreCase = true) || sim2.networkGen.contains("UMTS", ignoreCase = true)
    val s2Val = when { s2Is2g -> sim2.rssi ?: sim2.rsrp; s2Is3g -> sim2.rscp ?: sim2.rsrp; else -> sim2.rsrp }
    val s2Lbl = when { s2Is2g -> "SIM 2 RSSI"; s2Is3g -> "SIM 2 RSCP"; else -> "SIM 2 RSRP" }

    fun rsrpColorAndLabel(valDbm: Int?, is2g: Boolean = false): Pair<Color, String> = when {
        valDbm == null -> TextSecondaryDark to (if (isCs) "Bez signálu" else "No Signal")
        is2g && valDbm >= -70 -> EmeraldSignal to (if (isCs) "Silný signál" else "Strong")
        is2g && valDbm >= -85 -> AmberWarning to (if (isCs) "Střední" else "Fair")
        is2g -> RoseCritical to (if (isCs) "Slabý" else "Weak")
        valDbm >= -85 -> EmeraldSignal to (if (isCs) "Silný signál" else "Strong")
        valDbm >= -100 -> AmberWarning to (if (isCs) "Střední" else "Fair")
        else -> RoseCritical to (if (isCs) "Slabý" else "Weak")
    }

    val (s1Color, s1Status) = rsrpColorAndLabel(s1Val, s1Is2g)
    val (s2Color, s2Status) = rsrpColorAndLabel(s2Val, s2Is2g)

    val techColor = when {
        primarySim.networkGen.contains("5G") -> Purple5G
        primarySim.networkGen.contains("4G") -> EmeraldSignal
        primarySim.networkGen.contains("2G") -> RoseCritical
        primarySim.isServing -> AmberWarning
        else -> TextSecondaryDark
    }
    val techValue = primarySim.networkGen.ifBlank { "—" }
    val techStatus = "${primarySim.band} • ${primarySim.operatorAlpha}"

    val satColor = when {
        !gnss.hasFix -> RoseCritical
        gnss.l5Count > 0 -> EmeraldSignal
        gnss.satellitesUsedInFix >= 6 -> CyanTertiary
        else -> AmberWarning
    }
    val satValue = "${gnss.satellitesUsedInFix}/${gnss.satellitesInView}"
    val satStatus = when {
        !gnss.hasFix -> if (isCs) "Hledám fix" else "Searching"
        gnss.l5Count > 0 -> "L1+L5 Dual"
        else -> "Single L1"
    }

    val accColor = when {
        !gnss.hasFix || gnss.horizontalAccuracyM <= 0f -> TextSecondaryDark
        gnss.horizontalAccuracyM <= 3f -> EmeraldSignal
        gnss.horizontalAccuracyM <= 10f -> AmberWarning
        else -> RoseCritical
    }
    val accValue = if (gnss.hasFix && gnss.horizontalAccuracyM > 0f) {
        "±${String.format(Locale.US, "%.1f", gnss.horizontalAccuracyM)}m"
    } else "—"
    val accStatus = when {
        !gnss.hasFix -> if (isCs) "Bez fixu" else "No fix"
        gnss.horizontalAccuracyM <= 3f -> if (isCs) "Vysoká (CEP68)" else "High (CEP68)"
        gnss.horizontalAccuracyM <= 10f -> if (isCs) "Střední" else "Moderate"
        else -> if (isCs) "Nízká" else "Low"
    }

    val riskColor = when (securityStatus) {
        ThreatSeverity.CRITICAL -> RoseCritical
        ThreatSeverity.WARNING -> AmberWarning
        ThreatSeverity.INFO -> CyanTertiary
        ThreatSeverity.OK -> EmeraldSignal
        ThreatSeverity.NOT_EVALUATED -> TextSecondaryDark
    }
    val riskValue = securityScore?.let { "$it%" } ?: "—"
    val riskStatus = when (securityStatus) {
        ThreatSeverity.CRITICAL -> "CRITICAL"
        ThreatSeverity.WARNING -> "WARNING"
        ThreatSeverity.INFO -> "INFO"
        ThreatSeverity.OK -> "OK"
        ThreatSeverity.NOT_EVALUATED -> if (isCs) "Nehodnoceno" else "N/A"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("driving_mode_hud"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DrivingTile(
                title = s1Lbl,
                value = s1Val?.let { "$it dBm" } ?: "—",
                status = s1Status,
                accent = s1Color,
                modifier = Modifier.weight(1f)
            )
            DrivingTile(
                title = s2Lbl,
                value = s2Val?.let { "$it dBm" } ?: "—",
                status = s2Status,
                accent = s2Color,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DrivingTile(
                title = if (isCs) "SÍŤ / PÁSMO" else "TECH / BAND",
                value = techValue,
                status = techStatus,
                accent = techColor,
                modifier = Modifier.weight(1f)
            )
            DrivingTile(
                title = if (isCs) "SATELITY" else "SATELLITES",
                value = satValue,
                status = satStatus,
                accent = satColor,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DrivingTile(
                title = if (isCs) "PŘESNOST GNSS" else "GNSS ACCURACY",
                value = accValue,
                status = accStatus,
                accent = accColor,
                modifier = Modifier.weight(1f)
            )
            DrivingTile(
                title = "RISK INDEX",
                value = riskValue,
                status = riskStatus,
                accent = riskColor,
                modifier = Modifier.weight(1f)
            )
        }

        // V1: Quick cellular throughput chip on Driving HUD
        val appCtx = LocalContext.current.applicationContext as? com.example.SignalLoggerApp
        val tputState = appCtx?.throughputEngine?.state?.collectAsState()?.value
        val curSettings = appCtx?.settings?.collectAsState()?.value
        var showTputConfirm by remember { mutableStateOf(false) }
        var pendingMaxTest by remember { mutableStateOf(false) }

        if (appCtx != null && tputState != null && curSettings != null) {
            val tgtMbps = curSettings.throughputTargetKbps / 1000.0
            val mbPerHr = com.example.telemetry.ThroughputEngine.estimateMbPerHour(curSettings.throughputTargetKbps)
            val liveMbps = (tputState.dlKbps ?: tputState.ulKbps)?.let { String.format(Locale.US, "%.2f", it / 1000f) } ?: "—"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        if (tputState.isRunning) {
                            appCtx.throughputEngine.stop("user")
                        } else {
                            pendingMaxTest = false
                            showTputConfirm = true
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("throughput_quick_chip"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (tputState.isRunning) RoseCritical else EmeraldSignal
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    val label = if (tputState.isRunning) {
                        "DL $liveMbps Mb/s ■"
                    } else {
                        String.format(Locale.US, "DL %.1f Mb/s ▶", tgtMbps)
                    }
                    Text(label, fontWeight = FontWeight.Bold, color = DarkSlate900, maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        if (tputState.isRunning) {
                            appCtx.throughputEngine.stop("user")
                        } else {
                            pendingMaxTest = true
                            showTputConfirm = true
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("throughput_max_test_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (isCs) "MAX test" else "MAX test", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }

            if (tputState.stoppedReason != null && !tputState.isRunning) {
                Text(
                    text = if (isCs) "Datový test: ${tputState.stoppedReason} • ${tputState.iperfSummary ?: ""}".trim()
                    else "Data test: ${tputState.stoppedReason} • ${tputState.iperfSummary ?: ""}".trim(),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryDark
                )
            }

            if (showTputConfirm) {
                val roamingWarn = tputState.isRoaming && curSettings.throughputConfirmRoaming
                AlertDialog(
                    onDismissRequest = { showTputConfirm = false },
                    title = { Text(if (isCs) "Spustit datový test přes mobilní síť?" else "Start cellular data test?") },
                    text = {
                        Text(
                            if (pendingMaxTest) {
                                if (isCs) {
                                    "Rychlý MAX test změří 10× RTT a 4 paralelní streamy (cca 20–100 MB).${if (roamingWarn) "\n\nPOZOR: Telefon je v ROAMINGU!" else ""}"
                                } else {
                                    "Fast MAX test runs 10× RTT and 4 parallel streams (~20–100 MB).${if (roamingWarn) "\n\nWARNING: Device is ROAMING!" else ""}"
                                }
                            } else {
                                if (isCs) {
                                    String.format(
                                        Locale.US,
                                        "Cíl: %.1f Mbit/s → odhad spotřeby ≈ %.0f MB/h (1 Mbit/s ≈ 450 MB/h). Limit: %d MB.\n\nTest běží výhradně přes mobilní data (bez Wi-Fi).%s",
                                        tgtMbps, mbPerHr, curSettings.throughputDataLimitMb,
                                        if (roamingWarn) "\n\nPOZOR: Telefon je v ROAMINGU!" else ""
                                    )
                                } else {
                                    String.format(
                                        Locale.US,
                                        "Target: %.1f Mbit/s → est. ≈ %.0f MB/h (1 Mbit/s ≈ 450 MB/h). Cap: %d MB.\n\nStrictly cellular-bound (no Wi-Fi fallback).%s",
                                        tgtMbps, mbPerHr, curSettings.throughputDataLimitMb,
                                        if (roamingWarn) "\n\nWARNING: Device is ROAMING!" else ""
                                    )
                                }
                            }
                        )
                    },
                    confirmButton = {
                        Button(onClick = {
                            showTputConfirm = false
                            if (pendingMaxTest) {
                                appCtx.throughputEngine.runMaxSpeedtest(
                                    primaryUrl = curSettings.throughputServerUrl,
                                    backupUrl = curSettings.throughputBackupUrl,
                                    dataLimitMb = curSettings.throughputDataLimitMb
                                )
                            } else {
                                appCtx.throughputEngine.startCbr(
                                    mode = "CBR_DL",
                                    targetKbps = curSettings.throughputTargetKbps,
                                    primaryUrl = curSettings.throughputServerUrl,
                                    backupUrl = curSettings.throughputBackupUrl,
                                    dataLimitMb = curSettings.throughputDataLimitMb
                                )
                            }
                        }) { Text(if (isCs) "Spustit" else "Start") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showTputConfirm = false }) { Text(if (isCs) "Zrušit" else "Cancel") }
                    }
                )
            }
        }

        if (isLogging) {
            Spacer(modifier = Modifier.height(4.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSlate800)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Button(
                        onClick = onOpenCustomWaypoint,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("driving_quick_waypoint_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddLocationAlt,
                            contentDescription = null,
                            tint = DarkSlate900,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isCs) "+ ZNAČKA (WAYPOINT)" else "+ WAYPOINT MARK",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = DarkSlate900
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    val presets = if (isCs) {
                        listOf("Tunel", "Výpadek", "Handover", "Rušení")
                    } else {
                        listOf("Tunnel", "Drop", "Handover", "Jamming")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.forEach { preset ->
                            FilledTonalButton(
                                onClick = { onAddWaypoint(preset) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = preset,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrivingTile(
    title: String,
    value: String,
    status: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.heightIn(min = 118.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSlate800),
        border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(accent.copy(alpha = 0.65f)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = TextSecondaryDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                fontSize = 28.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = accent.copy(alpha = 0.16f)
            ) {
                Text(
                    text = status,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
