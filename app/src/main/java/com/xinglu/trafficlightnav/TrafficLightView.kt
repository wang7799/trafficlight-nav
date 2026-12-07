package com.xinglu.trafficlightnav

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

/**
 * 车机专用红绿灯自定义 View。
 *
 * 圆角灯框 + 径向发光 + 内部反光高光。
 * 尺寸完全由控件可用空间决定：给定宽高后自动把三盏灯撑满，
 * 因此在 33 英寸超宽屏和普通 16:9 屏上都能正确铺开。
 */
class TrafficLightView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class LightState { RED, YELLOW, GREEN, OFF }

    private val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private var state: LightState = LightState.OFF

    private var cx = 0f
    private var cy = 0f
    private var radius = 0f
    private var gap = 0f

    private val colors: IntArray

    init {
        colors = intArrayOf(
            ContextCompat.getColor(context, android.R.color.transparent),
            ContextCompat.getColor(context, R.color.light_red),
            ContextCompat.getColor(context, R.color.light_yellow),
            ContextCompat.getColor(context, R.color.light_green),
            ContextCompat.getColor(context, R.color.light_off)
        )
    }

    fun setState(state: LightState) {
        if (this.state == state) return
        this.state = state
        invalidate()
    }

    fun currentState(): LightState = state

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val density = context.resources.displayMetrics.density
        val framePadding = FRAME_PADDING_DP * density

        // 竖排三盏灯：总高 = 3d + 2*gap，其中 gap = GAP_RATIO * d
        val availH = (h - 2 * framePadding).coerceAtLeast(1f)
        val availW = (w - 2 * framePadding).coerceAtLeast(1f)
        val diameter = minOf(availW, availH / (3f + 2f * GAP_RATIO))

        radius = diameter / 2f
        gap = diameter * GAP_RATIO
        cx = w / 2f
        cy = h / 2f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (radius <= 0f) return

        val density = context.resources.displayMetrics.density
        val framePadding = FRAME_PADDING_DP * density
        val step = radius * 2f + gap

        val centerY = floatArrayOf(cy - step, cy, cy + step)

        val stateIndex = when (state) {
            LightState.RED -> 1
            LightState.YELLOW -> 2
            LightState.GREEN -> 3
            LightState.OFF -> 0
        }

        // 1. 圆角灯框
        val frameRect = RectF(
            cx - radius - framePadding,
            centerY[0] - radius - framePadding,
            cx + radius + framePadding,
            centerY[2] + radius + framePadding
        )
        framePaint.color = ContextCompat.getColor(context, R.color.bg_surface)
        canvas.drawRoundRect(frameRect, radius * 0.35f, radius * 0.35f, framePaint)

        // 2. 熄灭灯底色
        lightPaint.color = colors[4]
        for (y in centerY) {
            canvas.drawCircle(cx, y, radius, lightPaint)
        }

        // 3. 发光光晕
        if (stateIndex > 0) {
            val activeY = centerY[stateIndex - 1]
            glowPaint.color = colors[stateIndex]
            glowPaint.alpha = 46
            canvas.drawCircle(cx, activeY, radius * 1.45f, glowPaint)
            glowPaint.alpha = 22
            canvas.drawCircle(cx, activeY, radius * 1.9f, glowPaint)
        }

        // 4. 三盏灯
        for (i in centerY.indices) {
            val isActive = (i + 1 == stateIndex)
            lightPaint.color = if (isActive) colors[i + 1] else colors[4]
            canvas.drawCircle(cx, centerY[i], radius, lightPaint)

            if (isActive) {
                highlightPaint.color = 0x44FFFFFF.toInt()
                highlightPaint.strokeWidth = density * 1.5f
                canvas.drawCircle(cx, centerY[i], radius * 0.88f, highlightPaint)

                lightPaint.color = 0x28FFFFFF.toInt()
                canvas.drawCircle(
                    cx - radius * 0.28f,
                    centerY[i] - radius * 0.28f,
                    radius * 0.28f,
                    lightPaint
                )
            }
        }
    }

    private companion object {
        const val GAP_RATIO = 0.22f
        const val FRAME_PADDING_DP = 10f
    }
}
