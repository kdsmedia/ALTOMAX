package com.altomedia.altomax

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.altomedia.altomax.audio.AudioEngine
import com.altomedia.altomax.audio.AudioRoute
import com.altomedia.altomax.audio.ConnectionMonitor
import com.altomedia.altomax.model.AppState
import com.altomedia.altomax.ui.EffectsScreen
import com.altomedia.altomax.ui.NavBar
import com.altomedia.altomax.ui.Palette
import com.altomedia.altomax.ui.PresetsScreen
import com.altomedia.altomax.ui.SettingsScreen
import com.altomedia.altomax.ui.actionButton
import com.altomedia.altomax.ui.darkDialog
import com.altomedia.altomax.ui.dialogBody
import com.altomedia.altomax.ui.dialogButtonRow
import com.altomedia.altomax.ui.dialogPanel
import com.altomedia.altomax.ui.dialogTitle
import com.altomedia.altomax.ui.dp

class MainActivity : AppCompatActivity() {

    private lateinit var content: FrameLayout
    private lateinit var nav: NavBar
    private lateinit var effects: EffectsScreen
    private lateinit var presets: PresetsScreen
    private lateinit var settings: SettingsScreen
    private lateinit var monitor: ConnectionMonitor

    private val handler = Handler(Looper.getMainLooper())
    private var lastDeviceSig = ""
    private var restarting = false
    private var currentTab = 0
    private var pendingConnect = false
    private var lastReady = false

    private var lastRunning = false
    private val ticker = object : Runnable {
        override fun run() {
            if (currentTab == 2) settings.refreshLive()
            val nowRunning = AudioEngine.isRunning()
            if (nowRunning != lastRunning) {
                lastRunning = nowRunning
                updateAll()
                if (!nowRunning) {
                    val err = AudioEngine.status().error
                    if (!err.isNullOrBlank()) {
                        Toast.makeText(this@MainActivity, err, Toast.LENGTH_LONG).show()
                    }
                }
            }
            handler.postDelayed(this, 120)
        }
    }

    private val stateListener: () -> Unit = {
        if (::effects.isInitialized) effects.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppState.init(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Palette.BG)
        }

        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        nav = NavBar(this) { index -> showTab(index) }
        root.addView(nav, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(66f)))

        effects = EffectsScreen(this)
        presets = PresetsScreen(this)
        settings = SettingsScreen(this)
        content.addView(effects, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        content.addView(presets, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        content.addView(settings, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        effects.onConnectClick = { connectPressed() }
        effects.onRecheck = { recheckDevices(true) }
        effects.onOpenPresets = { showTab(1) }
        presets.onPresetLoaded = {
            effects.refresh()
            showTab(0)
        }
        settings.onConnectClick = { connectPressed() }
        settings.onRecheck = { recheckDevices(true) }
        settings.onAudioRestart = { restartIfRunning() }

        setContentView(root)
        applyInsets(root)

        monitor = ConnectionMonitor(this) { onDevicesChanged() }
        monitor.start()
        AppState.addListener(stateListener)
        showTab(0)
    }

    private fun applyInsets(root: View) {
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }

    private fun showTab(index: Int) {
        currentTab = index
        effects.visibility = if (index == 0) View.VISIBLE else View.GONE
        presets.visibility = if (index == 1) View.VISIBLE else View.GONE
        settings.visibility = if (index == 2) View.VISIBLE else View.GONE
        nav.select(index)
        when (index) {
            0 -> effects.refresh()
            1 -> presets.refresh()
            2 -> settings.refresh()
        }
    }

    // ------------------------------------------------------------------ audio

    private fun connectPressed() {
        if (AudioEngine.isRunning()) {
            AudioEngine.stop()
            updateAll()
            Toast.makeText(this, "Audio diputuskan", Toast.LENGTH_SHORT).show()
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            pendingConnect = true
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC)
            return
        }
        var info = detect()
        if (!info.ready && (AppState.inputSource != 0 || AppState.outputRoute != 0)) {
            // A stale HEADSET/MIC HP/SPEAKER choice must not block detection.
            AppState.updateAudioSettings(inputSource = 0, outputRoute = 0)
            info = detect()
        }
        if (info.ready) {
            startAudio()
        } else {
            showNotDetectedDialog(info)
        }
    }

    private fun startAudio() {
        val ok = AudioEngine.start(this)
        if (!ok) {
            val err = AudioEngine.status().error ?: "Audio gagal dimulai"
            showErrorDialog(err)
        } else {
            lastDeviceSig = deviceSignature()
            lastReady = detect().ready
            val st = AudioEngine.status()
            Toast.makeText(
                this,
                if (st.headsetInput) "Audio aktif • ${st.inputName}" else "Audio aktif • mic bawaan",
                Toast.LENGTH_SHORT
            ).show()
        }
        updateAll()
    }

    private fun restartIfRunning() {
        if (!AudioEngine.isRunning()) {
            updateAll()
            return
        }
        restarting = true
        AudioEngine.restart(this)
        lastDeviceSig = deviceSignature()
        lastReady = detect().ready
        restarting = false
        updateAll()
    }

    private fun detect(): AudioRoute.Info =
        AudioRoute.detect(this, AppState.inputSource, AppState.outputRoute)

    private fun deviceSignature(): String {
        val info = detect()
        return "${info.input?.id}:${info.output?.id}:${AppState.sampleRate}:${AppState.bufferMode}"
    }

    private fun onDevicesChanged() {
        val info = detect()
        effects.updateConnection(info, AudioEngine.isRunning(), AudioEngine.status().error)
        settings.setConnection(info)
        if (AudioEngine.isRunning() && !restarting) {
            if (lastReady && !info.ready) {
                AudioEngine.stop()
                updateAll()
                Toast.makeText(this, "Headset terlepas — audio dihentikan. Colok lagi lalu HUBUNGKAN.", Toast.LENGTH_LONG).show()
                return
            }
            val sig = deviceSignature()
            if (sig != lastDeviceSig) {
                lastDeviceSig = sig
                handler.postDelayed({
                    if (AudioEngine.isRunning()) {
                        restarting = true
                        AudioEngine.restart(this)
                        restarting = false
                        updateAll()
                    }
                }, 420)
            }
        } else {
            updateAll()
        }
    }

    private fun recheckDevices(showToast: Boolean) {
        val info = detect()
        effects.updateConnection(info, AudioEngine.isRunning(), AudioEngine.status().error)
        settings.setConnection(info)
        if (showToast) {
            val msg = when {
                AudioEngine.isRunning() -> "Audio aktif • ${info.inputLabel}"
                info.ready -> "Headset terdeteksi • ${info.inputLabel}"
                else -> info.warning ?: "Headset belum terdeteksi"
            }
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateAll() {
        val info = detect()
        val st = AudioEngine.status()
        effects.updateConnection(info, st.running, st.error)
        settings.setConnection(info)
        settings.refreshLive()
        effects.refresh()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_MIC) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                if (pendingConnect) {
                    pendingConnect = false
                    connectPressed()
                }
            } else {
                showErrorDialog("Izin mikrofon diperlukan untuk menerima sinyal audio dari mikrofon headset.")
            }
        }
    }

    // ------------------------------------------------------------------ dialogs

    private fun showNotDetectedDialog(info: AudioRoute.Info) {
        val panel = dialogPanel()
        panel.addView(dialogTitle("HEADSET BELUM TERDETEKSI"))
        panel.addView(
            dialogBody(
                "${info.warning ?: "Headset belum terdeteksi."}\n\n" +
                    "1. Pakai headset 4-pole / 4 kontak (jack 3.5 mm TRRS).\n" +
                    "2. Colok headset ke jack headset HP.\n" +
                    "3. Pastikan mikrofon headset berfungsi.\n\n" +
                    "Tanpa headset, aplikasi memakai mic + speaker HP dan berisiko feedback.\n\n" +
                    "INPUT: ${info.inputLabel}\nOUTPUT: ${info.outputLabel}"
            )
        )
        val dialog = darkDialog(panel)
        val cancel = actionButton(this, "BATAL", false, 42)
        val again = actionButton(this, "AUTO + CEK", false, 42)
        val proceed = actionButton(this, "TETAP HUBUNGKAN", true, 42)
        cancel.setOnClickListener { dialog.dismiss() }
        again.setOnClickListener {
            dialog.dismiss()
            AppState.updateAudioSettings(inputSource = 0, outputRoute = 0)
            recheckDevices(true)
            val fresh = detect()
            if (fresh.ready) startAudio() else handler.postDelayed({ showNotDetectedDialog(detect()) }, 250)
        }
        proceed.setOnClickListener {
            dialog.dismiss()
            startAudio()
        }
        panel.addView(dialogButtonRow(cancel, again))
        panel.addView(proceed, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(42f)
        ).also { it.topMargin = dp(8f) })
        dialog.show()
    }

    private fun showErrorDialog(message: String) {
        val panel = dialogPanel()
        panel.addView(dialogTitle("AUDIO TIDAK AKTIF"))
        panel.addView(dialogBody(message + "\n\nPeriksa izin mikrofon dan colokan headset, lalu tekan HUBUNGKAN lagi."))
        val dialog = darkDialog(panel)
        val ok = actionButton(this, "MENGERTI", true, 42)
        ok.setOnClickListener { dialog.dismiss() }
        panel.addView(ok, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42f)))
        dialog.show()
    }

    // ------------------------------------------------------------------ lifecycle

    override fun onStart() {
        super.onStart()
        monitor.start()
        recheckDevices(false)
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onStop() {
        super.onStop()
        handler.removeCallbacks(ticker)
        monitor.stop()
        if (AudioEngine.isRunning()) {
            AudioEngine.stop()
        }
        AppState.flush()
        updateAll()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        AppState.removeListener(stateListener)
        monitor.stop()
        AudioEngine.stop()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (currentTab != 0) {
            showTab(0)
        } else {
            super.onBackPressed()
        }
    }

    companion object {
        private const val REQ_MIC = 1001
    }
}
