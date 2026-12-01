package id.timesync.autoclicker

import android.content.Context

data class ClickSettings(
    val target1X: Float = 0.50f,
    val target1Y: Float = 0.50f,
    val target2X: Float = 0.60f,
    val target2Y: Float = 0.60f,
    val t1OffsetMs: Long = 0L,
    val t2StartOffsetMs: Long = 500L,
    val t2EndOffsetMs: Long = 5000L,
    val intervalMs: Long = 100L,
    val scheduledEpochMs: Long = System.currentTimeMillis() + 60_000L
)

object SettingsStore {
    private const val PREF = "timesync_settings"
    fun load(context: Context): ClickSettings {
        val p = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        return ClickSettings(
            p.getFloat("t1x", .50f), p.getFloat("t1y", .50f),
            p.getFloat("t2x", .60f), p.getFloat("t2y", .60f),
            p.getLong("t1off", 0L), p.getLong("t2start", 500L),
            p.getLong("t2end", 5000L), p.getLong("interval", 100L),
            p.getLong("scheduled", System.currentTimeMillis() + 60_000L)
        )
    }
    fun save(context: Context, s: ClickSettings) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putFloat("t1x", s.target1X).putFloat("t1y", s.target1Y)
            .putFloat("t2x", s.target2X).putFloat("t2y", s.target2Y)
            .putLong("t1off", s.t1OffsetMs).putLong("t2start", s.t2StartOffsetMs)
            .putLong("t2end", s.t2EndOffsetMs).putLong("interval", s.intervalMs)
            .putLong("scheduled", s.scheduledEpochMs).apply()
    }
}
