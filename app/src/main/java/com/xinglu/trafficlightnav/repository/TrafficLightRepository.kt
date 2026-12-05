package com.xinglu.trafficlightnav.repository

import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.xinglu.trafficlightnav.api.RetrofitClient
import com.xinglu.trafficlightnav.api.TrafficLightApi
import com.xinglu.trafficlightnav.api.TrafficLightResponse
import com.xinglu.trafficlightnav.model.LightStatus
import com.xinglu.trafficlightnav.model.TrafficLight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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

    private val mockLights = listOf(
        TrafficLight("tl_001", "A", 39.9060, 116.4074, LightStatus.GREEN, 28, 220),
        TrafficLight("tl_002", "B", 39.9105, 116.4120, LightStatus.RED, 42, 860),
        TrafficLight("tl_003", "C", 39.9140, 116.4175, LightStatus.YELLOW, 4, 1450),
        TrafficLight("tl_004", "D", 39.9080, 116.3880, LightStatus.RED, 55, 1880),
        TrafficLight("tl_005", "E", 39.9055, 116.3620, LightStatus.GREEN, 15, 2100),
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
    private val context: Context,
    private val fallback: TrafficLightRepository = MockTrafficLightRepository.getInstance()
) : TrafficLightRepository {

    override fun getNearbyTrafficLights(maxRadiusMeters: Int): Flow<List<TrafficLight>> = flow {
        val api: TrafficLightApi = RetrofitClient.getApi(context)
        val cars: List<TrafficLight> = try {
            val location = getLastKnownLocation()
            val lat = location?.latitude ?: 39.9042
            val lng = location?.longitude ?: 116.4074
            val response: Response<List<TrafficLightResponse>> = withContext(Dispatchers.IO) {
                api.getNearbyTrafficLights(lat, lng, maxRadiusMeters).execute()
            }
            if (response.isSuccessful && response.body() != null) {
                response.body()!!.map { r ->
                    val dist = location?.let { loc ->
                        calculateDistanceMeters(loc.latitude, loc.longitude, r.latitude, r.longitude)
                    } ?: 0.0
                    r.toTrafficLight(dist.toInt())
                }.filter { it.distanceMeters <= maxRadiusMeters }.sortedBy { it.distanceMeters }
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            emptyList()
        }

        val result = if (cars.isNotEmpty()) cars else fallback.getNearbyTrafficLights(maxRadiusMeters).first()
        emit(result)
    }

    override fun getTrafficLightById(id: String): Flow<TrafficLight?> = flow {
        val light: TrafficLight? = try {
            fallback.getTrafficLightById(id).first()
        } catch (e: Exception) {
            fallback.getTrafficLightById(id).first()
        }
        emit(light)
    }

    @Suppress("MissingPermission")
    private fun getLastKnownLocation(): Location? {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) !=
                PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return lm.allProviders.mapNotNull { provider ->
            try {
                lm.getLastKnownLocation(provider)
            } catch (_: Exception) {
                null
            }
        }.maxByOrNull { it.time }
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
