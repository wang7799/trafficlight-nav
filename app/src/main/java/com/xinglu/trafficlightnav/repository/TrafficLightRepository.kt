package com.xinglu.trafficlightnav.repository

import android.content.Context
import com.xinglu.trafficlightnav.BuildConfig
import com.xinglu.trafficlightnav.api.RetrofitClient
import com.xinglu.trafficlightnav.api.TrafficLightApi
import com.xinglu.trafficlightnav.model.LightStatus
import com.xinglu.trafficlightnav.model.TrafficLight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

interface TrafficLightRepository {
    fun getNearbyTrafficLights(maxRadiusMeters: Int): Flow<List<TrafficLight>>
    fun getTrafficLightById(id: String): Flow<TrafficLight?>
}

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
 * 百度地图 API 实现：基于 dynamic_lamp_search（按 linkid 查询红绿灯动态）。
 */
class RemoteTrafficLightRepository(
    private val context: Context,
    private val linkIds: String = "15295295770,15295212120",
    private val fallback: TrafficLightRepository = MockTrafficLightRepository.getInstance()
) : TrafficLightRepository {

    override fun getNearbyTrafficLights(maxRadiusMeters: Int): Flow<List<TrafficLight>> = flow {
        val api: TrafficLightApi = RetrofitClient.getApi()
        val ak = BuildConfig.BAIDU_AK

        val lights: List<TrafficLight> = try {
            val response = withContext(Dispatchers.IO) {
                api.dynamicLampSearch(linkIds, ak).execute()
            }

            if (response.isSuccessful && response.body() != null && response.body()!!.status == 0) {
                val results = response.body()!!.result ?: emptyList()
                results.mapNotNull { item ->
                    val status = lampStatusToEnum(item.lampStatus1)
                    val countdown = item.countDown1?.let { if (it == 10000) 0 else it } ?: 0
                    TrafficLight(
                        id = item.linkid ?: "unknown",
                        name = "路口_${item.linkid ?: "unknown"}",
                        latitude = 0.0,
                        longitude = 0.0,
                        status = status,
                        countdownSeconds = countdown,
                        distanceMeters = 0
                    )
                }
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

    private fun lampStatusToEnum(code: Int?): LightStatus {
        return when (code) {
            21 -> LightStatus.RED
            22 -> LightStatus.YELLOW
            23 -> LightStatus.GREEN
            else -> LightStatus.UNKNOWN
        }
    }
}
