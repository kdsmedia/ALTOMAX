package com.altomedia.altomax.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Realistic chicken-head / aluminium pedal knob with drag control. */
class KnobView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var label: String = "PARAM"
        set(value) { field = value; invalidate() }
    var value: Float = 0.5f
        set(v) {
            field = v.coerceIn(0f, 1f)
            invalidate()
        }
    var displayText: String = ""
        set(value) { field = value; invalidate() }
    var accent: Int = Palette.AMBER
        set(value) { field = value; ringShader = null; invalidate() }
    var active: Boolean = true
        set(value) { field = value; invalidate() }
    var compact: Boolean = false
        set(value) { field = value; requestLayout(); invalidate() }
    var onValueChange: ((Float) -> Unit)? = null
    var onReset: (() -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val scaled = resources.displayMetrics.scaledDensity
    private var startY = 0f
    private var startValue = 0f
    private var dragging = false
    private var travelled = 0f
    private var lastHaptic = 0f
    private var resetRunnable: Runnable? = null
    private var diameter = 0f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var bodyShader: Shader? = null
    private var ringShader: Shader? = null
    private var capShader: Shader? = null
    private var glowShader: Shader? = null
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        letterSpacing = 0.1f
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("monospace", Typeface.BOLD)
    }

    init {
        isClickable = true
        isFocusable = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val width = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) dp(84f).toInt() else w
        val extra = if (compact) dp(2f).toInt() else dp(34f).toInt()
        val height = if (compact) width else width + extra
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
    }

    private fun dp(v: Float): Float = v * density

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        diameter = if (compact) min(w - dp(6f), h - dp(15f)) else min(w - dp(6f), h - dp(34f))
        val r = diameter / 2f
        val cx = w / 2f
        val cy = if (compact) (h - dp(14f)) / 2f else r + dp(3f)
        bodyShader = LinearGradient(
            cx - r, cy - r, cx + r, cy + r,
            intArrayOf(0xFFF4F6F9.toInt(), 0xFFC7CED7.toInt(), 0xFF8B949F.toInt()),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        capShader = RadialGradient(
            cx - r * 0.35f, cy - r * 0.4f, r * 1.15f,
            intArrayOf(0xFFFFFFFF.toInt(), 0xFFDCE1E7.toInt(), 0xFF98A2AD.toInt()),
            floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP
        )
        ringShader = RadialGradient(
            cx, cy, r,
            intArrayOf(0x00000000, 0x00000000, 0x66000000),
            floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP
        )
        glowShader = RadialGradient(
            cx, cy, r,
            intArrayOf(blend(accent, 0xFFFFFFFF.toInt(), 0.4f), accent, 0x00FF8A1F),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val r = diameter / 2f
        val cx = w / 2f
        val cy = if (compact) (height - dp(14f)) / 2f else r + dp(3f)
        val dim = if (active) 1f else 0.45f

        // tick ring
        val tickCount = if (compact) 0 else 11
        for (i in 0 until tickCount) {
            val t = i / (tickCount - 1f)
            val a = Math.toRadians((-135f + 270f * t).toDouble())
            val r1 = r + dp(4f)
            val r2 = r + dp(8f)
            paint.color = if (t <= value + 0.001f) withAlpha(accent, (150 * dim).toInt())
            else withAlpha(0xFFFFFFFF.toInt(), (40 * dim).toInt())
            paint.strokeWidth = dp(if (i % 5 == 0) 1.8f else 1.1f)
            paint.style = Paint.Style.STROKE
            canvas.drawLine(
                cx + (cos(a) * r1).toFloat(), cy + (sin(a) * r1).toFloat(),
                cx + (cos(a) * r2).toFloat(), cy + (sin(a) * r2).toFloat(), paint
            )
        }
        paint.style = Paint.Style.FILL

        // drop shadow
        paint.color = 0x66000000
        canvas.drawCircle(cx, cy + dp(2.5f), r, paint)

        // outer ring
        stroke.alpha = 255
        stroke.shader = bodyShader
        stroke.strokeWidth = dp(3.5f)
        canvas.drawCircle(cx, cy, r - dp(1.8f), stroke)
        stroke.shader = null

        // body
        paint.alpha = 255
        paint.shader = bodyShader
        canvas.drawCircle(cx, cy, r - dp(3.2f), paint)
        paint.shader = null

        // knurled edge
        paint.strokeWidth = dp(1.1f)
        paint.style = Paint.Style.STROKE
        for (i in 0 until 44) {
            val a = Math.toRadians(i * 360.0 / 44.0)
            val r1 = r - dp(6.5f)
            val r2 = r - dp(3.4f)
            paint.color = if (i % 2 == 0) 0x55FFFFFF else 0x33000000
            canvas.drawLine(
                cx + (cos(a) * r1).toFloat(), cy + (sin(a) * r1).toFloat(),
                cx + (cos(a) * r2).toFloat(), cy + (sin(a) * r2).toFloat(), paint
            )
        }
        paint.style = Paint.Style.FILL

        // cap
        paint.alpha = 255
        paint.shader = capShader
        canvas.drawCircle(cx, cy, r - dp(9f), paint)
        paint.shader = null
        paint.color = withAlpha(0xFF000000.toInt(), (70 * dim).toInt())
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1f)
        canvas.drawCircle(cx, cy, r - dp(9f), paint)
        paint.style = Paint.Style.FILL

        // indicator
        val angle = Math.toRadians((-135f + 270f * value).toDouble())
        val ix1 = cx + (cos(angle) * r * 0.30f).toFloat()
        val iy1 = cy + (sin(angle) * r * 0.30f).toFloat()
        val ix2 = cx + (cos(angle) * r * 0.78f).toFloat()
        val iy2 = cy + (sin(angle) * r * 0.78f).toFloat()
        paint.color = if (active) accent else 0xFF6B717B.toInt()
        paint.strokeWidth = dp(2.6f)
        paint.strokeCap = Paint.Cap.ROUND
        paint.style = Paint.Style.STROKE
        canvas.drawLine(ix1, iy1, ix2, iy2, paint)
        paint.style = Paint.Style.FILL
        paint.strokeCap = Paint.Cap.BUTT

        if (!compact) {
            labelPaint.textSize = 9f * scaled
            labelPaint.color = if (active) 0xFFD7DAE0.toInt() else 0xFF6E747E.toInt()
            canvas.drawText(label, cx, cy + r + dp(17f), labelPaint)
            valuePaint.textSize = 8f * scaled
            valuePaint.color = if (active) withAlpha(lighten(accent, 0.72f), 235) else 0xFF5E646D.toInt()
            canvas.drawText(displayText, cx, cy + r + dp(29f), valuePaint)
        } else {
            valuePaint.textSize = 7f * scaled
            valuePaint.color = if (active) withAlpha(lighten(accent, 0.72f), 235) else 0xFF5E646D.toInt()
            canvas.drawText(displayText, cx, height - dp(1.5f), valuePaint)
        }

        if (dragging && active) {
            paint.color = 0xCC000000.toInt()
            val bw = dp(46f)
            val bh = dp(20f)
            val top = (cy - r - dp(26f)).coerceAtLeast(0f)
            canvas.drawRoundRect(RectF(cx - bw / 2, top, cx + bw / 2, top + bh), bh / 2, bh / 2, paint)
            valuePaint.textSize = 8.5f * scaled
            valuePaint.color = accent
            canvas.drawText(displayText, cx, top + bh * 0.68f, valuePaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!active) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                startY = event.y
                startValue = value
                dragging = true
                travelled = 0f
                lastHaptic = value
                scheduleReset()
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging) return false
                val dy = startY - event.y
                travelled = maxOf(travelled, abs(dy))
                if (abs(dy) > dp(3f)) cancelReset()
                val next = (startValue + dy / dp(170f)).coerceIn(0f, 1f)
                if (abs(next - value) > 0.0005f) {
                    value = next
                    if (abs(value - lastHaptic) >= 0.02f) {
                        lastHaptic = value
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    onValueChange?.invoke(value)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                cancelReset()
                if (dragging) {
                    dragging = false
                    invalidate()
                    performClick()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun scheduleReset() {
        val r = Runnable {
            onReset?.invoke()
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        }
        resetRunnable = r
        postDelayed(r, 650)
    }

    private fun cancelReset() {
        resetRunnable?.let { removeCallbacks(it) }
        resetRunnable = null
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)

    private fun blend(a: Int, b: Int, f: Float): Int {
        val fa = 1f - f
        return Color.argb(
            255,
            (Color.red(a) * fa + Color.red(b) * f).toInt(),
            (Color.green(a) * fa + Color.green(b) * f).toInt(),
            (Color.blue(a) * fa + Color.blue(b) * f).toInt()
        )
    }
}
