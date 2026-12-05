package com.xinglu.trafficlightnav.api

import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * 百度地图红绿灯服务 API。
 *
 * 两个端点：
 * 1. probe_lamp — 前向路口灯态查询（按坐标），POST
 * 2. dynamic_lamp_search — 红绿灯动态查询（按 linkid），GET
 *
 * AK 通过 BuildConfig.BAIDU_AK 注入（来自 GitHub Secret），不在源码中硬编码。
 */
interface TrafficLightApi {

    /** 前向路口灯态查询（按坐标）。 */
    @POST("api_lamp_service/v1/probe_lamp")
    fun probeLamp(@Body body: ProbeLampRequest): Call<ProbeLampResponse>

    /** 红绿灯动态查询（按 linkid）。 */
    @GET("api_lamp_service/v1/dynamic_lamp_search")
    fun dynamicLampSearch(
        @Query("links") links: String,
        @Query("ak") ak: String
    ): Call<DynamicLampResponse>

    companion object {
        const val BASE_URL = "http://api.map.baidu.com/"
    }
}

/** probe_lamp 请求体。 */
data class ProbeLampRequest(
    val entity_name: String,
    val lng: Double,
    val lat: Double,
    val loc_time: Long,
    val coord_type: String,
    val ak: String,
    val first_crossing: Int,
    val speed: Double? = null,
    val direction: Int? = null
)
