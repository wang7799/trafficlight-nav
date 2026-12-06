package com.xinglu.trafficlightnav.service

import android.content.Context
import com.xinglu.trafficlightnav.BuildConfig
import com.xinglu.trafficlightnav.api.RetrofitClient
import com.xinglu.trafficlightnav.model.LightStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 红绿灯轮询服务：定时调用百度 dynamic_lamp_search API 获取红绿灯真实灯态和倒计时。
 *
 * 按 linkid 查询，每 [intervalMs] 毫秒轮询一次。
 * linkid 可在设置中配置，默认使用北京测试 linkid。
 */
class TrafficLightPoller(
    private val context: Context,
    private val intervalMs: Long = 5000
) {

    data class RealTimeLight(
        val status: LightStatus,
        val countdownSeconds: Int,
        val linkId: String?,
        val roadFlowDirection: String?,
        val outLinkIds: String?
    )

    interface Listener {
        fun onRealTimeLight(light: RealTimeLight)
        fun onFallback()
    }

    private var listener: Listener? = null
    private var pollJob: Job? = null

    // 默认测试 linkid（北京长安街附近），用户可在设置中修改
    private var linkIds: String = "15295295770,15295212120"

    fun setListener(listener: Listener) {
        this.listener = listener
    }

    fun setLinkIds(links: String) {
        this.linkIds = links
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
            val ak = BuildConfig.BAIDU_AK
            val response = withContext(Dispatchers.IO) {
                RetrofitClient.getApi().dynamicLampSearch(linkIds, ak).execute()
            }

            if (response.isSuccessful && response.body() != null && response.body()!!.status == 0) {
                val results = response.body()!!.result
                if (!results.isNullOrEmpty()) {
                    // 取第一个有灯态数据的结果
                    val item = results[0]
                    val status = lampStatusToEnum(item.lampStatus1)
                    val countdown = item.countDown1?.let { if (it == 10000) 0 else it } ?: 0
                    listener?.onRealTimeLight(
                        RealTimeLight(
                            status = status,
                            countdownSeconds = countdown,
                            linkId = item.linkid,
                            roadFlowDirection = item.roadFlowDirection,
                            outLinkIds = item.outLinkIds
                        )
                    )
                    return
                }
                // 有响应但无数据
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
}
