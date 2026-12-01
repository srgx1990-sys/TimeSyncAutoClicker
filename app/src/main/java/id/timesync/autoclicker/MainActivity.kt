package id.timesync.autoclicker

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val activity = this@MainActivity
        setContent {
            val navy = Color(0xFF101827)
            val panel = Color(0xFF1C293B)
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF42D6C5),
                    secondary = Color(0xFF7BA7FF),
                    background = navy,
                    surface = panel,
                    onPrimary = navy,
                    onBackground = Color(0xFFF2F5FA),
                    onSurface = Color(0xFFF2F5FA)
                )
            ) {
                val scope = rememberCoroutineScope()
                var settings by remember { mutableStateOf(SettingsStore.load(activity)) }
                var status by remember { mutableStateOf("Belum tersinkron") }
                var message by remember { mutableStateOf("Sinkronkan waktu sebelum menjalankan jadwal.") }
                var busy by remember { mutableStateOf(false) }
                var scheduleText by remember { mutableStateOf(formatTime(settings.scheduledEpochMs)) }
                fun save(s: ClickSettings) {
                    settings = s
                    SettingsStore.save(activity, s)
                }
                fun setSchedule(value: String) {
                    scheduleText = value
                    val parts = value.split(":")
                    if (parts.size != 3) return
                    val h = parts[0].toIntOrNull() ?: return
                    val m = parts[1].toIntOrNull() ?: return
                    val sec = parts[2].toIntOrNull() ?: return
                    if (h !in 0..23 || m !in 0..59 || sec !in 0..59) return
                    val cal = Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m)
                        set(Calendar.SECOND, sec); set(Calendar.MILLISECOND, 0)
                    }
                    if (cal.timeInMillis <= System.currentTimeMillis()) cal.add(Calendar.DAY_OF_YEAR, 1)
                    save(settings.copy(scheduledEpochMs = cal.timeInMillis))
                    message = "Jadwal disimpan untuk pukul " + formatTime(cal.timeInMillis)
                }
                Surface(Modifier.fillMaxSize(), color = navy) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("TimeSync", style = MaterialTheme.typography.headlineLarge, color = Color(0xFF42D6C5))
                        Text("AUTO CLICKER  •  CONTROL CENTER", style = MaterialTheme.typography.labelMedium, color = Color(0xFF9BAAC0))
                        Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(22.dp)) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Sinkronisasi waktu", style = MaterialTheme.typography.titleLarge)
                                Text(status, color = Color(0xFF42D6C5))
                                Button(
                                    enabled = !busy,
                                    onClick = {
                                        scope.launch {
                                            busy = true
                                            try {
                                                val r = TimeSync.synchronize()
                                                status = "Tersinkron • NTP ${r.ntpOffsetMs} ms • Google ${r.googleOffsetMs} ms"
                                                message = "Waktu acuan siap. Jadwal WAR dapat dijalankan."
                                            } catch (e: Exception) {
                                                status = "Sinkronisasi gagal"
                                                message = e.message ?: "Periksa koneksi internet."
                                            }
                                            busy = false
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(if (busy) "MENYINKRONKAN…" else "SINKRONKAN WAKTU NTP") }
                            }
                        }
                        Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(22.dp)) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Jadwal WAR", style = MaterialTheme.typography.titleLarge)
                                Text("Masukkan jam mulai. Tanggal tidak ditampilkan.", color = Color(0xFF9BAAC0), style = MaterialTheme.typography.bodySmall)
                                OutlinedTextField(
                                    value = scheduleText,
                                    onValueChange = { setSchedule(it) },
                                    label = { Text("Jam mulai (HH:mm:ss)") },
                                    placeholder = { Text("19:59:59") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                NumberField("Offset T1 / refresh (ms)", settings.t1OffsetMs.toString()) { v ->
                                    v.toLongOrNull()?.let { save(settings.copy(t1OffsetMs = it.coerceAtLeast(0L))) }
                                }
                                NumberField("Jeda T1 ke T2 (ms)", settings.t2StartOffsetMs.toString()) { v ->
                                    v.toLongOrNull()?.let { save(settings.copy(t2StartOffsetMs = it.coerceAtLeast(0L))) }
                                }
                                NumberField("Durasi klik T2 (ms)", settings.t2EndOffsetMs.toString()) { v ->
                                    v.toLongOrNull()?.let { save(settings.copy(t2EndOffsetMs = it.coerceAtLeast(0L))) }
                                }
                                NumberField("Interval klik T2 (50–1.000 ms)", settings.intervalMs.toString()) { v ->
                                    v.toLongOrNull()?.let { save(settings.copy(intervalMs = it.coerceIn(50L, 1000L))) }
                                }
                            }
                        }
                        Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(22.dp)) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Kontrol", style = MaterialTheme.typography.titleLarge)
                                Button(onClick = {
                                    if (!Settings.canDrawOverlays(activity)) {
                                        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                                        message = "Izinkan tampil di atas aplikasi lain, lalu tekan BUKA HUD lagi."
                                    } else {
                                        activity.startService(Intent(activity, FloatingHudService::class.java))
                                        message = "Floating HUD diminta untuk dibuka."
                                    }
                                }, modifier = Modifier.fillMaxWidth()) { Text("BUKA FLOATING HUD") }
                                OutlinedButton(onClick = {
                                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                }, modifier = Modifier.fillMaxWidth()) { Text("PENGATURAN AKSESIBILITAS") }
                                Button(onClick = {
                                    when {
                                        !ClockCalibration.isCalibrated() -> message = "Sinkronkan waktu NTP terlebih dahulu."
                                        ClickAccessibilityService.instance == null -> {
                                            message = "Aktifkan TimeSync AutoClicker pada Accessibility."
                                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                        }
                                        else -> {
                                            WarScheduler.start(activity)
                                            message = "Perintah START dikirim ke penjadwal."
                                        }
                                    }
                                }, modifier = Modifier.fillMaxWidth()) { Text("START WAR") }
                                OutlinedButton(onClick = {
                                    WarScheduler.stop()
                                    message = "Proses WAR dihentikan."
                                }, modifier = Modifier.fillMaxWidth()) { Text("STOP WAR") }
                                Text(message, color = Color(0xFFB9C7D9), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text("T1 melakukan satu sentuhan. T2 melakukan sentuhan berulang sesuai interval. Posisi target diatur dengan menggeser penanda pada HUD.", color = Color(0xFF9BAAC0), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    private fun formatTime(epoch: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = epoch }
        return String.format(Locale.US, "%02d:%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), c.get(Calendar.SECOND))
    }
}

@Composable
private fun NumberField(label: String, initial: String, onCommit: (String) -> Unit) {
    var value by remember(label) { mutableStateOf(initial) }
    OutlinedTextField(
        value = value,
        onValueChange = { value = it; onCommit(it) },
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}
