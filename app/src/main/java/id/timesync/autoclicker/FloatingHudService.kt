package id.timesync.autoclicker

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Calendar
import java.util.Locale

class FloatingHudService : Service() {
    private lateinit var windowManager: WindowManager
    private var panel: LinearLayout? = null
    private var clockView: TextView? = null
    private var statusView: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            val now = ClockCalibration.nowEpochMs()
            clockView?.text = formatClock(now)
            statusView?.text = when {
                !ClockCalibration.isCalibrated() -> "NTP BELUM SINKRON"
                WarScheduler.isRunning() && now < SettingsStore.load(this@FloatingHudService).scheduledEpochMs -> "MENUNGGU JADWAL WAR"
                WarScheduler.isRunning() -> "WAR BERJALAN"
                else -> "WAR TIDAK AKTIF"
            }
            handler.postDelayed(this, 100L)
        }
    }

    private fun formatClock(epochMs: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = epochMs }
        return String.format(Locale.US, "%02d:%02d:%02d.%d",
            c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE),
            c.get(Calendar.SECOND), c.get(Calendar.MILLISECOND) / 100)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (panel != null) return START_NOT_STICKY
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                   else WindowManager.LayoutParams.TYPE_PHONE

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 10, 14, 10)
            setBackgroundColor(0xF0182638.toInt())
        }
        val title = TextView(this).apply {
            text = "TIMESYNC WAR"
            textSize = 11f
            setTextColor(0xFF42D6C5.toInt())
        }
        root.addView(title)
        clockView = TextView(this).apply {
            text = formatClock(ClockCalibration.nowEpochMs())
            textSize = 23f
            setTextColor(0xFFFFFFFF.toInt())
        }
        root.addView(clockView)
        statusView = TextView(this).apply {
            text = "SIAP"
            textSize = 10f
            setTextColor(0xFFB9C7D9.toInt())
            setPadding(0, 0, 0, 6)
        }
        root.addView(statusView)

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(Button(this).apply {
            text = "START"
            isAllCaps = false
            setOnClickListener {
                when {
                    !ClockCalibration.isCalibrated() -> statusView?.text = "SINKRONKAN NTP DI APLIKASI"
                    ClickAccessibilityService.instance == null -> statusView?.text = "AKTIFKAN ACCESSIBILITY"
                    WarScheduler.isRunning() -> statusView?.text = "WAR SUDAH AKTIF"
                    WarScheduler.start(this@FloatingHudService) -> statusView?.text = "MENUNGGU JADWAL WAR"
                    else -> statusView?.text = "START GAGAL • CEK PENGATURAN"
                }
            }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        buttons.addView(Button(this).apply {
            text = "STOP"
            isAllCaps = false
            setOnClickListener {
                WarScheduler.stop()
                statusView?.text = "WAR DIHENTIKAN"
            }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(buttons)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 20
            y = 140
        }
        windowManager.addView(root, params)
        panel = root

        // Drag the compact panel by its title row without adding extra controls.
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        title.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX; downRawY = event.rawY
                    startX = params.x; startY = params.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = (startX - (event.rawX - downRawX).toInt()).coerceAtLeast(0)
                    params.y = (startY + (event.rawY - downRawY).toInt()).coerceAtLeast(0)
                    runCatching { windowManager.updateViewLayout(root, params) }
                    true
                }
                else -> false
            }
        }
        handler.removeCallbacks(tick)
        handler.post(tick)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        panel?.let { runCatching { windowManager.removeView(it) } }
        panel = null
        clockView = null
        statusView = null
        super.onDestroy()
    }
}
