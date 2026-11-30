package com.example.security

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.model.AlertSoundMode
import com.example.model.SecurityCheckResult
import com.example.model.ThreatSeverity
import java.util.Locale

/**
 * F5: Security alarm notifications on "Bezpečnostní alarmy" channel with N-second hysteresis
 * and >= 5-minute per-check repeat cooldown + Sound / Vibrate / Silent mode.
 * F17: Optional TextToSpeech driving voice announcements (max 1 per 20s during active recording).
 */
class SecurityAlertNotifier(private val context: Context) {

    companion object {
        const val SECURITY_CHANNEL_ID = "channel_security_alarms"
        private const val REPEAT_COOLDOWN_MS = 5 * 60_000L
        private const val VOICE_COOLDOWN_MS = 20_000L
    }

    private val firstTriggeredElapsedMs = HashMap<String, Long>()
    private val lastNotifiedElapsedMs = HashMap<String, Long>()
    private var lastVoiceElapsedMs: Long = 0L

    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady: Boolean = false
    @Volatile
    private var ttsInitAttempted: Boolean = false

    fun resetSessionState() {
        synchronized(this) {
            firstTriggeredElapsedMs.clear()
            lastNotifiedElapsedMs.clear()
            lastVoiceElapsedMs = 0L
        }
    }

    fun processSecurityEvaluation(
        checks: List<SecurityCheckResult>,
        nowElapsedMs: Long,
        hysteresisSeconds: Int,
        soundMode: AlertSoundMode,
        isCs: Boolean
    ) {
        val activeAlerts = checks.filter {
            it.severity == ThreatSeverity.WARNING || it.severity == ThreatSeverity.CRITICAL
        }
        val activeIds = activeAlerts.map { it.id }.toSet()

        synchronized(this) {
            firstTriggeredElapsedMs.keys.retainAll(activeIds)
            val hysteresisMs = hysteresisSeconds.coerceIn(0, 60) * 1000L

            for (chk in activeAlerts) {
                val startMs = firstTriggeredElapsedMs[chk.id]
                if (startMs == null) {
                    firstTriggeredElapsedMs[chk.id] = nowElapsedMs
                    continue
                }
                if (nowElapsedMs - startMs < hysteresisMs) continue
                val lastNotif = lastNotifiedElapsedMs[chk.id] ?: Long.MIN_VALUE
                if (nowElapsedMs - lastNotif >= REPEAT_COOLDOWN_MS) {
                    lastNotifiedElapsedMs[chk.id] = nowElapsedMs
                    postNotification(chk, soundMode, isCs)
                }
            }
        }
    }

    private fun ensureChannel(soundMode: AlertSoundMode, isCs: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val importance = when (soundMode) {
            AlertSoundMode.SILENT -> NotificationManager.IMPORTANCE_LOW
            else -> NotificationManager.IMPORTANCE_HIGH
        }
        val ch = NotificationChannel(
            SECURITY_CHANNEL_ID,
            if (isCs) "Bezpečnostní alarmy" else "Security Alarms",
            importance
        ).apply {
            description = if (isCs) {
                "Upozornění na podezření ze spoofingu GNSS, rušení nebo falešných BTS"
            } else {
                "GNSS spoofing, jamming, and rogue BTS security alerts"
            }
            if (soundMode == AlertSoundMode.SOUND) {
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .build()
                )
            } else {
                setSound(null, null)
            }
            enableVibration(soundMode != AlertSoundMode.SILENT)
        }
        nm.createNotificationChannel(ch)
    }

    private fun postNotification(
        chk: SecurityCheckResult,
        soundMode: AlertSoundMode,
        isCs: Boolean
    ) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            ensureChannel(soundMode, isCs)
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pi = PendingIntent.getActivity(
                context,
                2001,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val title = if (isCs) "[${chk.severity.name}] ${chk.titleCs}" else "[${chk.severity.name}] ${chk.titleEn}"
            val text = if (isCs) "${chk.summaryCs} (${chk.measuredValue})" else "${chk.summaryEn} (${chk.measuredValue})"

            val builder = NotificationCompat.Builder(context, SECURITY_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setPriority(
                    if (soundMode == AlertSoundMode.SILENT) NotificationCompat.PRIORITY_LOW
                    else NotificationCompat.PRIORITY_HIGH
                )

            if (soundMode == AlertSoundMode.SILENT) {
                builder.setSilent(true)
            } else if (soundMode == AlertSoundMode.VIBRATE) {
                builder.setSilent(true)
                triggerShortVibration()
            } else {
                triggerShortVibration()
            }

            nm.notify(2000 + (chk.id.hashCode() and 0x0FFF), builder.build())
        } catch (_: Exception) {
        }
    }

    private fun triggerShortVibration() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(250L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(250L)
                }
            }
        } catch (_: Exception) {
        }
    }

    // =========================================================================
    // F17: Optional Driving Voice Announcements (TextToSpeech, max 1 / 20s)
    // =========================================================================

    fun ensureTtsInitialized(isCs: Boolean) {
        if (ttsInitAttempted) return
        ttsInitAttempted = true
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val targetLocale = if (isCs) Locale("cs", "CZ") else Locale.US
                    tts?.language = targetLocale
                    ttsReady = true
                }
            }
        } catch (_: Throwable) {
            ttsReady = false
        }
    }

    fun speakIfAllowed(text: String, nowElapsedMs: Long, isCs: Boolean) {
        synchronized(this) {
            if (nowElapsedMs - lastVoiceElapsedMs < VOICE_COOLDOWN_MS) return
            lastVoiceElapsedMs = nowElapsedMs
        }
        ensureTtsInitialized(isCs)
        try {
            if (ttsReady) {
                val targetLocale = if (isCs) Locale("cs", "CZ") else Locale.US
                tts?.language = targetLocale
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sec_${nowElapsedMs}")
            }
        } catch (_: Throwable) {
        }
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
        } finally {
            tts = null
            ttsReady = false
            ttsInitAttempted = false
        }
    }
}
