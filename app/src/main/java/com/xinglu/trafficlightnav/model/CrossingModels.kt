package com.xinglu.trafficlightnav.model

/**
 * 红绿灯状态。
 *
 * - [RED] / [YELLOW] / [GREEN] 常规三色
 * - [FLASH_YELLOW] 黄闪（24），一般表示注意瞭望通行
 * - [OFF] 灭灯（11），没有可用灯态
 */
enum class LightStatus {
    RED, YELLOW, GREEN, FLASH_YELLOW, OFF, UNKNOWN;

    /** 是否可以通行（绿灯或黄闪）。 */
    fun canPass(): Boolean = this == GREEN || this == FLASH_YELLOW

    fun label(): String = when (this) {
        RED -> "红灯"
        YELLOW -> "黄灯"
        GREEN -> "绿灯"
        FLASH_YELLOW -> "黄闪"
        OFF -> "灭灯"
        UNKNOWN -> "未知"
    }
}

/**
 * 单个信号相位：某一灯态及其持续时长。
 *
 * [durationSec] <= 0 表示该相位倒计时未知（接口返回 10000）。
 */
data class LampPhase(
    val status: LightStatus,
    val durationSec: Int
)

/**
 * 一个行驶方向的红绿灯（直行 / 左转 / 右转 …）。
 *
 * [directionCode] 为百度 road_flow_direction：11 直行 12 左转 13 右转
 * 21 直左 22 直右 23 左右 24 直左右 31 掉头 99 其他。
 */
data class DirectionLamp(
    val directionCode: String?,
    val label: String,
    val phases: List<LampPhase>,
    val confidence: Int,
    val linkId: String? = null,
    val updatedAtSec: Long = 0L
) {
    companion object {
        val DIRECTION_LABELS: Map<String, String> = mapOf(
            "11" to "直行",
            "12" to "左转",
            "13" to "右转",
            "21" to "直行+左转",
            "22" to "直行+右转",
            "23" to "左转+右转",
            "24" to "全向",
            "31" to "掉头",
            "99" to "其他"
        )

        fun labelOf(code: String?): String =
            DIRECTION_LABELS[code] ?: (code?.let { "流向$it" } ?: "未知方向")
    }
}

/**
 * 前方路口的实时状态快照。
 */
data class CrossingState(
    /** 路口距离，米（服务端返回的沿路距离） */
    val distanceMeters: Int,
    val latitude: Double,
    val longitude: Double,
    val lamps: List<DirectionLamp>,
    /** 客户端收到该数据时的时间基准（elapsedRealtime，毫秒），用于本地插值 */
    val receivedAtElapsedMs: Long,
    /** 服务端数据生成时间（秒） */
    val dataTimestampSec: Long = 0L
)

/** 行驶意图，决定匹配哪个方向的灯。 */
enum class Turner {
    STRAIGHT, LEFT, RIGHT, UTURN;

    fun label(): String = when (this) {
        STRAIGHT -> "直行"
        LEFT -> "左转"
        RIGHT -> "右转"
        UTURN -> "掉头"
    }

    companion object {
        fun fromName(name: String?): Turner =
            Turner.values().firstOrNull { it.name == name } ?: STRAIGHT
    }
}
