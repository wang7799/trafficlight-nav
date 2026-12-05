package com.example.trafficlightcountdown

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

/**
 * 车机专用红绿灯自定义 View。
 * 绘制竖直排列的红 / 黄 / 绿三盏灯，当前状态高亮，其余灯熄灭。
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

    private var state: LightState = LightState.OFF

    // 单位 dp，会在 onSizeChanged 中换算成 px
    private var diameterDp = 160f
    private var gapDp = 24f
    private var outerMarginDp = 40f

    private var cx = 0f
    private var cy = 0f
    private var radius = 0f
    private var glowRadius = 0f

    private val colors: IntArray

    init {
        // 颜色索引：0=背景, 1=红, 2=黄, 3=绿, 4=熄灭（兼容 minSdk 21，使用 ContextCompat）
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
        glowRadius = radius * 1.35f
        cx = w / 2f
        cy = h / 2f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val density = context.resources.displayMetrics.density
        val gap = gapDp * density
        val outerMargin = outerMarginDp * density

        // 绘制三盏灯的中心位置（从上到下：红、黄、绿）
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

        // 外轮廓暗背景（让熄灭状态也有立体感）
        lightPaint.color = colors[4]
        for (i in positions.indices) {
            canvas.drawCircle(cx, positions[i], radius, lightPaint)
        }

        // 发光晕晕（仅当前亮灯）
        if (stateIndex > 0) {
            glowPaint.color = colors[stateIndex]
            glowPaint.alpha = 90
            canvas.drawCircle(cx, positions[stateIndex - 1], glowRadius, glowPaint)
        }

        // 三盏灯本体
        for (i in positions.indices) {
            val isActive = (i + 1 == stateIndex)
            lightPaint.color = if (isActive) colors[i + 1] else colors[4]
            canvas.drawCircle(cx, positions[i], radius, lightPaint)

            // 亮灯时画亮边高光
            if (isActive) {
                val highlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = 0x33FFFFFF.toInt()
                    strokeWidth = density * 3f
                }
                canvas.drawCircle(cx, positions[i], radius * 0.92f, highlight)
            }
        }
    }
}
