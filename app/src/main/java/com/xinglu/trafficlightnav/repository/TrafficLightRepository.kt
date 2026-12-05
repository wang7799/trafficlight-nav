package com.xinglu.trafficlightnav.repository

import com.xinglu.trafficlightnav.model.TrafficLight
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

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

/** 预留：真实网络API实现的占位类。接入真实数据源时在此实现 Retrofit/OkHttp 请求。 */
class RemoteTrafficLightRepository : TrafficLightRepository {
    override fun getNearbyTrafficLights(maxRadiusMeters: Int): Flow<List<TrafficLight>> = flow {
        // TODO: 接入真实红绿灯数据API（如城市交通开放平台）
        emit(emptyList())
    }

    override fun getTrafficLightById(id: String): Flow<TrafficLight?> = flow {
        emit(null)
    }
}
