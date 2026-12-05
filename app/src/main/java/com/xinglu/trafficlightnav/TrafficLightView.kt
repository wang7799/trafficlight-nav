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
 * 绘制竖直排列的红 / 黄 / 绿三盏灯，当前状态高亮，其余灯熄灭。
 * 带圆角灯框背景和径向发光效果。
 */
class TrafficLightView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class LightState {
        RED, YELLOW, GREEN, OFF
    }

    private val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private var state: LightState = LightState.OFF

    private var diameterDp = 100f
    private var gapDp = 16f

    private var cx = 0f
    private var cy = 0f
    private var radius = 0f
    private var glowRadius = 0f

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
        this.state = state
        invalidate()
    }

    fun currentState(): LightState = state

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val density = context.resources.displayMetrics.density
        val diameter = diameterDp * density
        radius = diameter / 2f
        glowRadius = radius * 1.4f
        cx = w / 2f
        cy = h / 2f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val density = context.resources.displayMetrics.density
        val gap = gapDp * density
        val framePadding = 12f * density

        val positions = floatArrayOf(
            cy - (radius + gap),
            cy,
            cy + (radius + gap)
        )

        val stateIndex = when (state) {
            LightState.RED -> 1
            LightState.YELLOW -> 2
            LightState.GREEN -> 3
            LightState.OFF -> 0
        }

        // 1. 绘制圆角灯框背景
        val frameTop = positions[0] - radius - framePadding
        val frameBottom = positions[2] + radius + framePadding
        val frameLeft = cx - radius - framePadding
        val frameRight = cx + radius + framePadding
        val frameRect = RectF(frameLeft, frameTop, frameRight, frameBottom)
        framePaint.color = ContextCompat.getColor(context, R.color.bg_surface)
        canvas.drawRoundRect(frameRect, 20f * density, 20f * density, framePaint)

        // 2. 绘制熄灭灯底色
        lightPaint.color = colors[4]
        for (i in positions.indices) {
            canvas.drawCircle(cx, positions[i], radius, lightPaint)
        }

        // 3. 绘制发光光晕（仅当前亮灯）
        if (stateIndex > 0) {
            glowPaint.color = colors[stateIndex]
            glowPaint.alpha = 50
            canvas.drawCircle(cx, positions[stateIndex - 1], glowRadius, glowPaint)
            glowPaint.alpha = 25
            canvas.drawCircle(cx, positions[stateIndex - 1], glowRadius * 1.2f, glowPaint)
        }

        // 4. 绘制三盏灯本体
        for (i in positions.indices) {
            val isActive = (i + 1 == stateIndex)
            lightPaint.color = if (isActive) colors[i + 1] else colors[4]
            canvas.drawCircle(cx, positions[i], radius, lightPaint)

            // 亮灯时画高光边
            if (isActive) {
                highlightPaint.color = 0x55FFFFFF.toInt()
                highlightPaint.strokeWidth = density * 2f
                canvas.drawCircle(cx, positions[i], radius * 0.9f, highlightPaint)

                // 内部高光点（模拟反光）
                lightPaint.color = 0x33FFFFFF.toInt()
                canvas.drawCircle(
                    cx - radius * 0.25f,
                    positions[i] - radius * 0.25f,
                    radius * 0.3f,
                    lightPaint
                )
            }
        }
    }
}
