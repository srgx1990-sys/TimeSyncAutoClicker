package id.timesync.autoclicker

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

object WarScheduler {
    private val running = AtomicBoolean(false)
    @Volatile private var job: Job? = null

    fun start(context: Context): Boolean {
        if (!ClockCalibration.isCalibrated()) return false
        if (!running.compareAndSet(false, true)) return false
        val app = context.applicationContext
        val s = SettingsStore.load(app)
        val accessibility = ClickAccessibilityService.instance
        if (accessibility == null) {
            running.set(false)
            return false
        }

        val safeInterval = s.intervalMs.coerceIn(50L, 1000L)
        val safeDelay = s.t2StartOffsetMs.coerceAtLeast(0L)
        val safeDuration = s.t2EndOffsetMs.coerceAtLeast(1L)
        job = CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                // The scheduled wall-clock instant is converted through the NTP/monotonic calibration.
                val scheduledElapsed = ClockCalibration.epochToElapsedMs(s.scheduledEpochMs)
                val t1At = scheduledElapsed + s.t1OffsetMs.coerceAtLeast(0L)
                val t2Start = t1At + safeDelay
                val t2End = t2Start + safeDuration
                var t1Done = false
                var nextT2 = t2Start

                while (isActive && running.get()) {
                    val now = SystemClock.elapsedRealtime()
                    if (!t1Done && now >= t1At) {
                        accessibility.tapNormalized(s.target1X, s.target1Y)
                        t1Done = true
                    }
                    if (t1Done && now >= t2Start && now <= t2End && now >= nextT2) {
                        accessibility.tapNormalized(s.target2X, s.target2Y)
                        nextT2 += safeInterval
                    }
                    if (t1Done && now > t2End) break

                    val nextEvent = when {
                        !t1Done -> t1At
                        now < t2Start -> t2Start
                        else -> minOf(nextT2, t2End + 1L)
                    }
                    val wait = (nextEvent - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                    if (wait > 2L) delay(wait - 1L) else yield()
                }
            } finally {
                running.set(false)
            }
        }
        return true
    }

    fun stop() {
        running.set(false)
        job?.cancel()
        job = null
    }

    fun isRunning(): Boolean = running.get()
}
