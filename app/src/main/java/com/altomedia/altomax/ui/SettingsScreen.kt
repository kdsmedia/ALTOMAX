package com.altomedia.altomax.ui

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.altomedia.altomax.BuildConfig
import com.altomedia.altomax.audio.AudioEngine
import com.altomedia.altomax.audio.AudioRoute
import com.altomedia.altomax.model.AppState

class SettingsScreen(context: Context) : LinearLayout(context) {

    var onConnectClick: (() -> Unit)? = null
    var onRecheck: (() -> Unit)? = null
    var onAudioRestart: (() -> Unit)? = null

    private val statusDot: View
    private val statusTitle: TextView
    private val statusSub: TextView
    private val connectButton: TextView
    private val inputValue: TextView
    private val outputValue: TextView
    private val metrics: TextView
    private val humDetected: TextView
    private val inMeter = MeterView(context)
    private val outMeter = MeterView(context)
    private val inDbLabel: TextView
    private val outDbLabel: TextView
    private val inputSeg: Segmented
    private val outputSeg: Segmented
    private val rateSeg: Segmented
    private val bufferSeg: Segmented
    private val humSeg: Segmented
    private val gateSwitch: SwitchRow
    private val hpSwitch: SwitchRow
    private val limiterSwitch: SwitchRow
    private val gainSlider: SliderRow
    private val masterSlider: SliderRow
    private val humDepthSlider: SliderRow
    private var suppress = false

    init {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Palette.BG)

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18f), dp(14f), dp(18f), dp(4f))
        }
        header.addView(textView(context, "SETING", 20f, Palette.TEXT, context.condensedBold(), 0.16f))
        header.addView(textView(context, "AUDIO • NOISE • KONEKSI", 7.6f, Palette.AMBER, context.medium(), 0.20f))
        addView(header, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58f)))

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            setPadding(dp(14f), 0, dp(14f), dp(18f))
        }
        val content = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(scroll, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // ---------------- connection ----------------
        content.addView(context.sectionTitle("KONEKSI AUDIO"))
        val conn = context.card(14f)
        val statusRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        statusDot = View(context).apply {
            background = rounded(Palette.RED, dpf(5f))
        }
        statusRow.addView(statusDot, LayoutParams(dp(10f), dp(10f)))
        val statusCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        statusTitle = textView(context, "AUDIO TERPUTUS", 11f, Palette.TEXT, context.condensedBold(), 0.10f)
        statusSub = textView(context, "Tekan HUBUNGKAN untuk memulai", 8f, Palette.MUTED, context.regular())
        statusCol.addView(statusTitle)
        statusCol.addView(statusSub)
        statusRow.addView(statusCol, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also {
            it.leftMargin = dp(10f)
        })
        connectButton = actionButton(context, "HUBUNGKAN", true, 34)
        connectButton.setOnClickListener { onConnectClick?.invoke() }
        statusRow.addView(connectButton, LayoutParams(dp(104f), dp(34f)))
        conn.addView(statusRow)

        conn.addView(context.divider())
        inputValue = infoRow(conn, "INPUT")
        outputValue = infoRow(conn, "OUTPUT")
        metrics = textView(context, "", 8.2f, Palette.MUTED, context.mono(), 0f)
        metrics.setPadding(0, dp(6f), 0, 0)
        conn.addView(metrics)
        val recheck = textView(context, "CEK ULANG PERANGKAT  ↻", 8.4f, Palette.AMBER, context.condensedBold(), 0.10f)
        recheck.setPadding(0, dp(10f), 0, dp(2f))
        recheck.isClickable = true
        recheck.setOnClickListener { onRecheck?.invoke() }
        conn.addView(recheck)
        content.addView(conn)

        // ---------------- routing ----------------
        content.addView(context.sectionTitle("ROUTING & LATENCY"))
        val routing = context.card(14f)
        routing.addView(miniLabel("SUMBER INPUT"))
        inputSeg = Segmented(context, listOf("HEADSET", "MIC HP"), if (AppState.inputSource == 2) 1 else 0) { i ->
            if (!suppress) {
                AppState.updateAudioSettings(inputSource = if (i == 0) 1 else 2)
                onAudioRestart?.invoke()
            }
        }
        routing.addView(inputSeg, matchWrap(6f))
        routing.addView(miniLabel("OUTPUT"))
        outputSeg = Segmented(context, listOf("HEADSET", "SPEAKER"), if (AppState.outputRoute == 2) 1 else 0) { i ->
            if (!suppress) {
                AppState.updateAudioSettings(outputRoute = if (i == 0) 1 else 2)
                onAudioRestart?.invoke()
            }
        }
        routing.addView(outputSeg, matchWrap(6f))
        routing.addView(miniLabel("SAMPLE RATE"))
        rateSeg = Segmented(context, listOf("44.1 kHz", "48 kHz"), if (AppState.sampleRate == 44100) 0 else 1) { i ->
            if (!suppress) {
                AppState.updateAudioSettings(sampleRate = if (i == 0) 44100 else 48000)
                onAudioRestart?.invoke()
            }
        }
        routing.addView(rateSeg, matchWrap(6f))
        routing.addView(miniLabel("BUFFER"))
        bufferSeg = Segmented(context, listOf("AUTO", "LOW", "AMAN"), AppState.bufferMode) { i ->
            if (!suppress) {
                AppState.updateAudioSettings(bufferMode = i)
                onAudioRestart?.invoke()
            }
        }
        routing.addView(bufferSeg, matchWrap(0f))
        content.addView(routing)

        // ---------------- gain & meters ----------------
        content.addView(context.sectionTitle("GAIN & LEVEL"))
        val gain = context.card(14f)
        gainSlider = SliderRow(context, "INPUT GAIN", 0f, 36f, 1f, AppState.inputGainDb, { "${it.toInt()} dB" }) { v ->
            if (!suppress) AppState.updateAudioSettings(inputGainDb = v)
        }
        gain.addView(gainSlider)
        gain.addView(
            textView(context, "Target meter INPUT: -18…-6 dB saat gitar dipetik keras.", 7.8f, Palette.MUTED, context.regular())
                .apply { setPadding(0, dp(2f), 0, dp(8f)) }
        )
        masterSlider = SliderRow(context, "OUTPUT VOLUME", 0f, 100f, 1f, AppState.masterVolume * 100f, { "${it.toInt()} %" }) { v ->
            if (!suppress) AppState.setMaster(v / 100f)
        }
        gain.addView(masterSlider)
        gain.addView(context.divider())
        val inRow = meterRow("INPUT", inMeter)
        inDbLabel = inRow.second
        gain.addView(inRow.first)
        val outRow = meterRow("OUTPUT", outMeter)
        outDbLabel = outRow.second
        gain.addView(outRow.first)
        content.addView(gain)

        // ---------------- noise ----------------
        content.addView(context.sectionTitle("NOISE & HUM CONTROL"))
        val noise = context.card(14f)
        gateSwitch = SwitchRow(context, "NOISE GATE MASTER", "Wajib aktif untuk menghilangkan noise", AppState.gateMasterOn) { on ->
            if (!suppress) AppState.updateAudioSettings(gateMasterOn = on)
        }
        noise.addView(gateSwitch)
        noise.addView(context.divider())
        noise.addView(miniLabel("FILTER DENGUNG (GROUND LOOP)"))
        humSeg = Segmented(context, listOf("OFF", "50 Hz", "60 Hz", "AUTO"), AppState.humMode) { i ->
            if (!suppress) AppState.updateAudioSettings(humMode = i)
        }
        noise.addView(humSeg, matchWrap(8f))
        humDepthSlider = SliderRow(context, "KEDALAMAN NOTCH", 0f, 100f, 5f, AppState.humDepth * 100f, { "${it.toInt()} %" }) { v ->
            if (!suppress) AppState.updateAudioSettings(humDepth = v / 100f)
        }
        noise.addView(humDepthSlider)
        humDetected = textView(context, "Hum terdeteksi: —", 8.2f, Palette.MUTED, context.mono(), 0f)
        noise.addView(humDetected)
        noise.addView(context.divider())
        hpSwitch = SwitchRow(context, "RUMBLE FILTER 70 Hz", "Buang getaran body & angin mikrofon", AppState.highPassOn) { on ->
            if (!suppress) AppState.updateAudioSettings(highPassOn = on)
        }
        noise.addView(hpSwitch)
        limiterSwitch = SwitchRow(context, "OUTPUT LIMITER", "Cegah clipping digital di HP/ampli", AppState.limiterOn) { on ->
            if (!suppress) AppState.updateAudioSettings(limiterOn = on)
        }
        noise.addView(limiterSwitch)
        content.addView(noise)

        // ---------------- guide ----------------
        content.addView(context.sectionTitle("PANDUAN KONEKSI"))
        val guide = context.card(14f)
        guide.addView(
            textView(
                context,
                "1. Gunakan headset 4-pole / 4 kontak (jack 3.5 mm TRRS: L, R, Mic, GND). Mikrofon menjadi input, earphone menjadi output.\n\n" +
                    "2. Colok headset ke jack headset HP, lalu tekan HUBUNGKAN. Status harus hijau TERHUBUNG.\n\n" +
                    "3. Jangan mengisi daya saat bermain. Charger membuat ground loop → dengung. Filter 50 Hz membantu, tetapi mencabut charger adalah solusi terbaik.\n\n" +
                    "4. Nyalakan mode pesawat bila masih ada noise digital dari sinyal HP.\n\n" +
                    "5. Atur volume media HP 70–80%, lalu atur OUTPUT di aplikasi.\n\n" +
                    "6. Setel gate: putar THRESH sampai noise hilang saat gitar tidak dipetik, lalu naikkan sedikit agar sustain tidak terpotong.\n\n" +
                    "7. Listrik Indonesia 50 Hz. Pilih AUTO agar aplikasi mendeteksi 50/60 Hz sendiri.",
                9.2f, Palette.MUTED, context.regular()
            ).apply { setLineSpacing(dp(2f).toFloat(), 1f) }
        )
        content.addView(guide)

        // ---------------- about ----------------
        content.addView(context.sectionTitle("TENTANG APLIKASI"))
        val about = context.card(14f)
        about.addView(textView(context, "ALTOMAX  v${BuildConfig.VERSION_NAME}", 12f, Palette.TEXT, context.condensedBold(), 0.10f))
        about.addView(textView(context, "com.altomedia.altomax", 8.6f, Palette.AMBER, context.mono(), 0f))
        about.addView(
            textView(
                context,
                "Engine DSP float 32-bit • 4x oversampling • gate + hum notch + limiter.\nDibuat untuk ALTOMEDIA.",
                8.4f, Palette.MUTED, context.regular()
            ).apply { setPadding(0, dp(6f), 0, dp(12f)) }
        )
        val reset = actionButton(context, "HAPUS SEMUA PRESET SIMPANAN", false, 40)
        reset.setOnClickListener { confirmResetPresets() }
        about.addView(reset, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40f)))
        content.addView(about)
        content.addView(context.space(10f))

        refresh()
    }

    private fun infoRow(parent: LinearLayout, label: String): TextView {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(3f), 0, dp(3f))
        }
        row.addView(textView(context, label, 8.4f, Palette.MUTED, context.condensedBold(), 0.14f), LayoutParams(dp(54f), ViewGroup.LayoutParams.WRAP_CONTENT))
        val value = textView(context, "—", 8.6f, Palette.TEXT, context.medium(), 0f, Gravity.END, 1)
        value.ellipsize = TextUtils.TruncateAt.END
        row.addView(value, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        parent.addView(row)
        return value
    }

    private fun meterRow(label: String, meter: MeterView): Pair<LinearLayout, TextView> {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(5f), 0, 0)
        }
        row.addView(textView(context, label, 7.6f, Palette.MUTED, context.condensedBold(), 0.12f), LayoutParams(dp(48f), ViewGroup.LayoutParams.WRAP_CONTENT))
        row.addView(meter, LayoutParams(0, dp(8f), 1f))
        val db = textView(context, "-∞", 7.6f, Palette.MUTED, context.mono(), 0f, Gravity.END)
        row.addView(db, LayoutParams(dp(46f), ViewGroup.LayoutParams.WRAP_CONTENT))
        return row to db
    }

    private fun miniLabel(text: String): TextView = textView(
        context, text, 7.4f, Palette.MUTED, context.condensedBold(), 0.16f
    ).apply { setPadding(0, dp(10f), 0, dp(5f)) }

    private fun matchWrap(bottomDp: Float): LayoutParams =
        LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also {
            it.bottomMargin = dp(bottomDp)
        }

    fun refresh() {
        suppress = true
        inputSeg.select(if (AppState.inputSource == 2) 1 else 0)
        outputSeg.select(if (AppState.outputRoute == 2) 1 else 0)
        rateSeg.select(if (AppState.sampleRate == 44100) 0 else 1)
        bufferSeg.select(AppState.bufferMode)
        humSeg.select(AppState.humMode)
        gateSwitch.toggle.isChecked = AppState.gateMasterOn
        hpSwitch.toggle.isChecked = AppState.highPassOn
        limiterSwitch.toggle.isChecked = AppState.limiterOn
        gainSlider.setValue(AppState.inputGainDb)
        masterSlider.setValue(AppState.masterVolume * 100f)
        humDepthSlider.setValue(AppState.humDepth * 100f)
        suppress = false
        refreshLive()
    }

    fun refreshLive() {
        val status = AudioEngine.status()
        if (status.running) {
            statusDot.background = rounded(if (status.headsetInput) Palette.GREEN else Palette.AMBER, dpf(5f))
            statusTitle.text = if (status.headsetInput && !status.speakerOutput) "AUDIO AKTIF • HEADSET" else "AUDIO AKTIF • CEK ROUTING"
            statusTitle.setTextColor(Palette.GREEN)
            statusSub.text = "Mesin berjalan. Layar tetap menyala."
            connectButton.text = "PUTUSKAN"
            inputValue.text = status.inputName
            outputValue.text = status.outputName
            metrics.text = "${status.sampleRate / 1000f} kHz • ${status.frames} fr • ${"%.0f".format(status.latencyMs)} ms" +
                if (status.xruns > 0) "  •  xrun ${status.xruns}" else ""
            humDetected.text = "Hum terdeteksi: ${status.humHz} Hz"
        } else {
            statusDot.background = rounded(Palette.RED, dpf(5f))
            statusTitle.text = "AUDIO TERPUTUS"
            statusTitle.setTextColor(Palette.TEXT)
            statusSub.text = status.error ?: "Tekan HUBUNGKAN untuk memulai"
            connectButton.text = "HUBUNGKAN"
            inputValue.text = "—"
            outputValue.text = "—"
            metrics.text = "${AppState.sampleRate / 1000f} kHz • buffer ${bufferName(AppState.bufferMode)}"
            humDetected.text = "Hum terdeteksi: —"
            inMeter.db = -120f
            outMeter.db = -120f
            inDbLabel.text = "-∞"
            outDbLabel.text = "-∞"
            return
        }
        inMeter.db = status.inputDb
        outMeter.db = status.outputDb
        inDbLabel.text = dbText(status.inputDb)
        outDbLabel.text = dbText(status.outputDb)
        inDbLabel.setTextColor(if (status.inputDb > -6f) Palette.RED else Palette.MUTED)
        outDbLabel.setTextColor(if (status.outputDb > -3f) Palette.RED else Palette.MUTED)
    }

    fun setConnection(info: AudioRoute.Info?) {
        if (!AudioEngine.status().running && info != null) {
            statusSub.text = info.warning ?: "Siap • ${info.inputLabel}"
            statusSub.setTextColor(if (info.ready) Palette.GREEN else Palette.AMBER)
        }
    }

    private fun confirmResetPresets() {
        val panel = context.dialogPanel()
        panel.addView(context.dialogTitle("HAPUS PRESET SIMPANAN"))
        panel.addView(context.dialogBody("Semua preset buatan sendiri akan dihapus. Preset pabrik tetap aman."))
        val dialog = context.darkDialog(panel)
        val cancel = actionButton(context, "BATAL", false, 42)
        val delete = actionButton(context, "HAPUS", true, 42)
        cancel.setOnClickListener { dialog.dismiss() }
        delete.setOnClickListener {
            AppState.resetFactoryPresets()
            dialog.dismiss()
            Toast.makeText(context, "Preset simpanan dihapus", Toast.LENGTH_SHORT).show()
        }
        panel.addView(context.dialogButtonRow(cancel, delete))
        dialog.show()
    }

    private fun dbText(db: Float): String =
        if (db < -90f) "-∞" else "${db.toInt()} dB"

    private fun bufferName(mode: Int): String = when (mode) {
        1 -> "LOW"
        2 -> "AMAN"
        else -> "AUTO"
    }

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun dpf(v: Float): Float = v * resources.displayMetrics.density
}
