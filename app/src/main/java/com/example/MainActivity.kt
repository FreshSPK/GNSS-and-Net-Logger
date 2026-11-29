package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bts.BtsGeoUtils
import com.example.data.db.TelemetryRecord
import com.example.model.ThreatSeverity
import com.example.service.TelemetryLoggingService
import com.example.ui.components.AboutAndHelpDialog
import com.example.ui.components.BtsDatabaseDialog
import com.example.ui.tabs.*
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DarkSlate800
import com.example.ui.theme.DarkSlate900
import com.example.ui.theme.RoseCritical
import com.example.ui.theme.SignalLoggerTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

class MainActivity : ComponentActivity() {

    private fun openBatteryOptimizationSettings() {
        try {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: Exception) {}
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as SignalLoggerApp

        setContent {
            val settings by app.settings.collectAsStateWithLifecycle()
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

            var currentTab by rememberSaveable { mutableStateOf(AppTab.OVERVIEW) }
            var showSettingsDialog by rememberSaveable { mutableStateOf(false) }
            var showHelpDialog by rememberSaveable { mutableStateOf(false) }
            var showBtsDatabaseDialog by rememberSaveable { mutableStateOf(false) }
            var btsDialogInitialQuery by rememberSaveable { mutableStateOf("") }
            var showExitConfirmDialog by rememberSaveable { mutableStateOf(false) }
            var replayRecords by remember { mutableStateOf<List<TelemetryRecord>?>(null) }
            var focusedReplayPoint by remember { mutableStateOf<TelemetryRecord?>(null) }
            var focusedBtsCoord by remember { mutableStateOf<Triple<Double, Double, String>?>(null) }
            var historicalChartTitle by remember { mutableStateOf<String?>(null) }
            var historicalChartRecords by remember { mutableStateOf<List<TelemetryRecord>?>(null) }

            val serviceError by TelemetryLoggingService.serviceError.collectAsStateWithLifecycle()
            LaunchedEffect(serviceError) {
                val err = serviceError ?: return@LaunchedEffect
                Toast.makeText(this@MainActivity, err, Toast.LENGTH_LONG).show()
                TelemetryLoggingService.clearServiceError()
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

            val coroutineScope = rememberCoroutineScope()
            val lifecycleOwner = LocalLifecycleOwner.current

            // Lifecycle-aware sensor & GNSS pause when UI moves to background and no logging session is active
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> app.setUiInForeground(true)
                        Lifecycle.Event.ON_STOP -> app.setUiInForeground(false)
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

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) {
                app.reconcileEngines()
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

            val baseDensity = LocalDensity.current
            val scaledDensity = Density(
                density = baseDensity.density,
                fontScale = baseDensity.fontScale * settings.fontScaleMultiplier.coerceIn(1.0f, 1.5f)
            )

            CompositionLocalProvider(LocalDensity provides scaledDensity) {
            SignalLoggerTheme(darkTheme = true, highContrast = settings.highContrastMode) {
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
                                    onStartLogging = {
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
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                startForegroundService(intent)
                                            } else {
                                                startService(intent)
                                            }
                                        }
                                    },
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
                                    replayRecords = replayRecords,
                                    focusedReplayPoint = focusedReplayPoint,
                                    darkMapMode = settings.darkMapMode,
                                    onToggleDarkMap = { enabled ->
                                        app.updateSettings(settings.copy(darkMapMode = enabled))
                                    },
                                    lang = currentLang,
                                    onClearReplay = {
                                        replayRecords = null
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
                                    onClearFocusedBts = { focusedBtsCoord = null }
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
                                    lang = currentLang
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
                        onSaveSettings = { newSettings ->
                            app.updateSettings(newSettings)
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
