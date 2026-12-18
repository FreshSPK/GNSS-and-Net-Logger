package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.analytics.SessionAnalytics
import com.example.backup.AppBackupManager
import com.example.bts.BtsGeoUtils
import com.example.data.db.AppDatabase
import com.example.data.db.LearnedCellStats
import com.example.data.db.TelemetryRecord
import com.example.export.Exporter
import com.example.map.OfflineMapManager
import com.example.model.SecurityIncident
import com.example.model.ThreatSeverity
import com.example.security.CryptoVaultManager
import com.example.service.TelemetryLoggingService
import com.example.ui.components.AboutAndHelpDialog
import com.example.ui.components.BtsDatabaseDialog
import com.example.ui.components.SessionReplayState
import com.example.ui.tabs.*
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CyanTertiary
import com.example.ui.theme.DarkSlate800
import com.example.ui.theme.DarkSlate900
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.RoseCritical
import com.example.ui.theme.SignalLoggerTheme
import com.example.ui.theme.TextSecondaryDark
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppTab(val title: String, val icon: ImageVector) {
    OVERVIEW("Měření", Icons.Default.Speed),
    CELLULAR_RF("Mobily", Icons.Default.CellTower),
    GNSS("Satelity", Icons.Default.SatelliteAlt),
    MAP("Mapa", Icons.Default.Map),
    CHARTS("Grafy", Icons.Default.ShowChart),
    SECURITY("Podvody", Icons.Default.Security),
    HISTORY("Historie", Icons.Default.History)
}

class MainActivity : FragmentActivity() {

    companion object {
        const val EXTRA_START_LOGGING = "com.example.EXTRA_START_LOGGING"
    }

    private val startLoggingRequestSeq = MutableStateFlow(0)

    private fun openBatteryOptimizationSettings() {
        try {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: Exception) {}
        }
    }

    private fun restartAppProcess() {
        val relaunch = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivity(relaunch)
        finishAffinity()
        if (!Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
            Runtime.getRuntime().exit(0)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_START_LOGGING, false)) {
            intent.removeExtra(EXTRA_START_LOGGING)
            startLoggingRequestSeq.value += 1
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (intent?.getBooleanExtra(EXTRA_START_LOGGING, false) == true) {
            intent.removeExtra(EXTRA_START_LOGGING)
            startLoggingRequestSeq.value += 1
        }

        val app = application as SignalLoggerApp
        val initialBioLocked = getSharedPreferences("signal_logger_prefs", MODE_PRIVATE)
            .getBoolean("biometric_lock_enabled", false)

        setContent {
            val settings by app.settings.collectAsStateWithLifecycle()
            val dbOpenState by AppDatabase.dbOpenState.collectAsStateWithLifecycle()
            val encryptionStatusMsg by AppDatabase.encryptionStatusMessage.collectAsStateWithLifecycle()
            val startLoggingSeq by startLoggingRequestSeq.collectAsStateWithLifecycle()
            val gnssState by app.gnssEngine.gnssState.collectAsStateWithLifecycle()
            val cellularState by app.cellularEngine.cellularState.collectAsStateWithLifecycle()
            val envState by app.environmentEngine.envState.collectAsStateWithLifecycle()
            val securityState by app.securityEngine.securityState.collectAsStateWithLifecycle()

            val isLogging by TelemetryLoggingService.isLogging.collectAsStateWithLifecycle()
            val isPaused by TelemetryLoggingService.isPaused.collectAsStateWithLifecycle()
            val loggedPoints by TelemetryLoggingService.loggedPointsCount.collectAsStateWithLifecycle()
            val sessionStartTimeMs by TelemetryLoggingService.sessionStartTimeMs.collectAsStateWithLifecycle()
            val sessionDistanceMeters by TelemetryLoggingService.sessionDistanceMeters.collectAsStateWithLifecycle()
            val handoverCount by TelemetryLoggingService.handoverCount.collectAsStateWithLifecycle()
            val handoverCountSim1 by TelemetryLoggingService.handoverCountSim1.collectAsStateWithLifecycle()
            val handoverCountSim2 by TelemetryLoggingService.handoverCountSim2.collectAsStateWithLifecycle()
            val isStationaryHold by TelemetryLoggingService.isStationaryHold.collectAsStateWithLifecycle()
            val chartPoints by TelemetryLoggingService.recentChartPoints.collectAsStateWithLifecycle()
            val liveMapTrail by TelemetryLoggingService.liveMapTrail.collectAsStateWithLifecycle()

            val sessions by app.database.telemetryDao().getAllSessions().collectAsStateWithLifecycle(initialValue = emptyList())
            val btsStats by app.btsRepository.operatorStats.collectAsStateWithLifecycle(initialValue = emptyList())
            val coverageCells by app.database.coverageGridDao().observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
            val learnedCellStats by app.database.cellObservationDao().observeStats().collectAsStateWithLifecycle(initialValue = LearnedCellStats())
            val verdictStats by app.database.securityIncidentDao().observeVerdictStats().collectAsStateWithLifecycle(initialValue = emptyList())

            var isAppLocked by rememberSaveable { mutableStateOf(initialBioLocked) }
            var lastStoppedElapsedMs by rememberSaveable { mutableStateOf(0L) }
            var isAuthenticatingExternal by remember { mutableStateOf(false) }
            var bioAuthError by remember { mutableStateOf<String?>(null) }
            val biometricAvailable = remember { CryptoVaultManager.canUseBiometrics(this@MainActivity) }

            var currentTab by rememberSaveable { mutableStateOf(AppTab.OVERVIEW) }
            var showSettingsDialog by rememberSaveable { mutableStateOf(false) }
            var showHelpDialog by rememberSaveable { mutableStateOf(false) }
            var showBtsDatabaseDialog by rememberSaveable { mutableStateOf(false) }
            var btsDialogInitialQuery by rememberSaveable { mutableStateOf("") }
            var showExitConfirmDialog by rememberSaveable { mutableStateOf(false) }
            var showDeleteDbConfirmDialog by remember { mutableStateOf(false) }

            var replayRecords by remember { mutableStateOf<List<TelemetryRecord>?>(null) }
            var replayState by remember { mutableStateOf<SessionReplayState?>(null) }
            var focusedReplayPoint by remember { mutableStateOf<TelemetryRecord?>(null) }
            var focusedBtsCoord by remember { mutableStateOf<Triple<Double, Double, String>?>(null) }
            var focusedIncident by remember { mutableStateOf<SecurityIncident?>(null) }
            var handoverMarkers by remember { mutableStateOf<List<SessionAnalytics.HandoverPoint>>(emptyList()) }
            var historicalChartTitle by remember { mutableStateOf<String?>(null) }
            var historicalChartRecords by remember { mutableStateOf<List<TelemetryRecord>?>(null) }

            var isRebuildingCoverage by remember { mutableStateOf(false) }
            var coverageScanProgress by remember { mutableStateOf(0) }

            // Settings ancillary states (F6, F13, F14, F15/F18)
            var hasBtPermission by remember { mutableStateOf(app.externalGnssEngine.hasBluetoothConnectPermission()) }
            var pairedBtDevices by remember { mutableStateOf(app.externalGnssEngine.listPairedDevices()) }
            var taCalStats by remember { mutableStateOf(SessionAnalytics.getTaCalibrationStats(this@MainActivity)) }
            var offlineRegions by remember { mutableStateOf(OfflineMapManager.getSavedRegions(this@MainActivity)) }
            var offlineCacheBytes by remember { mutableStateOf(OfflineMapManager.getTotalCacheSizeBytes(this@MainActivity)) }

            var pendingBackupPassword by remember { mutableStateOf<String?>(null) }
            var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
            var showRestorePasswordDialog by remember { mutableStateOf(false) }
            var restorePasswordInput by remember { mutableStateOf("") }
            var pendingRawFileToExport by remember { mutableStateOf<File?>(null) }

            val serviceError by TelemetryLoggingService.serviceError.collectAsStateWithLifecycle()
            LaunchedEffect(serviceError) {
                val err = serviceError ?: return@LaunchedEffect
                Toast.makeText(this@MainActivity, err, Toast.LENGTH_LONG).show()
                TelemetryLoggingService.clearServiceError()
            }

            LaunchedEffect(encryptionStatusMsg) {
                val msg = encryptionStatusMsg ?: return@LaunchedEffect
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                AppDatabase.clearEncryptionStatusMessage()
            }

            DisposableEffect(settings.keepScreenOn) {
                if (settings.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            DisposableEffect(settings.hideInRecents) {
                if (settings.hideInRecents) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            val coroutineScope = rememberCoroutineScope()
            val lifecycleOwner = LocalLifecycleOwner.current

            // Lifecycle-aware sensor pause + lock timeout tracking (A12)
            DisposableEffect(lifecycleOwner, settings.biometricLockEnabled, settings.lockTimeoutSeconds) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> {
                            app.setUiInForeground(true)
                            if (settings.biometricLockEnabled &&
                                !isAppLocked &&
                                !isAuthenticatingExternal &&
                                lastStoppedElapsedMs > 0L
                            ) {
                                val elapsedMs = SystemClock.elapsedRealtime() - lastStoppedElapsedMs
                                val timeoutMs = settings.lockTimeoutSeconds.coerceAtLeast(0) * 1000L
                                if (elapsedMs >= timeoutMs) {
                                    isAppLocked = true
                                }
                            }
                        }
                        Lifecycle.Event.ON_STOP -> {
                            app.setUiInForeground(false)
                            if (!isAuthenticatingExternal) {
                                lastStoppedElapsedMs = SystemClock.elapsedRealtime()
                            }
                        }
                        else -> {}
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            val isCs = SignalLoggerApp.resolveIsCs(settings.language)
            val currentLang = if (isCs) "CS" else "EN"

            val deviceCredentialLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                isAuthenticatingExternal = false
                if (result.resultCode == RESULT_OK) {
                    bioAuthError = null
                    isAppLocked = false
                    lastStoppedElapsedMs = 0L
                } else {
                    bioAuthError = if (isCs) {
                        "Ověření zámku zařízení bylo zrušeno nebo selhalo."
                    } else {
                        "Device credential verification cancelled or failed."
                    }
                }
            }

            fun triggerBiometricUnlock() {
                bioAuthError = null
                val title = if (isCs) "Odemknout GNSS & Net Logger" else "Unlock GNSS & Net Logger"
                val subtitle = if (isCs) "Potvrďte totožnost pro přístup k měřením" else "Authenticate to access telemetry logs"
                if (CryptoVaultManager.canUseBiometrics(this@MainActivity)) {
                    CryptoVaultManager.authenticate(
                        activity = this@MainActivity,
                        title = title,
                        subtitle = subtitle,
                        negativeText = if (isCs) "Zrušit" else "Cancel",
                        onSuccess = {
                            bioAuthError = null
                            isAppLocked = false
                            lastStoppedElapsedMs = 0L
                        },
                        onError = { msg ->
                            bioAuthError = msg
                        }
                    )
                } else {
                    val fallbackIntent = CryptoVaultManager.createConfirmDeviceCredentialIntent(
                        context = this@MainActivity,
                        title = title,
                        subtitle = if (isCs) "Biometrie není k dispozici, zadejte zámek zařízení" else "Biometrics unavailable, enter device lock"
                    )
                    if (fallbackIntent != null) {
                        isAuthenticatingExternal = true
                        try {
                            deviceCredentialLauncher.launch(fallbackIntent)
                        } catch (t: Throwable) {
                            isAuthenticatingExternal = false
                            bioAuthError = t.message
                        }
                    } else {
                        bioAuthError = if (isCs) {
                            "Biometrie ani zámek zařízení nejsou v systému nastaveny. Nastavte PIN/vzorek/otisk v Nastavení systému."
                        } else {
                            "Biometrics and device lock are not configured. Set a screen lock in System Settings."
                        }
                    }
                }
            }

            LaunchedEffect(isAppLocked) {
                if (isAppLocked && dbOpenState != AppDatabase.DbOpenState.KEY_UNAVAILABLE) {
                    triggerBiometricUnlock()
                }
            }

            // Refresh F6 / F13 / F14 info when opening SettingsDialog
            LaunchedEffect(showSettingsDialog) {
                if (showSettingsDialog) {
                    hasBtPermission = app.externalGnssEngine.hasBluetoothConnectPermission()
                    pairedBtDevices = app.externalGnssEngine.listPairedDevices()
                    taCalStats = SessionAnalytics.getTaCalibrationStats(this@MainActivity)
                    offlineRegions = OfflineMapManager.getSavedRegions(this@MainActivity)
                    offlineCacheBytes = OfflineMapManager.getTotalCacheSizeBytes(this@MainActivity)
                }
            }

            // F10: Synced Replay Ticker across MapTab & ChartsTab
            LaunchedEffect(replayState?.isPlaying, replayState?.speedMultiplier, replayState?.records) {
                while (true) {
                    val rs = replayState ?: break
                    if (!rs.isPlaying || rs.records.isEmpty()) break
                    val stepMs = (1000L / rs.speedMultiplier.coerceAtLeast(1)).coerceAtLeast(125L)
                    delay(stepMs)
                    val cur = replayState ?: break
                    if (!cur.isPlaying) break
                    if (cur.currentIndex >= cur.records.lastIndex) {
                        replayState = cur.copy(isPlaying = false)
                        break
                    } else {
                        replayState = cur.copy(currentIndex = cur.currentIndex + 1)
                    }
                }
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) {
                app.reconcileEngines()
            }

            val btPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                hasBtPermission = granted || app.externalGnssEngine.hasBluetoothConnectPermission()
                pairedBtDevices = app.externalGnssEngine.listPairedDevices()
                app.reconcileEngines()
            }

            fun runRestoreFromUri(uri: Uri, password: String?) {
                coroutineScope.launch {
                    val result = withContext(Dispatchers.IO) {
                        contentResolver.openInputStream(uri)?.use { ins ->
                            AppBackupManager.restoreFullBackupZip(this@MainActivity, ins, password)
                        } ?: AppBackupManager.RestoreResult.Error("Unable to open backup stream")
                    }
                    when (result) {
                        is AppBackupManager.RestoreResult.Success -> {
                            pendingRestoreUri = null
                            showRestorePasswordDialog = false
                            restorePasswordInput = ""
                            Toast.makeText(
                                this@MainActivity,
                                if (isCs) "✓ Záloha obnovena (DB v${result.sourceDbVersion}). Restartuji aplikaci…" else "✓ Backup restored (DB v${result.sourceDbVersion}). Restarting app…",
                                Toast.LENGTH_LONG
                            ).show()
                            restartAppProcess()
                        }
                        AppBackupManager.RestoreResult.NeedsPassword -> {
                            pendingRestoreUri = uri
                            showRestorePasswordDialog = true
                        }
                        is AppBackupManager.RestoreResult.Error -> {
                            Toast.makeText(
                                this@MainActivity,
                                if (isCs) "Chyba obnovy: ${result.message}" else "Restore error: ${result.message}",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }

            val exportBackupZipLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/zip")
            ) { uri ->
                val pwd = pendingBackupPassword
                pendingBackupPassword = null
                if (uri == null) return@rememberLauncherForActivityResult
                coroutineScope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            contentResolver.openOutputStream(uri)?.use { os ->
                                AppBackupManager.exportFullBackupZip(this@MainActivity, os, pwd)
                            } ?: error("Cannot open destination")
                        }
                    }
                    res.onSuccess {
                        Toast.makeText(
                            this@MainActivity,
                            if (isCs) "✓ Plná záloha uložena" else "✓ Full backup saved",
                            Toast.LENGTH_LONG
                        ).show()
                    }.onFailure { err ->
                        Toast.makeText(
                            this@MainActivity,
                            if (isCs) "Chyba zálohy: ${err.message}" else "Backup error: ${err.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }

            val restoreBackupZipLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    runRestoreFromUri(uri, password = null)
                }
            }

            val importMbtilesLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                coroutineScope.launch {
                    val res = withContext(Dispatchers.IO) {
                        OfflineMapManager.importMbtilesFromUri(this@MainActivity, uri)
                    }
                    res.onSuccess { info ->
                        app.updateSettings(
                            settings.copy(
                                importedMbtilesPath = info.path,
                                importedMbtilesName = info.name
                            )
                        )
                        Toast.makeText(
                            this@MainActivity,
                            if (isCs) "✓ Offline mapa ${info.name} importována" else "✓ Imported offline map ${info.name}",
                            Toast.LENGTH_LONG
                        ).show()
                    }.onFailure { err ->
                        Toast.makeText(
                            this@MainActivity,
                            if (isCs) "Import offline mapy selhal: ${err.message}" else "Offline map import failed: ${err.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }

            val importCsvLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                coroutineScope.launch {
                    val res = withContext(Dispatchers.IO) {
                        contentResolver.openInputStream(uri)?.use { ins ->
                            AppBackupManager.importSessionFromCsv(
                                inputStream = ins,
                                defaultTitle = if (isCs) "Importovaná relace" else "Imported Session",
                                telemetryDao = app.database.telemetryDao()
                            )
                        } ?: Result.failure(IllegalStateException("Cannot open CSV"))
                    }
                    res.onSuccess {
                        Toast.makeText(
                            this@MainActivity,
                            if (isCs) "✓ CSV relace importována do Historie" else "✓ CSV session imported to History",
                            Toast.LENGTH_LONG
                        ).show()
                        currentTab = AppTab.HISTORY
                    }.onFailure { err ->
                        Toast.makeText(
                            this@MainActivity,
                            if (isCs) "Import CSV selhal: ${err.message}" else "CSV import failed: ${err.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }

            val exportIncidentsCsvLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("text/csv")
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                coroutineScope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            val list = app.database.securityIncidentDao().getAllList()
                            contentResolver.openOutputStream(uri)?.use { os ->
                                Exporter.writeIncidentsCsvToStream(list, os)
                            } ?: error("Cannot open stream")
                        }
                    }
                    Toast.makeText(
                        this@MainActivity,
                        if (res.isSuccess) {
                            if (isCs) "✓ Deník incidentů uložen (CSV)" else "✓ Incidents exported (CSV)"
                        } else {
                            "Export error: ${res.exceptionOrNull()?.message}"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            val exportIncidentsGeoJsonLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/geo+json")
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                coroutineScope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            val list = app.database.securityIncidentDao().getAllList()
                            contentResolver.openOutputStream(uri)?.use { os ->
                                Exporter.writeIncidentsGeoJsonToStream(list, os)
                            } ?: error("Cannot open stream")
                        }
                    }
                    Toast.makeText(
                        this@MainActivity,
                        if (res.isSuccess) {
                            if (isCs) "✓ Deník incidentů uložen (GeoJSON)" else "✓ Incidents exported (GeoJSON)"
                        } else {
                            "Export error: ${res.exceptionOrNull()?.message}"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            val exportCoverageGeoJsonLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/geo+json")
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                coroutineScope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            val cells = app.database.coverageGridDao().getAll()
                            contentResolver.openOutputStream(uri)?.use { os ->
                                Exporter.writeCoverageGeoJsonToStream(cells, os)
                            } ?: error("Cannot open stream")
                        }
                    }
                    Toast.makeText(
                        this@MainActivity,
                        if (res.isSuccess) {
                            if (isCs) "✓ Heatmapa pokrytí uložena (GeoJSON)" else "✓ Coverage GeoJSON saved"
                        } else {
                            "Export error: ${res.exceptionOrNull()?.message}"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            val exportSummariesCsvLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("text/csv")
            ) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                coroutineScope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            val dao = app.database.telemetryDao()
                            val allSessions = dao.getAllSessionsList()
                            val rows = allSessions.map { s ->
                                val recs = dao.getRecordsListForSession(s.id)
                                SessionAnalytics.computeSessionAnalytics(s, recs)
                            }
                            contentResolver.openOutputStream(uri)?.use { os ->
                                Exporter.writeSessionSummariesCsvToStream(rows, os)
                            } ?: error("Cannot open stream")
                        }
                    }
                    Toast.makeText(
                        this@MainActivity,
                        if (res.isSuccess) {
                            if (isCs) "✓ Souhrny všech relací uloženy (CSV)" else "✓ Session summaries exported (CSV)"
                        } else {
                            "Export error: ${res.exceptionOrNull()?.message}"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            val exportRawFileLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("text/plain")
            ) { uri ->
                val src = pendingRawFileToExport
                pendingRawFileToExport = null
                if (uri == null || src == null || !src.exists()) return@rememberLauncherForActivityResult
                coroutineScope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            contentResolver.openOutputStream(uri)?.use { os ->
                                src.inputStream().use { ins -> ins.copyTo(os) }
                            } ?: error("Cannot open destination")
                        }
                    }
                    Toast.makeText(
                        this@MainActivity,
                        if (res.isSuccess) {
                            if (isCs) "✓ Soubor ${src.name} uložen" else "✓ Saved ${src.name}"
                        } else {
                            "Export error: ${res.exceptionOrNull()?.message}"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            fun requiredRuntimePermissions(): Array<String> {
                val permissions = mutableListOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.READ_PHONE_STATE
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    permissions.add(Manifest.permission.ACTIVITY_RECOGNITION)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissions.add(Manifest.permission.POST_NOTIFICATIONS)
                }
                return permissions.toTypedArray()
            }

            LaunchedEffect(Unit) {
                val notGranted = requiredRuntimePermissions().filter {
                    ContextCompat.checkSelfPermission(this@MainActivity, it) != PackageManager.PERMISSION_GRANTED
                }
                if (notGranted.isNotEmpty()) {
                    permissionLauncher.launch(notGranted.toTypedArray())
                }
            }

            fun startLoggingFromForeground() {
                val hasFineLoc = ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasFineLoc) {
                    Toast.makeText(
                        this@MainActivity,
                        if (isCs) "Pro spuštění záznamu povolte přesnou polohu." else "Grant fine location permission to start logging.",
                        Toast.LENGTH_LONG
                    ).show()
                    permissionLauncher.launch(requiredRuntimePermissions())
                } else {
                    val intent = Intent(this@MainActivity, TelemetryLoggingService::class.java).apply {
                        action = TelemetryLoggingService.ACTION_START
                    }
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            startForegroundService(intent)
                        } else {
                            startService(intent)
                        }
                    } catch (e: IllegalStateException) {
                        Toast.makeText(
                            this@MainActivity,
                            if (isCs) "Záznam nelze spustit: ${e.message}" else "Cannot start logging: ${e.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    } catch (e: SecurityException) {
                        Toast.makeText(
                            this@MainActivity,
                            if (isCs) "Chybí oprávnění pro záznam: ${e.message}" else "Missing permission to start logging: ${e.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }

            LaunchedEffect(startLoggingSeq, dbOpenState, isAppLocked) {
                if (startLoggingSeq > 0 &&
                    dbOpenState != AppDatabase.DbOpenState.KEY_UNAVAILABLE &&
                    !isAppLocked
                ) {
                    startLoggingRequestSeq.value = 0
                    if (!TelemetryLoggingService.isLogging.value) {
                        startLoggingFromForeground()
                    }
                }
            }

            val baseDensity = LocalDensity.current
            val scaledDensity = Density(
                density = baseDensity.density,
                fontScale = baseDensity.fontScale * settings.fontScaleMultiplier.coerceIn(1.0f, 1.5f)
            )

            CompositionLocalProvider(LocalDensity provides scaledDensity) {
            SignalLoggerTheme(darkTheme = true, highContrast = settings.highContrastMode) {
                if (dbOpenState == AppDatabase.DbOpenState.KEY_UNAVAILABLE) {
                    Surface(
                        modifier = Modifier.fillMaxSize().testTag("db_recovery_screen"),
                        color = DarkSlate900
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = AmberWarning,
                                modifier = Modifier.size(64.dp)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = if (isCs) "Šifrovaná databáze je nedostupná" else "Encrypted Database Unavailable",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isCs) {
                                    "Klíč v Android Keystore nebyl nalezen nebo se změnil (např. po obnově z cloudu nebo změně zámku). Soubor databáze zůstal zachován beze změny."
                                } else {
                                    "The Android Keystore key is unavailable (e.g. after cloud restore or screen lock reset). Your database file was preserved intact."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondaryDark
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            Button(
                                onClick = {
                                    coroutineScope.launch {
                                        val reopenedState = withContext(Dispatchers.IO) {
                                            AppDatabase.retryOpen(this@MainActivity)
                                            AppDatabase.dbOpenState.value
                                        }
                                        if (reopenedState == AppDatabase.DbOpenState.READY) {
                                            restartAppProcess()
                                        } else {
                                            Toast.makeText(
                                                this@MainActivity,
                                                if (isCs) "Klíč je stále nedostupný" else "Key is still unavailable",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("db_recovery_retry_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSignal, contentColor = DarkSlate900)
                            ) {
                                Text(if (isCs) "Zkusit znovu" else "Retry", fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    restoreBackupZipLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                                },
                                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("db_recovery_restore_button")
                            ) {
                                Text(if (isCs) "Obnovit ze zálohy (ZIP)" else "Restore from Backup (ZIP)")
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { showDeleteDbConfirmDialog = true },
                                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("db_recovery_delete_button")
                            ) {
                                Text(
                                    text = if (isCs) "Smazat lokální databázi a začít znovu" else "Delete Local Database & Reset",
                                    color = RoseCritical
                                )
                            }
                        }
                    }

                    if (showRestorePasswordDialog) {
                        AlertDialog(
                            onDismissRequest = { showRestorePasswordDialog = false },
                            title = { Text(if (isCs) "Zašifrovaná záloha" else "Encrypted Backup") },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = if (isCs) "Zadejte heslo použité při vytváření zálohy:" else "Enter password used when creating this backup:",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    OutlinedTextField(
                                        value = restorePasswordInput,
                                        onValueChange = { restorePasswordInput = it },
                                        label = { Text(if (isCs) "Heslo" else "Password") },
                                        singleLine = true,
                                        visualTransformation = PasswordVisualTransformation(),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        val uri = pendingRestoreUri ?: return@Button
                                        runRestoreFromUri(uri, restorePasswordInput)
                                    }
                                ) {
                                    Text(if (isCs) "Dešifrovat a obnovit" else "Decrypt & Restore")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = {
                                    showRestorePasswordDialog = false
                                    pendingRestoreUri = null
                                    restorePasswordInput = ""
                                }) {
                                    Text(if (isCs) "Zrušit" else "Cancel")
                                }
                            }
                        )
                    }

                    if (showDeleteDbConfirmDialog) {
                        AlertDialog(
                            onDismissRequest = { showDeleteDbConfirmDialog = false },
                            title = { Text(if (isCs) "Smazat lokální databázi?" else "Delete Local Database?") },
                            text = {
                                Text(
                                    if (isCs) {
                                        "Nevratně odstraní lokální šifrovanou databázi a vytvoří novou prázdnou databázi."
                                    } else {
                                        "Permanently deletes the local encrypted database and resets to a fresh database."
                                    }
                                )
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        showDeleteDbConfirmDialog = false
                                        coroutineScope.launch {
                                            withContext(Dispatchers.IO) {
                                                AppDatabase.deleteLocalDatabaseAndReset(this@MainActivity)
                                            }
                                            restartAppProcess()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = RoseCritical)
                                ) {
                                    Text(if (isCs) "Smazat vše" else "Delete All")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showDeleteDbConfirmDialog = false }) {
                                    Text(if (isCs) "Zrušit" else "Cancel")
                                }
                            }
                        )
                    }
                    return@SignalLoggerTheme
                }

                if (isAppLocked) {
                    Surface(
                        modifier = Modifier.fillMaxSize().testTag("biometric_lock_screen"),
                        color = DarkSlate900
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.app_logo),
                                contentDescription = "Logo",
                                modifier = Modifier.size(72.dp)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "GNSS & Net Logger",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isCs) "Aplikace je uzamčena" else "Application Locked",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CyanTertiary
                            )
                            bioAuthError?.let { err ->
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(text = err, style = MaterialTheme.typography.bodySmall, color = RoseCritical)
                            }
                            Spacer(modifier = Modifier.height(24.dp))
                            Button(
                                onClick = { triggerBiometricUnlock() },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("biometric_unlock_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSignal, contentColor = DarkSlate900)
                            ) {
                                Icon(imageVector = Icons.Default.Fingerprint, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isCs) "Odemknout" else "Unlock",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (!CryptoVaultManager.canUseBiometrics(this@MainActivity) &&
                                !CryptoVaultManager.isDeviceSecure(this@MainActivity)
                            ) {
                                Spacer(modifier = Modifier.height(12.dp))
                                OutlinedButton(
                                    onClick = {
                                        try {
                                            startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                                        } catch (_: Exception) {
                                            try {
                                                startActivity(Intent(Settings.ACTION_SETTINGS))
                                            } catch (_: Exception) {}
                                        }
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(if (isCs) "Nastavení zabezpečení" else "Security Settings")
                                }
                            }
                        }
                    }
                    return@SignalLoggerTheme
                }

                BackHandler(
                    enabled = !showSettingsDialog &&
                        !showHelpDialog &&
                        !showBtsDatabaseDialog &&
                        !showExitConfirmDialog &&
                        ((currentTab == AppTab.CHARTS && historicalChartRecords != null) || currentTab != AppTab.OVERVIEW)
                ) {
                    if (currentTab == AppTab.CHARTS && historicalChartRecords != null) {
                        historicalChartTitle = null
                        historicalChartRecords = null
                    } else if (currentTab != AppTab.OVERVIEW) {
                        currentTab = AppTab.OVERVIEW
                    }
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    topBar = {
                        TopAppBar(
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Image(
                                        painter = painterResource(id = R.drawable.app_logo),
                                        contentDescription = "Logo",
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "GNSS & Net Logger",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp,
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                            if (settings.isDemoMode) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .background(AmberWarning, RoundedCornerShape(4.dp))
                                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                                ) {
                                                    Text(
                                                        text = "DEMO",
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = DarkSlate900
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = if (isCs) "Aplikaci vytvořil Jan Kufa z VUT" else "Developed by Jan Kufa (BUT Brno)",
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { showSettingsDialog = true },
                                    modifier = Modifier.testTag("settings_top_button")
                                ) {
                                    Icon(imageVector = Icons.Default.Tune, contentDescription = if (isCs) "Nastavení" else "Settings", tint = Color.White)
                                }

                                IconButton(
                                    onClick = { showHelpDialog = true },
                                    modifier = Modifier.testTag("help_top_button")
                                ) {
                                    Icon(imageVector = Icons.Default.Info, contentDescription = if (isCs) "Nápověda a autor" else "Help & Credits", tint = MaterialTheme.colorScheme.primary)
                                }

                                IconButton(
                                    onClick = {
                                        if (isLogging) {
                                            showExitConfirmDialog = true
                                        } else {
                                            app.shutdownApp()
                                            finishAndRemoveTask()
                                        }
                                    },
                                    modifier = Modifier.testTag("exit_app_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PowerSettingsNew,
                                        contentDescription = if (isCs) "Ukončit aplikaci" else "Exit Application",
                                        tint = RoseCritical
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = DarkSlate900
                            )
                        )
                    },
                    bottomBar = {
                        NavigationBar(
                            containerColor = DarkSlate900
                        ) {
                            AppTab.entries.forEach { tab ->
                                val tabTitle = when (tab) {
                                    AppTab.OVERVIEW -> if (isCs) "Měření" else "Overview"
                                    AppTab.CELLULAR_RF -> if (isCs) "Mobily" else "Cellular"
                                    AppTab.GNSS -> if (isCs) "Satelity" else "GNSS"
                                    AppTab.MAP -> if (isCs) "Mapa" else "Map"
                                    AppTab.CHARTS -> if (isCs) "Grafy" else "Charts"
                                    AppTab.SECURITY -> if (isCs) "Podvody" else "Spoofing"
                                    AppTab.HISTORY -> if (isCs) "Historie" else "History"
                                }
                                NavigationBarItem(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        if (tab == AppTab.SECURITY &&
                                            (securityState.overallStatus == ThreatSeverity.WARNING ||
                                                securityState.overallStatus == ThreatSeverity.CRITICAL)
                                        ) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(
                                                        containerColor = if (securityState.overallStatus == ThreatSeverity.CRITICAL) {
                                                            RoseCritical
                                                        } else {
                                                            AmberWarning
                                                        }
                                                    )
                                                }
                                            ) {
                                                Icon(imageVector = tab.icon, contentDescription = tabTitle)
                                            }
                                        } else {
                                            Icon(imageVector = tab.icon, contentDescription = tabTitle)
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = tabTitle,
                                            fontSize = 9.5.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = if (currentTab == tab) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    modifier = Modifier.testTag("tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (settings.isDemoMode) {
                            Surface(
                                color = AmberWarning.copy(alpha = 0.18f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("demo_mode_banner")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Science,
                                            contentDescription = null,
                                            tint = AmberWarning,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isCs) {
                                                "DEMO REŽIM AKTIVNÍ • Syntetická data (Brno FEKT)"
                                            } else {
                                                "DEMO MODE ACTIVE • Synthetic data (Brno FEKT)"
                                            },
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                            fontWeight = FontWeight.Bold,
                                            color = AmberWarning
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .background(AmberWarning, RoundedCornerShape(6.dp))
                                            .clickable {
                                                app.updateSettings(settings.copy(isDemoMode = false))
                                            }
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = if (isCs) "Vypnout" else "Disable",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = DarkSlate900
                                        )
                                    }
                                }
                            }
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (currentTab) {
                            AppTab.OVERVIEW -> {
                                OverviewTab(
                                    gnss = gnssState,
                                    cellular = cellularState,
                                    env = envState,
                                    isLogging = isLogging,
                                    isPaused = isPaused,
                                    isStationaryHold = isStationaryHold,
                                    loggedPoints = loggedPoints,
                                    sessionStartTimeMs = sessionStartTimeMs,
                                    sessionDistanceMeters = sessionDistanceMeters,
                                    handoverCount = handoverCount,
                                    handoverCountSim1 = handoverCountSim1,
                                    handoverCountSim2 = handoverCountSim2,
                                    fieldsSelection = settings.fieldsSelection,
                                    lang = currentLang,
                                    onStartLogging = { startLoggingFromForeground() },
                                    onPauseLogging = {
                                        val intent = Intent(this@MainActivity, TelemetryLoggingService::class.java).apply {
                                            action = TelemetryLoggingService.ACTION_PAUSE
                                        }
                                        startService(intent)
                                    },
                                    onResumeLogging = {
                                        val intent = Intent(this@MainActivity, TelemetryLoggingService::class.java).apply {
                                            action = TelemetryLoggingService.ACTION_RESUME
                                        }
                                        startService(intent)
                                    },
                                    onStopLogging = {
                                        val intent = Intent(this@MainActivity, TelemetryLoggingService::class.java).apply {
                                            action = TelemetryLoggingService.ACTION_STOP
                                        }
                                        startService(intent)
                                    },
                                    onAddWaypoint = { note ->
                                        val intent = Intent(this@MainActivity, TelemetryLoggingService::class.java).apply {
                                            action = TelemetryLoggingService.ACTION_ADD_WAYPOINT
                                            putExtra(TelemetryLoggingService.EXTRA_WAYPOINT_NOTE, note)
                                        }
                                        startService(intent)
                                    },
                                    onOpenBatterySettings = { openBatteryOptimizationSettings() },
                                    onUpdateFieldsSelection = { newFields ->
                                        app.updateSettings(settings.copy(fieldsSelection = newFields))
                                    },
                                    onOpenBtsDatabase = {
                                        btsDialogInitialQuery = ""
                                        showBtsDatabaseDialog = true
                                    },
                                    drivingMode = settings.drivingMode,
                                    securityScore = securityState.overallRiskScore,
                                    securityStatus = securityState.overallStatus,
                                    onToggleDrivingMode = { enabled ->
                                        app.updateSettings(settings.copy(drivingMode = enabled))
                                    }
                                )
                            }
                            AppTab.CELLULAR_RF -> {
                                CellularRfTab(
                                    cellular = cellularState,
                                    isLogging = isLogging,
                                    handoverCount = handoverCount,
                                    handoverCountSim1 = handoverCountSim1,
                                    handoverCountSim2 = handoverCountSim2,
                                    lang = currentLang,
                                    btsStats = btsStats,
                                    onOpenBtsDatabase = {
                                        btsDialogInitialQuery = ""
                                        showBtsDatabaseDialog = true
                                    },
                                    onGeocodeBts = { match ->
                                        app.applicationScope.launch {
                                            try {
                                                val res = app.btsRepository.geocodeAndSaveSiteDetailed(
                                                    plmn = match.operatorPlmn,
                                                    cellId = match.cellId,
                                                    enodebId = match.enodebId,
                                                    locationName = match.locationName,
                                                    tac = match.dbTac,
                                                    band = match.dbBand
                                                )
                                                withContext(Dispatchers.Main) {
                                                    if (res != null) {
                                                        Toast.makeText(
                                                            this@MainActivity,
                                                            if (isCs) {
                                                                "GPS BTS (${res.source}): ${String.format(Locale.US, "%.5f, %.5f", res.latitude, res.longitude)}"
                                                            } else {
                                                                "BTS GPS (${res.source}): ${String.format(Locale.US, "%.5f, %.5f", res.latitude, res.longitude)}"
                                                            },
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    } else {
                                                        Toast.makeText(
                                                            this@MainActivity,
                                                            if (isCs) "Adresu BTS se nepodařilo dohledat – upravte ji v DB BTS" else "Could not geocode BTS address – edit in BTS DB",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (_: Exception) {}
                                        }
                                    },
                                    onShowBtsOnMap = { match ->
                                        if (match.latitude != null && match.longitude != null) {
                                            focusedBtsCoord = Triple(
                                                match.latitude,
                                                match.longitude,
                                                "${match.operatorName} • ${match.locationName}"
                                            )
                                            currentTab = AppTab.MAP
                                        }
                                    }
                                )
                            }
                            AppTab.GNSS -> {
                                GnssTab(
                                    gnss = gnssState,
                                    lang = currentLang,
                                    onResetAgcBaseline = { app.gnssEngine.resetAgcBaseline() }
                                )
                            }
                            AppTab.MAP -> {
                                MapTab(
                                    gnss = gnssState,
                                    cellular = cellularState,
                                    liveTrail = liveMapTrail,
                                    replayRecords = replayState?.records ?: replayRecords,
                                    focusedReplayPoint = focusedReplayPoint,
                                    darkMapMode = settings.darkMapMode,
                                    onToggleDarkMap = { enabled ->
                                        app.updateSettings(settings.copy(darkMapMode = enabled))
                                    },
                                    lang = currentLang,
                                    onClearReplay = {
                                        replayRecords = null
                                        replayState = null
                                        focusedReplayPoint = null
                                    },
                                    onClearFocusedPoint = { focusedReplayPoint = null },
                                    onClearLiveTrail = { TelemetryLoggingService.clearLiveMapTrail() },
                                    loadNearbyBts = { lat, lon -> app.btsRepository.findNearbyTowers(lat, lon) },
                                    loadSiteCells = { plmn, enb, ci -> app.btsRepository.getSiteCells(plmn, enb, ci) },
                                    onInspectBtsInDb = { query ->
                                        btsDialogInitialQuery = query
                                        showBtsDatabaseDialog = true
                                    },
                                    focusedBts = focusedBtsCoord,
                                    onClearFocusedBts = { focusedBtsCoord = null },
                                    coverageCells = coverageCells,
                                    isRebuildingCoverage = isRebuildingCoverage,
                                    coverageScanProgress = coverageScanProgress,
                                    onRebuildCoverage = {
                                        if (!isRebuildingCoverage) {
                                            isRebuildingCoverage = true
                                            coverageScanProgress = 0
                                            app.applicationScope.launch {
                                                try {
                                                    val built = withContext(Dispatchers.IO) {
                                                        SessionAnalytics.rebuildCoverageGridPaged(
                                                            telemetryDao = app.database.telemetryDao(),
                                                            coverageGridDao = app.database.coverageGridDao(),
                                                            onProgress = { scanned -> coverageScanProgress = scanned }
                                                        )
                                                    }
                                                    withContext(Dispatchers.Main) {
                                                        Toast.makeText(
                                                            this@MainActivity,
                                                            if (isCs) "✓ Přepočteno ${built.size} dlaždic pokrytí" else "✓ Rebuilt ${built.size} coverage grid cells",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                } catch (_: Exception) {
                                                } finally {
                                                    withContext(Dispatchers.Main) {
                                                        isRebuildingCoverage = false
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    onExportCoverageGeoJson = {
                                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                        exportCoverageGeoJsonLauncher.launch("GNSS_Coverage_${stamp}.geojson")
                                    },
                                    offlineMapOnly = settings.offlineMapOnly,
                                    onToggleOfflineMapOnly = { enabled ->
                                        app.updateSettings(settings.copy(offlineMapOnly = enabled))
                                    },
                                    offlineTileCacheMaxMb = settings.offlineTileCacheMaxMb,
                                    onSelectTileCacheMaxMb = { mb ->
                                        app.updateSettings(settings.copy(offlineTileCacheMaxMb = mb))
                                    },
                                    importedMbtilesPath = settings.importedMbtilesPath,
                                    importedMbtilesName = settings.importedMbtilesName,
                                    onImportMbtiles = {
                                        importMbtilesLauncher.launch(arrayOf("*/*"))
                                    },
                                    onClearMbtiles = {
                                        OfflineMapManager.deleteImportedMbtiles(settings.importedMbtilesPath)
                                        app.updateSettings(settings.copy(importedMbtilesPath = "", importedMbtilesName = ""))
                                    },
                                    onClearOfflineCache = {
                                        OfflineMapManager.clearAllTileCache(this@MainActivity)
                                        offlineRegions = OfflineMapManager.getSavedRegions(this@MainActivity)
                                        offlineCacheBytes = OfflineMapManager.getTotalCacheSizeBytes(this@MainActivity)
                                    },
                                    replayState = replayState,
                                    onToggleReplayPlay = {
                                        replayState = replayState?.let { it.copy(isPlaying = !it.isPlaying) }
                                    },
                                    onSeekReplay = { idx ->
                                        replayState = replayState?.let {
                                            it.copy(currentIndex = idx.coerceIn(0, it.records.lastIndex.coerceAtLeast(0)))
                                        }
                                    },
                                    onCycleReplaySpeed = {
                                        replayState = replayState?.let { cur ->
                                            val nextSpeed = when (cur.speedMultiplier) {
                                                1 -> 2
                                                2 -> 4
                                                4 -> 8
                                                else -> 1
                                            }
                                            cur.copy(speedMultiplier = nextSpeed)
                                        }
                                    },
                                    onCloseReplay = {
                                        replayState = null
                                        replayRecords = null
                                        focusedReplayPoint = null
                                    },
                                    focusedIncident = focusedIncident,
                                    onClearFocusedIncident = { focusedIncident = null },
                                    handoverMarkers = handoverMarkers,
                                    onClearHandoverMarkers = { handoverMarkers = emptyList() }
                                )
                            }
                            AppTab.CHARTS -> {
                                ChartsTab(
                                    chartPoints = chartPoints,
                                    historicalSessionTitle = historicalChartTitle,
                                    historicalRecords = historicalChartRecords,
                                    onClearHistorical = {
                                        historicalChartTitle = null
                                        historicalChartRecords = null
                                    },
                                    lang = currentLang,
                                    sessions = sessions,
                                    loadRecords = { sId ->
                                        app.database.telemetryDao().getRecordsListForSession(sId)
                                    },
                                    replayState = replayState,
                                    onToggleReplayPlay = {
                                        replayState = replayState?.let { it.copy(isPlaying = !it.isPlaying) }
                                    },
                                    onSeekReplay = { idx ->
                                        replayState = replayState?.let {
                                            it.copy(currentIndex = idx.coerceIn(0, it.records.lastIndex.coerceAtLeast(0)))
                                        }
                                    },
                                    onCycleReplaySpeed = {
                                        replayState = replayState?.let { cur ->
                                            val nextSpeed = when (cur.speedMultiplier) {
                                                1 -> 2
                                                2 -> 4
                                                4 -> 8
                                                else -> 1
                                            }
                                            cur.copy(speedMultiplier = nextSpeed)
                                        }
                                    },
                                    onCloseReplay = {
                                        replayState = null
                                        replayRecords = null
                                        focusedReplayPoint = null
                                    }
                                )
                            }
                            AppTab.SECURITY -> {
                                SecurityTab(
                                    security = securityState,
                                    isDemoMode = settings.isDemoMode,
                                    lang = currentLang,
                                    onSyncNtpNow = { app.securityEngine.syncNtpNow(force = true) },
                                    onRunDeepScan = { app.runDeepSecurityScan() },
                                    onClearIncidents = { app.securityEngine.clearIncidents() },
                                    onSelectSimulatedAttack = { attack ->
                                        app.securityEngine.setSimulatedAttack(attack)
                                        app.runDeepSecurityScan()
                                    },
                                    onUpdateIncidentAnnotation = { id, verdict, note ->
                                        app.applicationScope.launch(Dispatchers.IO) {
                                            try {
                                                app.database.securityIncidentDao().updateAnnotation(id, note, verdict)
                                            } catch (_: Exception) {}
                                        }
                                    },
                                    onShowIncidentOnMap = { inc ->
                                        focusedIncident = inc
                                        currentTab = AppTab.MAP
                                    },
                                    onExportIncidentsCsv = {
                                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                        exportIncidentsCsvLauncher.launch("GNSS_Incidents_${stamp}.csv")
                                    },
                                    onExportIncidentsGeoJson = {
                                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                        exportIncidentsGeoJsonLauncher.launch("GNSS_Incidents_${stamp}.geojson")
                                    },
                                    onSelectProfile = { profile ->
                                        app.updateSettings(settings.copy(environmentProfile = profile))
                                    },
                                    onOpenBtsDatabase = {
                                        btsDialogInitialQuery = ""
                                        showBtsDatabaseDialog = true
                                    }
                                )
                            }
                            AppTab.HISTORY -> {
                                HistoryTab(
                                    sessions = sessions,
                                    lang = currentLang,
                                    onSelectSessionForReplay = { sessionId ->
                                        coroutineScope.launch {
                                            val records = app.database.telemetryDao().getRecordsListForSession(sessionId)
                                            focusedReplayPoint = null
                                            replayState = null
                                            replayRecords = records
                                            currentTab = AppTab.MAP
                                        }
                                    },
                                    onSelectSessionForCharts = { session ->
                                        coroutineScope.launch {
                                            val records = app.database.telemetryDao().getRecordsListForSession(session.id)
                                            historicalChartTitle = session.title
                                            historicalChartRecords = records
                                            currentTab = AppTab.CHARTS
                                        }
                                    },
                                    onSelectPointOnMap = { sessionRecords, record ->
                                        replayState = null
                                        replayRecords = sessionRecords
                                        focusedReplayPoint = record
                                        currentTab = AppTab.MAP
                                    },
                                    onRenameSession = { sessionId, newTitle ->
                                        app.applicationScope.launch(Dispatchers.IO) {
                                            try {
                                                app.database.telemetryDao().renameSession(sessionId, newTitle)
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (_: Exception) {}
                                        }
                                    },
                                    onDeleteSession = { session ->
                                        app.applicationScope.launch(Dispatchers.IO) {
                                            try {
                                                app.database.telemetryDao().deleteSession(session)
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (_: Exception) {}
                                        }
                                    },
                                    onDeleteRecord = { record ->
                                        app.applicationScope.launch(Dispatchers.IO) {
                                            try {
                                                app.database.telemetryDao().deleteRecord(record)
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (_: Exception) {}
                                        }
                                    },
                                    loadRecords = { sId ->
                                        app.database.telemetryDao().getRecordsListForSession(sId)
                                    },
                                    currentSettings = settings,
                                    onStartSyncedReplay = { session, records ->
                                        replayRecords = records
                                        replayState = SessionReplayState(
                                            sessionId = session.id,
                                            sessionTitle = session.title,
                                            records = records,
                                            currentIndex = 0,
                                            isPlaying = true,
                                            speedMultiplier = 1
                                        )
                                        focusedReplayPoint = null
                                        currentTab = AppTab.MAP
                                    },
                                    onShowHandoversOnMap = { records, hoList ->
                                        replayState = null
                                        replayRecords = records
                                        handoverMarkers = hoList
                                        currentTab = AppTab.MAP
                                    },
                                    onExportAllSummariesCsv = {
                                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                        exportSummariesCsvLauncher.launch("GNSS_Session_Summaries_${stamp}.csv")
                                    },
                                    onImportCsvSession = {
                                        importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                                    },
                                    onExportRawFile = { file, _ ->
                                        pendingRawFileToExport = file
                                        exportRawFileLauncher.launch(file.name)
                                    }
                                )
                            }
                        }
                        }
                    }
                }

                if (showSettingsDialog) {
                    SettingsDialog(
                        settings = settings,
                        lang = currentLang,
                        onDismiss = { showSettingsDialog = false },
                        onOpenBatterySettings = { openBatteryOptimizationSettings() },
                        onOpenBtsDatabase = {
                            btsDialogInitialQuery = ""
                            showBtsDatabaseDialog = true
                        },
                        learnedCellStats = learnedCellStats,
                        onClearLearnedCells = {
                            app.applicationScope.launch(Dispatchers.IO) {
                                try {
                                    app.database.cellObservationDao().deleteAll()
                                    app.clearBtsDensityCache()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(this@MainActivity, e.message ?: "Error", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        onClearOldLearnedCells = {
                            app.applicationScope.launch(Dispatchers.IO) {
                                try {
                                    val cutoffMs = System.currentTimeMillis() - 365L * 86_400_000L
                                    val deleted = app.database.cellObservationDao().deleteOlderThan(cutoffMs)
                                    app.clearBtsDensityCache()
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(
                                            this@MainActivity,
                                            if (isCs) "✓ Odstraněno $deleted starých pozorování buněk" else "✓ Deleted $deleted old cell observations",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(this@MainActivity, e.message ?: "Error", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        taCalStats = taCalStats,
                        onClearTaCal = {
                            SessionAnalytics.clearTaCalibrationStats(this@MainActivity)
                            taCalStats = SessionAnalytics.getTaCalibrationStats(this@MainActivity)
                        },
                        verdictStats = verdictStats,
                        offlineRegions = offlineRegions,
                        offlineCacheBytes = offlineCacheBytes,
                        onDeleteOfflineRegion = { id ->
                            OfflineMapManager.deleteRegion(this@MainActivity, id)
                            offlineRegions = OfflineMapManager.getSavedRegions(this@MainActivity)
                        },
                        onClearOfflineCache = {
                            OfflineMapManager.clearAllTileCache(this@MainActivity)
                            offlineRegions = OfflineMapManager.getSavedRegions(this@MainActivity)
                            offlineCacheBytes = OfflineMapManager.getTotalCacheSizeBytes(this@MainActivity)
                        },
                        onImportMbtiles = {
                            importMbtilesLauncher.launch(arrayOf("*/*"))
                        },
                        onClearMbtiles = {
                            OfflineMapManager.deleteImportedMbtiles(settings.importedMbtilesPath)
                            app.updateSettings(settings.copy(importedMbtilesPath = "", importedMbtilesName = ""))
                        },
                        pairedBtDevices = pairedBtDevices,
                        hasBtPermission = hasBtPermission,
                        onRequestBtPermission = {
                            val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Manifest.permission.BLUETOOTH_CONNECT
                            } else {
                                Manifest.permission.BLUETOOTH
                            }
                            btPermissionLauncher.launch(perm)
                        },
                        onExportBackupZip = { pwd ->
                            pendingBackupPassword = pwd
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            exportBackupZipLauncher.launch("GNSS_Net_Logger_Backup_${stamp}.zip")
                        },
                        onRestoreBackupZip = {
                            restoreBackupZipLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                        },
                        biometricAvailable = biometricAvailable,
                        isSqlCipherActive = AppDatabase.isSqlCipherHeader(getDatabasePath(AppDatabase.DB_NAME)),
                        onSaveSettings = { newSettings ->
                            app.updateSettings(newSettings)
                        }
                    )
                }

                if (showRestorePasswordDialog) {
                    AlertDialog(
                        onDismissRequest = { showRestorePasswordDialog = false },
                        title = { Text(if (isCs) "Zašifrovaná záloha" else "Encrypted Backup") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = if (isCs) "Zadejte heslo použité při vytváření zálohy:" else "Enter password used when creating this backup:",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                OutlinedTextField(
                                    value = restorePasswordInput,
                                    onValueChange = { restorePasswordInput = it },
                                    label = { Text(if (isCs) "Heslo" else "Password") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    val uri = pendingRestoreUri ?: return@Button
                                    runRestoreFromUri(uri, restorePasswordInput)
                                }
                            ) {
                                Text(if (isCs) "Dešifrovat a obnovit" else "Decrypt & Restore")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                showRestorePasswordDialog = false
                                pendingRestoreUri = null
                                restorePasswordInput = ""
                            }) {
                                Text(if (isCs) "Zrušit" else "Cancel")
                            }
                        }
                    )
                }

                if (showBtsDatabaseDialog) {
                    val refCoords = if (gnssState.hasFix && BtsGeoUtils.isValidCzechCoord(gnssState.latitude, gnssState.longitude)) {
                        gnssState.latitude to gnssState.longitude
                    } else null
                    BtsDatabaseDialog(
                        btsRepository = app.btsRepository,
                        lang = currentLang,
                        initialQuery = btsDialogInitialQuery,
                        referenceLocation = refCoords,
                        onDismiss = { showBtsDatabaseDialog = false },
                        onShowTowerOnMap = { lat, lon, label ->
                            showBtsDatabaseDialog = false
                            focusedBtsCoord = Triple(lat, lon, label)
                            currentTab = AppTab.MAP
                        }
                    )
                }

                if (showHelpDialog) {
                    AboutAndHelpDialog(
                        lang = currentLang,
                        onDismiss = { showHelpDialog = false }
                    )
                }

                if (showExitConfirmDialog) {
                    AlertDialog(
                        onDismissRequest = { showExitConfirmDialog = false },
                        containerColor = DarkSlate800,
                        title = {
                            Text(
                                text = if (isCs) "Ukončit aplikaci?" else "Exit Application?",
                                fontWeight = FontWeight.Bold
                            )
                        },
                        text = {
                            Text(
                                text = if (isCs) {
                                    "Aktuálně probíhá záznam telemetrie do databáze. Chcete záznam bezpečně uložit a ukončit celou aplikaci, nebo jen zavřít okno a ponechat záznam na pozadí?"
                                } else {
                                    "Field telemetry logging is currently running. Stop & save the session before exiting, or keep recording in the background?"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showExitConfirmDialog = false
                                    if (TelemetryLoggingService.isLogging.value) {
                                        val stopIntent = Intent(this@MainActivity, TelemetryLoggingService::class.java).apply {
                                            action = TelemetryLoggingService.ACTION_SHUTDOWN
                                        }
                                        startService(stopIntent)
                                    } else {
                                        app.shutdownApp()
                                    }
                                    finishAndRemoveTask()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RoseCritical)
                            ) {
                                Text(if (isCs) "Uložit & Ukončit" else "Stop & Exit", fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = { showExitConfirmDialog = false }) {
                                    Text(if (isCs) "Zrušit" else "Cancel")
                                }
                                TextButton(onClick = {
                                    showExitConfirmDialog = false
                                    moveTaskToBack(true)
                                }) {
                                    Text(if (isCs) "Na pozadí" else "Background")
                                }
                            }
                        }
                    )
                }
            }
            }
        }
    }
}
