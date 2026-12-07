package com.xinglu.trafficlightnav.api

import retrofit2.Call
import retrofit2.http.FieldMap
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * 百度地图红绿灯倒计时服务（lamp api）。
 *
 * 核心接口是 probe_lamp（前向路口灯态查询）：
 * 上报车辆实时坐标 / 航向 / 速度，服务端沿行驶方向向前探测最多 2km，
 * 返回第一个有灯的路口以及该路口各行驶流向的灯态与倒计时。
 *
 * 注意：
 * 1. 该接口要求「服务端类型」的 AK，且红绿灯倒计时属于高级服务，需要在
 *    百度地图开放平台提工单开通，否则会返回 status=4 或权限错误。
 * 2. 接口是 POST + form 表单，参数缺省时不要传空字符串，否则会报 status=3。
 */
interface TrafficLightApi {

    @FormUrlEncoded
    @POST("api_lamp_service/v1/probe_lamp")
    fun probeLamp(
        @FieldMap params: Map<String, String>
    ): Call<ProbeLampResponse>

    /** 逆地理编码：诊断页用来显示当前所在道路。 */
    @GET("reverse_geocoding/v3/")
    fun reverseGeocode(
        @Query("ak") ak: String,
        @Query("location") location: String,
        @Query("coordtype") coordType: String,
        @Query("output") output: String = "json"
    ): Call<ReverseGeocodeResponse>

    companion object {
        const val HOST_HTTPS = "https://api.map.baidu.com/"
        const val HOST_HTTP = "http://api.map.baidu.com/"
    }
}
