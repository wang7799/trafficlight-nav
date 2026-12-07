package com.xinglu.trafficlightnav.core

import com.xinglu.trafficlightnav.model.LampPhase
import com.xinglu.trafficlightnav.model.LightStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 灯态时序状态机单元测试（纯 Kotlin，可在 JVM 上直接运行）。 */
class LampTimelineTest {

    private val redThenGreen = listOf(
        LampPhase(LightStatus.RED, 30),
        LampPhase(LightStatus.GREEN, 20)
    )

    @Test
    fun first_phase_counts_down_from_full_duration() {
        val snapshot = LampTimeline.resolve(redThenGreen, 0)
        assertEquals(LightStatus.RED, snapshot?.status)
        assertEquals(30, snapshot?.remainingSec)
        assertEquals(0, snapshot?.phaseIndex)
    }

    @Test
    fun countdown_decreases_with_elapsed_time() {
        val snapshot = LampTimeline.resolve(redThenGreen, 29)
        assertEquals(LightStatus.RED, snapshot?.status)
        assertEquals(1, snapshot?.remainingSec)
    }

    @Test
    fun switches_to_next_phase_exactly_at_boundary() {
        val snapshot = LampTimeline.resolve(redThenGreen, 30)
        assertEquals(LightStatus.GREEN, snapshot?.status)
        assertEquals(20, snapshot?.remainingSec)
        assertEquals(1, snapshot?.phaseIndex)
    }

    @Test
    fun returns_null_when_all_phases_exhausted() {
        assertNull(LampTimeline.resolve(redThenGreen, 50))
        assertNull(LampTimeline.resolve(redThenGreen, 999))
    }

    @Test
    fun unknown_countdown_keeps_status_but_no_remaining() {
        val phases = listOf(LampPhase(LightStatus.GREEN, -1))
        val snapshot = LampTimeline.resolve(phases, 5)
        assertEquals(LightStatus.GREEN, snapshot?.status)
        assertEquals(-1, snapshot?.remainingSec)
    }

    @Test
    fun empty_phases_returns_null() {
        assertNull(LampTimeline.resolve(emptyList(), 0))
    }

    @Test
    fun negative_elapsed_is_clamped_to_zero() {
        val snapshot = LampTimeline.resolve(redThenGreen, -10)
        assertEquals(30, snapshot?.remainingSec)
    }

    @Test
    fun about_to_change_detects_last_seconds() {
        val snapshot = LampTimeline.resolve(redThenGreen, 27)!!
        assertEquals(3, snapshot.remainingSec)
        assert(LampTimeline.isAboutToChange(snapshot, 3))
        assert(!LampTimeline.isAboutToChange(snapshot, 2))
    }
}
