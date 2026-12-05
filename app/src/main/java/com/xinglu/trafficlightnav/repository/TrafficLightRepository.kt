package com.xinglu.trafficlightnav.repository

import android.content.Context
import com.xinglu.trafficlightnav.api.RetrofitClient
import com.xinglu.trafficlightnav.api.TrafficLightApi
import com.xinglu.trafficlightnav.api.TrafficLightResponse
import com.xinglu.trafficlightnav.location.LocationProvider
import com.xinglu.trafficlightnav.model.LightStatus
import com.xinglu.trafficlightnav.model.TrafficLight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import retrofit2.Response

/**
 * 红绿灯数据仓库接口。
 *
 * 默认提供基于本地模拟数据的实现（模拟前方2km内的红绿灯路口），
 * 未来可在此基础上替换为真实网络API实现：创建 RemoteTrafficLightRepository
 * 并通过依赖注入切换即可，无需改动 UI 层。
 */
interface TrafficLightRepository {
    /** 获取前方 maxRadiusMeters 米内的所有红绿灯。 */
    fun getNearbyTrafficLights(maxRadiusMeters: Int): Flow<List<TrafficLight>>

    /** 获取单盏红绿灯详情（按 id）。 */
    fun getTrafficLightById(id: String): Flow<TrafficLight?>
}

/** 本地模拟实现：模拟车辆位置附近的红绿灯，用于离线演示与 UI 原型验证。 */
class MockTrafficLightRepository : TrafficLightRepository {

    // 模拟车辆位置（北京天安门附近，供演示使用；实际应来自定位模块）
    private val carLat = 39.9042
    private val carLng = 116.4074

    private val mockLights = listOf(
        TrafficLight("tl_001", "长安街·东长安街口", 39.9060, 116.4074, LightStatus.GREEN, 28, 220),
        TrafficLight("tl_002", "长安街·王府井口", 39.9105, 116.4120, LightStatus.RED, 42, 860),
        TrafficLight("tl_003", "长安街·东单口", 39.9140, 116.4175, LightStatus.YELLOW, 4, 1450),
        TrafficLight("tl_004", "长安街·西单口", 39.9080, 116.3880, LightStatus.RED, 55, 1880),
        TrafficLight("tl_005", "长安街·复兴门口", 39.9055, 116.3620, LightStatus.GREEN, 15, 2100),
    )

    override fun getNearbyTrafficLights(maxRadiusMeters: Int): Flow<List<TrafficLight>> = flow {
        val result = mockLights
            .filter { it.distanceMeters <= maxRadiusMeters }
            .sortedBy { it.distanceMeters }
        emit(result)
    }

    override fun getTrafficLightById(id: String): Flow<TrafficLight?> = flow {
        emit(mockLights.firstOrNull { it.id == id })
    }

    companion object {
        @Volatile private var instance: MockTrafficLightRepository? = null
        fun getInstance(): MockTrafficLightRepository {
            return instance ?: synchronized(this) {
                instance ?: MockTrafficLightRepository().also { instance = it }
            }
        }
    }
}

/**
 * 真实网络API实现：基于 Retrofit 请求城市交通开放平台。
 *
 * 请求失败时自动回退到模拟数据，确保 UI 可用性。
 */
class RemoteTrafficLightRepository(
    private val context: android.content.Context,
    private val fallback: TrafficLightRepository = MockTrafficLightRepository.getInstance()
) : TrafficLightRepository {

    override fun getNearbyTrafficLights(maxRadiusMeters: Int): Flow<List<TrafficLight>> = flow {
        val api: TrafficLightApi = RetrofitClient.getApi(context)
        val cars = try {
            val location: android.location.Location? = try {
                context.getSystemService(android.content.Context.LOCATION_SERVICE) as android.location.LocationManager
            }.let { lm ->
                if (android.content.pm.PackageManager.PERMISSION_GRANTED ==
                    android.content.ContextCompat.checkSelfPermission(
                        context,
                        android.Manifest.permission.ACCESS_FINE_LOCATION
                    ) ||
                    android.content.pm.PackageManager.PERMISSION_GRANTED ==
                        android.content.ContextCompat.checkSelfPermission(
                            context,
                            android.Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                ) {
                    lm.allProviders.mapNotNull { provider ->
                        try {
                            lm.getLastKnownLocation(provider)
                        } catch (_: Exception) {
                            null
                        }
                    }.maxByOrNull { it.time }
                } else {
                    null
                }
            }
            val lat = location?.latitude ?: 39.9042
            val lng = location?.longitude ?: 116.4074
            val response: Response<List<TrafficLightResponse>> = withContext(Dispatchers.IO) {
                api.getNearbyTrafficLights(lat, lng, maxRadiusMeters).execute()
            }
            if (response.isSuccessful && response.body() != null) {
                val locationForDistance = location
                response.body()!!.map { r ->
                    val dist = locationForDistance?.let { loc ->
                        calculateDistanceMeters(loc.latitude, loc.longitude, r.latitude, r.longitude)
                    } ?: 0
                    r.toTrafficLight(dist.toInt())
                }.filter { it.distanceMeters <= maxRadiusMeters }.sortedBy { it.distanceMeters }
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            // 网络不可用或服务端异常，回退模拟数据
            emptyList()
        }

        val result = if (cars.isNotEmpty()) cars else fallback.getNearbyTrafficLights(maxRadiusMeters).first()
        emit(result)
    }

    override fun getTrafficLightById(id: String): Flow<TrafficLight?> = flow {
        val light = try {
            val api: TrafficLightApi = RetrofitClient.getApi(context)
            val response: Response<TrafficLightResponse> = withContext(Dispatchers.IO) {
                // TODO: 补充按 id 查询的端点后取消注释
                // api.getTrafficLightById(id).execute()
                null
            }
            null
        } catch (e: Exception) {
            null
        }
        emit(light ?: fallback.getTrafficLightById(id).first())
    }

    private fun calculateDistanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val R = 6371000.0
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val deltaPhi = Math.toRadians(lat2 - lat1)
        val deltaLambda = Math.toRadians(lng2 - lng1)
        val a = Math.sin(deltaPhi / 2) * Math.sin(deltaPhi / 2) +
            Math.cos(phi1) * Math.cos(phi2) *
            Math.sin(deltaLambda / 2) * Math.sin(deltaLambda / 2)
        val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
        return R * c
    }
}

/** 预留：纯模拟实现的占位标记（兼容旧引用）。 */
typealias MockRepository = MockTrafficLightRepository
