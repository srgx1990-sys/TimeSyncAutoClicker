package id.timesync.autoclicker

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.math.abs

data class SyncResult(val ntpOffsetMs: Long, val googleOffsetMs: Long, val sourceDifferenceMs: Long)
private data class NtpSample(val offsetMs: Long, val roundTripMs: Long, val epochAtResponseMs: Long, val elapsedAtResponseMs: Long)

object TimeSync {
    suspend fun synchronize(): SyncResult = withContext(Dispatchers.IO) {
        val pool = queryNtp("pool.ntp.org")
        val google = queryNtp("time.google.com")
        // Prefer the response with the lower measured RTT; absolute offset is not a quality metric.
        val chosen = if (pool.roundTripMs <= google.roundTripMs) pool else google
        ClockCalibration.set(chosen.epochAtResponseMs, chosen.elapsedAtResponseMs)
        SyncResult(pool.offsetMs, google.offsetMs, abs(pool.offsetMs - google.offsetMs))
    }

    private fun queryNtp(host: String): NtpSample {
        val address = InetAddress.getByName(host)
        val request = ByteArray(48)
        request[0] = 0x1B
        DatagramSocket().use { socket ->
            socket.soTimeout = 2500
            val wallT1 = System.currentTimeMillis()
            val monoT1 = SystemClock.elapsedRealtime()
            socket.send(DatagramPacket(request, request.size, address, 123))
            val responseBytes = ByteArray(512)
            val response = DatagramPacket(responseBytes, responseBytes.size)
            socket.receive(response)
            val monoT4 = SystemClock.elapsedRealtime()
            val wallT4 = System.currentTimeMillis()
            require(response.length >= 48) { "Respons NTP tidak lengkap dari $host" }
            val mode = responseBytes[0].toInt() and 0x7
            require(mode == 4 || mode == 5) { "Mode respons NTP tidak valid dari $host" }
            val stratum = responseBytes[1].toInt() and 0xff
            require(stratum in 1..15) { "Server NTP tidak tersinkron dari $host" }
            val sec = read32(responseBytes, 40)
            val frac = read32(responseBytes, 44)
            val serverTransmitMs = ((sec - 2_208_988_800L) * 1000L) + ((frac * 1000L) ushr 32)
            val rtt = (monoT4 - monoT1).coerceAtLeast(0L)
            val midpoint = wallT1 + (wallT4 - wallT1) / 2L
            val offset = serverTransmitMs - midpoint
            return NtpSample(offset, rtt, wallT4 + offset, monoT4)
        }
    }

    private fun read32(b: ByteArray, i: Int): Long =
        ((b[i].toLong() and 0xff) shl 24) or
        ((b[i + 1].toLong() and 0xff) shl 16) or
        ((b[i + 2].toLong() and 0xff) shl 8) or
        (b[i + 3].toLong() and 0xff)
}

object ClockCalibration {
    @Volatile private var baseEpochMs = 0L
    @Volatile private var baseElapsedMs = 0L
    @Volatile private var calibrated = false

    @Synchronized
    fun set(epochAtSyncMs: Long, elapsedAtSyncMs: Long) {
        baseEpochMs = epochAtSyncMs
        baseElapsedMs = elapsedAtSyncMs
        calibrated = true
    }

    fun isCalibrated(): Boolean = calibrated

    // After NTP calibration, time advances only from Android's monotonic elapsed clock.
    fun nowEpochMs(): Long = if (calibrated) {
        baseEpochMs + (SystemClock.elapsedRealtime() - baseElapsedMs)
    } else System.currentTimeMillis()

    fun epochToElapsedMs(epochMs: Long): Long = if (calibrated) {
        baseElapsedMs + (epochMs - baseEpochMs)
    } else {
        SystemClock.elapsedRealtime() + (epochMs - System.currentTimeMillis())
    }
}
