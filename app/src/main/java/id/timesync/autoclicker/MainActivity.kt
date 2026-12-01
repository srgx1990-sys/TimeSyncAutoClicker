package id.timesync.autoclicker

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val activity = this@MainActivity
        setContent {
            MaterialTheme {
                val scope = rememberCoroutineScope()
                var settings by remember { mutableStateOf(SettingsStore.load(activity)) }
                var status by remember { mutableStateOf("Belum sinkron") }
                var busy by remember { mutableStateOf(false) }
                fun save(s: ClickSettings) { settings = s; SettingsStore.save(activity, s) }
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("TimeSync AutoClicker", style = MaterialTheme.typography.headlineSmall)
                    Text("Proyek mandiri • dua target • waktu terkalibrasi")
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Sinkronisasi waktu", style = MaterialTheme.typography.titleMedium)
                            Text(status)
                            Button(enabled = !busy, onClick = {
                                scope.launch {
                                    busy = true
                                    status = try {
                                        val r = TimeSync.synchronize()
                                        "NTP offset: ${r.ntpOffsetMs} ms • Pembanding Google NTP: ${r.googleOffsetMs} ms • Selisih: ${r.sourceDifferenceMs} ms"
                                    } catch (e: Exception) { "Sinkronisasi gagal: ${e.message}" }
                                    busy = false
                                }
                            }) { Text(if (busy) "Menyinkronkan…" else "Sinkronkan NTP + time.google.com") }
                        }
                    }
                    OutlinedTextField(
                        value = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(settings.scheduledEpochMs)),
                        onValueChange = { value ->
                            runCatching { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(value)?.time }.getOrNull()?.let {
                                save(settings.copy(scheduledEpochMs = it))
                            }
                        }, label = { Text("Waktu mulai (yyyy-MM-dd HH:mm:ss)") }, modifier = Modifier.fillMaxWidth()
                    )
                    Text("T1 • Refresh", style = MaterialTheme.typography.titleMedium)
                    NumberField("Offset T1 (ms)", settings.t1OffsetMs.toString()) { v -> v.toLongOrNull()?.let { save(settings.copy(t1OffsetMs = it.coerceAtLeast(0L))) } }
                    Text("T2 • Spam klik", style = MaterialTheme.typography.titleMedium)
                    NumberField("Jeda setelah T1 sebelum T2 (ms)", settings.t2StartOffsetMs.toString()) { v -> v.toLongOrNull()?.let { save(settings.copy(t2StartOffsetMs = it.coerceAtLeast(0L))) } }
                    NumberField("Durasi klik T2 (ms)", settings.t2EndOffsetMs.toString()) { v -> v.toLongOrNull()?.let { save(settings.copy(t2EndOffsetMs = it.coerceAtLeast(0L))) } }
                    NumberField("Interval klik (50–1.000 ms)", settings.intervalMs.toString()) { v -> v.toLongOrNull()?.let { save(settings.copy(intervalMs = it.coerceIn(50L, 1000L))) } }
                    Text("Koordinat target (normalisasi 0–1)", style = MaterialTheme.typography.titleMedium)
                    NumberField("T1 X", settings.target1X.toString()) { v -> save(settings.copy(target1X = v.toFloat().coerceIn(0f,1f))) }
                    NumberField("T1 Y", settings.target1Y.toString()) { v -> save(settings.copy(target1Y = v.toFloat().coerceIn(0f,1f))) }
                    NumberField("T2 X", settings.target2X.toString()) { v -> save(settings.copy(target2X = v.toFloat().coerceIn(0f,1f))) }
                    NumberField("T2 Y", settings.target2Y.toString()) { v -> save(settings.copy(target2Y = v.toFloat().coerceIn(0f,1f))) }
                    Button(onClick = {
                        if (!Settings.canDrawOverlays(activity)) {
                            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                        } else activity.startService(Intent(activity, FloatingHudService::class.java))
                    }, modifier = Modifier.fillMaxWidth()) { Text("Buka Floating HUD") }
                    Button(onClick = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }, modifier = Modifier.fillMaxWidth()) { Text("Aktifkan Accessibility Service") }
                    Button(onClick = {
                        if (ClickAccessibilityService.instance == null) {
                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        } else {
                            WarScheduler.start(activity)
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("START") }
                    OutlinedButton(onClick = { WarScheduler.stop() }, modifier = Modifier.fillMaxWidth()) { Text("STOP") }
                    Text("Kompatibilitas: Android 7.0 (API 24) ke atas. Aktifkan Accessibility untuk klik otomatis dan izin overlay untuk HUD. T1 hanya satu klik; setelah jeda yang diatur, T2 mulai klik berulang. Produsen tertentu dapat membatasi proses latar belakang; jangan force-stop aplikasi selama jadwal.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun NumberField(label: String, initial: String, onCommit: (String) -> Unit) {
    var value by remember(label) { mutableStateOf(initial) }
    OutlinedTextField(value = value, onValueChange = { value = it; onCommit(it) },
        label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
}
