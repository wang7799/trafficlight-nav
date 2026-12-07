package com.xinglu.trafficlightnav.core

import com.xinglu.trafficlightnav.api.ProbeLamp
import com.xinglu.trafficlightnav.api.ProbeLampResponse
import com.xinglu.trafficlightnav.model.CrossingState
import com.xinglu.trafficlightnav.model.DirectionLamp
import com.xinglu.trafficlightnav.model.LampPhase
import com.xinglu.trafficlightnav.model.LightStatus

/**
 * 百度 probe_lamp 响应 → 领域模型。
 */
object LampMapper {

    /** 接口用 10000 表示「没挖掘到这个灯的倒计时数据」。 */
    private const val NO_COUNTDOWN = 10000

    fun statusOf(code: Int?): LightStatus = when (code) {
        21 -> LightStatus.RED
        22 -> LightStatus.YELLOW
        23 -> LightStatus.GREEN
        24 -> LightStatus.FLASH_YELLOW
        11 -> LightStatus.OFF
        else -> LightStatus.UNKNOWN
    }

    /** "lng,lat" → Pair(lat, lng) */
    fun parseLocation(raw: String?): Pair<Double, Double>? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split(',')
        if (parts.size < 2) return null
        val lng = parts[0].trim().toDoubleOrNull() ?: return null
        val lat = parts[1].trim().toDoubleOrNull() ?: return null
        if (lng == 0.0 && lat == 0.0) return null
        return lat to lng
    }

    private fun durationOf(countDown: Int?, period: Int?): Int {
        if (countDown != null && countDown > 0 && countDown != NO_COUNTDOWN) return countDown
        // count_down 不可用时，period 只代表「这段时间内灯态可信」，不能当作倒计时展示
        return -1
    }

    fun toDirectionLamp(lamp: ProbeLamp): DirectionLamp? {
        val phases = lamp.phases().mapNotNull { (status, countDown, period) ->
            val st = statusOf(status)
            if (st == LightStatus.UNKNOWN) return@mapNotNull null
            LampPhase(st, durationOf(countDown, period))
        }
        if (phases.isEmpty()) return null
        return DirectionLamp(
            directionCode = lamp.road_flow_direction,
            label = DirectionLamp.labelOf(lamp.road_flow_direction),
            phases = phases,
            confidence = lamp.confidence ?: 0,
            linkId = lamp.linkid,
            updatedAtSec = lamp.timestamp ?: 0L
        )
    }

    /**
     * 解析出「最近的、且真的带灯态数据」的那个路口。
     *
     * @return null 表示接口成功但没有可用灯态（该路口未挖掘到动态数据）。
     */
    fun toCrossingState(resp: ProbeLampResponse, receivedAtElapsedMs: Long): CrossingState? {
        val results = resp.result.orEmpty()
        if (results.isEmpty()) return null

        val best = results
            .mapNotNull { r ->
                val lamps = r.lamps.orEmpty().mapNotNull { toDirectionLamp(it) }
                if (lamps.isEmpty()) null else (r.crossing to lamps)
            }
            .minByOrNull { it.first?.distance ?: Int.MAX_VALUE }
            ?: return null

        val (crossing, lamps) = best
        val (lat, lng) = parseLocation(crossing?.location) ?: (0.0 to 0.0)
        val timestamp = lamps.maxOfOrNull { it.updatedAtSec } ?: 0L

        return CrossingState(
            distanceMeters = crossing?.distance ?: 0,
            latitude = lat,
            longitude = lng,
            lamps = lamps,
            receivedAtElapsedMs = receivedAtElapsedMs,
            dataTimestampSec = timestamp
        )
    }
}
