package com.xinglu.trafficlightnav.api

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor

/**
 * Retrofit 客户端。
 *
 * 同时构建 https / http 两份实例：百度 webapi 正常走 https，
 * 个别车机上 https 证书链异常（车机系统证书较旧）时自动回退到 http。
 */
object RetrofitClient {

    private val okHttp: OkHttpClient by lazy {
        val logger = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor(logger)
            .build()
    }

    private val httpsApi: TrafficLightApi by lazy {
        build(TrafficLightApi.HOST_HTTPS)
    }

    private val httpApi: TrafficLightApi by lazy {
        build(TrafficLightApi.HOST_HTTP)
    }

    private fun build(baseUrl: String): TrafficLightApi =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttp)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TrafficLightApi::class.java)

    fun api(useHttps: Boolean = true): TrafficLightApi = if (useHttps) httpsApi else httpApi
}
