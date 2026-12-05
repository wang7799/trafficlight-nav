package com.xinglu.trafficlightnav.model

/**
 * 红绿灯状态。
 */
enum class LightStatus {
    RED, YELLOW, GREEN, UNKNOWN
}

/**
 * 单盏红绿灯信息。
 *
 * distanceMeters 为距当前车辆位置的直线距离（米）。
 * countdownSeconds 为该灯剩余倒计时秒数（0 表示未知/已结束）。
 */
data class TrafficLight(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val status: LightStatus,
    val countdownSeconds: Int,
    val distanceMeters: Int
) {
    fun isGreen() = status == LightStatus.GREEN
    fun isRed() = status == LightStatus.RED
    fun statusColorRes(): Int = when (status) {
        LightStatus.RED -> com.xinglu.trafficlightnav.R.color.light_red
        LightStatus.YELLOW -> com.xinglu.trafficlightnav.R.color.light_yellow
        LightStatus.GREEN -> com.xinglu.trafficlightnav.R.color.light_green
        LightStatus.UNKNOWN -> com.xinglu.trafficlightnav.R.color.text_secondary
    }
    fun statusLabel(context: android.content.Context): String = when (status) {
        LightStatus.RED -> context.getString(com.xinglu.trafficlightnav.R.string.red_light)
        LightStatus.YELLOW -> context.getString(com.xinglu.trafficlightnav.R.string.yellow_light)
        LightStatus.GREEN -> context.getString(com.xinglu.trafficlightnav.R.string.green_light)
        LightStatus.UNKNOWN -> context.getString(com.xinglu.trafficlightnav.R.string.status_unknown)
    }
}
