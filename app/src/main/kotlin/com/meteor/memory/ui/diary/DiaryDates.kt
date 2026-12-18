package com.meteor.memory.ui.diary

import com.meteor.memory.core.storage.Document
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 一篇日记有两个时刻：它属于哪一天（文件名上的 [diaryDay]），以及它是
 * 什么时候真正写下的。
 *
 * 页头的主日期始终是日记所属那天。只有**当天写的**日记才在日期后补一个
 * `HH:mm`；**补写**（写于另一天）的日记不显示具体时间，页头只剩那天本身。
 */
internal object DiaryDates {

    /** 写下这份记录的时刻：正文里的 `meteor-sig` 印记，没有印记则取时间戳。 */
    fun writtenAt(doc: Document): Instant = doc.signedAt ?: doc.timestamp

    /** [writtenAt] 是否落在与 [diaryDay] 不同的一天——即这篇是补写的。 */
    fun isBackfilled(
        diaryDay: LocalDate,
        writtenAt: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Boolean = writtenAt.atZone(zone).toLocalDate() != diaryDay

    /**
     * 页头日期后展示的时间（`HH:mm`）：仅当 [writtenAt] 落在 [diaryDay] 当天，
     * 补写返回 null。是否当天按 [zone] 判断，跨过午夜就不算当天。
     */
    fun sameDayTimeLabel(
        diaryDay: LocalDate,
        writtenAt: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String? = if (isBackfilled(diaryDay, writtenAt, zone)) {
        null
    } else {
        TIME_FORMATTER.withZone(zone).format(writtenAt)
    }

    /**
     * 分享图右下角的时间水印：始终是日记所属那天的 `yyyy-MM-dd`，只有当天写的
     * 才追加 `HH:mm`。与页头共用 [sameDayTimeLabel] 的判定，补写不显示具体时间，
     * 也不会把补写那天的日期写进水印。
     */
    fun shareWatermarkLabel(
        diaryDay: LocalDate,
        writtenAt: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val time = sameDayTimeLabel(diaryDay, writtenAt, zone)
        return if (time == null) diaryDay.toString() else "$diaryDay $time"
    }

    private val TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
}
