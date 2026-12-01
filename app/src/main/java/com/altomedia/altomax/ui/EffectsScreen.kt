package com.altomedia.altomax.ui

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.altomedia.altomax.audio.AudioRoute
import com.altomedia.altomax.model.AppState
import com.altomedia.altomax.model.ChainLayout
import com.altomedia.altomax.model.EffectType

class EffectsScreen(context: Context) : LinearLayout(context) {

    var onConnectClick: (() -> Unit)? = null
    var onRecheck: (() -> Unit)? = null
    var onOpenPresets: (() -> Unit)? = null

    private val presetName: TextView
    private val connDot: View
    private val connText: TextView
    private val connChip: LinearLayout
    private val outputKnob: KnobView
    private val pedal = PedalView(context)
    private val overlay: LinearLayout
    private val overlayStatusDot: View
    private val overlayStatus: TextView
    private val overlayError: TextView
    private val typeRow: LinearLayout
    private val typeScroll: HorizontalScrollView
    private val stripScroll: HorizontalScrollView
    private val strip: LinearLayout
    private val minis = ArrayList<MiniPedalView>()
    private var lastTypeSignature = ""
    private var running = false
    private var connection: AudioRoute.Info? = null
    private var lastError: String? = null

    init {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Palette.BG)
        setPadding(0, 0, 0, 0)

        // ---------- header ----------
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16f), dp(10f), dp(12f), dp(4f))
        }
        val logoCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        logoCol.addView(
            textView(context, "ALTOMAX", 21f, Palette.TEXT, context.condensedBold(), 0.16f)
        )
        logoCol.addView(
            textView(context, "GUITAR MULTI EFFECTS", 7.2f, Palette.AMBER, context.medium(), 0.24f)
        )
        header.addView(logoCol, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        connChip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ripple(
                rounded(0x1FFFFFFF, dpf(14f), Palette.STROKE_STRONG, dp(1f))
            )
            setPadding(dp(10f), dp(7f), dp(11f), dp(7f))
            isClickable = true
            setOnClickListener { onConnectClick?.invoke() }
        }
        connDot = View(context).apply {
            background = rounded(Palette.RED, dpf(4f))
            layoutParams = LayoutParams(dp(8f), dp(8f))
        }
        connChip.addView(connDot)
        connText = textView(context, "HUBUNGKAN", 8.6f, Palette.TEXT, context.condensedBold(), 0.10f)
        connChip.addView(connText, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also {
            it.leftMargin = dp(6f)
        })
        header.addView(connChip)
        header.addView(context.hSpace(10f))

        val outCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        outCol.addView(textView(context, "OUTPUT", 6.2f, Palette.MUTED, context.medium(), 0.16f, Gravity.CENTER))
        outputKnob = KnobView(context).apply {
            compact = true
            label = "OUTPUT"
            accent = Palette.AMBER
            displayText = "100%"
        }
        outputKnob.onValueChange = { v ->
            AppState.setMaster(v)
            outputKnob.displayText = "${(v * 100).toInt()}%"
        }
        outputKnob.onReset = {
            AppState.setMaster(1f)
            outputKnob.value = 1f
            outputKnob.displayText = "100%"
        }
        outCol.addView(outputKnob, LayoutParams(dp(44f), dp(44f)))
        header.addView(outCol)
        addView(header, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(62f)))

        // ---------- preset row ----------
        val presetRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18f), 0, dp(16f), 0)
            isClickable = true
            setOnClickListener { onOpenPresets?.invoke() }
        }
        presetRow.addView(
            textView(context, "PRESET", 6.6f, Palette.AMBER, context.condensedBold(), 0.22f)
        )
        presetName = textView(context, "CLEAN ROOM", 10.5f, Palette.TEXT, context.condensedBold(), 0.10f)
        presetRow.addView(presetName, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also {
            it.leftMargin = dp(8f)
        })
        presetRow.addView(textView(context, "GANTI  ›", 8.2f, Palette.MUTED, context.medium(), 0.08f))
        addView(presetRow, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(26f)))

        // ---------- pedal + connect overlay ----------
        val pedalArea = FrameLayout(context)
        pedalArea.addView(pedal, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ).also {
            it.leftMargin = dp(18f)
            it.rightMargin = dp(18f)
        })
        pedal.onParamChange = { index, value ->
            AppState.setParam(AppState.selectedSlot, index, value)
        }
        pedal.onParamReset = { index ->
            AppState.resetParam(AppState.selectedSlot, index)
        }
        pedal.onToggle = {
            AppState.toggleSlot(AppState.selectedSlot)
        }
        pedal.onSwipe = { dir ->
            val next = (AppState.selectedSlot + dir).coerceIn(0, ChainLayout.COUNT - 1)
            if (next != AppState.selectedSlot) {
                pedal.animate().cancel()
                pedal.alpha = 0.45f
                pedal.translationX = dpf(if (dir > 0) 22f else -22f)
                pedal.animate().alpha(1f).translationX(0f).setDuration(150).start()
                AppState.selectSlot(next)
                scrollToMini(next)
            }
        }

        overlay = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = rounded(0xF20C0E13.toInt(), dpf(18f), Palette.STROKE_STRONG, dp(1f))
            setPadding(dp(18f), dp(18f), dp(18f), dp(16f))
            isClickable = true
        }
        overlay.addView(textView(context, "AUDIO BELUM AKTIF", 13.5f, Palette.TEXT, context.condensedBold(), 0.12f, Gravity.CENTER))
        val hint = textView(
            context,
            "Colok headset 4-pole ke jack headset HP.\nInput dari mikrofon headset, output ke earphone.",
            9f, Palette.MUTED, context.regular(), 0f, Gravity.CENTER
        ).apply {
            setLineSpacing(dp(3f).toFloat(), 1f)
            setPadding(0, dp(8f), 0, dp(12f))
        }
        overlay.addView(hint)

        val statusRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(12f))
        }
        overlayStatusDot = View(context).apply {
            background = rounded(Palette.RED, dpf(4f))
            layoutParams = LayoutParams(dp(8f), dp(8f))
        }
        statusRow.addView(overlayStatusDot)
        overlayStatus = textView(context, "Mendeteksi perangkat…", 8.8f, Palette.MUTED, context.medium(), 0.02f)
        statusRow.addView(overlayStatus, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also {
            it.leftMargin = dp(7f)
        })
        overlay.addView(statusRow)

        overlayError = textView(context, "", 8.2f, Palette.RED, context.medium(), 0f, Gravity.CENTER).apply {
            visibility = GONE
            setPadding(0, 0, 0, dp(8f))
        }
        overlay.addView(overlayError)

        val connectBtn = actionButton(context, "HUBUNGKAN", true, 46)
        connectBtn.setOnClickListener { onConnectClick?.invoke() }
        overlay.addView(connectBtn, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46f)))
        val recheck = textView(context, "CEK ULANG PERANGKAT", 8.2f, Palette.MUTED, context.condensedBold(), 0.12f, Gravity.CENTER)
        recheck.setPadding(0, dp(12f), 0, 0)
        recheck.isClickable = true
        recheck.setOnClickListener { onRecheck?.invoke() }
        overlay.addView(recheck)

        val overlayWrap = FrameLayout(context)
        overlayWrap.addView(overlay, FrameLayout.LayoutParams(
            (context.resources.displayMetrics.widthPixels * 0.84f).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).also { it.bottomMargin = dp(10f) })
        pedalArea.addView(overlayWrap, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))
        addView(pedalArea, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // ---------- type selector ----------
        typeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16f), 0, dp(16f), 0)
        }
        typeScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            visibility = GONE
        }
        typeScroll.addView(typeRow, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))
        addView(typeScroll, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40f)))

        // ---------- pedalboard strip ----------
        stripScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(dp(14f), dp(2f), dp(14f), dp(2f))
        }
        strip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        for (i in 0 until ChainLayout.COUNT) {
            val mini = MiniPedalView(context)
            mini.index = i
            mini.type = AppState.slots.getOrNull(i)?.type ?: ChainLayout.slots[i].types.first()
            mini.onSelect = { idx ->
                AppState.selectSlot(idx)
                scrollToMini(idx)
            }
            mini.onToggle = { idx -> AppState.toggleSlot(idx) }
            val lp = LayoutParams(dp(70f), dp(98f))
            lp.rightMargin = dp(8f)
            strip.addView(mini, lp)
            minis.add(mini)
        }
        stripScroll.addView(strip, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(stripScroll, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(106f)))

        val hintBar = textView(
            context, "GESER PEDAL KIRI/KANAN  •  TAP MINI PILIH  •  TAHAN BYPASS", 6.4f, 0xFF5E646E.toInt(),
            context.medium(), 0.14f, Gravity.CENTER
        )
        addView(hintBar, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(16f)))

        refresh()
    }

    fun refresh() {
        if (AppState.slots.isEmpty()) return
        val slotIndex = AppState.selectedSlot.coerceIn(0, AppState.slots.size - 1)
        val slot = AppState.slots[slotIndex]
        presetName.text = AppState.currentPresetName
        outputKnob.value = AppState.masterVolume
        outputKnob.displayText = "${(AppState.masterVolume * 100).toInt()}%"

        val signature = "$slotIndex:${slot.type.id}:${slot.enabled}"
        if (signature != lastTypeSignature) {
            lastTypeSignature = signature
            pedal.bind(slot.type, slot.enabled, slot.params)
            rebuildTypeChips(slotIndex, slot.type)
        } else {
            pedal.refreshValues(slot.params)
            pedal.setEnabledState(slot.enabled)
        }

        for (i in 0 until minis.size) {
            val s = AppState.slots.getOrNull(i) ?: continue
            val mini = minis[i]
            if (mini.type != s.type) mini.type = s.type
            mini.isOn = s.enabled
            mini.isChosen = i == slotIndex
        }
        updateConnection(connection, running, lastError)
    }

    private fun rebuildTypeChips(slotIndex: Int, current: EffectType) {
        typeRow.removeAllViews()
        val types = ChainLayout.slots[slotIndex].types
        typeScroll.visibility = VISIBLE
        if (types.size > 1) {
            typeRow.addView(
                textView(context, "TYPE", 6.6f, Palette.MUTED, context.condensedBold(), 0.18f).also {
                    it.setPadding(0, 0, dp(10f), 0)
                }
            )
        }
        for (type in types) {
            val on = type == current
            val chip = textView(
                context, type.shortName, 8.6f,
                if (on) Palette.AMBER else Palette.MUTED,
                context.condensedBold(), 0.08f, Gravity.CENTER
            )
            chip.background = if (on) {
                rounded(0x33FF8A1F, dpf(13f), Palette.AMBER, dp(1f))
            } else {
                rounded(Palette.PANEL2, dpf(13f), Palette.STROKE, dp(1f))
            }
            chip.setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
            chip.isClickable = true
            chip.setOnClickListener {
                AppState.setSlotType(slotIndex, type)
            }
            typeRow.addView(chip, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also {
                it.rightMargin = dp(6f)
            })
        }
        val library = textView(
            context, "PEDAL LAIN ›", 8.2f, Palette.AMBER,
            context.condensedBold(), 0.08f, Gravity.CENTER
        )
        library.background = rounded(Palette.PANEL2, dpf(13f), Palette.STROKE, dp(1f))
        library.setPadding(dp(12f), dp(6f), dp(12f), dp(6f))
        library.isClickable = true
        library.setOnClickListener { showPedalLibrary() }
        typeRow.addView(library, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun showPedalLibrary() {
        val types = EffectType.values().filter { type ->
            ChainLayout.slots.any { it.types.contains(type) }
        }
        val labels = types.map { "${it.fullName}  •  ${it.model}" }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle("PILIH PEDAL")
            .setItems(labels) { _, which ->
                val type = types[which]
                val slotIndex = ChainLayout.slots.indexOfFirst { it.types.contains(type) }
                if (slotIndex >= 0) {
                    AppState.selectSlot(slotIndex)
                    AppState.setSlotType(slotIndex, type)
                    if (!AppState.slots[slotIndex].enabled) AppState.toggleSlot(slotIndex)
                    refresh()
                    scrollToMini(slotIndex)
                }
            }
            .setNegativeButton("TUTUP", null)
            .show()
    }

    fun updateConnection(info: AudioRoute.Info?, isRunning: Boolean, error: String?) {
        connection = info
        running = isRunning
        lastError = error
        if (isRunning) {
            connDot.background = rounded(Palette.GREEN, dpf(4f))
            connText.text = if (info?.ready == false) "CEK KONEKSI" else "TERHUBUNG"
            connText.setTextColor(if (info?.ready == false) Palette.AMBER else Palette.GREEN)
            overlay.visibility = GONE
        } else {
            connDot.background = rounded(Palette.RED, dpf(4f))
            connText.text = "HUBUNGKAN"
            connText.setTextColor(Palette.TEXT)
            overlay.visibility = VISIBLE
            if (info == null) {
                overlayStatusDot.background = rounded(Palette.MUTED, dpf(4f))
                overlayStatus.text = "Mendeteksi perangkat…"
                overlayStatus.setTextColor(Palette.MUTED)
            } else if (info.ready) {
                overlayStatusDot.background = rounded(Palette.GREEN, dpf(4f))
                overlayStatus.text = "Siap • ${info.inputLabel}"
                overlayStatus.setTextColor(Palette.GREEN)
            } else {
                overlayStatusDot.background = rounded(Palette.AMBER, dpf(4f))
                overlayStatus.text = info.warning ?: "Headset belum terdeteksi"
                overlayStatus.setTextColor(Palette.AMBER)
            }
            if (error.isNullOrBlank()) {
                overlayError.visibility = GONE
            } else {
                overlayError.visibility = VISIBLE
                overlayError.text = error
            }
        }
    }

    private fun scrollToMini(index: Int) {
        stripScroll.post {
            val child = strip.getChildAt(index) ?: return@post
            stripScroll.smoothScrollTo((child.left - dp(14f)).coerceAtLeast(0), 0)
        }
    }

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun dpf(v: Float): Float = v * resources.displayMetrics.density
}
