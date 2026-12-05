package com.xinglu.trafficlightnav.api

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Retrofit 客户端单例。
 *
 * baseUrl 固定为百度地图 API。
 * AK 通过 BuildConfig.BAIDU_AK 注入（来自 GitHub Secret 或 local.properties）。
 */
object RetrofitClient {

    private var api: TrafficLightApi? = null

    fun getApi(): TrafficLightApi {
        if (api == null) {
            api = Retrofit.Builder()
                .baseUrl(TrafficLightApi.BASE_URL)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(TrafficLightApi::class.java)
        }
        return api!!
    }
}
