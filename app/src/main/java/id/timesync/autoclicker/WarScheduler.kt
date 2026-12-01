package id.timesync.autoclicker

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

object WarScheduler {
    private val running = AtomicBoolean(false)
    private var job: Job? = null

    fun start(context: Context) {
        if (!ClockCalibration.isCalibrated()) return
        if (!running.compareAndSet(false, true)) return
        val app = context.applicationContext
        val s = SettingsStore.load(app)
        val accessibility = ClickAccessibilityService.instance
        if (accessibility == null) {
            running.set(false)
            return
        }
        val safeInterval = s.intervalMs.coerceIn(50L, 1000L)
        val safeDelay = s.t2StartOffsetMs.coerceAtLeast(0L)
        val safeDuration = s.t2EndOffsetMs.coerceAtLeast(0L)
        job = CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val baseElapsed = ClockCalibration.epochToElapsedMs(s.scheduledEpochMs)
                val t1At = baseElapsed + s.t1OffsetMs.coerceAtLeast(0L)
                // T2 is explicitly chained after the single T1 refresh tap.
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
                    if (now >= t2Start && now <= t2End && now >= nextT2) {
                        accessibility.tapNormalized(s.target2X, s.target2Y)
                        nextT2 += safeInterval
                    }
                    if (now > t2End && t1Done) break
                    val nextEvent = when {
                        !t1Done && now < t1At -> t1At
                        now < t2Start -> minOf(t1At.takeIf { !t1Done } ?: t2Start, t2Start)
                        else -> nextT2
                    }
                    val wait = (nextEvent - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                    if (wait > 2L) delay(wait - 1L) else yield()
                }
            } finally { running.set(false) }
        }
    }
    fun stop() { running.set(false); job?.cancel(); job = null }
    fun isRunning() = running.get()
}
