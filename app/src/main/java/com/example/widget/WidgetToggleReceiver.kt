package com.example.widget

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.service.TelemetryLoggingService

/**
 * A5 / A11: Non-exported internal BroadcastReceiver for widget start/stop toggling.
 * Prevents external apps from starting or stopping telemetry recording via exported broadcasts,
 * and safely falls back to MainActivity if Android 12+ blocks background FGS start.
 */
class WidgetToggleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelemetryWidgetProvider.ACTION_TOGGLE_LOGGING) return

        val isLogging = TelemetryLoggingService.isLogging.value
        if (isLogging) {
            val stopIntent = Intent(context, TelemetryLoggingService::class.java).apply {
                action = TelemetryLoggingService.ACTION_STOP
            }
            try {
                context.startService(stopIntent)
            } catch (_: IllegalStateException) {
            } catch (_: SecurityException) {
            }
        } else {
            val hasLoc = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasLoc) {
                launchMainForStart(context)
            } else {
                val startIntent = Intent(context, TelemetryLoggingService::class.java).apply {
                    action = TelemetryLoggingService.ACTION_START
                }
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(startIntent)
                    } else {
                        context.startService(startIntent)
                    }
                } catch (_: IllegalStateException) {
                    launchMainForStart(context)
                } catch (_: SecurityException) {
                    launchMainForStart(context)
                }
            }
        }
        TelemetryWidgetProvider.updateWidgetsIfDue(context, force = true)
    }

    private fun launchMainForStart(context: Context) {
        val launch = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(MainActivity.EXTRA_START_LOGGING, true)
        }
        context.startActivity(launch)
    }
}
