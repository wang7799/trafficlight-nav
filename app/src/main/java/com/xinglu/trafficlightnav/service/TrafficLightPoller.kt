package com.xinglu.trafficlightnav.service

import android.content.Context
import android.location.Location
import com.xinglu.trafficlightnav.BuildConfig
import com.xinglu.trafficlightnav.api.ProbeLampRequest
import com.xinglu.trafficlightnav.api.RetrofitClient
import com.xinglu.trafficlightnav.model.LightStatus
import com.xinglu.trafficlightnav.util.CoordinateUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 红绿灯轮询服务：定时调用百度 probe_lamp API 获取前方路口真实灯态和倒计时。
 */
class TrafficLightPoller(
    private val context: Context,
    private val intervalMs: Long = 5000
) {

    data class RealTimeLight(
        val status: LightStatus,
        val countdownSeconds: Int,
        val distance: Int,
        val linkId: String?,
        val roadFlowDirection: String?,
        val crossingLocation: String?
    )

    interface Listener {
        fun onRealTimeLight(light: RealTimeLight)
        fun onFallback()
        fun onLocationUnavailable()
    }

    private var listener: Listener? = null
    private var pollJob: Job? = null

    fun setListener(listener: Listener) {
        this.listener = listener
    }

    fun start() {
        stop()
        pollJob = CoroutineScope(Dispatchers.Main).launch {
            while (isActive) {
                pollOnce()
                delay(intervalMs)
            }
        }
    }

    fun stop() {
        pollJob?.cancel()
        pollJob = null
    }

    private suspend fun pollOnce() {
        try {
            val location = getLastKnownLocation()
            if (location == null) {
                listener?.onLocationUnavailable()
                return
            }

            val (bdLat, bdLng) = CoordinateUtil.wgs84ToBd09ll(location.latitude, location.longitude)
            val locTime = System.currentTimeMillis() / 1000
            val ak = BuildConfig.BAIDU_AK

            val request = ProbeLampRequest(
                entity_name = "trafficlight_nav_device",
                lng = bdLng,
                lat = bdLat,
                loc_time = locTime,
                coord_type = "bd09ll",
                ak = ak,
                first_crossing = 0
            )

            val response = withContext(Dispatchers.IO) {
                RetrofitClient.getApi().probeLamp(request).execute()
            }

            if (response.isSuccessful && response.body() != null && response.body()!!.status == 0) {
                val results = response.body()!!.result
                if (!results.isNullOrEmpty()) {
                    val first = results[0]
                    val crossing = first.crossing
                    val lamps = first.lamps
                    if (crossing != null && !lamps.isNullOrEmpty()) {
                        val lamp = lamps[0]
                        val status = lampStatusToEnum(lamp.lampStatus1)
                        val countdown = lamp.countDown1?.let { if (it == 10000) 0 else it } ?: 0
                        listener?.onRealTimeLight(
                            RealTimeLight(
                                status = status,
                                countdownSeconds = countdown,
                                distance = crossing.distance,
                                linkId = lamp.linkid,
                                roadFlowDirection = lamp.roadFlowDirection,
                                crossingLocation = crossing.location
                            )
                        )
                        return
                    }
                }
                listener?.onFallback()
            } else {
                listener?.onFallback()
            }
        } catch (e: Exception) {
            listener?.onFallback()
        }
    }

    private fun lampStatusToEnum(code: Int?): LightStatus {
        return when (code) {
            21 -> LightStatus.RED
            22 -> LightStatus.YELLOW
            23 -> LightStatus.GREEN
            else -> LightStatus.UNKNOWN
        }
    }

    @Suppress("MissingPermission")
    private fun getLastKnownLocation(): Location? {
        if (androidx.core.content.ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.ACCESS_FINE_LOCATION
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.ACCESS_COARSE_LOCATION
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
        return lm.allProviders.mapNotNull { provider ->
            try { lm.getLastKnownLocation(provider) } catch (_: Exception) { null }
        }.maxByOrNull { it.time }
    }
}
