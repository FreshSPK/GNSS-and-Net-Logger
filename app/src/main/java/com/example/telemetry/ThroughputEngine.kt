package com.example.telemetry

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.SystemClock
import android.telephony.TelephonyManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.min

/**
 * T1–T6: Cellular-bound data throughput & passive TrafficStats engine.
 * Active tests ALWAYS bind to the cellular [Network] via [CellularTelemetryEngine.findCellularNetwork]
 * and never silently fall back to Wi-Fi.
 */
data class ThroughputState(
    val isRunning: Boolean = false,
    val mode: String = "IDLE", // IDLE, CBR_DL, CBR_UL, CBR_BOTH, MAX_TEST, IPERF
    val targetKbps: Int = 1000,
    val dlKbps: Float? = null,
    val ulKbps: Float? = null,
    val rttIdleMs: Float? = null,
    val rttLoadedMs: Float? = null,
    val stallMs: Long = 0L,
    val mobileRxKbps: Float? = null,
    val mobileTxKbps: Float? = null,
    val linkDlEstKbps: Int? = null,
    val linkUlEstKbps: Int? = null,
    val totalBytes: Long = 0L,
    val limitBytes: Long = 500L * 1024L * 1024L,
    val stoppedReason: String? = null,
    val serverUsed: String? = null,
    val iperfSummary: String? = null,
    val isOnCellular: Boolean = false,
    val isRoaming: Boolean = false
)

class ThroughputEngine(
    private val context: Context,
    private val scope: CoroutineScope
) {
    /**
     * Pure deterministic token bucket for CBR DL/UL pacing (easily unit-tested).
     */
    class TokenBucket(
        private val rateBytesPerSec: Double,
        private val burstBytes: Double = maxOf(rateBytesPerSec * 0.25, 4096.0)
    ) {
        private var tokens: Double = 0.0
        private var lastRefillMs: Long = -1L

        fun refill(nowMs: Long) {
            if (lastRefillMs < 0L) {
                lastRefillMs = nowMs
                return
            }
            val dtSec = ((nowMs - lastRefillMs).coerceAtLeast(0L)) / 1000.0
            tokens = min(burstBytes, tokens + dtSec * rateBytesPerSec)
            lastRefillMs = nowMs
        }

        fun tryConsume(bytes: Double, nowMs: Long): Boolean {
            refill(nowMs)
            return if (tokens >= bytes) {
                tokens -= bytes
                true
            } else {
                false
            }
        }

        fun availableBytes(nowMs: Long): Double {
            refill(nowMs)
            return tokens
        }

        fun consumeAvailable(maxBytes: Double, nowMs: Long): Int {
            refill(nowMs)
            val take = min(tokens, maxBytes).toInt()
            if (take > 0) tokens -= take.toDouble()
            return take
        }
    }

    private val _state = MutableStateFlow(ThroughputState())
    val state: StateFlow<ThroughputState> = _state.asStateFlow()

    private var passiveJob: Job? = null
    private var activeJob: Job? = null
    private var onActiveStateChanged: ((Boolean) -> Unit)? = null
    private var onSpeedtestWaypoint: ((String) -> Unit)? = null

    private var prevRxBytes: Long = TrafficStats.UNSUPPORTED.toLong()
    private var prevTxBytes: Long = TrafficStats.UNSUPPORTED.toLong()
    private var prevSampleElapsedMs: Long = 0L

    fun setOnActiveStateChanged(listener: (Boolean) -> Unit) {
        onActiveStateChanged = listener
    }

    fun setOnSpeedtestWaypoint(listener: (String) -> Unit) {
        onSpeedtestWaypoint = listener
    }

    fun startPassiveMonitor() {
        if (passiveJob?.isActive == true) return
        prevRxBytes = TrafficStats.getMobileRxBytes()
        prevTxBytes = TrafficStats.getMobileTxBytes()
        prevSampleElapsedMs = SystemClock.elapsedRealtime()
        passiveJob = scope.launch(Dispatchers.Default) {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            while (isActive) {
                delay(1000L)
                val nowElapsed = SystemClock.elapsedRealtime()
                val dtSec = ((nowElapsed - prevSampleElapsedMs) / 1000.0).coerceAtLeast(0.2)
                val rx = TrafficStats.getMobileRxBytes()
                val tx = TrafficStats.getMobileTxBytes()
                val rxKbps = if (rx >= 0L && prevRxBytes >= 0L && rx >= prevRxBytes) {
                    (((rx - prevRxBytes) * 8.0) / dtSec / 1000.0).toFloat()
                } else null
                val txKbps = if (tx >= 0L && prevTxBytes >= 0L && tx >= prevTxBytes) {
                    (((tx - prevTxBytes) * 8.0) / dtSec / 1000.0).toFloat()
                } else null
                prevRxBytes = rx
                prevTxBytes = tx
                prevSampleElapsedMs = nowElapsed

                val cellNet = CellularTelemetryEngine.findCellularNetwork(cm)
                val caps = cellNet?.let { runCatching { cm?.getNetworkCapabilities(it) }.getOrNull() }
                val linkDl = caps?.linkDownstreamBandwidthKbps?.takeIf { it > 0 }
                val linkUl = caps?.linkUpstreamBandwidthKbps?.takeIf { it > 0 }
                val roaming = runCatching { tm?.isNetworkRoaming == true }.getOrDefault(false)

                _state.value = _state.value.copy(
                    mobileRxKbps = rxKbps,
                    mobileTxKbps = txKbps,
                    linkDlEstKbps = linkDl,
                    linkUlEstKbps = linkUl,
                    isOnCellular = cellNet != null,
                    isRoaming = roaming
                )
            }
        }
    }

    fun stopPassiveMonitor() {
        passiveJob?.cancel()
        passiveJob = null
    }

    fun stop(reason: String? = "stopped") {
        val wasRunning = _state.value.isRunning
        activeJob?.cancel()
        activeJob = null
        _state.value = _state.value.copy(
            isRunning = false,
            mode = "IDLE",
            dlKbps = null,
            ulKbps = null,
            stallMs = 0L,
            stoppedReason = reason
        )
        if (wasRunning) onActiveStateChanged?.invoke(false)
    }

    fun startCbr(
        mode: String, // "CBR_DL", "CBR_UL", "CBR_BOTH"
        targetKbps: Int,
        primaryUrl: String,
        backupUrl: String = "",
        dataLimitMb: Int = 500
    ) {
        stop(reason = null)
        val limitBytes = dataLimitMb.coerceIn(10, 10_000).toLong() * 1024L * 1024L
        val safeTarget = targetKbps.coerceIn(64, 50_000)
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val cellNet = CellularTelemetryEngine.findCellularNetwork(cm)
        if (cellNet == null) {
            _state.value = _state.value.copy(
                isRunning = false,
                mode = "IDLE",
                stoppedReason = "no_cellular"
            )
            return
        }
        checkBatterySafety()?.let { reason ->
            _state.value = _state.value.copy(isRunning = false, mode = "IDLE", stoppedReason = reason)
            return
        }

        _state.value = _state.value.copy(
            isRunning = true,
            mode = mode,
            targetKbps = safeTarget,
            totalBytes = 0L,
            limitBytes = limitBytes,
            stoppedReason = null,
            dlKbps = null,
            ulKbps = null,
            stallMs = 0L,
            serverUsed = primaryUrl.trim().ifBlank { DEFAULT_SERVER }
        )
        onActiveStateChanged?.invoke(true)

        activeJob = scope.launch(Dispatchers.IO) {
            val baseUrls = listOf(primaryUrl.trim().ifBlank { DEFAULT_SERVER }, backupUrl.trim())
                .filter { it.isNotBlank() }
                .distinct()
            var totalBytes = 0L
            var stallStartMs = 0L
            val rateBytesPerSec = (safeTarget * 1000.0) / 8.0
            val runDl = mode == "CBR_DL" || mode == "CBR_BOTH"
            val runUl = mode == "CBR_UL" || mode == "CBR_BOTH"
            var urlIndex = 0
            var stopReason: String? = null

            try {
                while (isActive) {
                    val activeCell = CellularTelemetryEngine.findCellularNetwork(cm)
                    if (activeCell == null) {
                        stopReason = "no_cellular"
                        break
                    }
                    checkBatterySafety()?.let {
                        stopReason = it
                        break
                    }
                    if (totalBytes >= limitBytes) {
                        stopReason = "data_limit"
                        break
                    }

                    val baseUrl = baseUrls[urlIndex % baseUrls.size].trimEnd('/')
                    val windowStartMs = SystemClock.elapsedRealtime()
                    var windowDlBytes = 0L
                    var windowUlBytes = 0L

                    val dlRes = if (runDl) {
                        async { runCbrDownloadChunk(activeCell, "$baseUrl/__down?bytes=2000000", rateBytesPerSec, 2500L) }
                    } else null
                    val ulRes = if (runUl) {
                        async { runCbrUploadChunk(activeCell, "$baseUrl/__up", rateBytesPerSec, 2500L) }
                    } else null

                    val dlPair = dlRes?.await()
                    val ulPair = ulRes?.await()

                    if ((runDl && (dlPair == null || !dlPair.first)) && (runUl && (ulPair == null || !ulPair.first))) {
                        urlIndex++
                    } else if (runDl && !runUl && (dlPair == null || !dlPair.first)) {
                        urlIndex++
                    } else if (runUl && !runDl && (ulPair == null || !ulPair.first)) {
                        urlIndex++
                    }

                    windowDlBytes = dlPair?.second ?: 0L
                    windowUlBytes = ulPair?.second ?: 0L
                    totalBytes += windowDlBytes + windowUlBytes

                    val dtSec = ((SystemClock.elapsedRealtime() - windowStartMs) / 1000.0).coerceAtLeast(0.2)
                    val dlKbps = if (runDl) ((windowDlBytes * 8.0) / dtSec / 1000.0).toFloat() else null
                    val ulKbps = if (runUl) ((windowUlBytes * 8.0) / dtSec / 1000.0).toFloat() else null

                    val primaryKbps = dlKbps ?: ulKbps ?: 0f
                    val nowMs = SystemClock.elapsedRealtime()
                    val stalled = primaryKbps < safeTarget * 0.10f
                    val curStallMs = if (stalled) {
                        if (stallStartMs == 0L) stallStartMs = nowMs
                        nowMs - stallStartMs
                    } else {
                        stallStartMs = 0L
                        0L
                    }

                    val rttMs = measureHttpRttMs(activeCell, "$baseUrl/__down?bytes=0")

                    _state.value = _state.value.copy(
                        dlKbps = dlKbps,
                        ulKbps = ulKbps,
                        rttLoadedMs = rttMs,
                        stallMs = curStallMs,
                        totalBytes = totalBytes,
                        serverUsed = baseUrl
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                stopReason = e.message ?: "error"
            } finally {
                val stillCurrent = _state.value.mode == mode
                if (stillCurrent) {
                    _state.value = _state.value.copy(
                        isRunning = false,
                        mode = "IDLE",
                        stoppedReason = stopReason ?: _state.value.stoppedReason
                    )
                    onActiveStateChanged?.invoke(false)
                }
            }
        }
    }

    /**
     * T3: Fast MAX speed test — 10× idle RTT + 4 parallel streams (t0–t3.speed.cloudflare.com).
     */
    fun runMaxSpeedtest(
        primaryUrl: String = DEFAULT_SERVER,
        backupUrl: String = "",
        dataLimitMb: Int = 500
    ) {
        stop(reason = null)
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val cellNet = CellularTelemetryEngine.findCellularNetwork(cm)
        if (cellNet == null) {
            _state.value = _state.value.copy(isRunning = false, mode = "IDLE", stoppedReason = "no_cellular")
            return
        }
        checkBatterySafety()?.let { reason ->
            _state.value = _state.value.copy(isRunning = false, mode = "IDLE", stoppedReason = reason)
            return
        }

        val limitBytes = dataLimitMb.coerceIn(10, 10_000).toLong() * 1024L * 1024L
        _state.value = _state.value.copy(
            isRunning = true,
            mode = "MAX_TEST",
            dlKbps = null,
            ulKbps = null,
            rttIdleMs = null,
            rttLoadedMs = null,
            stallMs = 0L,
            totalBytes = 0L,
            limitBytes = limitBytes,
            stoppedReason = null,
            serverUsed = primaryUrl.trim().ifBlank { DEFAULT_SERVER }
        )
        onActiveStateChanged?.invoke(true)

        activeJob = scope.launch(Dispatchers.IO) {
            var stopReason: String? = null
            try {
                val base = primaryUrl.trim().ifBlank { DEFAULT_SERVER }.trimEnd('/')
                val idleSamples = mutableListOf<Float>()
                repeat(10) {
                    if (!isActive) return@launch
                    measureHttpRttMs(cellNet, "$base/__down?bytes=0")?.let { idleSamples.add(it) }
                    delay(80L)
                }
                val rttIdle = idleSamples.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
                _state.value = _state.value.copy(rttIdleMs = rttIdle)

                val streamHosts = if (base.contains("speed.cloudflare.com", ignoreCase = true)) {
                    listOf(
                        "https://t0.speed.cloudflare.com",
                        "https://t1.speed.cloudflare.com",
                        "https://t2.speed.cloudflare.com",
                        "https://t3.speed.cloudflare.com"
                    )
                } else {
                    listOf(base, base, base, base)
                }

                // 4 parallel DL streams (~6s max)
                val dlStart = SystemClock.elapsedRealtime()
                val dlBytesList = streamHosts.map { host ->
                    async {
                        val fallbackHost = backupUrl.trim().takeIf { it.isNotBlank() }?.trimEnd('/') ?: base
                        val r = downloadUnthrottled(cellNet, "$host/__down?bytes=25000000", 6000L)
                        if (r > 0L) r else downloadUnthrottled(cellNet, "$fallbackHost/__down?bytes=10000000", 4000L)
                    }
                }.awaitAll()
                val dlBytes = dlBytesList.sum()
                val dlSec = ((SystemClock.elapsedRealtime() - dlStart) / 1000.0).coerceAtLeast(0.25)
                val dlKbps = ((dlBytes * 8.0) / dlSec / 1000.0).toFloat()
                val loadedRtt = measureHttpRttMs(cellNet, "$base/__down?bytes=0")

                _state.value = _state.value.copy(
                    dlKbps = dlKbps,
                    rttLoadedMs = loadedRtt,
                    totalBytes = dlBytes
                )

                // 4 parallel UL streams (~5s max)
                val ulStart = SystemClock.elapsedRealtime()
                val ulBytesList = streamHosts.map { host ->
                    async { uploadUnthrottled(cellNet, "$host/__up", 5000L) }
                }.awaitAll()
                val ulBytes = ulBytesList.sum()
                val ulSec = ((SystemClock.elapsedRealtime() - ulStart) / 1000.0).coerceAtLeast(0.25)
                val ulKbps = ((ulBytes * 8.0) / ulSec / 1000.0).toFloat()
                val total = dlBytes + ulBytes

                _state.value = _state.value.copy(
                    ulKbps = ulKbps,
                    totalBytes = total
                )

                val summary = String.format(
                    Locale.US,
                    "DL %.1f / UL %.1f Mb/s | RTT %s ms",
                    dlKbps / 1000f,
                    ulKbps / 1000f,
                    rttIdle?.let { String.format(Locale.US, "%.0f", it) } ?: "—"
                )
                onSpeedtestWaypoint?.invoke(summary)
                stopReason = "completed"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                stopReason = e.message ?: "error"
            } finally {
                if (_state.value.mode == "MAX_TEST") {
                    _state.value = _state.value.copy(
                        isRunning = false,
                        mode = "IDLE",
                        stoppedReason = stopReason
                    )
                    onActiveStateChanged?.invoke(false)
                }
            }
        }
    }

    /**
     * T7: Run an iperf3 TCP/UDP upload test strictly over cellular.
     */
    fun runIperf3(
        host: String,
        port: Int,
        useUdp: Boolean,
        targetKbps: Int
    ) {
        stop(reason = null)
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val cellNet = CellularTelemetryEngine.findCellularNetwork(cm)
        if (cellNet == null) {
            _state.value = _state.value.copy(isRunning = false, mode = "IDLE", stoppedReason = "no_cellular")
            return
        }
        checkBatterySafety()?.let { reason ->
            _state.value = _state.value.copy(isRunning = false, mode = "IDLE", stoppedReason = reason)
            return
        }

        _state.value = _state.value.copy(
            isRunning = true,
            mode = "IPERF",
            targetKbps = targetKbps,
            serverUsed = "$host:$port",
            stoppedReason = null,
            iperfSummary = null
        )
        onActiveStateChanged?.invoke(true)

        activeJob = scope.launch(Dispatchers.IO) {
            try {
                val res = Iperf3Client.runTest(
                    network = cellNet,
                    host = host,
                    basePort = port,
                    useUdp = useUdp,
                    durationSec = 8,
                    targetKbps = targetKbps,
                    onProgress = { kbps, bytes ->
                        _state.value = _state.value.copy(ulKbps = kbps, totalBytes = bytes)
                    }
                )
                _state.value = _state.value.copy(
                    ulKbps = res.ulKbps ?: _state.value.ulKbps,
                    totalBytes = res.bytesTransferred,
                    iperfSummary = res.toCompactSummary(),
                    stoppedReason = if (res.success) "completed" else (res.errorMessage ?: "error")
                )
                if (res.success) {
                    onSpeedtestWaypoint?.invoke(res.toCompactSummary())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    iperfSummary = "iperf3 ERR: ${e.message}",
                    stoppedReason = e.message ?: "error"
                )
            } finally {
                if (_state.value.mode == "IPERF") {
                    _state.value = _state.value.copy(isRunning = false, mode = "IDLE")
                    onActiveStateChanged?.invoke(false)
                }
            }
        }
    }

    private fun checkBatterySafety(): String? {
        return try {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
            val pct = if (level >= 0) (level * 100) / scale else 100
            val tempC = tempTenths / 10f
            when {
                !charging && pct < 15 -> "low_battery"
                tempC > 45f -> "high_temp"
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun runCbrDownloadChunk(
        network: Network,
        urlStr: String,
        rateBytesPerSec: Double,
        durationMs: Long
    ): Pair<Boolean, Long> {
        var conn: HttpURLConnection? = null
        var received = 0L
        return try {
            conn = (network.openConnection(URL(urlStr)) as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                useCaches = false
                setRequestProperty("User-Agent", "GNSS-Net-Logger/1.12")
            }
            if (conn.responseCode !in 200..299) return false to 0L
            val input: InputStream = conn.inputStream
            val bucket = TokenBucket(rateBytesPerSec)
            val buf = ByteArray(16_384)
            val deadline = SystemClock.elapsedRealtime() + durationMs
            while (SystemClock.elapsedRealtime() < deadline) {
                val now = SystemClock.elapsedRealtime()
                val allowed = bucket.consumeAvailable(buf.size.toDouble(), now)
                if (allowed <= 0) {
                    Thread.sleep(10L)
                    continue
                }
                val n = input.read(buf, 0, allowed)
                if (n < 0) break
                received += n
            }
            true to received
        } catch (_: Exception) {
            false to received
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun runCbrUploadChunk(
        network: Network,
        urlStr: String,
        rateBytesPerSec: Double,
        durationMs: Long
    ): Pair<Boolean, Long> {
        var conn: HttpURLConnection? = null
        var sent = 0L
        return try {
            conn = (network.openConnection(URL(urlStr)) as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 5000
                readTimeout = 5000
                setChunkedStreamingMode(8192)
                setRequestProperty("Content-Type", "application/octet-stream")
                setRequestProperty("User-Agent", "GNSS-Net-Logger/1.12")
            }
            val bucket = TokenBucket(rateBytesPerSec)
            val buf = ByteArray(8192)
            val out = conn.outputStream
            val deadline = SystemClock.elapsedRealtime() + durationMs
            while (SystemClock.elapsedRealtime() < deadline) {
                val now = SystemClock.elapsedRealtime()
                val allowed = bucket.consumeAvailable(buf.size.toDouble(), now)
                if (allowed <= 0) {
                    Thread.sleep(10L)
                    continue
                }
                out.write(buf, 0, allowed)
                sent += allowed
            }
            out.flush()
            val ok = conn.responseCode in 200..299
            ok to sent
        } catch (_: Exception) {
            false to sent
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun downloadUnthrottled(network: Network, urlStr: String, maxDurationMs: Long): Long {
        var conn: HttpURLConnection? = null
        var total = 0L
        return try {
            conn = (network.openConnection(URL(urlStr)) as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                useCaches = false
                setRequestProperty("User-Agent", "GNSS-Net-Logger/1.12")
            }
            if (conn.responseCode !in 200..299) return 0L
            val buf = ByteArray(32_768)
            val input = conn.inputStream
            val deadline = SystemClock.elapsedRealtime() + maxDurationMs
            while (SystemClock.elapsedRealtime() < deadline) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
            }
            total
        } catch (_: Exception) {
            total
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun uploadUnthrottled(network: Network, urlStr: String, maxDurationMs: Long): Long {
        var conn: HttpURLConnection? = null
        var total = 0L
        return try {
            conn = (network.openConnection(URL(urlStr)) as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 5000
                readTimeout = 5000
                setChunkedStreamingMode(32_768)
                setRequestProperty("Content-Type", "application/octet-stream")
                setRequestProperty("User-Agent", "GNSS-Net-Logger/1.12")
            }
            val buf = ByteArray(32_768)
            val out = conn.outputStream
            val deadline = SystemClock.elapsedRealtime() + maxDurationMs
            while (SystemClock.elapsedRealtime() < deadline) {
                out.write(buf)
                total += buf.size
            }
            out.flush()
            runCatching { conn.responseCode }
            total
        } catch (_: Exception) {
            total
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun measureHttpRttMs(network: Network, urlStr: String): Float? {
        var conn: HttpURLConnection? = null
        return try {
            val t0 = SystemClock.elapsedRealtimeNanos()
            conn = (network.openConnection(URL(urlStr)) as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                useCaches = false
                setRequestProperty("User-Agent", "GNSS-Net-Logger/1.12")
            }
            val code = conn.responseCode
            runCatching { conn.inputStream.close() }
            if (code in 200..399) {
                ((SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000.0).toFloat()
            } else null
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    companion object {
        const val DEFAULT_SERVER = "https://speed.cloudflare.com"
        const val MB_PER_HOUR_PER_MBPS = 450 // 1 Mbit/s ≈ 450 MB/h

        fun estimateMbPerHour(targetKbps: Int): Double =
            (targetKbps / 1000.0) * MB_PER_HOUR_PER_MBPS
    }
}
