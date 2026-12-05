package com.xinglu.trafficlightnav.api

import android.content.Context
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Retrofit 客户端单例。
 *
 * baseUrl 默认使用 {@link TrafficLightApi#DEFAULT_BASE_URL}；
 * 若未配置真实服务端，所有请求将失败，仓库层会自动回退到模拟数据。
 */
object RetrofitClient {

    private var api: TrafficLightApi? = null

    fun getApi(context: Context): TrafficLightApi {
        if (api == null) {
            api = Retrofit.Builder()
                .baseUrl(TrafficLightApi.DEFAULT_BASE_URL)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(TrafficLightApi::class.java)
        }
        return api!!
    }
}
