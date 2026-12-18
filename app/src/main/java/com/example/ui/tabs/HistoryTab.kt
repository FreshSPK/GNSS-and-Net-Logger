package com.example.ui.tabs

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.R
import com.example.SignalLoggerApp
import com.example.analytics.SessionAnalytics
import com.example.data.db.LogSession
import com.example.data.db.TelemetryDao
import com.example.data.db.TelemetryRecord
import com.example.export.Exporter
import com.example.export.RawGnssLogger
import com.example.model.LoggingSettings
import com.example.model.WaypointType
import com.example.security.SecurityInputSerializer
import com.example.security.SessionReEvaluationSummary
import com.example.ui.components.SessionAnalyticsPanel
import com.example.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun HistoryTab(
    sessions: List<LogSession>,
    lang: String,
    onSelectSessionForReplay: (Long) -> Unit,
    onSelectSessionForCharts: (LogSession) -> Unit = {},
    onSelectPointOnMap: (List<TelemetryRecord>, TelemetryRecord) -> Unit = { _, _ -> },
    onRenameSession: (Long, String) -> Unit,
    onDeleteSession: (LogSession) -> Unit,
    onDeleteRecord: (TelemetryRecord) -> Unit,
    loadRecords: suspend (Long) -> List<TelemetryRecord>,
    currentSettings: LoggingSettings = LoggingSettings(),
    onStartSyncedReplay: (LogSession, List<TelemetryRecord>) -> Unit = { _, _ -> },
    onShowHandoversOnMap: (List<TelemetryRecord>, List<SessionAnalytics.HandoverPoint>) -> Unit = { _, _ -> },
    onExportAllSummariesCsv: () -> Unit = {},
    onImportCsvSession: () -> Unit = {},
    onExportRawFile: (File, String) -> Unit = { _, _ -> }
) {
    val isCs = lang != "EN"
    val context = LocalContext.current
    val app = context.applicationContext as? SignalLoggerApp
    val coroutineScope = rememberCoroutineScope()
    val exportScope = app?.applicationScope ?: coroutineScope
    val telemetryDao = app?.database?.telemetryDao()
    var searchQuery by remember { mutableStateOf("") }

    var inspectedSession by remember { mutableStateOf<LogSession?>(null) }
    var inspectedRecords by remember { mutableStateOf<List<TelemetryRecord>?>(null) }

    var sessionToRename by remember { mutableStateOf<LogSession?>(null) }
    var renameText by remember { mutableStateOf("") }

    var sessionForExportDialog by remember { mutableStateOf<LogSession?>(null) }
    var selectedExportFormat by remember { mutableStateOf("CSV") }

    var sessionPendingConfirmDelete by remember { mutableStateOf<LogSession?>(null) }
    var pendingDeleteSession by remember { mutableStateOf<LogSession?>(null) }
    var recordToDelete by remember { mutableStateOf<TelemetryRecord?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val latestPendingDelete by rememberUpdatedState(pendingDeleteSession)
    val latestOnDeleteSession by rememberUpdatedState(onDeleteSession)

    DisposableEffect(Unit) {
        onDispose {
            latestPendingDelete?.let { latestOnDeleteSession(it) }
        }
    }

    LaunchedEffect(pendingDeleteSession) {
        val target = pendingDeleteSession ?: return@LaunchedEffect
        val timerJob = launch {
            delay(5_000L)
            snackbarHostState.currentSnackbarData?.dismiss()
        }
        val msg = if (isCs) "Relace „${target.title}“ odstraněna" else "Deleted \"${target.title}\""
        val undoLabel = if (isCs) "Vrátit" else "Undo"
        val res = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = undoLabel,
            duration = SnackbarDuration.Indefinite
        )
        timerJob.cancel()
        if (res == SnackbarResult.ActionPerformed) {
            if (pendingDeleteSession?.id == target.id) {
                pendingDeleteSession = null
            }
        } else if (pendingDeleteSession?.id == target.id) {
            pendingDeleteSession = null
            latestOnDeleteSession(target)
        }
    }

    sessionForExportDialog?.let { exportSession ->
        ExportSessionDialog(
            session = exportSession,
            isCs = isCs,
            selectedFormat = selectedExportFormat,
            onSelectFormat = { selectedExportFormat = it },
            onDismiss = { sessionForExportDialog = null },
            onDownload = {
                val fmt = selectedExportFormat
                sessionForExportDialog = null
                exportScope.launch {
                    saveSessionFileToDownloads(context, isCs, exportSession, fmt, telemetryDao, loadRecords)
                }
            },
            onShare = {
                val fmt = selectedExportFormat
                sessionForExportDialog = null
                exportScope.launch {
                    exportSessionFile(context, isCs, exportSession, fmt, telemetryDao, loadRecords)
                }
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (inspectedSession != null && inspectedRecords != null) {
            BackHandler {
                inspectedSession = null
                inspectedRecords = null
            }

            SessionDetailInspector(
                session = inspectedSession!!,
                records = inspectedRecords!!,
                lang = lang,
                currentSettings = currentSettings,
                onBack = {
                    inspectedSession = null
                    inspectedRecords = null
                },
                onExportCsv = {
                    sessionForExportDialog = inspectedSession
                    selectedExportFormat = "CSV"
                },
                onOpenCharts = {
                    val target = inspectedSession!!
                    inspectedSession = null
                    inspectedRecords = null
                    onSelectSessionForCharts(target)
                },
                onDeletePoint = { record ->
                    recordToDelete = record
                },
                onOpenPointOnMap = { record ->
                    val list = inspectedRecords ?: emptyList()
                    inspectedSession = null
                    inspectedRecords = null
                    onSelectPointOnMap(list, record)
                },
                onStartSyncedReplay = {
                    val target = inspectedSession!!
                    val list = inspectedRecords ?: emptyList()
                    inspectedSession = null
                    inspectedRecords = null
                    onStartSyncedReplay(target, list)
                },
                onShowHandoversOnMap = { handovers ->
                    val list = inspectedRecords ?: emptyList()
                    inspectedSession = null
                    inspectedRecords = null
                    onShowHandoversOnMap(list, handovers)
                },
                onExportRawFile = onExportRawFile
            )
        } else {
            val filtered = remember(sessions, searchQuery, pendingDeleteSession) {
                val visible = pendingDeleteSession?.let { pending ->
                    sessions.filter { it.id != pending.id }
                } ?: sessions
                if (searchQuery.isBlank()) visible
                else visible.filter {
                    it.title.contains(searchQuery, ignoreCase = true) ||
                        it.operatorSummary.contains(searchQuery, ignoreCase = true) ||
                        it.primaryTech.contains(searchQuery, ignoreCase = true) ||
                        it.primaryBand.contains(searchQuery, ignoreCase = true)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                Column {
                    Text(
                        text = if (isCs) "HISTORIE MĚŘICÍCH RELACÍ" else "MEASUREMENT SESSIONS HISTORY",
                        style = MaterialTheme.typography.titleMedium,
                        color = CyanTertiary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isCs) "Lokální SQLite databáze • Export CSV / 3D KML / GPX / GeoJSON" else "Local SQLite Room DB • Export CSV / 3D KML / GPX / GeoJSON",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryDark
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth().testTag("history_search_field"),
                    placeholder = { Text(text = if (isCs) "Hledat relaci podle názvu, technologie, pásma..." else "Search sessions by title, network, band...") },
                    leadingIcon = { Icon(imageVector = Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportAllSummariesCsv,
                        enabled = sessions.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("export_summaries_csv_button"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Analytics, contentDescription = null, modifier = Modifier.size(16.dp), tint = CyanTertiary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isCs) "Export souhrnů (CSV)" else "Export Summaries (CSV)",
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = onImportCsvSession,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("import_csv_session_button"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(imageVector = Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp), tint = EmeraldSignal)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isCs) "Import CSV" else "Import CSV",
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isCs) "Zatím žádné zaznamenané relace. Spusťte měření na záložce Měření." else "No sessions recorded yet. Start logging from the Measurement tab.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.id }) { session ->
                            SessionCard(
                                session = session,
                                lang = lang,
                                onOpenInspector = {
                                    coroutineScope.launch {
                                        val list = loadRecords(session.id)
                                        inspectedRecords = list
                                        inspectedSession = session
                                    }
                                },
                                onRename = {
                                    sessionToRename = session
                                    renameText = session.title
                                },
                                onReplay = { onSelectSessionForReplay(session.id) },
                                onCharts = { onSelectSessionForCharts(session) },
                                onDelete = { sessionPendingConfirmDelete = session },
                                onExport = { format ->
                                    sessionForExportDialog = session
                                    selectedExportFormat = format
                                }
                            )
                        }

                        item {
                            Spacer(modifier = Modifier.height(16.dp))
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_vut_logo),
                                    contentDescription = "VUT Logo",
                                    modifier = Modifier.height(28.dp).width(90.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(24.dp))
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp)
        )
    }

    sessionPendingConfirmDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { sessionPendingConfirmDelete = null },
            title = { Text(if (isCs) "Smazat relaci?" else "Delete Session?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = if (isCs) {
                        "Opravdu chcete odstranit relaci „${target.title}“ (${target.pointCount} záznamů)? Po potvrzení ji lze ještě 5 s vrátit."
                    } else {
                        "Delete session \"${target.title}\" (${target.pointCount} records)? You can undo this for 5 seconds."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        sessionPendingConfirmDelete = null
                        pendingDeleteSession?.takeIf { it.id != target.id }?.let { previous ->
                            onDeleteSession(previous)
                        }
                        pendingDeleteSession = target
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseCritical)
                ) {
                    Text(if (isCs) "Smazat" else "Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { sessionPendingConfirmDelete = null }) {
                    Text(if (isCs) "Zrušit" else "Cancel")
                }
            }
        )
    }

    recordToDelete?.let { rec ->
        AlertDialog(
            onDismissRequest = { recordToDelete = null },
            title = { Text(if (isCs) "Smazat bod záznamu?" else "Delete Recorded Point?", fontWeight = FontWeight.Bold) },
            text = {
                val timeStr = remember(rec.timestampMs) {
                    SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date(rec.timestampMs))
                }
                Text(
                    text = if (isCs) {
                        "Odstranit naměřený bod z $timeStr (${String.format(Locale.US, "%.5f, %.5f", rec.latitude, rec.longitude)})?"
                    } else {
                        "Delete recorded point at $timeStr (${String.format(Locale.US, "%.5f, %.5f", rec.latitude, rec.longitude)})?"
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        recordToDelete = null
                        onDeleteRecord(rec)
                        inspectedRecords = inspectedRecords?.filter { it.id != rec.id }
                        inspectedSession = inspectedSession?.let {
                            it.copy(pointCount = (it.pointCount - 1).coerceAtLeast(0))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseCritical)
                ) {
                    Text(if (isCs) "Smazat" else "Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { recordToDelete = null }) {
                    Text(if (isCs) "Zrušit" else "Cancel")
                }
            }
        )
    }

    // Rename Session Dialog
    if (sessionToRename != null) {
        AlertDialog(
            onDismissRequest = { sessionToRename = null },
            title = { Text(if (isCs) "Přejmenovat relaci" else "Rename Session", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text(if (isCs) "Nový název relace" else "New session title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (renameText.isNotBlank()) {
                        onRenameSession(sessionToRename!!.id, renameText.trim())
                    }
                    sessionToRename = null
                }) {
                    Text(if (isCs) "Uložit" else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { sessionToRename = null }) {
                    Text(if (isCs) "Zrušit" else "Cancel")
                }
            }
        )
    }

}

@Composable
private fun ExportSessionDialog(
    session: LogSession,
    isCs: Boolean,
    selectedFormat: String,
    onSelectFormat: (String) -> Unit,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = Icons.Default.SaveAlt, contentDescription = null, tint = CyanTertiary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isCs) "Export & Stažení do zařízení" else "Export & Download to Device",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column {
                Text(
                    text = session.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimaryDark
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (isCs) "Zvolte formát exportu:" else "Select export format:",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryDark
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("CSV", "KML", "GPX", "GEOJSON").forEach { fmt ->
                        val isSel = selectedFormat == fmt
                        OutlinedButton(
                            onClick = { onSelectFormat(fmt) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isSel) CyanTertiary.copy(alpha = 0.2f) else DarkSlate700
                            ),
                            border = if (isSel) ButtonDefaults.outlinedButtonBorder.copy(brush = androidx.compose.ui.graphics.SolidColor(CyanTertiary)) else null,
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (fmt == "GEOJSON") "JSON" else fmt,
                                fontSize = 10.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSel) CyanTertiary else TextSecondaryDark,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onDownload,
                    modifier = Modifier.fillMaxWidth().testTag("download_to_device_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(imageVector = Icons.Default.Download, contentDescription = null, tint = DarkSlate900, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isCs) "Stáhnout do zařízení (Downloads)" else "Save to Device (Downloads)",
                        fontWeight = FontWeight.Bold,
                        color = DarkSlate900
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier.fillMaxWidth().testTag("share_export_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(imageVector = Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isCs) "Sdílet soubor (Share dialog)" else "Share file (System share)",
                        color = TextPrimaryDark
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isCs) "Zavřít" else "Close", color = TextSecondaryDark)
            }
        }
    )
}

@Composable
fun SessionCard(
    session: LogSession,
    lang: String,
    onOpenInspector: () -> Unit,
    onRename: () -> Unit,
    onReplay: () -> Unit,
    onCharts: () -> Unit,
    onDelete: () -> Unit,
    onExport: (String) -> Unit
) {
    val isCs = lang != "EN"
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    val startTimeStr = remember(session.startTimeMs) { dateFormat.format(Date(session.startTimeMs)) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenInspector() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSlate800)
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
                    Text(
                        text = session.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = CyanTertiary
                    )
                    IconButton(onClick = onRename, modifier = Modifier.size(44.dp)) {
                        Icon(imageVector = Icons.Default.Edit, contentDescription = if (isCs) "Přejmenovat" else "Rename", tint = TextSecondaryDark, modifier = Modifier.size(18.dp))
                    }
                }
                Text(
                    text = startTimeStr,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryDark
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                HistoryMetricItem(label = if (isCs) "Vzorků" else "Samples", value = session.pointCount.toString(), modifier = Modifier.weight(1f))
                HistoryMetricItem(label = if (isCs) "Vzdálenost" else "Distance", value = String.format(Locale.US, "%.2f km", session.distanceMeters / 1000.0), modifier = Modifier.weight(1f))
                HistoryMetricItem(label = if (isCs) "Max rychlost" else "Max Speed", value = String.format(Locale.US, "%.0f km/h", session.maxSpeedKmh), modifier = Modifier.weight(1f))
            }

            if (session.primaryTech.isNotBlank() || session.operatorSummary.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                val netLabel = if (isCs) "Síť" else "Network"
                val opPart = session.operatorSummary.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                Text(
                    text = "$netLabel: ${session.primaryTech.ifBlank { "N/A" }}$opPart",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = TextSecondaryDark,
                    maxLines = 2
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onOpenInspector,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(imageVector = Icons.Default.List, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(text = if (isCs) "Body" else "Points", fontSize = 11.sp)
                }

                OutlinedButton(
                    onClick = onReplay,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(imageVector = Icons.Default.Map, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(text = if (isCs) "Mapa" else "Map", fontSize = 11.sp)
                }

                OutlinedButton(
                    onClick = onCharts,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(imageVector = Icons.Default.ShowChart, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(text = if (isCs) "Grafy" else "Charts", fontSize = 11.sp)
                }

                var showMenu by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(
                        onClick = { showMenu = true },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(imageVector = Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(text = "Export", fontSize = 11.sp)
                    }

                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(text = { Text("Export CSV") }, onClick = { showMenu = false; onExport("CSV") })
                        DropdownMenuItem(text = { Text("Export 3D KML") }, onClick = { showMenu = false; onExport("KML") })
                        DropdownMenuItem(text = { Text("Export GPX 1.1") }, onClick = { showMenu = false; onExport("GPX") })
                        DropdownMenuItem(text = { Text("Export GeoJSON") }, onClick = { showMenu = false; onExport("GEOJSON") })
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(imageVector = Icons.Default.Delete, contentDescription = if (isCs) "Smazat" else "Delete", tint = RoseCritical, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
fun SessionDetailInspector(
    session: LogSession,
    records: List<TelemetryRecord>,
    lang: String,
    currentSettings: LoggingSettings = LoggingSettings(),
    onBack: () -> Unit,
    onExportCsv: () -> Unit,
    onOpenCharts: () -> Unit,
    onDeletePoint: (TelemetryRecord) -> Unit,
    onOpenPointOnMap: (TelemetryRecord) -> Unit = {},
    onStartSyncedReplay: () -> Unit = {},
    onShowHandoversOnMap: (List<SessionAnalytics.HandoverPoint>) -> Unit = {},
    onExportRawFile: (File, String) -> Unit = { _, _ -> }
) {
    val isCs = lang != "EN"
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()) }

    val analyticsSummary = remember(session.id, records) {
        SessionAnalytics.computeSessionAnalytics(session, records)
    }
    val rawFiles = remember(session.id) {
        RawGnssLogger.findSessionFiles(context, session.id)
    }
    var showDeepAnalytics by remember { mutableStateOf(false) }
    var isReEvaluating by remember { mutableStateOf(false) }
    var reEvalSummary by remember { mutableStateOf<SessionReEvaluationSummary?>(null) }
    var selectedWaypointFilter by remember { mutableStateOf<WaypointType?>(null) }

    val filteredRecords = remember(records, selectedWaypointFilter) {
        val wpFilter = selectedWaypointFilter ?: return@remember records
        records.filter { r ->
            val wt = WaypointType.fromCode(r.waypointType)
                ?: if (!r.waypointNote.isNullOrBlank()) WaypointType.MANUAL else null
            wt == wpFilter
        }
    }

    reEvalSummary?.let { summary ->
        AlertDialog(
            onDismissRequest = { reEvalSummary = null },
            containerColor = DarkSlate800,
            title = {
                Text(
                    text = if (isCs) "Přepočet detekce (${currentSettings.environmentProfile.labelCs})" else "Re-evaluation (${currentSettings.environmentProfile.labelEn})",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isCs) {
                            "Vyhodnoceno záznamů s uloženými vstupy: ${summary.evaluatedRecords}"
                        } else {
                            "Evaluated records with stored inputs: ${summary.evaluatedRecords}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimaryDark
                    )
                    Text(
                        text = if (isCs) {
                            "Nové alarmy: +${summary.addedAlarmsCount}  |  Odstraněné: -${summary.removedAlarmsCount}  |  Nezměněné: ${summary.unchangedAlarmsCount}"
                        } else {
                            "Added alarms: +${summary.addedAlarmsCount}  |  Removed: -${summary.removedAlarmsCount}  |  Unchanged: ${summary.unchangedAlarmsCount}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = CyanTertiary
                    )
                    if (summary.addedByCheck.isNotEmpty() || summary.removedByCheck.isNotEmpty()) {
                        HorizontalDivider(color = DarkSlate700)
                        val allIds = (summary.addedByCheck.keys + summary.removedByCheck.keys).distinct()
                        allIds.take(8).forEach { id ->
                            val title = summary.checkTitles[id]?.let { if (isCs) it.first else it.second } ?: id
                            val add = summary.addedByCheck[id] ?: 0
                            val rem = summary.removedByCheck[id] ?: 0
                            Text(
                                text = "• $title: +$add / -$rem",
                                fontSize = 11.sp,
                                color = TextSecondaryDark
                            )
                        }
                    } else if (summary.evaluatedRecords == 0) {
                        Text(
                            text = if (isCs) "Tato relace neobsahuje serializovaná vstupní data (vytvořena před v1.10)." else "This session was logged before v1.10 and has no saved input snapshots.",
                            fontSize = 11.sp,
                            color = AmberWarning
                        )
                    }
                    if (summary.legacySnapshotCount > 0) {
                        Text(
                            text = if (isCs) {
                                "Pozn.: Starší relace/záznamy bez kompletního snapshotu (${summary.legacySnapshotCount}) jsou orientační."
                            } else {
                                "Note: Older records without complete v1.11 snapshot (${summary.legacySnapshotCount}) are approximate."
                            },
                            fontSize = 11.sp,
                            color = AmberWarning
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { reEvalSummary = null }) {
                    Text(if (isCs) "Zavřít" else "Close")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = if (isCs) "Zpět" else "Back", tint = TextPrimaryDark)
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column {
                    Text(
                        text = session.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimaryDark
                    )
                    Text(
                        text = if (isCs) "Inspekce ${records.size} záznamů" else "Inspection of ${records.size} records",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryDark
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = onOpenCharts,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(imageVector = Icons.Default.ShowChart, contentDescription = null, modifier = Modifier.size(16.dp), tint = CyanTertiary)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = if (isCs) "Grafy" else "Charts", fontSize = 12.sp)
                }
                Button(
                    onClick = onExportCsv,
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(imageVector = Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp), tint = DarkSlate900)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "Export", fontWeight = FontWeight.Bold, color = DarkSlate900, fontSize = 12.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // F2, F8, F10, F11 quick action strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilledTonalButton(
                onClick = onStartSyncedReplay,
                enabled = records.isNotEmpty(),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("start_synced_replay_button")
            ) {
                Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp), tint = EmeraldSignal)
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = if (isCs) "Přehrát (Mapa + Graf)" else "Replay (Map + Chart)", fontSize = 11.sp)
            }

            OutlinedButton(
                onClick = { showDeepAnalytics = !showDeepAnalytics },
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_deep_analytics_button")
            ) {
                Icon(imageVector = Icons.Default.Analytics, contentDescription = null, modifier = Modifier.size(16.dp), tint = CyanTertiary)
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isCs) {
                        if (showDeepAnalytics) "Skrýt analytiku" else "Analytika"
                    } else {
                        if (showDeepAnalytics) "Hide Analytics" else "Analytics"
                    },
                    fontSize = 11.sp
                )
            }

            OutlinedButton(
                onClick = {
                    if (isReEvaluating) return@OutlinedButton
                    isReEvaluating = true
                    scope.launch {
                        val res = withContext(Dispatchers.Default) {
                            SecurityInputSerializer.reEvaluateSession(
                                records = records,
                                profile = currentSettings.environmentProfile,
                                disabledCheckIds = currentSettings.disabledSecurityChecks
                            )
                        }
                        isReEvaluating = false
                        reEvalSummary = res
                    }
                },
                enabled = !isReEvaluating && records.isNotEmpty(),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("re_evaluate_session_button")
            ) {
                Icon(imageVector = Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp), tint = AmberWarning)
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = if (isCs) "Znovu vyhodnotit" else "Re-evaluate", fontSize = 11.sp)
            }

            rawFiles.gnssLoggerFile?.let { file ->
                OutlinedButton(
                    onClick = { onExportRawFile(file, "text/plain") },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("export_raw_gnss_button")
                ) {
                    Text(text = "Raw .txt", fontSize = 11.sp, color = CyanTertiary)
                }
            }

            rawFiles.rinexObsFile?.let { file ->
                OutlinedButton(
                    onClick = { onExportRawFile(file, "text/plain") },
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("export_rinex_button")
                ) {
                    Text(text = "RINEX .obs", fontSize = 11.sp, color = EmeraldSignal)
                }
            }
        }

        if (showDeepAnalytics) {
            Spacer(modifier = Modifier.height(8.dp))
            SessionAnalyticsPanel(
                summary = analyticsSummary,
                isCs = isCs,
                onShowHandoversOnMap = onShowHandoversOnMap
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Session Analytics Summary Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSlate800)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = if (isCs) "SOUHRNNÁ STATISTIKA RELACE" else "SESSION ANALYTICS SUMMARY",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = CyanTertiary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    HistoryMetricItem(
                        label = "SIM 1 RSRP",
                        value = records.mapNotNull { it.sim1Rsrp }.takeIf { it.isNotEmpty() }?.average()?.toInt()?.let { "$it dBm" } ?: "—",
                        modifier = Modifier.weight(1f)
                    )
                    HistoryMetricItem(
                        label = "SIM 2 RSRP",
                        value = records.mapNotNull { it.sim2Rsrp }.takeIf { it.isNotEmpty() }?.average()?.toInt()?.let { "$it dBm" } ?: "—",
                        modifier = Modifier.weight(1f)
                    )
                    HistoryMetricItem(
                        label = if (isCs) "Prům. PDOP" else "Avg PDOP",
                        value = records.filter { it.satellitesUsedInFix >= 4 && it.pdop > 0f && it.pdop < 9f }
                            .map { it.pdop }.takeIf { it.isNotEmpty() }?.average()
                            ?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
                        modifier = Modifier.weight(1f)
                    )
                    HistoryMetricItem(
                        label = "S1 5G/4G",
                        value = run {
                            val tot = records.size.coerceAtLeast(1)
                            val nr = records.count { it.sim1NetworkGen.contains("5G") } * 100 / tot
                            val lte = records.count { it.sim1NetworkGen.contains("4G") || it.sim1NetworkGen.contains("LTE") } * 100 / tot
                            "$nr%/$lte%"
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                val secRecords = records.filter { it.securityRiskScore != null }
                if (secRecords.isNotEmpty()) {
                    val maxRisk = secRecords.maxOf { it.securityRiskScore ?: 0 }
                    val alertCount = secRecords.count { it.securityStatus == "WARNING" || it.securityStatus == "CRITICAL" }
                    val secSummaryColor = when {
                        maxRisk >= 65 || secRecords.any { it.securityStatus == "CRITICAL" } -> RoseCritical
                        maxRisk >= 25 || alertCount > 0 -> AmberWarning
                        else -> EmeraldSignal
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isCs) {
                            "Max riziko: $maxRisk% (výstrah: $alertCount)"
                        } else {
                            "Max risk: $maxRisk% (alerts: $alertCount)"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = secSummaryColor
                    )
                }
            }
        }

        // F12: Waypoint filter bar when waypoints exist
        val waypointCount = remember(records) {
            records.count { !it.waypointNote.isNullOrBlank() || it.waypointType.isNotBlank() }
        }
        if (waypointCount > 0) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedWaypointFilter == null,
                    onClick = { selectedWaypointFilter = null },
                    modifier = Modifier.testTag("wp_filter_all"),
                    label = { Text(if (isCs) "Vše (${records.size})" else "All (${records.size})", fontSize = 10.sp) }
                )
                WaypointType.entries.forEach { wt ->
                    val cnt = records.count {
                        (WaypointType.fromCode(it.waypointType) ?: if (!it.waypointNote.isNullOrBlank()) WaypointType.MANUAL else null) == wt
                    }
                    if (cnt > 0) {
                        FilterChip(
                            selected = selectedWaypointFilter == wt,
                            onClick = { selectedWaypointFilter = if (selectedWaypointFilter == wt) null else wt },
                            modifier = Modifier.testTag("wp_filter_${wt.code.lowercase()}"),
                            label = { Text("${if (isCs) wt.labelCs else wt.labelEn} ($cnt)", fontSize = 10.sp) }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(filteredRecords, key = { _, r -> r.id }) { index, r ->
                val timeStr = timeFormat.format(Date(r.timestampMs))
                val hasDop = r.satellitesUsedInFix >= 4 && r.pdop > 0f && r.pdop < 9.0f
                val hasCoords = r.latitude != 0.0 || r.longitude != 0.0
                val wpType = WaypointType.fromCode(r.waypointType)
                    ?: if (!r.waypointNote.isNullOrBlank()) WaypointType.MANUAL else null
                val wpBadgeColor = when (wpType) {
                    WaypointType.AUTO_NO_SERVICE, WaypointType.AUTO_ALARM -> RoseCritical
                    WaypointType.AUTO_2G, WaypointType.AUTO_GNSS_LOSS -> AmberWarning
                    WaypointType.AUTO_TAC -> Purple5G
                    WaypointType.SPEEDTEST -> EmeraldSignal
                    WaypointType.MANUAL, null -> CyanTertiary
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = hasCoords) { onOpenPointOnMap(r) },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSlate800)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "#${index + 1} • $timeStr",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimaryDark
                                )
                                if (wpType != null || !r.waypointNote.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .background(wpBadgeColor.copy(alpha = 0.25f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        val prefix = if (wpType == WaypointType.MANUAL || wpType == null) "★ " else "● "
                                        val txt = r.waypointNote?.takeIf { it.isNotBlank() }
                                            ?: wpType?.let { if (isCs) it.labelCs else it.labelEn }.orEmpty()
                                        Text(
                                            text = "$prefix$txt",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = wpBadgeColor
                                        )
                                    }
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (hasCoords) {
                                    IconButton(
                                        onClick = { onOpenPointOnMap(r) },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PinDrop,
                                            contentDescription = if (isCs) "Zobrazit bod na mapě" else "Show point on map",
                                            tint = CyanTertiary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                IconButton(onClick = { onDeletePoint(r) }, modifier = Modifier.size(44.dp)) {
                                    Icon(imageVector = Icons.Default.Delete, contentDescription = if (isCs) "Smazat bod" else "Delete Point", tint = RoseCritical, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "GNSS: ${String.format(Locale.US, "%.5f", r.latitude)}, ${String.format(Locale.US, "%.5f", r.longitude)} (±${String.format(Locale.US, "%.1f", r.horizontalAccuracyM)}m)",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = CyanTertiary
                            )
                            val uniqSuffix = if (r.uniqueSatellitesInView > 0) " (${r.uniqueSatellitesUsed}/${r.uniqueSatellitesInView} sat.)" else ""
                            Text(
                                text = "Sats: ${r.satellitesUsedInFix}/${r.satellitesInView}$uniqSuffix",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = EmeraldSignal
                            )
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val dopText = if (hasDop) {
                                "HDOP: ${String.format(Locale.US, "%.2f", r.hdop)} • VDOP: ${String.format(Locale.US, "%.2f", r.vdop)} • PDOP: ${String.format(Locale.US, "%.2f", r.pdop)}"
                            } else "HDOP: — • VDOP: — • PDOP: —"
                            Text(
                                text = dopText,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = TextSecondaryDark
                            )
                            Text(
                                text = if (isCs) "Rychlost: ${String.format(Locale.US, "%.1f km/h", r.speedKmh)}" else "Speed: ${String.format(Locale.US, "%.1f km/h", r.speedKmh)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = TextPrimaryDark
                            )
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        val s1Tech = r.sim1NetworkGen.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                        val s2Tech = r.sim2NetworkGen.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                        val s1Txt = if (r.sim1Operator.isNotEmpty()) {
                            "S1: ${r.sim1Operator}$s1Tech ${r.sim1Rsrp?.let { "$it dBm" } ?: ""}".trim()
                        } else "S1: N/A"
                        val s2Txt = if (r.sim2Operator.isNotEmpty() &&
                            !r.sim2Operator.equals("No SIM", ignoreCase = true) &&
                            !r.sim2Operator.equals("Žádná SIM", ignoreCase = true) &&
                            !r.sim2Operator.equals("N/A", ignoreCase = true)
                        ) {
                            "S2: ${r.sim2Operator}$s2Tech ${r.sim2Rsrp?.let { "$it dBm" } ?: ""}".trim()
                        } else ""
                        Text(
                            text = if (s2Txt.isNotEmpty()) "$s1Txt\n$s2Txt" else s1Txt,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = AmberWarning
                        )

                        if (r.sim1CaSummary.isNotBlank() || r.sim2CaSummary.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            val caTxt = listOfNotNull(
                                r.sim1CaSummary.takeIf { it.isNotBlank() }?.let { "S1 CA: $it" },
                                r.sim2CaSummary.takeIf { it.isNotBlank() }?.let { "S2 CA: $it" }
                            ).joinToString(" | ")
                            Text(
                                text = caTxt,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                fontFamily = FontFamily.Monospace,
                                color = Purple5G,
                                maxLines = 2
                            )
                        }

                        if (!r.sim1BtsLocation.isNullOrBlank() || !r.sim2BtsLocation.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            val btsParts = listOfNotNull(
                                r.sim1BtsLocation?.takeIf { it.isNotBlank() }?.let { loc ->
                                    val d = r.sim1BtsDistanceM?.let { " • ${com.example.bts.BtsGeoUtils.formatDistance(it)}" } ?: ""
                                    val az = r.sim1BtsAzimuthDeg?.let {
                                        " (${String.format(Locale.US, "%.0f° %s", it, com.example.bts.BtsGeoUtils.bearingToCardinal(it, isCs))})"
                                    } ?: ""
                                    "S1 BTS: $loc$d$az"
                                },
                                r.sim2BtsLocation?.takeIf { it.isNotBlank() }?.let { loc ->
                                    val d = r.sim2BtsDistanceM?.let { " • ${com.example.bts.BtsGeoUtils.formatDistance(it)}" } ?: ""
                                    val az = r.sim2BtsAzimuthDeg?.let {
                                        " (${String.format(Locale.US, "%.0f° %s", it, com.example.bts.BtsGeoUtils.bearingToCardinal(it, isCs))})"
                                    } ?: ""
                                    "S2 BTS: $loc$d$az"
                                }
                            ).joinToString("\n")
                            Text(
                                text = btsParts,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                color = EmeraldSignal,
                                maxLines = 2
                            )
                        }

                        if (r.rawDopplerHz != null || r.batteryTempC != null) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Doppler: ${r.rawDopplerHz?.let { String.format(Locale.US, "%.0f Hz", it) } ?: "—"}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                    color = CyanTertiary
                                )
                                Text(
                                    text = "${if (isCs) "Baterie" else "Battery"}: ${r.batteryTempC?.let { String.format(Locale.US, "%.1f °C", it) } ?: "—"}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                    color = TextSecondaryDark
                                )
                            }
                        }

                        if (r.securityRiskScore != null) {
                            Spacer(modifier = Modifier.height(3.dp))
                            val secColor = when (r.securityStatus) {
                                "CRITICAL" -> RoseCritical
                                "WARNING" -> AmberWarning
                                "INFO" -> CyanTertiary
                                else -> EmeraldSignal
                            }
                            val deltaTaTxt = r.sim1TaVsBtsDeltaM?.let { " | ΔTA ${String.format(Locale.US, "%.0f", it)}m" } ?: ""
                            val ntpTxt = r.gnssMinusNtpMs?.let { " | NTP ${it}ms" } ?: ""
                            val alertSuffix = r.securityAlertsSummary.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""
                            Text(
                                text = if (isCs) {
                                    "Bezpečnost: ${r.securityRiskScore}% [${r.securityStatus.ifBlank { "OK" }}]$deltaTaTxt$ntpTxt$alertSuffix"
                                } else {
                                    "Security: ${r.securityRiskScore}% [${r.securityStatus.ifBlank { "OK" }}]$deltaTaTxt$ntpTxt$alertSuffix"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                                fontFamily = FontFamily.Monospace,
                                color = secColor,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryMetricItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(text = label, style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = TextSecondaryDark)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            color = TextPrimaryDark
        )
    }
}

private fun writeSessionStream(format: String, session: LogSession, records: List<TelemetryRecord>, out: OutputStream) {
    BufferedOutputStream(out, 32 * 1024).use { bos ->
        when (format) {
            "CSV" -> Exporter.writeCsvToStream(session, records, bos)
            "KML" -> Exporter.writeKmlToStream(session, records, bos)
            "GPX" -> Exporter.writeGpxToStream(session, records, bos)
            else -> Exporter.writeGeoJsonToStream(session, records, bos)
        }
    }
}

private suspend fun writePagedSessionStream(format: String, session: LogSession, telemetryDao: TelemetryDao, out: OutputStream) {
    BufferedOutputStream(out, 32 * 1024).use { bos ->
        when (format) {
            "CSV" -> Exporter.writeCsvToStream(session, telemetryDao, bos)
            "KML" -> Exporter.writeKmlToStream(session, telemetryDao, bos)
            "GPX" -> Exporter.writeGpxToStream(session, telemetryDao, bos)
            else -> Exporter.writeGeoJsonToStream(session, telemetryDao, bos)
        }
    }
}

private suspend fun exportSessionFile(
    context: Context,
    isCs: Boolean,
    session: LogSession,
    format: String,
    telemetryDao: TelemetryDao?,
    loadRecords: suspend (Long) -> List<TelemetryRecord>
) {
    withContext(Dispatchers.IO) {
        try {
            val fallbackRecords = if (telemetryDao != null) {
                if (telemetryDao.getRecordsPage(session.id, 0L, 1).isEmpty()) emptyList() else null
            } else {
                loadRecords(session.id)
            }
            if (fallbackRecords != null && fallbackRecords.isEmpty()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        if (isCs) "Žádné záznamy k exportu v této relaci" else "No records to export in this session",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                return@withContext
            }

            val exportDir = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
            val cleanTitle = session.title.replace("[^a-zA-Z0-9_.-]".toRegex(), "_")
            val ext = when (format) {
                "CSV" -> "csv"
                "KML" -> "kml"
                "GPX" -> "gpx"
                else -> "geojson"
            }
            val file = File(exportDir, "${cleanTitle}_${session.id}.$ext")
            FileOutputStream(file).use { fos ->
                if (telemetryDao != null) {
                    writePagedSessionStream(format, session, telemetryDao, fos)
                } else {
                    writeSessionStream(format, session, fallbackRecords!!, fos)
                }
            }

            withContext(Dispatchers.Main) {
                try {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = when (format) {
                            "CSV" -> "text/csv"
                            "KML" -> "application/vnd.google-earth.kml+xml"
                            "GPX" -> "application/gpx+xml"
                            else -> "application/geo+json"
                        }
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, "GNSS & Net Logger Export: ${session.title}")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(
                        Intent.createChooser(
                            shareIntent,
                            if (isCs) "Sdílet / Uložit export" else "Share / Save export"
                        )
                    )
                } catch (_: Exception) {
                    Toast.makeText(
                        context,
                        if (isCs) "Export uložen do: ${file.name}" else "Export saved to: ${file.name}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    (if (isCs) "Chyba exportu: " else "Export error: ") + (e.localizedMessage ?: "IO"),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}

private suspend fun saveSessionFileToDownloads(
    context: Context,
    isCs: Boolean,
    session: LogSession,
    format: String,
    telemetryDao: TelemetryDao?,
    loadRecords: suspend (Long) -> List<TelemetryRecord>
) {
    withContext(Dispatchers.IO) {
        var insertedUri: Uri? = null
        try {
            val fallbackRecords = if (telemetryDao != null) {
                if (telemetryDao.getRecordsPage(session.id, 0L, 1).isEmpty()) emptyList() else null
            } else {
                loadRecords(session.id)
            }
            if (fallbackRecords != null && fallbackRecords.isEmpty()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        if (isCs) "Žádné záznamy k exportu v této relaci" else "No records to export in this session",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                return@withContext
            }

            val cleanTitle = session.title.replace("[^a-zA-Z0-9_.-]".toRegex(), "_")
            val ext = when (format) {
                "CSV" -> "csv"
                "KML" -> "kml"
                "GPX" -> "gpx"
                else -> "geojson"
            }
            val filename = "${cleanTitle}_${session.id}.$ext"
            val mimeType = when (format) {
                "CSV" -> "text/csv"
                "KML" -> "application/vnd.google-earth.kml+xml"
                "GPX" -> "application/gpx+xml"
                else -> "application/geo+json"
            }

            var savedPath = ""
            var success = false

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, filename)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/GNSS_Net_Logger")
                    put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    insertedUri = uri
                    val os = resolver.openOutputStream(uri)
                        ?: throw IOException("Unable to open MediaStore output stream")
                    os.use { out ->
                        if (telemetryDao != null) {
                            writePagedSessionStream(format, session, telemetryDao, out)
                        } else {
                            writeSessionStream(format, session, fallbackRecords!!, out)
                        }
                    }
                    values.clear()
                    values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    insertedUri = null
                    success = true
                    savedPath = "Download/GNSS_Net_Logger/$filename"
                }
            }

            if (!success) {
                val downloadsDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                val appFolder = File(downloadsDir, "GNSS_Net_Logger").apply { if (!exists()) mkdirs() }
                val targetFile = File(appFolder, filename)
                FileOutputStream(targetFile).use { fos ->
                    if (telemetryDao != null) {
                        writePagedSessionStream(format, session, telemetryDao, fos)
                    } else {
                        writeSessionStream(format, session, fallbackRecords!!, fos)
                    }
                }
                success = true
                savedPath = targetFile.absolutePath
            }

            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    if (isCs) "✓ Soubor stažen do: $savedPath" else "✓ Saved to: $savedPath",
                    Toast.LENGTH_LONG
                ).show()
            }
        } catch (e: CancellationException) {
            insertedUri?.let { runCatching { context.contentResolver.delete(it, null, null) } }
            throw e
        } catch (e: Exception) {
            insertedUri?.let { runCatching { context.contentResolver.delete(it, null, null) } }
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    (if (isCs) "Nepodařilo se uložit soubor: " else "Failed to save file: ") + (e.localizedMessage ?: "IO"),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}
