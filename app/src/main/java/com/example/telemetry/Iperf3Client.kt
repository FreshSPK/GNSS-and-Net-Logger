package com.example.telemetry

import android.net.Network
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

/**
 * T7: Pure Kotlin iperf3 3.x client (TCP & UDP) bound strictly to a cellular [Network].
 * No external libraries required.
 */
object Iperf3Client {
    const val CMD_TEST_START: Byte = 1
    const val CMD_TEST_RUNNING: Byte = 2
    const val CMD_TEST_END: Byte = 4
    const val CMD_PARAM_EXCHANGE: Byte = 9
    const val CMD_CREATE_STREAMS: Byte = 10
    const val CMD_SERVER_TERMINATE: Byte = 11
    const val CMD_CLIENT_TERMINATE: Byte = 12
    const val CMD_EXCHANGE_RESULTS: Byte = 13
    const val CMD_DISPLAY_RESULTS: Byte = 14
    const val CMD_IPERF_START: Byte = 15
    const val CMD_IPERF_DONE: Byte = 16
    const val CMD_ACCESS_DENIED: Byte = -1
    const val CMD_SERVER_ERROR: Byte = -2

    const val UDP_COOKIE_CLIENT: Int = 0x36373839
    const val UDP_COOKIE_SERVER: Int = 0x39383736
    const val COOKIE_LENGTH = 37

    data class ServerPreset(
        val label: String,
        val host: String,
        val port: Int
    )

    val PUBLIC_PRESETS = listOf(
        ServerPreset("Online.net (FR)", "ping.online.net", 5201),
        ServerPreset("Bouygues (FR)", "bouygues.iperf.fr", 5200),
        ServerPreset("Hurricane Electric (US)", "iperf.he.net", 5201),
        ServerPreset("Clouvider (UK)", "lon.speedtest.clouvider.net", 5200)
    )

    data class IperfResult(
        val success: Boolean,
        val host: String,
        val portUsed: Int,
        val protocol: String,
        val ulKbps: Float? = null,
        val dlKbps: Float? = null,
        val jitterMs: Double? = null,
        val lossPct: Double? = null,
        val bytesTransferred: Long = 0L,
        val durationSec: Double = 0.0,
        val errorMessage: String? = null
    ) {
        fun toCompactSummary(): String {
            if (!success) return "iperf3 ERR: ${errorMessage ?: "failed"}"
            val rate = ulKbps ?: dlKbps
            val rateStr = rate?.let { String.format(java.util.Locale.US, "%.2f Mb/s", it / 1000f) } ?: "—"
            val extra = buildString {
                if (jitterMs != null) append(String.format(java.util.Locale.US, " jit %.1fms", jitterMs))
                if (lossPct != null) append(String.format(java.util.Locale.US, " loss %.1f%%", lossPct))
            }
            return "iperf3 $protocol ($portUsed): $rateStr$extra"
        }
    }

    /**
     * Generates a 37-byte ASCII cookie terminated by '\0' (iperf3 spec: 36 printable + NUL).
     */
    fun generateCookie(random: SecureRandom = SecureRandom()): ByteArray {
        val alphabet = "abcdefghijklmnopqrstuvwxyz234567"
        val out = ByteArray(COOKIE_LENGTH)
        for (i in 0 until COOKIE_LENGTH - 1) {
            out[i] = alphabet[random.nextInt(alphabet.length)].code.toByte()
        }
        out[COOKIE_LENGTH - 1] = 0
        return out
    }

    /**
     * Encodes an iperf3 UDP header (12 bytes: sec, usec, pcount in big-endian).
     */
    fun encodeUdpHeader(dest: ByteArray, sec: Int, usec: Int, pcount: Int) {
        val bb = ByteBuffer.wrap(dest, 0, minOf(dest.size, 12)).order(ByteOrder.BIG_ENDIAN)
        bb.putInt(sec)
        bb.putInt(usec)
        bb.putInt(pcount)
    }

    /**
     * Decodes an iperf3 UDP header (sec, usec, pcount).
     */
    fun decodeUdpHeader(buf: ByteArray, length: Int = buf.size): Triple<Int, Int, Int>? {
        if (length < 12) return null
        val bb = ByteBuffer.wrap(buf, 0, 12).order(ByteOrder.BIG_ENDIAN)
        return Triple(bb.int, bb.int, bb.int)
    }

    /**
     * Computes packet loss % from received count and highest observed 1-based sequence number.
     */
    fun computeLossPct(receivedCount: Long, highestSeq: Long): Double {
        if (highestSeq <= 0L) return 0.0
        val lost = (highestSeq - receivedCount).coerceAtLeast(0L)
        return (lost.toDouble() / highestSeq.toDouble() * 100.0).coerceIn(0.0, 100.0)
    }

    /**
     * Pure RFC 3550 interarrival jitter estimator (in milliseconds).
     */
    class Rfc3550Jitter {
        private var prevTransitMs: Double? = null
        var jitterMs: Double = 0.0
            private set

        fun update(sendTimeMs: Double, arrivalTimeMs: Double): Double {
            val transit = arrivalTimeMs - sendTimeMs
            val prev = prevTransitMs
            if (prev != null) {
                val d = abs(transit - prev)
                jitterMs += (d - jitterMs) / 16.0
            }
            prevTransitMs = transit
            return jitterMs
        }
    }

    /**
     * Runs an iperf3 upload test bound strictly to [network].
     * Tries up to 3 consecutive ports on [CMD_ACCESS_DENIED] (busy server).
     */
    suspend fun runTest(
        network: Network,
        host: String,
        basePort: Int = 5201,
        useUdp: Boolean = false,
        durationSec: Int = 8,
        targetKbps: Int = 1000,
        onProgress: (ulKbps: Float, bytes: Long) -> Unit = { _, _ -> }
    ): IperfResult = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) {
            return@withContext IperfResult(false, host, basePort, if (useUdp) "UDP" else "TCP", errorMessage = "empty host")
        }
        val portsToTry = listOf(basePort, basePort + 1, basePort + 2).filter { it in 1..65535 }.distinct()
        var lastError = "unreachable"
        for (port in portsToTry) {
            val result = executeSingleAttempt(
                network = network,
                host = cleanHost,
                port = port,
                useUdp = useUdp,
                durationSec = durationSec.coerceIn(3, 60),
                targetKbps = targetKbps.coerceIn(64, 50_000),
                onProgress = onProgress
            )
            if (result.success) return@withContext result
            lastError = result.errorMessage ?: lastError
            if (!lastError.contains("busy", ignoreCase = true) && !lastError.contains("ACCESS_DENIED", ignoreCase = true)) {
                return@withContext result
            }
        }
        IperfResult(false, cleanHost, basePort, if (useUdp) "UDP" else "TCP", errorMessage = lastError)
    }

    private suspend fun executeSingleAttempt(
        network: Network,
        host: String,
        port: Int,
        useUdp: Boolean,
        durationSec: Int,
        targetKbps: Int,
        onProgress: (ulKbps: Float, bytes: Long) -> Unit
    ): IperfResult {
        var ctrlSock: Socket? = null
        var dataTcp: Socket? = null
        var dataUdp: DatagramSocket? = null
        val proto = if (useUdp) "UDP" else "TCP"
        try {
            val addr = network.getByName(host)
            ctrlSock = network.socketFactory.createSocket()
            ctrlSock.soTimeout = 10_000
            ctrlSock.connect(InetSocketAddress(addr, port), 7_000)

            val out = DataOutputStream(ctrlSock.getOutputStream())
            val input = DataInputStream(ctrlSock.getInputStream())
            val cookie = generateCookie()
            out.write(cookie)
            out.flush()

            var bytesSent = 0L
            var startMs = 0L
            var endMs = 0L
            var serverJitterMs: Double? = null
            var serverLossPct: Double? = null
            var serverBps: Double? = null
            val blockSize = if (useUdp) 1200 else 16_384

            while (coroutineContext.isActive) {
                val cmd = input.readByte()
                when (cmd) {
                    CMD_PARAM_EXCHANGE -> {
                        val params = JSONObject().apply {
                            if (useUdp) put("udp", true) else put("tcp", true)
                            put("omit", 0)
                            put("time", durationSec)
                            put("parallel", 1)
                            put("len", blockSize)
                            put("bandwidth", targetKbps.toLong() * 1000L)
                            put("client_version", "3.14")
                        }.toString().toByteArray(Charsets.UTF_8)
                        out.writeInt(params.size)
                        out.write(params)
                        out.flush()
                    }
                    CMD_CREATE_STREAMS -> {
                        if (useUdp) {
                            dataUdp = DatagramSocket().apply {
                                network.bindSocket(this)
                                soTimeout = 3_000
                                connect(InetSocketAddress(addr, port))
                            }
                            val initBuf = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN)
                                .putInt(UDP_COOKIE_CLIENT).array()
                            dataUdp.send(DatagramPacket(initBuf, initBuf.size))
                            val reply = ByteArray(4)
                            runCatching { dataUdp.receive(DatagramPacket(reply, reply.size)) }
                        } else {
                            dataTcp = network.socketFactory.createSocket()
                            dataTcp.soTimeout = 10_000
                            dataTcp.connect(InetSocketAddress(addr, port), 7_000)
                            dataTcp.getOutputStream().write(cookie)
                            dataTcp.getOutputStream().flush()
                        }
                    }
                    CMD_TEST_START -> { /* wait for TEST_RUNNING */ }
                    CMD_TEST_RUNNING -> {
                        startMs = System.currentTimeMillis()
                        val deadlineMs = startMs + durationSec * 1000L
                        val bucket = ThroughputEngine.TokenBucket((targetKbps * 1000.0) / 8.0)
                        val payload = ByteArray(blockSize)
                        var seq = 1
                        var lastReportMs = startMs

                        while (coroutineContext.isActive && System.currentTimeMillis() < deadlineMs) {
                            val now = System.currentTimeMillis()
                            if (bucket.tryConsume(blockSize.toDouble(), now)) {
                                if (useUdp && dataUdp != null) {
                                    val sec = (now / 1000L).toInt()
                                    val usec = ((now % 1000L) * 1000L).toInt()
                                    encodeUdpHeader(payload, sec, usec, seq++)
                                    dataUdp.send(DatagramPacket(payload, payload.size))
                                } else if (dataTcp != null) {
                                    dataTcp.getOutputStream().write(payload)
                                }
                                bytesSent += blockSize
                            } else {
                                kotlinx.coroutines.delay(5L)
                            }
                            if (now - lastReportMs >= 500L) {
                                val elapsedSec = ((now - startMs) / 1000.0).coerceAtLeast(0.1)
                                val kbps = ((bytesSent * 8.0) / elapsedSec / 1000.0).toFloat()
                                onProgress(kbps, bytesSent)
                                lastReportMs = now
                            }
                        }
                        endMs = System.currentTimeMillis()
                        out.writeByte(CMD_TEST_END.toInt())
                        out.flush()
                    }
                    CMD_EXCHANGE_RESULTS -> {
                        val elapsedSec = ((if (endMs > startMs) endMs - startMs else 1000L) / 1000.0).coerceAtLeast(0.1)
                        val clientJson = JSONObject().apply {
                            put("cpu_util_total", 0.0)
                            put("cpu_util_user", 0.0)
                            put("cpu_util_system", 0.0)
                            put("sender_has_retransmits", -1)
                            put(
                                "streams",
                                org.json.JSONArray().put(
                                    JSONObject().apply {
                                        put("id", 1)
                                        put("bytes", bytesSent)
                                        put("retransmits", -1)
                                        put("jitter", 0.0)
                                        put("errors", 0)
                                        put("packets", (bytesSent / blockSize).coerceAtLeast(1L))
                                        put("start_time", 0.0)
                                        put("end_time", elapsedSec)
                                    }
                                )
                            )
                        }.toString().toByteArray(Charsets.UTF_8)
                        out.writeInt(clientJson.size)
                        out.write(clientJson)
                        out.flush()

                        val srvLen = input.readInt()
                        if (srvLen in 1..65_536) {
                            val srvBytes = ByteArray(srvLen)
                            input.readFully(srvBytes)
                            runCatching {
                                val obj = JSONObject(String(srvBytes, Charsets.UTF_8))
                                val sArr = obj.optJSONArray("streams")
                                val s0 = sArr?.optJSONObject(0)
                                if (s0 != null) {
                                    val sb = s0.optLong("bytes", -1L)
                                    val endT = s0.optDouble("end_time", elapsedSec).coerceAtLeast(0.1)
                                    if (sb > 0L) serverBps = (sb * 8.0) / endT
                                    val jitSec = s0.optDouble("jitter", Double.NaN)
                                    if (jitSec.isFinite() && jitSec >= 0.0) serverJitterMs = jitSec * 1000.0
                                    val errs = s0.optLong("errors", -1L)
                                    val pkts = s0.optLong("packets", -1L)
                                    if (errs >= 0L && pkts > 0L) {
                                        serverLossPct = (errs.toDouble() / pkts.toDouble() * 100.0).coerceIn(0.0, 100.0)
                                    }
                                }
                            }
                        }
                    }
                    CMD_DISPLAY_RESULTS -> {
                        out.writeByte(CMD_IPERF_DONE.toInt())
                        out.flush()
                        val elapsedSec = ((if (endMs > startMs) endMs - startMs else durationSec * 1000L) / 1000.0).coerceAtLeast(0.1)
                        val kbps = ((serverBps ?: ((bytesSent * 8.0) / elapsedSec)) / 1000.0).toFloat()
                        return IperfResult(
                            success = true,
                            host = host,
                            portUsed = port,
                            protocol = proto,
                            ulKbps = kbps,
                            jitterMs = serverJitterMs,
                            lossPct = serverLossPct,
                            bytesTransferred = bytesSent,
                            durationSec = elapsedSec
                        )
                    }
                    CMD_ACCESS_DENIED -> {
                        return IperfResult(false, host, port, proto, errorMessage = "ACCESS_DENIED (server busy)")
                    }
                    CMD_SERVER_ERROR -> {
                        return IperfResult(false, host, port, proto, errorMessage = "SERVER_ERROR")
                    }
                    CMD_SERVER_TERMINATE -> {
                        val elapsedSec = ((if (endMs > startMs) endMs - startMs else 1000L) / 1000.0).coerceAtLeast(0.1)
                        val kbps = if (bytesSent > 0L) ((bytesSent * 8.0) / elapsedSec / 1000.0).toFloat() else null
                        return IperfResult(
                            success = kbps != null,
                            host = host,
                            portUsed = port,
                            protocol = proto,
                            ulKbps = kbps,
                            bytesTransferred = bytesSent,
                            durationSec = elapsedSec,
                            errorMessage = if (kbps == null) "server terminated" else null
                        )
                    }
                }
            }
            return IperfResult(false, host, port, proto, errorMessage = "cancelled")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return IperfResult(false, host, port, proto, errorMessage = e.message ?: e.javaClass.simpleName)
        } finally {
            runCatching { dataTcp?.close() }
            runCatching { dataUdp?.close() }
            runCatching { ctrlSock?.close() }
        }
    }
}
