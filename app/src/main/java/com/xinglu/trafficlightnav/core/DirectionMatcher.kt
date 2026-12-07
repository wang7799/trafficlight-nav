package com.xinglu.trafficlightnav.core

import com.xinglu.trafficlightnav.model.DirectionLamp
import com.xinglu.trafficlightnav.model.Turner

/**
 * 方向匹配：同一个路口会下发多个流向的灯（直行 / 左转 / 右转 / 混行）。
 * 驾驶员关心的是自己这一股车道的灯，所以要按行驶意图挑一个出来。
 *
 * 混行灯（21 直左 / 22 直右 / 23 左右 / 24 全向）会给一个次高优先级的分，
 * 只有在没有专用灯的时候才用；这样「直行」优先拿到纯直行灯，而不是全向灯。
 */
object DirectionMatcher {

    fun score(directionCode: String?, turner: Turner): Int = when (turner) {
        Turner.STRAIGHT -> when (directionCode) {
            "11" -> 100
            "21" -> 80      // 直行+左转
            "22" -> 78      // 直行+右转
            "24" -> 70      // 全向
            "99" -> 20
            else -> 0
        }

        Turner.LEFT -> when (directionCode) {
            "12" -> 100
            "21" -> 80      // 直行+左转
            "23" -> 76      // 左转+右转
            "24" -> 70
            "31" -> 40      // 掉头灯常常兼着左转
            "99" -> 20
            else -> 0
        }

        Turner.RIGHT -> when (directionCode) {
            "13" -> 100
            "22" -> 80      // 直行+右转
            "23" -> 76      // 左转+右转
            "24" -> 70
            "99" -> 20
            else -> 0
        }

        Turner.UTURN -> when (directionCode) {
            "31" -> 100
            "12" -> 50
            "21" -> 45
            "24" -> 40
            "99" -> 20
            else -> 0
        }
    }

    /**
     * 从该路口的所有方向里挑出最匹配 [turner] 的一个。
     *
     * 排序规则：方向匹配分 → 置信度 → 相位数量。全部不匹配时退化为返回置信度最高的灯，
     * 保证界面上至少有一盏灯可以显示。
     */
    fun pick(lamps: List<DirectionLamp>, turner: Turner): DirectionLamp? {
        val candidates = lamps.filter { it.phases.isNotEmpty() }
        if (candidates.isEmpty()) return null
        return candidates.sortedWith(
            compareByDescending<DirectionLamp> { score(it.directionCode, turner) }
                .thenByDescending { it.confidence }
                .thenByDescending { it.phases.size }
        ).first()
    }

    /**
     * 把方向列表按「当前驾驶意图相关度」排序，用于右侧各方向列表展示：
     * 当前匹配的方向排第一，其余按匹配分降序。
     */
    fun sortForDisplay(lamps: List<DirectionLamp>, turner: Turner): List<DirectionLamp> =
        lamps.sortedWith(
            compareByDescending<DirectionLamp> { score(it.directionCode, turner) }
                .thenByDescending { it.confidence }
        )
}
