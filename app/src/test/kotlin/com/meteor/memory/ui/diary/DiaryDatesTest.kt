package com.meteor.memory.ui.diary

import com.meteor.memory.core.storage.Document
import com.meteor.memory.core.storage.RecordSource
import com.meteor.memory.core.storage.RecordType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 补写判定与写入时刻的取值规则。
 *
 * 页头只在日期后展示时间，只有当天写的才展示 `HH:mm`；判错一天，补写的日记
 * 就会错误地显示具体时间。
 */
class DiaryDatesTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun `write moment prefers the signature stamp and falls back to the timestamp`() {
        val stamp = Instant.parse("2026-11-21T07:30:00Z")
        val stamped = document(timestamp = Instant.parse("2026-11-20T00:00:00Z"), signedAt = stamp)
        assertEquals(stamp, DiaryDates.writtenAt(stamped))

        val unsigned = document(timestamp = stamp, signedAt = null)
        assertEquals(stamp, DiaryDates.writtenAt(unsigned))
    }

    @Test
    fun `a diary written on its own day is not back filled`() {
        // 23:59:59 仍然属于那一天。
        val writtenAt = Instant.parse("2026-11-03T15:59:59Z") // +08 → 23:59:59
        assertFalse(DiaryDates.isBackfilled(LocalDate.parse("2026-11-03"), writtenAt, zone))
    }

    @Test
    fun `a diary written on another day is back filled`() {
        val writtenAt = Instant.parse("2026-11-21T07:30:00Z")
        assertTrue(DiaryDates.isBackfilled(LocalDate.parse("2026-11-03"), writtenAt, zone))
    }

    @Test
    fun `crossing midnight makes the entry back filled`() {
        val writtenAt = Instant.parse("2026-11-03T16:00:01Z") // +08 → 11-04 00:00:01
        assertTrue(DiaryDates.isBackfilled(LocalDate.parse("2026-11-03"), writtenAt, zone))
    }

    @Test
    fun `back fill is decided in the local zone, not UTC`() {
        // UTC 看还是 11-03，上海已经是 11-04：补写与否必须按用户所在时区。
        val writtenAt = Instant.parse("2026-11-03T16:30:00Z")
        assertTrue(DiaryDates.isBackfilled(LocalDate.parse("2026-11-03"), writtenAt, zone))
        assertFalse(
            DiaryDates.isBackfilled(
                LocalDate.parse("2026-11-03"),
                writtenAt,
                ZoneId.of("UTC"),
            ),
        )
    }

    @Test
    fun `a diary written on its own day shows only the time after the date`() {
        val writtenAt = Instant.parse("2026-11-03T15:59:59Z") // +08 → 23:59:59
        assertEquals(
            "23:59",
            DiaryDates.sameDayTimeLabel(LocalDate.parse("2026-11-03"), writtenAt, zone),
        )
    }

    @Test
    fun `header time uses zero padded 24 hour hours and minutes`() {
        val writtenAt = Instant.parse("2026-11-21T00:05:00Z") // +08 → 08:05
        assertEquals(
            "08:05",
            DiaryDates.sameDayTimeLabel(LocalDate.parse("2026-11-21"), writtenAt, zone),
        )
    }

    @Test
    fun `a back filled diary shows no header time`() {
        val writtenAt = Instant.parse("2026-11-21T07:30:00Z") // +08 → 11-21 15:30
        assertNull(DiaryDates.sameDayTimeLabel(LocalDate.parse("2026-11-03"), writtenAt, zone))
    }

    @Test
    fun `crossing midnight hides the header time`() {
        val writtenAt = Instant.parse("2026-11-03T16:00:01Z") // +08 → 11-04 00:00:01
        assertNull(DiaryDates.sameDayTimeLabel(LocalDate.parse("2026-11-03"), writtenAt, zone))
    }

    @Test
    fun `header time is decided and formatted in the local zone`() {
        val writtenAt = Instant.parse("2026-11-03T16:30:00Z")
        assertNull(DiaryDates.sameDayTimeLabel(LocalDate.parse("2026-11-03"), writtenAt, zone))
        assertEquals(
            "16:30",
            DiaryDates.sameDayTimeLabel(
                LocalDate.parse("2026-11-03"),
                writtenAt,
                ZoneId.of("UTC"),
            ),
        )
    }

    @Test
    fun `share watermark follows the same day rule as the header`() {
        val sameDay = Instant.parse("2026-11-21T00:44:00Z") // +08 → 11-21 08:44
        assertEquals(
            "2026-11-21 08:44",
            DiaryDates.shareWatermarkLabel(LocalDate.parse("2026-11-21"), sameDay, zone),
        )

        val backfilled = Instant.parse("2026-11-21T16:44:00Z") // +08 → 11-22 00:44
        assertEquals(
            "2026-11-21",
            DiaryDates.shareWatermarkLabel(LocalDate.parse("2026-11-21"), backfilled, zone),
        )
    }

    @Test
    fun `share watermark uses the diary day and local time across midnight`() {
        val writtenAt = Instant.parse("2026-11-03T16:30:00Z") // +08 → 11-04 00:30
        assertEquals(
            "2026-11-03",
            DiaryDates.shareWatermarkLabel(LocalDate.parse("2026-11-03"), writtenAt, zone),
        )
        assertEquals(
            "2026-11-03 16:30",
            DiaryDates.shareWatermarkLabel(
                LocalDate.parse("2026-11-03"),
                writtenAt,
                ZoneId.of("UTC"),
            ),
        )
    }

    private fun document(timestamp: Instant, signedAt: Instant?): Document = Document(
        file = File("2026-11-03.md"),
        personId = null,
        type = RecordType.DIARY,
        timestamp = timestamp,
        source = RecordSource.USER,
        body = "",
        signedAt = signedAt,
    )
}
