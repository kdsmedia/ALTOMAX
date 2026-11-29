package com.altomedia.altomax.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import com.altomedia.altomax.model.EffectType

/** Small pedal on the board strip. Tap = select, long-press = bypass. */
class MiniPedalView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var type: EffectType = EffectType.GATE
        set(value) {
            field = value
            rebuildShader()
            invalidate()
        }
    var isOn: Boolean = true
        set(value) { field = value; invalidate() }
    var isChosen: Boolean = false
        set(value) { field = value; invalidate() }
    var index: Int = 0
    var onSelect: ((Int) -> Unit)? = null
    var onToggle: ((Int) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val scaled = resources.displayMetrics.scaledDensity
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        letterSpacing = 0.06f
    }
    private val tinyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        letterSpacing = 0.16f
    }
    private var bodyShader: Shader? = null
    private var ledShader: Shader? = null
    private var downTime = 0L
    private var longFired = false
    private val handler = Handler(Looper.getMainLooper())
    private val longPress = Runnable {
        longFired = true
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        onToggle?.invoke(index)
    }

    init {
        isClickable = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(dp(70f).toInt(), dp(98f).toInt())
    }

    private fun rebuildShader() {
        if (width == 0 || height == 0) return
        bodyShader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(lighten(type.color, 0.30f), type.color, darken(type.color, 0.5f)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bodyShader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            intArrayOf(lighten(type.color, 0.30f), type.color, darken(type.color, 0.5f)),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
        ledShader = RadialGradient(
            w / 2f, h * 0.17f, dp(10f),
            intArrayOf(0x99FF3B30.toInt(), 0x22FF3B30, 0x00FF3B30),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = dp(9f)
        val rect = RectF(dp(3f), dp(3f), w - dp(3f), h - dp(3f))

        paint.color = 0x88000000.toInt()
        canvas.drawRoundRect(
            rect.left, rect.top + dp(3f), rect.right, rect.bottom + dp(2f), r, r, paint
        )

        paint.alpha = 255
        paint.shader = bodyShader
        canvas.drawRoundRect(rect, r, r, paint)
        paint.shader = null
        stroke.color = if (isChosen) Palette.AMBER else 0x44FFFFFF
        stroke.strokeWidth = if (isChosen) dp(2f) else dp(1f)
        canvas.drawRoundRect(rect, r, r, stroke)

        // top plate
        paint.color = 0x1C000000
        canvas.drawRoundRect(rect.left + dp(4f), rect.top + dp(4f), rect.right - dp(4f), rect.top + dp(8f), dp(3f), dp(3f), paint)

        // LED
        val ledY = h * 0.16f
        paint.color = 0xFF171A1F.toInt()
        canvas.drawCircle(w / 2f, ledY, dp(5.5f), paint)
        if (isOn) {
            paint.alpha = 255
            paint.shader = ledShader
            canvas.drawCircle(w / 2f, ledY, dp(10f), paint)
            paint.shader = null
            paint.color = 0xFFFF3B30.toInt()
            canvas.drawCircle(w / 2f, ledY, dp(3.6f), paint)
        } else {
            paint.color = 0xFF521310.toInt()
            canvas.drawCircle(w / 2f, ledY, dp(3.6f), paint)
        }

        // decorative knobs
        miniKnob(canvas, w * 0.34f, h * 0.42f, dp(7f))
        miniKnob(canvas, w * 0.66f, h * 0.42f, dp(7f))
        miniKnob(canvas, w * 0.5f, h * 0.60f, dp(6f))

        // name
        namePaint.textSize = 7.2f * scaled
        namePaint.color = if (isOn) 0xF2FFFFFF.toInt() else 0x88FFFFFF.toInt()
        canvas.drawText(type.shortName, w / 2f, h - dp(11f), namePaint)
        tinyPaint.textSize = 4.6f * scaled
        tinyPaint.color = 0x99FFFFFF.toInt()
        canvas.drawText(if (isOn) "ON" else "OFF", w / 2f, h - dp(4.5f), tinyPaint)

        if (!isOn) {
            paint.color = 0x66000000
            canvas.drawRoundRect(rect, r, r, paint)
        }
    }

    private fun miniKnob(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        paint.color = 0x99000000.toInt()
        canvas.drawCircle(cx, cy + dp(0.8f), r, paint)
        paint.alpha = 255
        paint.shader = RadialGradient(
            cx - r * 0.3f, cy - r * 0.35f, r * 1.4f,
            intArrayOf(0xFF4C525B.toInt(), 0xFF24282F.toInt(), 0xFF0B0D10.toInt()),
            floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r, paint)
        paint.shader = null
        stroke.color = 0x55FFFFFF
        stroke.strokeWidth = dp(0.8f)
        canvas.drawCircle(cx, cy, r, stroke)
        paint.color = 0xCCFFFFFF.toInt()
        paint.strokeWidth = dp(1.2f)
        canvas.drawLine(cx, cy, cx, cy - r * 0.65f, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downTime = System.currentTimeMillis()
                longFired = false
                handler.postDelayed(longPress, 420)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (Math.abs(event.y - height / 2f) > dp(20f)) {
                    handler.removeCallbacks(longPress)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPress)
                if (!longFired && System.currentTimeMillis() - downTime < 400) {
                    onSelect?.invoke(index)
                    performClick()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPress)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun dp(v: Float): Float = v * density
}
