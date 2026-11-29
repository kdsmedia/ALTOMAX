package com.altomedia.altomax.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.altomedia.altomax.model.AppState
import com.altomedia.altomax.model.Preset

class PresetsScreen(context: Context) : LinearLayout(context) {

    var onPresetLoaded: (() -> Unit)? = null
    private val list = LinearLayout(context)
    private val subtitle: TextView

    init {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Palette.BG)

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18f), dp(14f), dp(16f), dp(6f))
        }
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        col.addView(textView(context, "PRESET", 20f, Palette.TEXT, context.condensedBold(), 0.16f))
        subtitle = textView(context, "", 8f, Palette.MUTED, context.medium(), 0.06f)
        col.addView(subtitle)
        header.addView(col, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val save = actionButton(context, "SIMPAN", true, 36)
        save.setOnClickListener { showSaveDialog() }
        header.addView(save, LayoutParams(dp(92f), dp(36f)))
        addView(header, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(62f)))

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            setPadding(dp(14f), dp(4f), dp(14f), dp(14f))
        }
        list.orientation = LinearLayout.VERTICAL
        scroll.addView(list, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        addView(scroll, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        refresh()
    }

    fun refresh() {
        subtitle.text = "${AppState.presets.size} preset • tap muat • tahan hapus"
        list.removeAllViews()
        AppState.presets.forEachIndexed { i, preset ->
            list.addView(buildCard(preset), LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also {
                it.bottomMargin = dp(9f)
            })
            if (i == 0) { /* spacing handled by margin */ }
        }
    }

    private fun buildCard(preset: Preset): View {
        val active = preset.id == AppState.currentPresetId
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ripple(
                rounded(Palette.PANEL, dpf(15f), if (active) Palette.AMBER else Palette.STROKE, dp(1f))
            )
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            isClickable = true
            setOnClickListener {
                AppState.applyPreset(preset)
                Toast.makeText(context, "Preset ${preset.name} dimuat", Toast.LENGTH_SHORT).show()
                onPresetLoaded?.invoke()
            }
            if (!preset.factory) {
                setOnLongClickListener {
                    confirmDelete(preset)
                    true
                }
            }
        }

        val bar = View(context).apply {
            background = rounded(preset.slots[3].type.color, dpf(3f))
        }
        card.addView(bar, LayoutParams(dp(4f), dp(58f)).also { it.rightMargin = dp(12f) })

        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val top = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(
            textView(context, preset.name, 13f, Palette.TEXT, context.condensedBold(), 0.08f),
            LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        val tag = textView(
            context, preset.tag, 6.6f,
            if (preset.factory) Palette.AMBER else Palette.GREEN,
            context.condensedBold(), 0.16f, Gravity.CENTER
        ).apply {
            background = rounded(
                if (preset.factory) 0x26FF8A1F else 0x264ADE80,
                dpf(8f),
                if (preset.factory) 0x66FF8A1F else 0x664ADE80,
                dp(1f)
            )
            setPadding(dp(7f), dp(3f), dp(7f), dp(3f))
        }
        top.addView(tag)
        col.addView(top)

        if (preset.description.isNotEmpty()) {
            col.addView(
                textView(context, preset.description, 8.2f, Palette.MUTED, context.regular(), 0f, Gravity.START, 2).apply {
                    setPadding(0, dp(3f), 0, dp(4f))
                }
            )
        }

        val dots = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        preset.slots.forEach { slot ->
            val dot = View(context).apply {
                background = rounded(
                    if (slot.enabled) slot.type.color else 0xFF2A2E35.toInt(),
                    dpf(2.5f),
                    if (slot.enabled) 0x55FFFFFF else 0x00000000,
                    dp(1f)
                )
            }
            dots.addView(dot, LayoutParams(dp(7f), dp(7f)).also { it.rightMargin = dp(3f) })
        }
        col.addView(dots)
        card.addView(col, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        if (active) {
            card.addView(
                textView(context, "AKTIF", 6.6f, Palette.AMBER, context.condensedBold(), 0.14f, Gravity.CENTER).apply {
                    setPadding(dp(6f), dp(4f), dp(6f), dp(4f))
                }
            )
        }
        return card
    }

    private fun showSaveDialog() {
        val panel = context.dialogPanel()
        panel.addView(context.dialogTitle("SIMPAN PRESET"))
        panel.addView(context.dialogBody("Menyimpan seluruh kondisi pedal, type efek, dan level saat ini."))
        val name = context.textField("NAMA PRESET (mis. LEAD KONSER)")
        val tag = context.textField("TAG (mis. ROCK)")
        val desc = context.textField("DESKRIPSI SINGKAT", multiline = true)
        panel.addView(name, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.bottomMargin = dp(8f) })
        panel.addView(tag, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.bottomMargin = dp(8f) })
        panel.addView(desc, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.bottomMargin = dp(14f) })

        val dialog = context.darkDialog(panel)
        val cancel = actionButton(context, "BATAL", false, 42)
        val save = actionButton(context, "SIMPAN", true, 42)
        cancel.setOnClickListener { dialog.dismiss() }
        save.setOnClickListener {
            if (name.text.isBlank()) {
                Toast.makeText(context, "Nama preset wajib diisi", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            AppState.saveCurrentAsPreset(name.text.toString(), tag.text.toString(), desc.text.toString())
            dialog.dismiss()
            refresh()
            Toast.makeText(context, "Preset disimpan", Toast.LENGTH_SHORT).show()
            onPresetLoaded?.invoke()
        }
        panel.addView(context.dialogButtonRow(cancel, save))
        dialog.show()
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    private fun confirmDelete(preset: Preset) {
        val panel = context.dialogPanel()
        panel.addView(context.dialogTitle("HAPUS PRESET"))
        panel.addView(context.dialogBody("Hapus \"${preset.name}\" dari daftar preset simpanan?"))
        val dialog = context.darkDialog(panel)
        val cancel = actionButton(context, "BATAL", false, 42)
        val delete = actionButton(context, "HAPUS", true, 42)
        delete.setTextColor(Palette.BLACK)
        cancel.setOnClickListener { dialog.dismiss() }
        delete.setOnClickListener {
            AppState.deletePreset(preset.id)
            dialog.dismiss()
            refresh()
        }
        panel.addView(context.dialogButtonRow(cancel, delete))
        dialog.show()
    }

    private fun dp(v: Float): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun dpf(v: Float): Float = v * resources.displayMetrics.density
}
