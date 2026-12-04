package com.meteor.memory.ui.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiaryShareBodyTest {

    private val notice = "……截断……"

    @Test
    fun `short body passes through untouched`() {
        val body = "第一行\n第二行"
        val result = DiaryShareBody.bounded(body, notice)
        assertEquals(body, result.body)
        assertFalse(result.truncated)
    }

    @Test
    fun `char overflow truncates and appends notice`() {
        val body = (1..20).joinToString("\n") { "第 $it 行" }
        val result = DiaryShareBody.bounded(body, notice, maxChars = 30, maxMedia = 4)
        assertTrue(result.truncated)
        assertTrue(result.body.endsWith(notice))
        assertTrue(result.body.lines().size < body.lines().size + 1)
    }

    @Test
    fun `oversized first line is kept and truncation lands on the next line`() {
        val result = DiaryShareBody.bounded("一行非常长的日记\n第二行", notice, maxChars = 3)
        assertTrue(result.truncated)
        assertTrue(result.body.startsWith("一行非常长的日记"))
        assertTrue(result.body.endsWith(notice))
    }

    @Test
    fun `a single oversized line alone is never truncated`() {
        val result = DiaryShareBody.bounded("一行非常长的日记", notice, maxChars = 3)
        assertFalse(result.truncated)
        assertEquals("一行非常长的日记", result.body)
    }

    @Test
    fun `media references beyond the cap are dropped with a notice`() {
        val body = buildString {
            appendLine("正文")
            appendLine("![图一](meteor://image/aaa)")
            appendLine("![图二](meteor://image/bbb)")
        }
        val result = DiaryShareBody.bounded(body, notice, maxChars = 10_000, maxMedia = 1)
        assertTrue(result.truncated)
        assertTrue(result.body.contains("aaa"))
        assertFalse(result.body.contains("bbb"))
        assertTrue(result.body.endsWith(notice))
    }

    @Test
    fun `notice replaces trailing blank lines at the cut`() {
        val body = "第一行\n\n\n第二行"
        val result = DiaryShareBody.bounded(body, notice, maxChars = 8)
        assertTrue(result.truncated)
        assertEquals("第一行\n$notice", result.body)
    }

    @Test
    fun `empty body stays empty`() {
        val result = DiaryShareBody.bounded("", notice)
        assertEquals("", result.body)
        assertFalse(result.truncated)
    }
}
