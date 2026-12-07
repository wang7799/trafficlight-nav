package com.xinglu.trafficlightnav.model

/**
 * 单盏红绿灯信息（用于「各方向」列表展示）。
 *
 * distanceMeters 为距当前车辆位置的直线距离（米）。
 * countdownSeconds 为该灯剩余倒计时秒数，-1 表示倒计时未知。
 */
data class TrafficLight(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val status: LightStatus,
    val countdownSeconds: Int,
    val distanceMeters: Int,
    /** 行驶流向编码，如 11 / 12 / 13 */
    val directionCode: String? = null,
    /** 置信度 0-100 */
    val confidence: Int = 0,
    /** 当前方向是否被选中（UI 高亮） */
    val selected: Boolean = false
) {
    fun isGreen() = status == LightStatus.GREEN
    fun isRed() = status == LightStatus.RED

    fun statusColorRes(): Int = when (status) {
        LightStatus.RED -> com.xinglu.trafficlightnav.R.color.light_red
        LightStatus.YELLOW -> com.xinglu.trafficlightnav.R.color.light_yellow
        LightStatus.GREEN -> com.xinglu.trafficlightnav.R.color.light_green
        LightStatus.FLASH_YELLOW -> com.xinglu.trafficlightnav.R.color.light_yellow
        LightStatus.OFF, LightStatus.UNKNOWN -> com.xinglu.trafficlightnav.R.color.text_secondary
    }

    fun statusLabel(context: android.content.Context): String = when (status) {
        LightStatus.RED -> context.getString(com.xinglu.trafficlightnav.R.string.red_light)
        LightStatus.YELLOW -> context.getString(com.xinglu.trafficlightnav.R.string.yellow_light)
        LightStatus.GREEN -> context.getString(com.xinglu.trafficlightnav.R.string.green_light)
        LightStatus.FLASH_YELLOW -> context.getString(com.xinglu.trafficlightnav.R.string.flash_yellow_light)
        LightStatus.OFF -> context.getString(com.xinglu.trafficlightnav.R.string.light_off)
        LightStatus.UNKNOWN -> context.getString(com.xinglu.trafficlightnav.R.string.status_unknown)
    }
}
