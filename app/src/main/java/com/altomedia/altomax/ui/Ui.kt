package com.altomedia.altomax.ui

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Space
import android.widget.Switch
import android.widget.TextView

object Palette {
    val BG = 0xFF08090C.toInt()
    val PANEL = 0xFF121419.toInt()
    val PANEL2 = 0xFF1B1E25.toInt()
    val AMBER = 0xFFFF8A1F.toInt()
    val AMBER_SOFT = 0xFFFFC24B.toInt()
    val TEXT = 0xFFECEDEF.toInt()
    val MUTED = 0xFF8B919C.toInt()
    val GREEN = 0xFF4ADE80.toInt()
    val RED = 0xFFFF5252.toInt()
    val YELLOW = 0xFFFFC24B.toInt()
    val STROKE = 0x1FFFFFFF
    val STROKE_STRONG = 0x33FFFFFF
    val BLACK = 0xFF05060A.toInt()
}

fun Context.dp(v: Float): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
fun Context.dpf(v: Float): Float = v * resources.displayMetrics.density

fun Context.condensedBold(): Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
fun Context.medium(): Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
fun Context.regular(): Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
fun Context.mono(): Typeface = Typeface.create("monospace", Typeface.BOLD)

fun textView(
    context: Context,
    text: String,
    sizeSp: Float,
    color: Int = Palette.TEXT,
    typeface: Typeface? = null,
    letterSpacing: Float = 0f,
    gravity: Int = Gravity.START,
    maxLines: Int = Int.MAX_VALUE,
): TextView = TextView(context).apply {
    this.text = text
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    setTextColor(color)
    this.typeface = typeface ?: context.regular()
    this.letterSpacing = letterSpacing
    this.gravity = gravity
    this.maxLines = maxLines
    includeFontPadding = false
}

fun rounded(color: Int, radiusPx: Float, strokeColor: Int? = null, strokeWidthPx: Int = 0): GradientDrawable =
    GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(color)
        cornerRadius = radiusPx
        if (strokeColor != null && strokeWidthPx > 0) setStroke(strokeWidthPx, strokeColor)
    }

fun ripple(content: Drawable, color: Int = 0x33FFFFFF): RippleDrawable =
    RippleDrawable(ColorStateList.valueOf(color), content, null)

fun Context.panelBg(radiusDp: Float = 16f, color: Int = Palette.PANEL, stroke: Int = Palette.STROKE): Drawable =
    rounded(color, dpf(radiusDp), stroke, dp(1f))

fun actionButton(context: Context, label: String, primary: Boolean = true, heightDp: Int = 46): TextView {
    val tv = textView(
        context, label, 11f,
        if (primary) Palette.BLACK else Palette.TEXT,
        context.condensedBold(), 0.14f, Gravity.CENTER
    )
    val content = if (primary) {
        rounded(Palette.AMBER, context.dpf(heightDp / 2f), 0x55FFFFFF, context.dp(1f))
    } else {
        rounded(Palette.PANEL2, context.dpf(heightDp / 2f), Palette.STROKE_STRONG, context.dp(1f))
    }
    tv.background = ripple(content)
    tv.isClickable = true
    tv.isFocusable = true
    tv.minHeight = context.dp(heightDp.toFloat())
    tv.gravity = Gravity.CENTER
    tv.setPadding(context.dp(16f), 0, context.dp(16f), 0)
    return tv
}

fun Context.card(paddingDp: Float = 14f, radiusDp: Float = 16f): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = panelBg(radiusDp)
        setPadding(dp(paddingDp), dp(paddingDp), dp(paddingDp), dp(paddingDp))
    }

fun Context.space(heightDp: Float): Space = Space(this).apply {
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp))
}

fun Context.hSpace(widthDp: Float): Space = Space(this).apply {
    layoutParams = LinearLayout.LayoutParams(dp(widthDp), 1)
}

fun Context.sectionTitle(text: String): TextView = textView(
    this, text, 9f, Palette.AMBER, condensedBold(), 0.22f
).apply {
    setPadding(dp(4f), dp(6f), 0, dp(6f))
}

fun Context.divider(): View = View(this).apply {
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1f)).also {
        it.topMargin = dp(10f)
        it.bottomMargin = dp(10f)
    }
    setBackgroundColor(0x14FFFFFF)
}

class SwitchRow(
    context: Context,
    title: String,
    subtitle: String,
    checked: Boolean,
    private val onChange: (Boolean) -> Unit,
) : LinearLayout(context) {
    val toggle: Switch

    init {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, context.dp(6f), 0, context.dp(6f))
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        col.addView(textView(context, title, 11f, Palette.TEXT, context.medium(), 0.06f))
        if (subtitle.isNotEmpty()) {
            col.addView(textView(context, subtitle, 8.5f, Palette.MUTED, context.regular()))
        }
        addView(col, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        toggle = Switch(context).apply {
            isChecked = checked
            thumbTintList = ColorStateList.valueOf(Palette.AMBER)
            trackTintList = ColorStateList.valueOf(0x55FF8A1F)
            setOnCheckedChangeListener { _, v -> onChange(v) }
        }
        addView(toggle, LayoutParams(context.dp(48f), context.dp(32f)))
    }
}

class SliderRow(
    context: Context,
    private val title: String,
    private val rangeMin: Float,
    private val rangeMax: Float,
    private val step: Float,
    value: Float,
    private val format: (Float) -> String,
    private val onChange: (Float) -> Unit,
) : LinearLayout(context) {
    private val valueLabel: TextView
    private val bar: SeekBar
    private val steps: Int = ((rangeMax - rangeMin) / step).toInt().coerceAtLeast(1)

    init {
        orientation = LinearLayout.VERTICAL
        setPadding(0, context.dp(6f), 0, 0)
        val head = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(
            textView(context, title, 10.5f, Palette.TEXT, context.medium(), 0.08f),
            LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        valueLabel = textView(context, format(value), 10f, Palette.AMBER, context.mono(), 0f, Gravity.END)
        head.addView(valueLabel)
        addView(head)
        bar = SeekBar(context).apply {
            max = steps
            progress = (((value - rangeMin) / step).toInt()).coerceIn(0, steps)
            progressTintList = ColorStateList.valueOf(Palette.AMBER)
            thumbTintList = ColorStateList.valueOf(Palette.AMBER_SOFT)
            setPadding(0, context.dp(6f), 0, context.dp(6f))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val v = rangeMin + progress * step
                    valueLabel.text = format(v)
                    if (fromUser) onChange(v)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        addView(bar, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    fun setValue(v: Float) {
        val p = (((v - rangeMin) / step).toInt()).coerceIn(0, steps)
        if (bar.progress != p) bar.progress = p
        valueLabel.text = format(v)
    }
}

class Segmented(
    context: Context,
    private val options: List<String>,
    selected: Int,
    private val onChange: (Int) -> Unit,
) : LinearLayout(context) {
    private var selectedIndex = selected
    private val cells = ArrayList<TextView>()

    init {
        orientation = LinearLayout.HORIZONTAL
        background = rounded(Palette.PANEL2, context.dpf(11f), Palette.STROKE, context.dp(1f))
        setPadding(context.dp(3f), context.dp(3f), context.dp(3f), context.dp(3f))
        options.forEachIndexed { i, label ->
            val cell = textView(context, label, 9f, Palette.MUTED, context.medium(), 0.06f, Gravity.CENTER)
            cell.setPadding(context.dp(4f), context.dp(9f), context.dp(4f), context.dp(9f))
            cell.isClickable = true
            cell.setOnClickListener {
                if (selectedIndex != i) {
                    selectedIndex = i
                    paint()
                    onChange(i)
                }
            }
            addView(cell, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            cells.add(cell)
        }
        paint()
    }

    private fun paint() {
        cells.forEachIndexed { i, cell ->
            val on = i == selectedIndex
            cell.background = if (on) {
                rounded(0x4DFF8A1F, context.dpf(8f), Palette.AMBER, context.dp(1f))
            } else null
            cell.setTextColor(if (on) Palette.AMBER else Palette.MUTED)
        }
    }

    fun select(index: Int, notify: Boolean = false) {
        if (index !in options.indices || index == selectedIndex) return
        selectedIndex = index
        paint()
        if (notify) onChange(index)
    }
}

class MeterView(context: Context) : View(context) {
    var db: Float = -120f
        set(value) {
            field = value
            invalidate()
        }

    private val bgPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0C0E12.toInt()
    }
    private val barPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val markerPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        strokeWidth = context.dpf(1.5f)
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        val r = height / 2f
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, bgPaint)
        val norm = ((db + 60f) / 60f).coerceIn(0f, 1f)
        if (norm > 0.01f) {
            barPaint.shader = android.graphics.LinearGradient(
                0f, 0f, width.toFloat(), 0f,
                intArrayOf(Palette.GREEN, Palette.GREEN, Palette.YELLOW, Palette.RED),
                floatArrayOf(0f, 0.62f, 0.82f, 1f),
                android.graphics.Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(0f, 0f, width * norm, height.toFloat(), r, r, barPaint)
        }
        for (i in 0..12) {
            val x = width * i / 12f
            canvas.drawLine(x, 0f, x, height.toFloat(), markerPaint.apply { alpha = 14 })
        }
    }
}

fun Context.darkDialog(content: LinearLayout): Dialog {
    val dialog = Dialog(this)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    dialog.setContentView(content)
    val width = (resources.displayMetrics.widthPixels * 0.90f).toInt()
    dialog.window?.apply {
        setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        setDimAmount(0.6f)
    }
    dialog.setOnShowListener {
        dialog.window?.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
    }
    return dialog
}

fun Context.dialogPanel(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = rounded(Palette.PANEL, dpf(20f), Palette.STROKE_STRONG, dp(1f))
    setPadding(dp(20f), dp(20f), dp(20f), dp(18f))
}

fun Context.dialogTitle(title: String): TextView = textView(
    this, title, 15f, Palette.TEXT, condensedBold(), 0.12f
)

fun Context.dialogBody(body: String): TextView = textView(
    this, body, 10.5f, Palette.MUTED, regular(), 0f
).apply {
    setLineSpacing(dp(3f).toFloat(), 1f)
    setPadding(0, dp(10f), 0, dp(14f))
}

fun Context.dialogButtonRow(vararg buttons: TextView): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.END
    buttons.forEachIndexed { i, b ->
        addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also {
            if (i > 0) it.leftMargin = dp(8f)
        })
    }
}

fun Context.textField(hint: String, multiline: Boolean = false): EditText = EditText(this).apply {
    this.hint = hint
    setTextColor(Palette.TEXT)
    setHintTextColor(Palette.MUTED)
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
    typeface = regular()
    background = rounded(Palette.PANEL2, dpf(12f), Palette.STROKE, dp(1f))
    setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
    inputType = if (multiline) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
    else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
    maxLines = if (multiline) 3 else 1
    setSingleLine(!multiline)
    isFocusableInTouchMode = true
}

fun View.margins(left: Int = 0, top: Int = 0, right: Int = 0, bottom: Int = 0) {
    val lp = layoutParams
    if (lp is ViewGroup.MarginLayoutParams) {
        lp.setMargins(left, top, right, bottom)
        layoutParams = lp
    }
}

fun blend(a: Int, b: Int, f: Float): Int {
    val fa = 1f - f
    return Color.argb(
        255,
        (Color.red(a) * fa + Color.red(b) * f).toInt(),
        (Color.green(a) * fa + Color.green(b) * f).toInt(),
        (Color.blue(a) * fa + Color.blue(b) * f).toInt()
    )
}

fun lighten(color: Int, f: Float): Int = blend(color, 0xFFFFFFFF.toInt(), f)
fun darken(color: Int, f: Float): Int = blend(color, 0xFF000000.toInt(), f)
fun withAlpha(color: Int, alpha: Int): Int =
    (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)
