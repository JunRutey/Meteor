package com.meteor.memory.ui.theme

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 屏幕比例分档的边界：竖屏手机、分屏窄屏、横屏手机与平板各自走哪条布局分支。
 * 用内容区尺寸而不是整窗尺寸判断，所以横屏下矮而宽的组合必须同时命中两个标志。
 */
class ScreenProfileTest {

    @Test
    fun `standard portrait phone stays in the designed single-column layout`() {
        val profile = ScreenProfile.of(360.dp, 720.dp)

        assertFalse(profile.wide)
        assertFalse(profile.short)
        assertFalse(profile.narrow)
        assertTrue(profile.tall)
    }

    @Test
    fun `narrow split screen is both narrow and short`() {
        val profile = ScreenProfile.of(300.dp, 480.dp)

        assertFalse(profile.wide)
        assertTrue(profile.short)
        assertTrue(profile.narrow)
        assertFalse(profile.tall)
    }

    @Test
    fun `landscape phone is wide and short at the same time`() {
        val profile = ScreenProfile.of(760.dp, 340.dp)

        assertTrue(profile.wide)
        assertTrue(profile.short)
        assertFalse(profile.narrow)
        assertFalse(profile.tall)
    }

    @Test
    fun `tablet portrait is wide but not short`() {
        val profile = ScreenProfile.of(768.dp, 1024.dp)

        assertTrue(profile.wide)
        assertFalse(profile.short)
        assertFalse(profile.narrow)
        assertFalse(profile.tall)
    }

    @Test
    fun `zero height does not divide by zero`() {
        val profile = ScreenProfile.of(360.dp, 0.dp)

        assertFalse(profile.wide)
        assertTrue(profile.short)
    }
}
