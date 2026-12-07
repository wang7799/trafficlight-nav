package com.xinglu.trafficlightnav.api

/**
 * 百度地图「前向路口灯态查询」probe_lamp 接口响应模型。
 *
 * 文档：https://lbs.baidu.com/faq/api?title=webapi/countlight/probe
 *
 * 与 dynamic_lamp_search 的区别：本接口只需要上传车辆的经纬度 / 航向 / 速度，
 * 服务端会自己沿行驶方向向前探测最多 2km 找到第一个有灯的路口，
 * 并下发该路口**各个行驶流向**的红绿灯动态数据，不需要预先知道 linkid。
 *
 * 字段名直接沿用接口的下划线命名，Gson 按字段名精确匹配，避免注解写错。
 */
data class ProbeLampResponse(
    /** 0 成功；1 服务内部错误；2 http method 错误；3 参数错误；4 查询灯态失败；5 上传轨迹点失败；6 探路失败 */
    val status: Int = -1,
    val message: String? = null,
    /** 服务端绑路后的最新定位点，gcj02 坐标，格式 "lng,lat" */
    val latest_point: String? = null,
    /** 前方路口信息 */
    val crossing: ProbeCrossing? = null,
    /** 轨迹点绑路信息，mm_info.distance 可用于判断坐标系是否选错 */
    val mm_info: MmInfo? = null,
    /** 探测到的前方有红绿灯的路口列表 */
    val result: List<ProbeResult>? = null
)

data class ProbeCrossing(
    /** 路口与最新定位点的距离，单位米 */
    val distance: Int = 0,
    /** 路口坐标，gcj02，格式 "lng,lat" */
    val location: String? = null
)

data class MmInfo(
    /** 绑路位置与轨迹点之间的距离（米），越小说明坐标系越正确 */
    val distance: Double? = null,
    val location: String? = null,
    val road_grade: Int? = null
)

data class ProbeResult(
    val crossing: ProbeCrossing? = null,
    /** 该路口不同方向的红绿灯动态数据；为空表示该路口没有挖掘到动态数据 */
    val lamps: List<ProbeLamp>? = null
)

/**
 * 单个方向的红绿灯动态数据，最多下发连续四个周期的灯态。
 */
data class ProbeLamp(
    /** 置信度 0-100 */
    val confidence: Int? = null,
    /** 进入红绿灯路口的 link */
    val linkid: String? = null,
    /** 红绿灯路口退出 link */
    val outlinkids: List<String>? = null,
    /** 灯态数据的生成时间戳（秒） */
    val timestamp: Long? = null,
    /** 行驶流向：11 直行 12 左转 13 右转 21 直左 22 直右 23 左右 24 直左右 31 掉头 99 其他 */
    val road_flow_direction: String? = null,
    /** 简易八方向描述 */
    val simple_eight_direction: String? = null,

    val lamp_status_1: Int? = null,
    val count_down_1: Int? = null,
    val period_1: Int? = null,

    val lamp_status_2: Int? = null,
    val count_down_2: Int? = null,
    val period_2: Int? = null,

    val lamp_status_3: Int? = null,
    val count_down_3: Int? = null,
    val period_3: Int? = null,

    val lamp_status_4: Int? = null,
    val count_down_4: Int? = null,
    val period_4: Int? = null
) {
    /** 按顺序取出最多四个相位，遇到空相位即截断。 */
    fun phases(): List<Triple<Int?, Int?, Int?>> {
        val raw = listOf(
            Triple(lamp_status_1, count_down_1, period_1),
            Triple(lamp_status_2, count_down_2, period_2),
            Triple(lamp_status_3, count_down_3, period_3),
            Triple(lamp_status_4, count_down_4, period_4)
        )
        return raw.takeWhile { it.first != null }
    }
}

/** 逆地理编码响应（诊断页用来显示当前位置所在道路）。 */
data class ReverseGeocodeResponse(
    val status: Int = -1,
    val message: String? = null,
    val result: ReverseGeocodeResult? = null
)

data class ReverseGeocodeResult(
    val formatted_address: String? = null,
    val addressComponent: AddressComponent? = null,
    val roads: List<RoadInfo>? = null
)

data class AddressComponent(
    val province: String? = null,
    val city: String? = null,
    val district: String? = null,
    val street: String? = null
)

data class RoadInfo(
    val name: String? = null
)
