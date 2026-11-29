package com.altomedia.altomax.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout

/** Bottom navigation: EFEK / PRESET / SETING. */
class NavBar(context: Context, private val onSelect: (Int) -> Unit) : LinearLayout(context) {

    private val labels = listOf("EFEK", "PRESET", "SETING")
    private val items = ArrayList<NavItemView>()
    private var selected = 0

    init {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(0xF20B0C10.toInt())
        setPadding(0, context.dp(6f), 0, context.dp(4f))
        labels.forEachIndexed { i, label ->
            val item = NavItemView(context, i, label)
            item.isClickable = true
            item.setOnClickListener {
                select(i, false)
                onSelect(i)
            }
            addView(item, LayoutParams(0, context.dp(56f), 1f))
            items.add(item)
        }
    }

    fun select(index: Int, notify: Boolean = false) {
        if (index !in items.indices) return
        selected = index
        items.forEachIndexed { i, item -> item.navSelected = i == index }
        if (notify) onSelect(index)
    }

    fun selectedIndex(): Int = selected
}

class NavItemView(context: Context, private val kind: Int, private val label: String) : View(context) {
    var navSelected: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val scaled = resources.displayMetrics.scaledDensity
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        letterSpacing = 0.14f
    }
    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val color = if (navSelected) Palette.AMBER else 0xFF7D838E.toInt()
        val cx = w / 2f
        val iconCy = h * 0.38f
        val s = dp(9f)
        paint.color = color
        fill.color = color
        paint.strokeWidth = dp(1.8f)

        when (kind) {
            0 -> {
                // three sliders
                val ys = floatArrayOf(iconCy - s * 0.85f, iconCy, iconCy + s * 0.85f)
                val xs = floatArrayOf(0.32f, 0.68f, 0.46f)
                for (i in 0 until 3) {
                    canvas.drawLine(cx - s, ys[i], cx + s, ys[i], paint)
                    canvas.drawCircle(cx - s + 2 * s * xs[i], ys[i], dp(2.3f), fill)
                }
            }
            1 -> {
                // bookmark
                path.reset()
                path.moveTo(cx - s * 0.72f, iconCy - s)
                path.lineTo(cx + s * 0.72f, iconCy - s)
                path.lineTo(cx + s * 0.72f, iconCy + s)
                path.lineTo(cx, iconCy + s * 0.52f)
                path.lineTo(cx - s * 0.72f, iconCy + s)
                path.close()
                canvas.drawPath(path, paint)
            }
            else -> {
                // gear
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val r1 = s * 0.78f
                    val r2 = s * 1.08f
                    canvas.drawLine(
                        cx + (Math.cos(a) * r1).toFloat(), iconCy + (Math.sin(a) * r1).toFloat(),
                        cx + (Math.cos(a) * r2).toFloat(), iconCy + (Math.sin(a) * r2).toFloat(),
                        paint
                    )
                }
                canvas.drawCircle(cx, iconCy, s * 0.66f, paint)
                canvas.drawCircle(cx, iconCy, s * 0.26f, paint)
            }
        }

        labelPaint.textSize = 8.6f * scaled
        labelPaint.color = color
        canvas.drawText(label, cx, h - dp(6f), labelPaint)

        if (navSelected) {
            fill.color = Palette.AMBER
            val bw = dp(22f)
            val rect = android.graphics.RectF(cx - bw / 2, 0f, cx + bw / 2, dp(2.6f))
            canvas.drawRoundRect(rect, dp(2f), dp(2f), fill)
        }
    }

    private fun dp(v: Float): Float = v * density
}
