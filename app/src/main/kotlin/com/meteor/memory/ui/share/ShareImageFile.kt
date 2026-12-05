package com.meteor.memory.ui.share

import java.time.LocalDate

/**
 * 分享图片的命名规则（纯函数，便于单测）。
 *
 * 与相册分享的 `ImageShareFile` 同一思路：交给系统的名字必须是文件系统安全的，
 * 且重复分享不能覆盖接收方可能还在读的旧文件。长日记会渲染成多张图，页数大于
 * 一时文件名带页序（`Meteor-2025-03-14-2.png`），接收方按名字就能排好顺序。
 */
internal object ShareImageFile {

    const val MIME_PNG = "image/png"

    /** 「保存到本地」时给系统文件选择器的建议名：一眼能看出是哪天的日记、第几张。 */
    fun suggestedName(date: LocalDate, pageCount: Int, pageIndex: Int): String {
        require(pageIndex in 0 until pageCount.coerceAtLeast(1)) {
            "pageIndex($pageIndex) out of 0..${pageCount - 1}"
        }
        return if (pageCount <= 1) "Meteor-$date.png" else "Meteor-$date-${pageIndex + 1}.png"
    }

    /**
     * 系统分享用的缓存文件名。[timestampMs] 让同一份日记的两次分享各自成档，
     * 互不覆盖；页序从 1 起。
     */
    fun cacheFileName(date: LocalDate, timestampMs: Long, pageCount: Int, pageIndex: Int): String {
        require(pageIndex in 0 until pageCount.coerceAtLeast(1)) {
            "pageIndex($pageIndex) out of 0..${pageCount - 1}"
        }
        val stem = if (pageCount <= 1) "" else "-${pageIndex + 1}"
        return "meteor-diary-$date-$timestampMs$stem.png"
    }
}
