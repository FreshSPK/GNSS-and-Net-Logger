package com.example.widget

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.SignalLoggerApp
import com.example.service.TelemetryLoggingService

/**
 * F16: Home screen AppWidget showing S1/S2 RSRP, network technology, satellites, and Start/Stop button.
 * Rate-limited to max 1 update per 30s during passive ticks; immediate update on state flip.
 */
class TelemetryWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_LOGGING) {
            val isLogging = TelemetryLoggingService.isLogging.value
            if (isLogging) {
                val stopIntent = Intent(context, TelemetryLoggingService::class.java).apply {
                    action = TelemetryLoggingService.ACTION_STOP
                }
                context.startService(stopIntent)
            } else {
                val hasLoc = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
                if (!hasLoc) {
                    context.startActivity(Intent(context, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                } else {
                    val startIntent = Intent(context, TelemetryLoggingService::class.java).apply {
                        action = TelemetryLoggingService.ACTION_START
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(startIntent)
                    } else {
                        context.startService(startIntent)
                    }
                }
            }
            updateWidgetsIfDue(context, force = true)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        updateWidgetsInternal(context, appWidgetManager, appWidgetIds)
    }

    companion object {
        const val ACTION_TOGGLE_LOGGING = "com.example.widget.ACTION_TOGGLE_LOGGING"
        private const val MIN_UPDATE_INTERVAL_MS = 30_000L

        @Volatile
        private var lastUpdateElapsedMs: Long = 0L

        fun updateWidgetsIfDue(context: Context, force: Boolean = false) {
            val nowElapsed = SystemClock.elapsedRealtime()
            if (!force && lastUpdateElapsedMs > 0L && nowElapsed - lastUpdateElapsedMs < MIN_UPDATE_INTERVAL_MS) {
                return
            }
            lastUpdateElapsedMs = nowElapsed
            try {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(context, TelemetryWidgetProvider::class.java))
                if (ids.isEmpty()) return
                updateWidgetsInternal(context, manager, ids)
            } catch (_: Throwable) {
            }
        }

        private fun updateWidgetsInternal(
            context: Context,
            manager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val app = context.applicationContext as? SignalLoggerApp
            val cell = app?.cellularEngine?.cellularState?.value
            val gnss = app?.gnssEngine?.gnssState?.value
            val isLogging = TelemetryLoggingService.isLogging.value
            val isCs = SignalLoggerApp.resolveIsCs(app?.settings?.value?.language ?: "SYSTEM")

            val s1Rsrp = cell?.sim1?.rsrp?.let { "${it} dBm" } ?: "—"
            val s2Rsrp = cell?.sim2?.rsrp?.let { "${it} dBm" } ?: "—"
            val s1Tech = cell?.sim1?.networkGen?.takeIf { it.isNotBlank() } ?: "—"
            val satsUsed = gnss?.satellitesUsedInFix ?: 0
            val satsView = gnss?.satellitesInView ?: 0

            val rfLine = "S1: $s1Rsrp  |  S2: $s2Rsrp"
            val techSatLine = "Tech: $s1Tech  |  Sat: $satsUsed/$satsView"
            val badge = if (isLogging) (if (isCs) "ZÁZNAM" else "REC") else "IDLE"
            val btnText = if (isLogging) "STOP" else "START"

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openPi = PendingIntent.getActivity(
                context, 4001, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val toggleIntent = Intent(context, TelemetryWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_LOGGING
            }
            val togglePi = PendingIntent.getBroadcast(
                context, 4002, toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_telemetry).apply {
                    setTextViewText(R.id.widget_rf_line, rfLine)
                    setTextViewText(R.id.widget_tech_sat_line, techSatLine)
                    setTextViewText(R.id.widget_status_badge, badge)
                    setTextViewText(R.id.widget_toggle_button, btnText)
                    setOnClickPendingIntent(R.id.widget_root, openPi)
                    setOnClickPendingIntent(R.id.widget_toggle_button, togglePi)
                }
                manager.updateAppWidget(widgetId, views)
            }
        }
    }
}
