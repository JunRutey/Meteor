package com.meteor.memory.ui.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import kotlin.math.min

/**
 * 把一块 Compose 内容整块记录成 [ImageBitmap]，供「日记分享图片」导出。
 *
 * 技术路线取自 Android 官方的 GraphicsLayer 捕获方案（developer.android.com
 * 「将 composable 的内容写入位图文件」）与社区的"全高度截图"做法（Stack Overflow
 * 76405691）：`drawWithContent` + `record {}` 把绘制指令录进图层，再由
 * `toImageBitmap()` 光栅化。
 *
 * 两个布局节点各司其职，**处处满足父级约束**，不依赖"子节点可以超约束返回尺寸"：
 *
 * - 外层 [ShareImageHost] 的 `layout(0, 0)`：对外只占 0×0，放进任何页面都不
 *   影响排版；它用完全无界的 `Constraints()` 测量内层，因此内层报出的
 *   (宽, 全高) 是**合规**尺寸，不存在被父级裁剪收窄的可能。
 * - 内层 [ShareImageSurface] 是记录节点：内容按固定宽、不限高测量（正文可以
 *   比屏幕高），`record` 把整棵子树画进图层。它只记录、不向真实画布绘制，
 *   所以整块内容在屏幕上永远不可见。
 *
 * ⚠️ [content] 里不得出现 `verticalScroll` / `LazyColumn` 等可滚动组件——
 * 它们在不限高的测量下会直接抛异常。图片、文字、分割线等静态内容不受影响。
 */
@Composable
fun ShareImageHost(
    capture: ShareImageCapture,
    widthPx: Int,
    overlay: (DrawScope.(IntSize) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Layout(
        content = {
            ShareImageSurface(
                capture = capture,
                widthPx = widthPx,
                overlay = overlay,
                content = content,
            )
        },
    ) { measurables, _ ->
        // 无界测量让内层报出的全高尺寸合法；外层自己报 0×0，页面零感知。
        val placeables = measurables.map { it.measure(Constraints()) }
        layout(0, 0) {
            placeables.forEach { it.place(0, 0) }
        }
    }
}

/**
 * 记录节点：内容按 [widthPx] 定宽、不限高测量，整棵子树录进 [ShareImageCapture]
 * 的图层。超过 [maxHeightPx] 的部分不进图片（GPU 纹理上限与位图内存的共同
 * 兜底），时间水印由 [overlay] 画在记录区域的右下角，被截断时也仍在图上。
 *
 * ⚠️ [overlay] 的回调里不得读取 density（`dp.toPx()`、`fontScale` 等）：
 * `record` 块的 DrawScope 在录制期间 `density` 取值会无限互调导致
 * StackOverflowError。需要的像素值请在组合期换算好再传进来。
 */
@Composable
fun ShareImageSurface(
    capture: ShareImageCapture,
    widthPx: Int,
    overlay: (DrawScope.(IntSize) -> Unit)? = null,
    maxHeightPx: Int = MAX_SHARE_IMAGE_HEIGHT_PX,
    content: @Composable () -> Unit,
) {
    Layout(
        content = content,
        modifier = Modifier.drawWithContent {
            val recorded = capture.size
            if (recorded.width > 0 && recorded.height > 0) {
                capture.layer.record(size = recorded) {
                    this@drawWithContent.drawContent()
                    overlay?.invoke(this, recorded)
                }
                capture.recorded = true
            }
        },
    ) { measurables, _ ->
        val placeables = measurables.map { measurable ->
            measurable.measure(Constraints(minWidth = widthPx, maxWidth = widthPx))
        }
        var contentHeight = 0
        placeables.forEach { contentHeight += it.height }
        val height = min(contentHeight, maxHeightPx)
        capture.size = IntSize(widthPx, height)
        layout(widthPx, height) {
            var y = 0
            placeables.forEach { placeable ->
                placeable.place(0, y)
                y += placeable.height
            }
        }
    }
}

/** 一次离屏捕获的句柄：测量尺寸 + 图层本身。 */
@Stable
class ShareImageCapture internal constructor(
    internal val layer: GraphicsLayer,
) {
    /** 最近一次测量出的记录尺寸；绘制块在同帧的记录阶段读取。 */
    internal var size: IntSize = IntSize.Zero

    /** 图层至少被记录过一次，否则导出会得到空图。 */
    internal var recorded: Boolean = false

    /** 当前记录内容的位图；从未记录过时返回 null。 */
    suspend fun toImageBitmap(): ImageBitmap? {
        if (!recorded || size.width <= 0 || size.height <= 0) return null
        return layer.toImageBitmap()
    }
}

@Composable
fun rememberShareImageCapture(): ShareImageCapture {
    val layer = rememberGraphicsLayer()
    return remember(layer) { ShareImageCapture(layer) }
}

/**
 * 多页分享图的捕获句柄收集器：每页的 [ShareImageHost] 把自己的
 * [ShareImageCapture] 挂进来，「分享」时按页序逐页导出。
 *
 * [capturePngs] 每捕获一页就地编码 PNG 并释放位图——整本日记可能是几十兆
 * 像素，全部压成位图同时拿在手里会 OOM；PNG 字节则小两三个数量级。
 */
@Stable
class DiaryShareCaptures {

    private val attached = mutableStateMapOf<Int, ShareImageCapture>()

    internal fun attach(index: Int, capture: ShareImageCapture) {
        attached[index] = capture
    }

    internal fun detach(index: Int) {
        attached.remove(index)
    }

    /** 按页序导出全部页的 PNG；尚未完成首帧记录的页跳过。 */
    suspend fun capturePngs(): List<ByteArray> {
        val out = ArrayList<ByteArray>(attached.size)
        for (capture in attached.toSortedMap().values) {
            val bitmap = capture.toImageBitmap() ?: continue
            out += DiaryShareIo.pngBytes(bitmap)
            bitmap.asAndroidBitmap().recycle()
        }
        return out
    }
}

/**
 * 记录高度的硬上限（像素）。
 *
 * 硬件光栅化受 GPU 最大纹理尺寸约束（老设备 8192），位图内存也随高度线性
 * 涨（8192px 高、1080px 宽的 ARGB 位图约 35 MB）。超长日记由
 * [DiaryShareBody] 先按字数截断，这里只是最后一道保险。
 */
const val MAX_SHARE_IMAGE_HEIGHT_PX = 8192
