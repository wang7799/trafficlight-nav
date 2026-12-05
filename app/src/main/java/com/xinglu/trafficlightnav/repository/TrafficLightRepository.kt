package com.xinglu.trafficlightnav.repository

import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.xinglu.trafficlightnav.api.ProbeLampRequest
import com.xinglu.trafficlightnav.api.RetrofitClient
import com.xinglu.trafficlightnav.api.TrafficLightApi
import com.xinglu.trafficlightnav.model.LightStatus
import com.xinglu.trafficlightnav.model.TrafficLight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

/**
 * 红绿灯数据仓库接口。
 */
interface TrafficLightRepository {
    fun getNearbyTrafficLights(maxRadiusMeters: Int): Flow<List<TrafficLight>>
    fun getTrafficLightById(id: String): Flow<TrafficLight?>
}

/** 本地模拟实现。 */
class MockTrafficLightRepository : TrafficLightRepository {

    private val mockLights = listOf(
        TrafficLight("tl_001", "A", 39.9060, 116.4074, LightStatus.GREEN, 28, 220),
        TrafficLight("tl_002", "B", 39.9105, 116.4120, LightStatus.RED, 42, 860),
        TrafficLight("tl_003", "C", 39.9140, 116.4175, LightStatus.YELLOW, 4, 1450),
        TrafficLight("tl_004", "D", 39.9080, 116.3880, LightStatus.RED, 55, 1880),
        TrafficLight("tl_005", "E", 39.9055, 116.3620, LightStatus.GREEN, 15, 2100),
    )

    override fun getNearbyTrafficLights(maxRadiusMeters: Int): Flow<List<TrafficLight>> = flow {
        emit(mockLights.filter { it.distanceMeters <= maxRadiusMeters }.sortedBy { it.distanceMeters })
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
 * 百度地图 API 实现：基于 probe_lamp 前向路口灯态查询。
 *
 * 请求失败时自动回退到模拟数据。
 * AK 来自 BuildConfig.BAIDU_AK（GitHub Secret 注入）。
 */
class RemoteTrafficLightRepository(
    private val context: Context,
    private val fallback: TrafficLightRepository = MockTrafficLightRepository.getInstance()
) : TrafficLightRepository {

    override fun getNearbyTrafficLights(maxRadiusMeters: Int): Flow<List<TrafficLight>> = flow {
        val api: TrafficLightApi = RetrofitClient.getApi()
        val ak = com.xinglu.trafficlightnav.BuildConfig.BAIDU_AK

        val lights: List<TrafficLight> = try {
            val location = getLastKnownLocation()
            val lat = location?.latitude ?: 39.9042
            val lng = location?.longitude ?: 116.4074
            val locTime = System.currentTimeMillis() / 1000

            val request = ProbeLampRequest(
                entity_name = "trafficlight_nav_device",
                lng = lng,
                lat = lat,
                loc_time = locTime,
                coord_type = "bd09ll",
                ak = ak,
                first_crossing = 0,
                speed = null,
                direction = null
            )

            val response = withContext(Dispatchers.IO) {
                api.probeLamp(request).execute()
            }

            if (response.isSuccessful && response.body() != null && response.body()!!.status == 0) {
                val results = response.body()!!.result ?: emptyList()
                results.mapNotNull { crossingResult ->
                    val crossing = crossingResult.crossing ?: return@mapNotNull null
                    val distance = crossing.distance
                    if (distance > maxRadiusMeters) return@mapNotNull null

                    val lamps = crossingResult.lamps ?: emptyList()
                    val firstLamp = lamps.firstOrNull() ?: return@mapNotNull null

                    val status = lampStatusToEnum(firstLamp.lampStatus1)
                    val countdown = firstLamp.countDown1?.let { if (it == 10000) 0 else it } ?: 0
                    val name = "路口_${firstLamp.linkid ?: "unknown"}"

                    TrafficLight(
                        id = firstLamp.linkid ?: "unknown",
                        name = name,
                        latitude = lat,
                        longitude = lng,
                        status = status,
                        countdownSeconds = countdown,
                        distanceMeters = distance
                    )
                }.sortedBy { it.distanceMeters }
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            emptyList()
        }

        val result = if (lights.isNotEmpty()) lights else fallback.getNearbyTrafficLights(maxRadiusMeters).first()
        emit(result)
    }

    override fun getTrafficLightById(id: String): Flow<TrafficLight?> = flow {
        emit(fallback.getTrafficLightById(id).first())
    }

    /** 百度灯态码转枚举。 */
    private fun lampStatusToEnum(code: Int?): LightStatus {
        if (code == null) return LightStatus.UNKNOWN
        return when (code) {
            21 -> LightStatus.RED
            22 -> LightStatus.YELLOW
            23 -> LightStatus.GREEN
            else -> LightStatus.UNKNOWN
        }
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
}
