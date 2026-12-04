package com.meteor.memory.ui.share

import java.time.LocalDate

/**
 * 分享图片的命名规则（纯函数，便于单测）。
 *
 * 与相册分享的 `ImageShareFile` 同一思路：交给系统的名字必须是文件系统安全的，
 * 且重复分享不能覆盖接收方可能还在读的旧文件。
 */
internal object ShareImageFile {

    const val MIME_PNG = "image/png"

    /** 「保存到本地」时给系统文件选择器的建议名：一眼能看出是哪天的日记。 */
    fun suggestedName(date: LocalDate): String = "Meteor-$date.png"

    /**
     * 系统分享用的缓存文件名。[timestampMs] 让同一份日记的两次分享各自成档，
     * 互不覆盖。
     */
    fun cacheFileName(date: LocalDate, timestampMs: Long): String =
        "meteor-diary-$date-$timestampMs.png"
}
