package com.xinglu.trafficlightnav.api

import retrofit2.Call
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * 百度地图红绿灯服务 API。
 *
 * 使用 dynamic_lamp_search（按 linkid 查询红绿灯动态）。
 * AK 通过 BuildConfig.BAIDU_AK 注入（来自 GitHub Secret）。
 */
interface TrafficLightApi {

    /** 红绿灯动态查询（按 linkid）。 */
    @GET("api_lamp_service/v1/dynamic_lamp_search")
    fun dynamicLampSearch(
        @Query("links") links: String,
        @Query("ak") ak: String
    ): Call<DynamicLampResponse>

    /** 逆地理编码（获取位置附近的道路信息）。 */
    @GET("reverse_geocoding/v3/")
    fun reverseGeocode(
        @Query("ak") ak: String,
        @Query("location") location: String,
        @Query("coordtype") coordType: String,
        @Query("output") output: String = "json"
    ): Call<ReverseGeocodeResponse>

    companion object {
        const val BASE_URL = "http://api.map.baidu.com/"
    }
}

/** 逆地理编码响应。 */
data class ReverseGeocodeResponse(
    val status: Int,
    val message: String?,
    val result: ReverseGeocodeResult?
)

data class ReverseGeocodeResult(
    val formatted_address: String?,
    val addressComponent: AddressComponent?,
    val roads: List<RoadInfo>?
)

data class AddressComponent(
    val province: String?,
    val city: String?,
    val district: String?,
    val street: String?
)

data class RoadInfo(
    val name: String?
)
