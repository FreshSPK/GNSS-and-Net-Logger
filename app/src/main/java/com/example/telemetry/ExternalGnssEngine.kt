package com.example.telemetry

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.model.ExternalGnssState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID

data class PairedBluetoothDeviceInfo(
    val name: String,
    val address: String
)

/**
 * F6: External Bluetooth SPP NMEA GNSS receiver client (u-blox, Garmin GLO, etc.).
 * Supplies reference latitude, longitude, and UTC timestamp to SecurityAnalyzer (`gnss_external_ref`).
 */
class ExternalGnssEngine(
    private val context: Context,
    private val scope: CoroutineScope
) {
    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    private val _state = MutableStateFlow(ExternalGnssState())
    val state: StateFlow<ExternalGnssState> = _state.asStateFlow()

    private var readerJob: Job? = null
    @Volatile
    private var activeAddress: String = ""
    @Volatile
    private var activeName: String = ""

    fun hasBluetoothConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun listPairedDevices(): List<PairedBluetoothDeviceInfo> {
        if (!hasBluetoothConnectPermission()) return emptyList()
        return try {
            val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter: BluetoothAdapter = bm?.adapter ?: return emptyList()
            if (!adapter.isEnabled) return emptyList()
            adapter.bondedDevices.orEmpty()
                .map { dev ->
                    PairedBluetoothDeviceInfo(
                        name = dev.name ?: dev.address ?: "BT GNSS",
                        address = dev.address ?: ""
                    )
                }
                .filter { it.address.isNotBlank() }
                .sortedBy { it.name }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    fun configure(enabled: Boolean, address: String, deviceName: String) {
        if (!enabled || address.isBlank()) {
            stop()
            _state.value = ExternalGnssState(
                isEnabled = false,
                deviceAddress = address,
                deviceName = deviceName
            )
            return
        }
        if (readerJob?.isActive == true && activeAddress == address) {
            return
        }
        stop()
        activeAddress = address
        activeName = deviceName
        if (!hasBluetoothConnectPermission()) {
            _state.value = ExternalGnssState(
                isEnabled = true,
                isConnected = false,
                deviceAddress = address,
                deviceName = deviceName,
                lastError = "BLUETOOTH_CONNECT permission missing"
            )
            return
        }

        readerJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                var socket: BluetoothSocket? = null
                try {
                    _state.update {
                        it.copy(
                            isEnabled = true,
                            isConnected = false,
                            deviceAddress = address,
                            deviceName = deviceName,
                            lastError = null
                        )
                    }
                    val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                    val adapter = bm?.adapter ?: throw IllegalStateException("Bluetooth unavailable")
                    val device: BluetoothDevice = adapter.getRemoteDevice(address)
                    socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                    try { adapter.cancelDiscovery() } catch (_: Throwable) {}
                    socket.connect()

                    _state.update {
                        it.copy(isConnected = true, lastError = null)
                    }

                    val reader = BufferedReader(InputStreamReader(socket.inputStream, Charsets.US_ASCII))
                    while (isActive) {
                        val line = reader.readLine() ?: break
                        processNmeaLine(line)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    _state.update {
                        it.copy(
                            isConnected = false,
                            lastError = t.message ?: "BT connection failed"
                        )
                    }
                } finally {
                    try { socket?.close() } catch (_: Throwable) {}
                }
                delay(5_000L)
            }
        }
    }

    fun stop() {
        readerJob?.cancel()
        readerJob = null
        activeAddress = ""
        _state.update { it.copy(isConnected = false) }
    }

    /**
     * Parses a single NMEA line (exposed internal for unit testing).
     */
    internal fun processNmeaLine(rawLine: String) {
        val line = rawLine.trim()
        if (!GnssTelemetryEngine.isValidNmeaChecksum(line)) return
        val body = line.substringBefore('*')
        val tokens = body.split(',')
        if (tokens.isEmpty()) return

        when {
            tokens[0].endsWith("GGA") && tokens.size > 11 -> {
                val fixQ = tokens[6].toIntOrNull() ?: 0
                if (fixQ <= 0) return
                val latLon = GnssTelemetryEngine.parseNmeaLatLon(tokens[2], tokens[3], tokens[4], tokens[5]) ?: return
                val utcMillisOfDay = GnssTelemetryEngine.parseNmeaUtcMillisOfDay(tokens[1])
                val fullUtc = utcMillisOfDay?.let { resolveTodayUtcMs(it) }
                val sats = tokens[7].toIntOrNull() ?: 0
                val hdop = tokens[8].toFloatOrNull()
                _state.update { cur ->
                    cur.copy(
                        latitude = latLon.first,
                        longitude = latLon.second,
                        utcMs = fullUtc ?: cur.utcMs,
                        satellitesUsed = sats,
                        hdop = hdop ?: cur.hdop,
                        lastUpdateElapsedMs = SystemClock.elapsedRealtime()
                    )
                }
            }
            tokens[0].endsWith("RMC") && tokens.size >= 10 && tokens[2] == "A" -> {
                val latLon = GnssTelemetryEngine.parseNmeaLatLon(tokens[3], tokens[4], tokens[5], tokens[6]) ?: return
                val utcMs = parseRmcUtc(tokens[1], tokens[9])
                    ?: GnssTelemetryEngine.parseNmeaUtcMillisOfDay(tokens[1])?.let { resolveTodayUtcMs(it) }
                _state.update { cur ->
                    cur.copy(
                        latitude = latLon.first,
                        longitude = latLon.second,
                        utcMs = utcMs ?: cur.utcMs,
                        lastUpdateElapsedMs = SystemClock.elapsedRealtime()
                    )
                }
            }
        }
    }

    private fun resolveTodayUtcMs(millisOfDay: Long): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val dayStart = cal.timeInMillis
        val candidate = dayStart + millisOfDay
        val now = System.currentTimeMillis()
        return when {
            candidate - now > 43_200_000L -> candidate - 86_400_000L
            now - candidate > 43_200_000L -> candidate + 86_400_000L
            else -> candidate
        }
    }

    private fun parseRmcUtc(timeRaw: String, dateRaw: String): Long? {
        val millisOfDay = GnssTelemetryEngine.parseNmeaUtcMillisOfDay(timeRaw) ?: return null
        val d = dateRaw.trim()
        if (d.length != 6) return null
        val day = d.substring(0, 2).toIntOrNull() ?: return null
        val month = d.substring(2, 4).toIntOrNull() ?: return null
        val year2 = d.substring(4, 6).toIntOrNull() ?: return null
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(Calendar.YEAR, 2000 + year2)
            set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
            set(Calendar.DAY_OF_MONTH, day.coerceIn(1, 31))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis + millisOfDay
    }
}
