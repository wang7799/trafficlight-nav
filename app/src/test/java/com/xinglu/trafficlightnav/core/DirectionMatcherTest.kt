package com.xinglu.trafficlightnav.core

import com.xinglu.trafficlightnav.model.DirectionLamp
import com.xinglu.trafficlightnav.model.LampPhase
import com.xinglu.trafficlightnav.model.LightStatus
import com.xinglu.trafficlightnav.model.Turner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 方向匹配单元测试。 */
class DirectionMatcherTest {

    private fun lamp(code: String, confidence: Int) = DirectionLamp(
        directionCode = code,
        label = DirectionLamp.labelOf(code),
        phases = listOf(LampPhase(LightStatus.RED, 30)),
        confidence = confidence
    )

    private val lamps = listOf(
        lamp("11", 80),  // 直行
        lamp("12", 90),  // 左转
        lamp("21", 95)   // 直行+左转
    )

    @Test
    fun straight_prefers_dedicated_straight_lamp_over_mixed() {
        assertEquals("11", DirectionMatcher.pick(lamps, Turner.STRAIGHT)?.directionCode)
    }

    @Test
    fun left_prefers_dedicated_left_lamp() {
        assertEquals("12", DirectionMatcher.pick(lamps, Turner.LEFT)?.directionCode)
    }

    @Test
    fun falls_back_to_mixed_lamp_when_no_dedicated_one() {
        val mixedOnly = listOf(lamp("21", 60), lamp("23", 99))
        assertEquals("21", DirectionMatcher.pick(mixedOnly, Turner.STRAIGHT)?.directionCode)
    }

    @Test
    fun universal_lamp_matches_every_intent() {
        val universal = listOf(lamp("24", 50))
        assertEquals("24", DirectionMatcher.pick(universal, Turner.STRAIGHT)?.directionCode)
        assertEquals("24", DirectionMatcher.pick(universal, Turner.LEFT)?.directionCode)
        assertEquals("24", DirectionMatcher.pick(universal, Turner.RIGHT)?.directionCode)
    }

    @Test
    fun unknown_direction_still_returns_an_available_lamp() {
        val unknown = listOf(lamp("99", 30))
        assertEquals("99", DirectionMatcher.pick(unknown, Turner.RIGHT)?.directionCode)
    }

    @Test
    fun empty_list_returns_null() {
        assertNull(DirectionMatcher.pick(emptyList(), Turner.STRAIGHT))
    }

    @Test
    fun display_sort_puts_matching_direction_first() {
        val sorted = DirectionMatcher.sortForDisplay(lamps, Turner.LEFT)
        assertEquals("12", sorted.first().directionCode)
    }
}
