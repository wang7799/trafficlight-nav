package com.xinglu.trafficlightnav.core

import com.xinglu.trafficlightnav.model.LampPhase
import com.xinglu.trafficlightnav.model.LightStatus

/**
 * 灯态时序状态机。
 *
 * 百度 probe_lamp 一次最多下发连续四个周期的灯态（status_1..4 / count_down_1..4）。
 * 服务端数据是 3~5 秒才更新一次，如果直接显示 count_down_1，屏幕上的数字会「卡住再跳」。
 * 这里用本地单调时钟把秒数插值出来，做到每秒平滑递减，
 * 并且当第 1 相位走完时自动切到第 2 相位（灯色也跟着变），不需要等下一次请求。
 */
object LampTimeline {

    data class Snapshot(
        val status: LightStatus,
        /** 剩余秒数，-1 表示倒计时未知 */
        val remainingSec: Int,
        /** 当前处于第几个相位（0 起） */
        val phaseIndex: Int
    )

    /**
     * 计算 [elapsedSec] 秒后的灯态。
     *
     * @return null 表示所有已下发的相位都已经走完，需要立刻重新请求。
     */
    fun resolve(phases: List<LampPhase>, elapsedSec: Int): Snapshot? {
        if (phases.isEmpty()) return null
        val elapsed = elapsedSec.coerceAtLeast(0)
        var rest = elapsed

        for (index in phases.indices) {
            val phase = phases[index]
            val duration = phase.durationSec

            if (duration <= 0) {
                // 倒计时未知：只有第一个相位能展示灯色，无法推算后续
                return if (index == 0) Snapshot(phase.status, -1, 0) else null
            }

            if (rest < duration) {
                return Snapshot(phase.status, duration - rest, index)
            }
            rest -= duration
        }
        return null
    }

    /**
     * 到达该相位剩余到 [thresholdSec] 以内时返回 true（用于临变灯提醒）。
     */
    fun isAboutToChange(snapshot: Snapshot, thresholdSec: Int): Boolean =
        snapshot.remainingSec in 1..thresholdSec
}
