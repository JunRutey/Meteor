package com.meteor.memory.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 整屏淡入淡出必须顺序播放：页面没有各自的不透明底，退出与进入若同时进行，
 * 两页会互相透出（设置页返回首页时的重影就是这一处）。这组测试钉住进入页的
 * 起始延迟至少等于退出页的总时长，避免以后调快退场时又把两页叠在一起。
 */
class MotionTokensTest {

    @Test
    fun `a page enter without a delay starts immediately`() {
        // TweenSpec exposes the start offset as `delay`; `tween()` takes `delayMillis`.
        assertEquals(0, MotionTokens.pageIn<Float>().delay)
        assertEquals(0, MotionTokens.pageIn<Float>(delayMillis = 0).delay)
    }

    @Test
    fun `a delayed page enter waits for the outgoing page to finish leaving`() {
        val exit = MotionTokens.pageOut<Float>()
        val enter = MotionTokens.pageIn<Float>(delayMillis = MotionTokens.Short4)

        assertEquals(exit.durationMillis, enter.delay)
        assertTrue(enter.durationMillis > exit.durationMillis)
    }
}
