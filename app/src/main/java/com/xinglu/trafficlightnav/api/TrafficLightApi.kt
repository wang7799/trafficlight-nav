package com.xinglu.trafficlightnav.api

import com.xinglu.trafficlightnav.model.TrafficLight
import retrofit2.Call
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * 红绿灯数据网络API接口。
 *
 * 接入真实城市交通开放平台时，在此定义端点即可。默认 baseUrl 可通过
 * {@link TrafficLightApi#baseUrl} 覆盖；未配置时走模拟数据兜底。
 */
interface TrafficLightApi {

    /** 获取指定位置附近的红绿灯列表。 */
    @GET("/api/v1/traffic-lights/nearby")
    fun getNearbyTrafficLights(
        @Query("lat") lat: Double,
        @Query("lng") lng: Double,
        @Query("radius") radiusMeters: Int
    ): Call<List<TrafficLightResponse>>

    /** 默认服务端地址（可由构建配置或远程配置覆盖）。 */
    companion object {
        const val DEFAULT_BASE_URL = "https://api.trafficlight.example.com/"
    }
}

/** 网络层返回的红绿灯响应模型（与 TrafficiLight 内部模型解耦）。 */
data class TrafficLightResponse(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val status: String, // "RED" | "YELLOW" | "GREEN" | "UNKNOWN"
    val countdownSeconds: Int
) {
    fun toTrafficLight(distanceMeters: Int): TrafficLight =
        com.xinglu.trafficlightnav.model.TrafficLight(
            id = id,
            name = name,
            latitude = latitude,
            longitude = longitude,
            status = statusToEnum(status),
            countdownSeconds = countdownSeconds,
            distanceMeters = distanceMeters
        )

    private fun statusToEnum(value: String): com.xinglu.trafficlightnav.model.LightStatus =
        when (value.uppercase()) {
            "RED" -> com.xinglu.trafficlightnav.model.LightStatus.RED
            "YELLOW" -> com.xinglu.trafficlightnav.model.LightStatus.YELLOW
            "GREEN" -> com.xinglu.trafficlightnav.model.LightStatus.GREEN
            else -> com.xinglu.trafficlightnav.model.LightStatus.UNKNOWN
        }
}
