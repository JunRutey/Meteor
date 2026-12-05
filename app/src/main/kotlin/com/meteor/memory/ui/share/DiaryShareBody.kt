package com.meteor.memory.ui.share

/**
 * 每张分享图的总高预算（px），约 4~6 屏：既不让单张过长（真机反馈过
 * 截断反而"能保证图片不够长"，这点保留），也不把日记碎成一堆小图。
 * 低于 [MAX_SHARE_IMAGE_HEIGHT_PX] 的记录上限，正文永远到不了硬截断线。
 */
internal const val MAX_PAGE_HEIGHT_PX = 6000

/**
 * 分享图的分页规划（纯函数，便于单测）。
 *
 * 长日记不再截断，而是按「每张图的高度预算」切成多张，**完整分享全部内容**
 * （真机反馈：只截一部分不够用）。每一行是原子单位：文字行、图片、分隔线
 * 都不会被切在两张图之间。
 *
 * 高度由调用方按实际渲染测好传入（组合期 TextMeasurer + 图片缩放高度），
 * 这里只做装箱：贪心塞满一张再开下一张。
 */
internal object DiaryShareBody {

    /** 张数硬上限：极端长文在第 [MAX_PAGES] 张收尾并注明截断，防止内存爆炸。 */
    const val MAX_PAGES = 12

    data class Pages(
        /** 每张图包含的行下标区间（闭区间），按顺序排列。 */
        val slices: List<IntRange>,
        /** 超过 [MAX_PAGES] 被截断；截断说明由调用方附在最后一张。 */
        val truncated: Boolean,
    )

    /**
     * 把各行高度装箱进每张 [budgetPx] 的图里。
     *
     * 单行就超预算时它独占一张（绝不切行）；空输入返回一个空切片列表。
     */
    fun paginate(
        heights: List<Int>,
        budgetPx: Int,
        maxPages: Int = MAX_PAGES,
    ): Pages {
        if (heights.isEmpty()) return Pages(emptyList(), truncated = false)
        require(budgetPx > 0) { "budgetPx($budgetPx) must be positive" }

        val slices = ArrayList<IntRange>()
        var start = 0
        var used = 0
        for (index in heights.indices) {
            val height = heights[index]
            val overflow = used > 0 && used + height > budgetPx
            if (overflow) {
                slices += start until index
                if (slices.size == maxPages) {
                    return Pages(slices, truncated = true)
                }
                start = index
                used = 0
            }
            used += height
        }
        slices += start..heights.lastIndex
        return Pages(slices, truncated = false)
    }
}
