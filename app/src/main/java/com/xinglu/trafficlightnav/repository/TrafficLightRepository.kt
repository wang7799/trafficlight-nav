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
 * 绾㈢豢鐏暟鎹粨搴撴帴鍙ｃ€? *
 * 榛樿鎻愪緵鍩轰簬鏈湴妯℃嫙鏁版嵁鐨勫疄鐜帮紙妯℃嫙鍓嶆柟2km鍐呯殑绾㈢豢鐏矾鍙ｏ級锛? * 鏈潵鍙湪姝ゅ熀纭€涓婃浛鎹负鐪熷疄缃戠粶API瀹炵幇锛氬垱寤?RemoteTrafficLightRepository
 * 骞堕€氳繃渚濊禆娉ㄥ叆鍒囨崲鍗冲彲锛屾棤闇€鏀瑰姩 UI 灞傘€? */
interface TrafficLightRepository {
    /** 鑾峰彇鍓嶆柟 maxRadiusMeters 绫冲唴鐨勬墍鏈夌孩缁跨伅銆?*/
    fun getNearbyTrafficLights(maxRadiusMeters: Int): Flow<List<TrafficLight>>

    /** 鑾峰彇鍗曠洀绾㈢豢鐏鎯咃紙鎸?id锛夈€?*/
    fun getTrafficLightById(id: String): Flow<TrafficLight?>
}

/** 鏈湴妯℃嫙瀹炵幇锛氭ā鎷熻溅杈嗕綅缃檮杩戠殑绾㈢豢鐏紝鐢ㄤ簬绂荤嚎婕旂ず涓?UI 鍘熷瀷楠岃瘉銆?*/
class MockTrafficLightRepository : TrafficLightRepository {

    // 妯℃嫙杞﹁締浣嶇疆锛堝寳浜ぉ瀹夐棬闄勮繎锛屼緵婕旂ず浣跨敤锛涘疄闄呭簲鏉ヨ嚜瀹氫綅妯″潡锛?    private val carLat = 39.9042
    private val carLng = 116.4074

    private val mockLights = listOf(
        TrafficLight("tl_001", "闀垮畨琛椔蜂笢闀垮畨琛楀彛", 39.9060, 116.4074, LightStatus.GREEN, 28, 220),
        TrafficLight("tl_002", "闀垮畨琛椔风帇搴滀簳鍙?, 39.9105, 116.4120, LightStatus.RED, 42, 860),
        TrafficLight("tl_003", "闀垮畨琛椔蜂笢鍗曞彛", 39.9140, 116.4175, LightStatus.YELLOW, 4, 1450),
        TrafficLight("tl_004", "闀垮畨琛椔疯タ鍗曞彛", 39.9080, 116.3880, LightStatus.RED, 55, 1880),
        TrafficLight("tl_005", "闀垮畨琛椔峰鍏撮棬鍙?, 39.9055, 116.3620, LightStatus.GREEN, 15, 2100),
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
 * 鐪熷疄缃戠粶API瀹炵幇锛氬熀浜?Retrofit 璇锋眰鍩庡競浜ら€氬紑鏀惧钩鍙般€? *
 * 璇锋眰澶辫触鏃惰嚜鍔ㄥ洖閫€鍒版ā鎷熸暟鎹紝纭繚 UI 鍙敤鎬с€? */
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
            // TODO: 鎺ュ叆鐪熷疄鎸?id 鏌ヨ绔偣鍚庡湪姝ゅ疄鐜?            fallback.getTrafficLightById(id).first()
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
