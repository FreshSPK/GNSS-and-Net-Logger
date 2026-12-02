package com.example.service

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.SignalLoggerApp

/**
 * F16: Android Quick Settings tile to start/stop telemetry recording outside the app.
 */
@RequiresApi(Build.VERSION_CODES.N)
class QuickLogTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val isLogging = TelemetryLoggingService.isLogging.value
        if (isLogging) {
            val stopIntent = Intent(this, TelemetryLoggingService::class.java).apply {
                action = TelemetryLoggingService.ACTION_STOP
            }
            try {
                startService(stopIntent)
            } catch (_: IllegalStateException) {
            } catch (_: SecurityException) {
            }
        } else {
            val hasLoc = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
            if (!hasLoc) {
                launchMainToStartLogging()
                return
            }
            val startIntent = Intent(this, TelemetryLoggingService::class.java).apply {
                action = TelemetryLoggingService.ACTION_START
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(startIntent)
                } else {
                    startService(startIntent)
                }
            } catch (_: IllegalStateException) {
                launchMainToStartLogging()
            } catch (_: SecurityException) {
                launchMainToStartLogging()
            }
        }
        refreshTile()
    }

    private fun launchMainToStartLogging() {
        val launch = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(MainActivity.EXTRA_START_LOGGING, true)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = android.app.PendingIntent.getActivity(
                this, 3001, launch,
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(launch)
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val isLogging = TelemetryLoggingService.isLogging.value
        val isPaused = TelemetryLoggingService.isPaused.value
        val pts = TelemetryLoggingService.loggedPointsCount.value
        val app = application as? SignalLoggerApp
        val isCs = SignalLoggerApp.resolveIsCs(app?.settings?.value?.language ?: "SYSTEM")

        tile.state = if (isLogging) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (isCs) "GNSS Záznam" else "GNSS Log"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                isLogging && isPaused -> if (isCs) "Pozastaveno ($pts b.)" else "Paused ($pts pts)"
                isLogging -> if (isCs) "Aktivní • $pts b." else "Recording • $pts pts"
                else -> if (isCs) "Neaktivní" else "Idle"
            }
        }
        tile.updateTile()
    }

    companion object {
        fun requestTileUpdate(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    requestListeningState(context, ComponentName(context, QuickLogTileService::class.java))
                } catch (_: Throwable) {
                }
            }
        }
    }
}
