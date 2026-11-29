package com.altomedia.altomax.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import com.altomedia.altomax.model.EffectType
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Top-down, photo-realistic stompbox chassis with four knobs and a footswitch. */
class PedalView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    var onParamChange: ((Int, Float) -> Unit)? = null
    var onParamReset: ((Int) -> Unit)? = null
    var onToggle: (() -> Unit)? = null
    /** -1 = previous pedal, +1 = next pedal. */
    var onSwipe: ((Int) -> Unit)? = null

    private val knobs = Array(4) { KnobView(context) }
    private val footswitch = FootswitchView(context)
    private val density = resources.displayMetrics.density
    private val scaled = resources.displayMetrics.scaledDensity

    private var type: EffectType = EffectType.DRIVE
    private var enabled = true
    private var accent = EffectType.DRIVE.color
    private val bodyRect = RectF()
    private var bodyShader: Shader? = null
    private var ledGlow: Shader? = null
    private var bezelShader: Shader? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        letterSpacing = 0.30f
    }
    private val modelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        letterSpacing = 0.18f
    }
    private val tinyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        letterSpacing = 0.12f
    }
    private val screwPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val jackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ledPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clipPath = Path()
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var swiping = false

    init {
        setWillNotDraw(false)
        clipToPadding = false
        for (i in 0 until 4) {
            val knob = knobs[i]
            knob.onValueChange = { v -> onParamChange?.invoke(i, v) }
            knob.onReset = { onParamReset?.invoke(i) }
            addView(knob)
        }
        footswitch.onToggle = { onToggle?.invoke() }
        addView(footswitch)
    }

    fun bind(type: EffectType, enabled: Boolean, params: FloatArray) {
        this.type = type
        this.enabled = enabled
        this.accent = type.color
        for (i in 0 until 4) {
            val def = type.params[i]
            val v = params.getOrElse(i) { def.toNorm(def.default) }
            knobs[i].label = def.label
            knobs[i].value = v
            knobs[i].displayText = def.display(v)
            knobs[i].accent = accent
            knobs[i].active = enabled
        }
        ledGlow = null
        bodyShader = null
        requestLayout()
        invalidate()
    }

    fun refreshValues(params: FloatArray) {
        for (i in 0 until 4) {
            val def = type.params[i]
            val v = params.getOrElse(i) { def.toNorm(def.default) }
            if (knobs[i].value != v) {
                knobs[i].value = v
                knobs[i].displayText = def.display(v)
            }
        }
    }

    fun setEnabledState(on: Boolean) {
        enabled = on
        knobs.forEach { it.active = on }
        invalidate()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                swiping = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.x - downX
                val dy = ev.y - downY
                if (!swiping && abs(dx) > touchSlop * 2 && abs(dx) > abs(dy) * 1.5f) {
                    swiping = true
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> swiping = false
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                swiping = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!swiping) {
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    if (abs(dx) > touchSlop * 2 && abs(dx) > abs(dy) * 1.5f) swiping = true
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (swiping) {
                    val dx = ev.x - downX
                    if (abs(dx) > dp(44f)) {
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSwipe?.invoke(if (dx < 0) 1 else -1)
                    }
                }
                swiping = false
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                swiping = false
                return true
            }
        }
        return super.onTouchEvent(ev)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val availW = MeasureSpec.getSize(widthMeasureSpec)
        val availH = MeasureSpec.getSize(heightMeasureSpec)
        val ratio = 0.60f
        var w = if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) dp(320f).toInt() else availW
        var h = (w / ratio).toInt()
        if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED && h > availH) {
            h = availH
            w = (h * ratio).toInt()
        }
        if (w < dp(180f).toInt()) w = dp(180f).toInt()
        if (h < dp(300f).toInt()) h = dp(300f).toInt()
        setMeasuredDimension(w, h)

        val m = dp(7f)
        val bodyW = w - m * 2f
        val bodyH = h - m * 2f
        val cell = bodyW / 4f
        val kw = (cell * 0.94f).toInt()
        val kh = kw + dp(34f).toInt()
        for (knob in knobs) {
            knob.measure(
                MeasureSpec.makeMeasureSpec(kw, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(kh, MeasureSpec.EXACTLY)
            )
        }
        val fs = (bodyW * 0.27f).toInt()
        footswitch.measure(
            MeasureSpec.makeMeasureSpec(fs, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(fs, MeasureSpec.EXACTLY)
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val m = dp(7f)
        val bodyW = width - m * 2f
        val bodyH = height - m * 2f
        val cell = bodyW / 4f
        val cy = m + bodyH * 0.315f
        for (i in 0 until 4) {
            val knob = knobs[i]
            val kw = knob.measuredWidth
            val left = (m + i * cell + (cell - kw) / 2f).toInt()
            val knobCy = kw * 0.86f / 2f + dp(3f)
            val top = (cy - knobCy).toInt()
            knob.layout(left, top, left + kw, top + knob.measuredHeight)
        }
        val fs = footswitch.measuredWidth
        val fcy = (m + bodyH * 0.725f).toInt()
        footswitch.layout((width - fs) / 2, fcy - fs / 2, (width + fs) / 2, fcy + fs / 2)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val m = dp(7f)
        bodyRect.set(m, m, w - m, h - m)
        bodyShader = LinearGradient(
            bodyRect.left, bodyRect.top, bodyRect.right, bodyRect.bottom,
            intArrayOf(lighten(accent, 0.18f), accent, darken(accent, 0.62f)),
            floatArrayOf(0f, 0.46f, 1f), Shader.TileMode.CLAMP
        )
        bezelShader = RadialGradient(
            w / 2f, h * 0.545f, dp(12f),
            intArrayOf(0xFFD8DDE4.toInt(), 0xFF6C747F.toInt(), 0xFF262A31.toInt()),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val m = dp(7f)
        val r = dp(15f)

        // layered soft shadow
        paint.shader = null
        for (i in 5 downTo 1) {
            paint.color = withAlpha(0xFF000000.toInt(), 10 + (6 - i) * 5)
            canvas.drawRoundRect(
                m - i * dp(1.2f), m + i * dp(1.6f),
                w - m + i * dp(1.2f), h - m + i * dp(2.2f), r + i, r + i, paint
            )
        }

        // chassis
        paint.alpha = 255
        paint.shader = bodyShader
        canvas.drawRoundRect(bodyRect, r, r, paint)
        paint.shader = null

        // brushed metal grain
        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(bodyRect, r, r, Path.Direction.CW)
        canvas.clipPath(clipPath)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(0.7f)
        var y = bodyRect.top
        var i = 0
        while (y < bodyRect.bottom) {
            paint.color = if (i % 2 == 0) 0x06FFFFFF else 0x04000000
            canvas.drawLine(bodyRect.left, y, bodyRect.right, y, paint)
            y += dp(4f)
            i++
        }
        // diagonal sheen
        paint.style = Paint.Style.FILL
        paint.alpha = 255
        paint.shader = LinearGradient(
            bodyRect.left, bodyRect.top, bodyRect.right, bodyRect.bottom * 0.6f,
            intArrayOf(0x14FFFFFF, 0x00FFFFFF, 0x26000000),
            floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(bodyRect, paint)

        // top sheen
        paint.alpha = 255
        paint.shader = RadialGradient(
            w * 0.32f, bodyRect.top + h * 0.10f, w * 0.85f,
            intArrayOf(0x1FFFFFFF, 0x00FFFFFF),
            floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(bodyRect, paint)

        // edge vignette
        paint.alpha = 255
        paint.shader = RadialGradient(
            w / 2f, h * 0.42f, w * 0.95f,
            intArrayOf(0x00000000, 0x00000000, 0x44000000),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawRect(bodyRect, paint)
        paint.shader = null
        canvas.restore()

        // rim + bevel
        stroke.shader = null
        stroke.color = 0x66FFFFFF
        stroke.strokeWidth = dp(1.4f)
        canvas.drawRoundRect(bodyRect, r, r, stroke)
        stroke.color = 0x55000000
        stroke.strokeWidth = dp(1f)
        canvas.drawRoundRect(
            bodyRect.left + dp(2f), bodyRect.top + dp(2f),
            bodyRect.right - dp(2f), bodyRect.bottom - dp(2f), r - dp(2f), r - dp(2f), stroke
        )
        paint.color = 0x30FFFFFF
        canvas.drawRoundRect(
            bodyRect.left + dp(4f), bodyRect.top + dp(4f),
            bodyRect.right - dp(4f), bodyRect.top + dp(7f), dp(4f), dp(4f), paint
        )

        // screws
        val inset = dp(14f)
        screw(canvas, bodyRect.left + inset, bodyRect.top + inset, dp(4.2f))
        screw(canvas, bodyRect.right - inset, bodyRect.top + inset, dp(4.2f))
        screw(canvas, bodyRect.left + inset, bodyRect.bottom - inset, dp(4.2f))
        screw(canvas, bodyRect.right - inset, bodyRect.bottom - inset, dp(4.2f))

        // brand
        brandPaint.textSize = (width / 21f).coerceAtLeast(19f * density).coerceAtMost(30f * density)
        brandPaint.color = 0xF2FFFFFF.toInt()
        canvas.drawText("ALTOMAX", w / 2f, m + h * 0.062f, brandPaint)
        modelPaint.textSize = 7.6f * scaled
        modelPaint.color = withAlpha(0xFFFFFFFF.toInt(), 185)
        canvas.drawText("${type.model}   ${type.fullName}", w / 2f, m + h * 0.098f, modelPaint)
        tinyPaint.textSize = 5.6f * scaled
        tinyPaint.color = withAlpha(0xFFFFFFFF.toInt(), 120)
        canvas.drawText("MULTI EFFECTS PEDAL", w / 2f, m + h * 0.121f, tinyPaint)

        // side jacks
        jack(canvas, bodyRect.left + dp(1f), m + h * 0.178f, dp(9.5f))
        jack(canvas, bodyRect.right - dp(1f), m + h * 0.178f, dp(9.5f))
        tinyPaint.textSize = 6f * scaled
        tinyPaint.color = 0xCCFFFFFF.toInt()
        canvas.drawText("IN", bodyRect.left + dp(24f), m + h * 0.178f + dp(2f), tinyPaint)
        canvas.drawText("OUT", bodyRect.right - dp(26f), m + h * 0.178f + dp(2f), tinyPaint)

        // LED
        val ledY = h * 0.545f
        ledPaint.alpha = 255
        ledPaint.shader = bezelShader
        ledPaint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(w / 2f, ledY, dp(9.5f), ledPaint)
        ledPaint.shader = null
        ledPaint.color = 0xFF1A1D22.toInt()
        canvas.drawCircle(w / 2f, ledY, dp(7.2f), ledPaint)

        if (enabled) {
            if (ledGlow == null) {
                ledGlow = RadialGradient(
                    w / 2f, ledY, dp(26f),
                    intArrayOf(0x88FF3B30.toInt(), 0x33FF3B30, 0x00FF3B30),
                    floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
                )
            }
            ledPaint.alpha = 255
            ledPaint.shader = ledGlow
            canvas.drawCircle(w / 2f, ledY, dp(26f), ledPaint)
            ledPaint.shader = null
            ledPaint.color = 0xFFFF3B30.toInt()
            canvas.drawCircle(w / 2f, ledY, dp(6.2f), ledPaint)
            ledPaint.color = 0x66FFFFFF
            canvas.drawCircle(w / 2f - dp(1.8f), ledY - dp(1.8f), dp(2f), ledPaint)
        } else {
            ledPaint.color = 0xFF57120F.toInt()
            canvas.drawCircle(w / 2f, ledY, dp(6.2f), ledPaint)
        }
        tinyPaint.textSize = 6.2f * scaled
        tinyPaint.color = if (enabled) 0xFFFF8A80.toInt() else 0x66FFFFFF
        canvas.drawText(if (enabled) "ON" else "BYPASS", w / 2f, ledY + dp(20f), tinyPaint)

        // bottom silkscreen
        tinyPaint.textSize = 5.4f * scaled
        tinyPaint.color = withAlpha(0xFFFFFFFF.toInt(), 105)
        canvas.drawText("TRUE BYPASS  •  9V DC  •  ALTOMEDIA", w / 2f, h - m - dp(13f), tinyPaint)
        tinyPaint.textSize = 4.8f * scaled
        tinyPaint.color = withAlpha(0xFFFFFFFF.toInt(), 75)
        canvas.drawText("SN.AMX-${type.model}-0001", w / 2f, h - m - dp(5f), tinyPaint)
    }

    private fun screw(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        screwPaint.color = 0xFF15181D.toInt()
        canvas.drawCircle(cx, cy + dp(0.7f), radius, screwPaint)
        screwPaint.alpha = 255
        screwPaint.shader = RadialGradient(
            cx - radius * 0.3f, cy - radius * 0.35f, radius * 1.4f,
            intArrayOf(0xFFC9CFD7.toInt(), 0xFF7C848F.toInt(), 0xFF3A4048.toInt()),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, screwPaint)
        screwPaint.shader = null
        paint.color = 0xAA2A2F36.toInt()
        paint.strokeWidth = dp(1.1f)
        paint.style = Paint.Style.STROKE
        canvas.drawLine(cx - radius * 0.55f, cy, cx + radius * 0.55f, cy, paint)
        canvas.drawLine(cx, cy - radius * 0.55f, cx, cy + radius * 0.55f, paint)
        paint.style = Paint.Style.FILL
    }

    private fun jack(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        jackPaint.color = 0xFF0A0C0F.toInt()
        canvas.drawCircle(cx, cy, radius + dp(2.5f), jackPaint)
        jackPaint.alpha = 255
        jackPaint.shader = RadialGradient(
            cx - radius * 0.3f, cy - radius * 0.35f, radius * 1.5f,
            intArrayOf(0xFFD5DAE1.toInt(), 0xFF858D98.toInt(), 0xFF3B414A.toInt()),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, jackPaint)
        jackPaint.shader = null
        jackPaint.color = 0xFF080A0D.toInt()
        canvas.drawCircle(cx, cy, radius * 0.62f, jackPaint)
        jackPaint.color = 0xFF232830.toInt()
        canvas.drawCircle(cx, cy, radius * 0.42f, jackPaint)
    }

    private fun dp(v: Float): Float = v * density
}

/** Chunky metal stomp switch with a real press animation. */
class FootswitchView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var onToggle: (() -> Unit)? = null
    private var pressed = false
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var capShader: Shader? = null
    private var washerShader: Shader? = null

    init {
        isClickable = true
        isFocusable = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val r = w / 2f
        capShader = RadialGradient(
            w * 0.36f, h * 0.32f, r * 0.95f,
            intArrayOf(0xFFF1F4F8.toInt(), 0xFFB7BEC8.toInt(), 0xFF6E7681.toInt(), 0xFF3B4149.toInt()),
            floatArrayOf(0f, 0.38f, 0.75f, 1f), Shader.TileMode.CLAMP
        )
        washerShader = RadialGradient(
            w / 2f, h / 2f, r,
            intArrayOf(0xFF2A2F36.toInt(), 0xFF14171C.toInt(), 0xFF07080A.toInt()),
            floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val r = w / 2f

        paint.color = 0x77000000
        canvas.drawCircle(cx, cy + dp(2f), r, paint)

        paint.alpha = 255
        paint.shader = washerShader
        canvas.drawCircle(cx, cy, r, paint)
        paint.shader = null

        stroke.color = 0x44FFFFFF
        stroke.strokeWidth = dp(1.2f)
        canvas.drawCircle(cx, cy, r - dp(1f), stroke)
        stroke.color = 0x55000000
        stroke.strokeWidth = dp(1.4f)
        canvas.drawCircle(cx, cy, r * 0.74f, stroke)

        // knurled washer ring
        paint.strokeWidth = dp(1f)
        paint.style = Paint.Style.STROKE
        for (i in 0 until 40) {
            val a = Math.toRadians(i * 9.0)
            paint.color = if (i % 2 == 0) 0x1AFFFFFF else 0x22000000
            canvas.drawLine(
                cx + (cos(a) * r * 0.78f).toFloat(), cy + (sin(a) * r * 0.78f).toFloat(),
                cx + (cos(a) * r * 0.97f).toFloat(), cy + (sin(a) * r * 0.97f).toFloat(), paint
            )
        }
        paint.style = Paint.Style.FILL

        val offset = if (pressed) dp(2.2f) else 0f
        val capR = r * 0.64f
        paint.color = 0x88000000.toInt()
        canvas.drawCircle(cx, cy + dp(3f) + offset, capR, paint)
        paint.alpha = 255
        paint.shader = capShader
        canvas.drawCircle(cx, cy + offset, capR, paint)
        paint.shader = null
        paint.color = 0x33FFFFFF
        canvas.drawCircle(cx - capR * 0.15f, cy - capR * 0.28f + offset, capR * 0.62f, paint)
        paint.color = if (pressed) 0x22000000 else 0x12000000
        canvas.drawCircle(cx, cy + offset, capR * 0.7f, paint)
        stroke.color = 0x66000000
        stroke.strokeWidth = dp(1.2f)
        canvas.drawCircle(cx, cy + offset, capR, stroke)
        paint.color = 0xAAFFFFFF.toInt()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(1f)
        canvas.drawCircle(cx - capR * 0.08f, cy - capR * 0.1f + offset, capR * 0.82f, paint)
        paint.style = Paint.Style.FILL
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressed = true
                invalidate()
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                return true
            }
            MotionEvent.ACTION_UP -> {
                pressed = false
                invalidate()
                if (event.x >= 0 && event.y >= 0 && event.x <= width && event.y <= height) {
                    performClick()
                    onToggle?.invoke()
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pressed = false
                invalidate()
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
