package com.xinglu.trafficlightnav.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 红绿灯数据模型单元测试（纯 Kotlin，无 Android 依赖，可在 JVM 上直接运行）。 */
class TrafficLightTest {

    @Test
    fun isGreen_and_isRed_should_reflect_status() {
        val green = TrafficLight("tl_1", "灯A", 0.0, 0.0, LightStatus.GREEN, 10, 100)
        val red = TrafficLight("tl_2", "灯B", 0.0, 0.0, LightStatus.RED, 20, 200)
        val yellow = TrafficLight("tl_3", "灯C", 0.0, 0.0, LightStatus.YELLOW, 3, 300)

        assertTrue(green.isGreen())
        assertFalse(green.isRed())
        assertTrue(red.isRed())
        assertFalse(red.isGreen())
        assertFalse(yellow.isGreen())
        assertFalse(yellow.isRed())
    }

    @Test
    fun countdown_seconds_should_be_preserved() {
        val light = TrafficLight("tl_1", "灯A", 0.0, 0.0, LightStatus.GREEN, 42, 100)
        assertEquals(42, light.countdownSeconds)
    }

    @Test
    fun distance_should_be_preserved() {
        val light = TrafficLight("tl_1", "灯A", 0.0, 0.0, LightStatus.GREEN, 10, 1500)
        assertEquals(1500, light.distanceMeters)
    }
}
