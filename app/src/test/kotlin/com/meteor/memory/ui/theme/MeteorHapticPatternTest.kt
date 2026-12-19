package com.meteor.memory.ui.theme

import com.meteor.memory.feature.settings.HapticStrength
import org.junit.Assert.assertTrue
import org.junit.Test

/** 分级曲线：档位越高，每种语义事件的振幅与时长都单调增强，并始终落在安全范围。 */
class MeteorHapticPatternTest {

    @Test
    fun `higher strength always produces a longer and stronger pulse`() {
        MeteorHapticKind.entries.forEach { kind ->
            val light = MeteorHapticPattern.forEvent(kind, HapticStrength.LIGHT)
            val medium = MeteorHapticPattern.forEvent(kind, HapticStrength.MEDIUM)
            val strong = MeteorHapticPattern.forEvent(kind, HapticStrength.STRONG)

            assertTrue(light.amplitude in 1..255)
            assertTrue(light.amplitude < medium.amplitude)
            assertTrue(medium.amplitude < strong.amplitude)
            assertTrue(light.durationMs < medium.durationMs)
            assertTrue(medium.durationMs < strong.durationMs)
        }
    }

    @Test
    fun `strong pulses stay within the platform amplitude ceiling`() {
        MeteorHapticKind.entries.forEach { kind ->
            val strong = MeteorHapticPattern.forEvent(kind, HapticStrength.STRONG)
            assertTrue(strong.amplitude <= 255)
            assertTrue(strong.durationMs >= 5)
        }
    }

    @Test
    fun `mood and selection haptics are tangible and stronger than a tick`() {
        val tick = MeteorHapticPattern.forEvent(MeteorHapticKind.Tick, HapticStrength.MEDIUM)
        val select = MeteorHapticPattern.forEvent(MeteorHapticKind.Select, HapticStrength.MEDIUM)
        val toggle = MeteorHapticPattern.forEvent(MeteorHapticKind.Toggle, HapticStrength.MEDIUM)
        val mood = MeteorHapticPattern.forEvent(MeteorHapticKind.Mood, HapticStrength.MEDIUM)

        assertTrue(select.amplitude > tick.amplitude)
        assertTrue(select.durationMs > tick.durationMs)
        assertTrue(mood.amplitude > toggle.amplitude)
        assertTrue(mood.durationMs > toggle.durationMs)
        assertTrue(mood.amplitude >= 200)
        assertTrue(mood.durationMs >= 45)
        assertTrue(toggle.amplitude >= 180)
        assertTrue(toggle.durationMs >= 28)
    }
}
