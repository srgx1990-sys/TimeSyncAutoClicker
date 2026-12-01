package id.timesync.autoclicker

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import java.util.Locale
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class FloatingHudService : Service() {
    private lateinit var wm: WindowManager
    private val views = mutableListOf<android.view.View>()
    private val clockHandler = Handler(Looper.getMainLooper())
    private var clockView: TextView? = null
    private val clockTick = object : Runnable {
        override fun run() {
            clockView?.text = formatClock(ClockCalibration.nowEpochMs())
            clockHandler.postDelayed(this, 100L)
        }
    }
    private fun formatClock(epochMs: Long): String {
        val c = java.util.Calendar.getInstance().apply { timeInMillis = epochMs }
        return String.format(Locale.US, "%02d:%02d:%02d.%d", c.get(java.util.Calendar.HOUR_OF_DAY),
            c.get(java.util.Calendar.MINUTE), c.get(java.util.Calendar.SECOND), c.get(java.util.Calendar.MILLISECOND) / 100)
    }
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (views.isNotEmpty()) return START_STICKY
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                   else WindowManager.LayoutParams.TYPE_PHONE

        lateinit var mini: TextView
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 14, 18, 14)
            setBackgroundColor(0xEE20242B.toInt())
        }
        clockView = TextView(this).apply { text = formatClock(ClockCalibration.nowEpochMs()); setTextColor(0xFF66D9FF.toInt()); textSize = 20f }
        panel.addView(clockView)
        panel.addView(TextView(this).apply {
            val cfg = SettingsStore.load(this@FloatingHudService)
            text = "Jeda ${cfg.t2StartOffsetMs} ms  •  T2 ${cfg.intervalMs} ms"
            setTextColor(-1); textSize = 12f
        })
        panel.addView(Button(this).apply { text = "START"; setOnClickListener { WarScheduler.start(this@FloatingHudService) } })
        panel.addView(Button(this).apply { text = "STOP"; setOnClickListener { WarScheduler.stop() } })
        panel.addView(Button(this).apply { text = "MINIMALKAN"; setOnClickListener {
            panel.visibility = android.view.View.GONE
            mini.visibility = android.view.View.VISIBLE
        } })
        val panelParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 24; y = 160 }
        wm.addView(panel, panelParams)
        views.add(panel)
        clockHandler.removeCallbacks(clockTick)
        clockHandler.post(clockTick)

        mini = TextView(this).apply {
            text = "TS • HUD"
            textSize = 12f
            setTextColor(-1)
            setPadding(16, 12, 16, 12)
            setBackgroundColor(0xEE1565C0.toInt())
            setOnClickListener { visibility = android.view.View.GONE; panel.visibility = android.view.View.VISIBLE }
        }
        val miniParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 24; y = 160 }
        wm.addView(mini, miniParams)
        mini.visibility = android.view.View.GONE
        views.add(mini)

        addDraggableMarker("T1", true, type)
        addDraggableMarker("T2", false, type)
        return START_STICKY
    }

    private fun addDraggableMarker(label: String, first: Boolean, type: Int) {
        val s = SettingsStore.load(this)
        val marker = TextView(this).apply {
            text = label
            textSize = 14f
            setTextColor(-1)
            setPadding(14, 10, 14, 10)
            setBackgroundColor(if (first) 0xEE008577.toInt() else 0xEED84315.toInt())
        }
        val dm = resources.displayMetrics
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = ((if (first) s.target1X else s.target2X) * dm.widthPixels).toInt().coerceIn(0, dm.widthPixels - 60)
            y = ((if (first) s.target1Y else s.target2Y) * dm.heightPixels).toInt().coerceIn(0, dm.heightPixels - 60)
        }
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        marker.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startX = params.x; startY = params.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = (startX + event.rawX - downX).toInt().coerceIn(0, dm.widthPixels - 60)
                    params.y = (startY + event.rawY - downY).toInt().coerceIn(0, dm.heightPixels - 60)
                    wm.updateViewLayout(marker, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val nx = (params.x.toFloat() / dm.widthPixels).coerceIn(0f, 1f)
                    val ny = (params.y.toFloat() / dm.heightPixels).coerceIn(0f, 1f)
                    val old = SettingsStore.load(this)
                    SettingsStore.save(this, if (first) old.copy(target1X = nx, target1Y = ny) else old.copy(target2X = nx, target2Y = ny))
                    true
                }
                else -> false
            }
        }
        wm.addView(marker, params)
        views.add(marker)
    }

    override fun onDestroy() {
        clockHandler.removeCallbacks(clockTick)
        clockView = null
        views.forEach { runCatching { wm.removeView(it) } }
        views.clear()
        super.onDestroy()
    }
}
