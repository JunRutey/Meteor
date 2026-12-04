package com.meteor.memory.ui.share

import com.meteor.memory.feature.editor.MarkdownReferences

/**
 * 分享图片的正文取舍（纯函数，便于单测）。
 *
 * 图片有像素与内存上限（[MAX_SHARE_IMAGE_HEIGHT_PX]），而正文长度没有。这里
 * 在进入渲染前先按**字数**与**媒体条数**把正文收进预算，超了就截断并接上一句
 * 说明，让分享图诚实地告诉读者"这是前半部分"，而不是被渲染层硬切一刀。
 */
internal object DiaryShareBody {

    /** 正文字数预算（含换行）。约等于 60 行满宽中文，配合媒体预算低于高度上限。 */
    const val MAX_CHARS = 3200

    /** 单张分享图里最多出现的图片/媒体条数。 */
    const val MAX_MEDIA = 4

    data class Bounded(val body: String, val truncated: Boolean)

    /**
     * 把 [body] 收进预算；截断时在末尾接一行 [notice]。
     *
     * 单行超预算时至少保留一行（哪怕它自己就超了），空结果没有意义。
     * 截断处的空行会被剪掉，说明紧贴最后一行有效内容。
     */
    fun bounded(
        body: String,
        notice: String,
        maxChars: Int = MAX_CHARS,
        maxMedia: Int = MAX_MEDIA,
    ): Bounded {
        val kept = ArrayList<String>()
        var chars = 0
        var media = 0
        for (line in body.lines()) {
            val isReference = MarkdownReferences.of(line) != null
            val cost = line.length + 1
            val overMedia = isReference && media >= maxMedia
            val overChars = kept.isNotEmpty() && chars + cost > maxChars
            if (overMedia || overChars) {
                return Bounded(withNotice(kept, notice), truncated = true)
            }
            if (isReference) media++
            kept += line
            chars += cost
        }
        return Bounded(body, truncated = false)
    }

    private fun withNotice(lines: List<String>, notice: String): String =
        (lines.dropLastWhile { it.isBlank() } + notice).joinToString("\n")
}
