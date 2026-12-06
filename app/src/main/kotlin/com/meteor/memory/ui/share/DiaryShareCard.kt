package com.meteor.memory.ui.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.meteor.memory.R
import com.meteor.memory.feature.editor.LineReference
import com.meteor.memory.feature.editor.MarkdownReferences
import com.meteor.memory.feature.editor.MarkdownStyles
import com.meteor.memory.feature.editor.MediaBlockState
import com.meteor.memory.ui.theme.LocalAccents

/**
 * 一行在分享图里的形态。**测量与渲染共用这一个模型**：分页预算用的高度和
 * 卡面实际画出来的高度来自同一份语义，不会漂移（也不会再出现"图片被截断"）。
 *
 * [heightPx] 含行间距（[ITEM_SPACING_DP]），渲染侧的 `spacedBy` 与它对应。
 */
internal sealed interface ShareItem {
    val heightPx: Int

    data class Text(
        val text: AnnotatedString,
        val style: TextStyle,
        override val heightPx: Int,
    ) : ShareItem

    data class Blank(override val heightPx: Int) : ShareItem

    data class Divider(override val heightPx: Int) : ShareItem

    data class Picture(
        val bitmap: ImageBitmap?,
        /** 已知是图片但位图缺失：占位文字而不是静默丢内容。 */
        val showPlaceholder: Boolean,
        val caption: String,
        override val heightPx: Int,
    ) : ShareItem
}

/**
 * 把日记正文逐行解析成 [ShareItem]，并按**实际渲染高度**标注。
 *
 * 高度在组合期用 TextMeasurer（与卡面同一个排版引擎）测得，图片高度由位图
 * 缩放比例精确给出；两者都以像素计——分享图的渲染/录制链路在绘制期禁止读取
 * density（见 [rememberDiaryWatermark]），测量期不受此限。
 */
@Composable
internal fun rememberShareItems(
    body: String,
    images: Map<String, ImageBitmap>,
    mediaBlocks: Map<String, MediaBlockState>,
    contentWidthPx: Int,
): List<ShareItem> {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val typography = MaterialTheme.typography
    val imageLabel = stringResource(R.string.diary_share_image_missing)
    return remember(body, images, mediaBlocks, contentWidthPx, density, typography, imageLabel) {
        val spacing = ITEM_SPACING_DP * density.density
        body.lines().map { line ->
            shareItemFor(
                line = line,
                images = images,
                mediaBlocks = mediaBlocks,
                imageLabel = imageLabel,
                measurer = measurer,
                density = density,
                typography = typography,
                contentWidthPx = contentWidthPx,
                spacing = spacing,
            )
        }
    }
}

private fun shareItemFor(
    line: String,
    images: Map<String, ImageBitmap>,
    mediaBlocks: Map<String, MediaBlockState>,
    imageLabel: String,
    measurer: TextMeasurer,
    density: Density,
    typography: Typography,
    contentWidthPx: Int,
    spacing: Float,
): ShareItem {
    val reference = MarkdownReferences.of(line)
    if (reference != null) {
        val bitmap: ImageBitmap? = when (reference) {
            is LineReference.Image -> images[reference.token]
            is LineReference.Media -> (mediaBlocks[reference.id] as? MediaBlockState.Image)?.bitmap
        }
        val knownImage = when (reference) {
            is LineReference.Image -> true
            is LineReference.Media -> mediaBlocks[reference.id] is MediaBlockState.Image
        }
        val caption = reference.caption
        val pictureHeight = when {
            bitmap != null -> (bitmap.height * contentWidthPx / bitmap.width.coerceAtLeast(1)).toFloat()
            knownImage -> measurer.textHeight(imageLabel, typography.bodySmall, contentWidthPx)
            else -> 0f
        }
        val captionHeight = if (caption.isNotBlank()) {
            measurer.textHeight(caption, typography.bodySmall, contentWidthPx)
        } else {
            0f
        }
        val captionGap = with(density) { PICTURE_CAPTION_GAP_DP.dp.toPx() }
        val height = pictureHeight +
            (if (pictureHeight > 0 && captionHeight > 0) captionGap else 0f) +
            captionHeight +
            spacing
        return ShareItem.Picture(
            bitmap = bitmap,
            showPlaceholder = knownImage && bitmap == null,
            caption = caption,
            heightPx = height.toInt(),
        )
    }

    val trimmed = line.trim()
    val (style, content) = when {
        trimmed.startsWith("### ") -> typography.titleSmall to trimmed.removePrefix("### ")
        trimmed.startsWith("## ") -> typography.titleMedium to trimmed.removePrefix("## ")
        trimmed.startsWith("# ") -> typography.titleLarge to trimmed.removePrefix("# ")
        trimmed.startsWith("- ") -> typography.bodyMedium to "• ${trimmed.removePrefix("- ")}"
        else -> typography.bodyMedium to trimmed
    }
    return when {
        trimmed.isBlank() -> ShareItem.Blank(
            (with(density) { BLANK_LINE_DP.dp.toPx() } + spacing).toInt(),
        )

        trimmed == "---" -> ShareItem.Divider(
            (with(density) { DIVIDER_BLOCK_DP.dp.toPx() } + spacing).toInt(),
        )

        else -> {
            val annotated = MarkdownStyles.annotate(content, imageLabel)
            val height = measurer.textHeight(annotated, style, contentWidthPx) + spacing
            ShareItem.Text(annotated, style, height.toInt())
        }
    }
}

private fun TextMeasurer.textHeight(
    text: String,
    style: TextStyle,
    widthPx: Int,
): Float = measure(text, style, constraints = Constraints(maxWidth = widthPx))
    .size.height.toFloat()

private fun TextMeasurer.textHeight(
    text: AnnotatedString,
    style: TextStyle,
    widthPx: Int,
): Float = measure(text, style, constraints = Constraints(maxWidth = widthPx))
    .size.height.toFloat()

/**
 * 分享图的多页宿主：每页一个离屏记录节点，堆在页面里但对外零占位
 * （见 [ShareImageHost]）。[captures] 收集各页的捕获句柄，供「分享」时
 * 逐页导出。
 */
@Composable
internal fun DiarySharePagesHost(
    captures: DiaryShareCaptures,
    widthPx: Int,
    dateLabel: String,
    pages: List<List<ShareItem>>,
    watermark: String,
) {
    pages.forEachIndexed { index, items ->
        DiarySharePageHost(
            captures = captures,
            index = index,
            pageCount = pages.size,
            widthPx = widthPx,
            dateLabel = dateLabel,
            items = items,
            watermark = watermark,
        )
    }
}

@Composable
private fun DiarySharePageHost(
    captures: DiaryShareCaptures,
    index: Int,
    pageCount: Int,
    widthPx: Int,
    dateLabel: String,
    items: List<ShareItem>,
    watermark: String,
) {
    val capture = rememberShareImageCapture()
    DisposableEffect(capture) {
        captures.attach(index, capture)
        onDispose { captures.detach(index) }
    }
    val marker = if (pageCount > 1) {
        stringResource(R.string.diary_share_page_marker, index + 1, pageCount)
    } else {
        null
    }
    ShareImageHost(
        capture = capture,
        widthPx = widthPx,
        overlay = rememberDiaryWatermark(watermark, marker),
    ) {
        DiaryShareCard(dateLabel = dateLabel, items = items)
    }
}

/**
 * 单页卡面。
 *
 * 配色按语义分配：品牌行用 teal、日期标题用 sky、正文与图注保持墨色（导出图里
 * 可读性优先）、分隔线用 sage、右下角水印小签用 iris，右上角再叠一层纯装饰几何。
 *
 * ⚠️ 这里**故意没有任何动画**：整张卡面被 [ShareImageHost] 录进离屏图层，动画
 * 既可能让导出抓到过渡中间帧，也会给一个永远不可见的图层挂上动画时钟。动效只
 * 存在于看得见的界面（分享对话框、诊断页）。
 */
@Composable
private fun DiaryShareCard(
    dateLabel: String,
    items: List<ShareItem>,
) {
    val imageLabel = stringResource(R.string.diary_share_image_missing)
    val accents = LocalAccents.current
    val density = LocalDensity.current
    // 装饰的像素参数在组合期算好：记录块的 DrawScope 绝不能读 density（见
    // [rememberDiaryWatermark]），所以回调里只出现像素值与颜色。
    val decorRadius = with(density) { DECOR_RADIUS_DP.dp.toPx() }
    val decorInset = with(density) { DECOR_INSET_DP.dp.toPx() }
    val decorStroke = with(density) { DECOR_STROKE_DP.dp.toPx() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .drawBehind {
                drawShareDecor(
                    radius = decorRadius,
                    inset = decorInset,
                    stroke = decorStroke,
                    discColor = accents.amber.container.copy(alpha = 0.5f),
                    lineColor = accents.iris.base.copy(alpha = 0.16f),
                )
            }
            .padding(horizontal = 28.dp, vertical = 26.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val appIcon = rememberAppIcon(
                sizePx = with(density) { APP_ICON_SIZE.roundToPx() },
            )
            if (appIcon != null) {
                Image(
                    bitmap = appIcon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(APP_ICON_SIZE)
                        // 只留很小的圆角：图标要完整可辨，不做圆形裁切。
                        .clip(RoundedCornerShape(8.dp)),
                )
                Spacer(modifier = Modifier.width(12.dp))
            }
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = accents.teal.base,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = dateLabel,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = accents.sky.base,
        )
        Spacer(modifier = Modifier.height(6.dp))

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEach { item -> ShareItemRow(item = item, imageLabel = imageLabel) }
        }

        // 给右下角时间水印预留的空白（与 [rememberDiaryWatermark] 的边距呼应）。
        Spacer(modifier = Modifier.height(46.dp))
    }
}

@Composable
private fun ShareItemRow(item: ShareItem, imageLabel: String) {
    val accents = LocalAccents.current
    when (item) {
        is ShareItem.Blank -> Spacer(modifier = Modifier.height(2.dp))

        // 分隔线自己画，不用 HorizontalDivider：记录块里的 DrawScope 一旦读取
        // density 就会触发 Compose 的无限互调（见 rememberDiaryWatermark 注释），
        // 而 Box + background 的绘制全程只用像素。
        is ShareItem.Divider -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .height(1.dp)
                .background(accents.sage.base.copy(alpha = 0.35f)),
        )

        is ShareItem.Text -> Text(
            text = item.text,
            style = item.style,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
        )

        is ShareItem.Picture -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            when {
                item.bitmap != null -> Image(
                    bitmap = item.bitmap,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.FillWidth,
                )

                item.showPlaceholder -> Text(
                    text = imageLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (item.caption.isNotBlank()) {
                Text(
                    text = item.caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
        }
    }
}

/**
 * 卡面右上角的轻量几何装饰：一枚淡色圆片、一圈细环与一段外弧。
 *
 * 纯粹装饰——不加语义节点、不承载任何信息，文字始终画在它上面，所以既不会改变
 * TalkBack 的播报，也不会降低正文的可读性。**所有像素值都由调用方在组合期换算
 * 好**：记录块的 DrawScope 一旦读取 density 就会无限互调（见
 * [rememberDiaryWatermark]），所以这里只接收像素与颜色。
 */
private fun DrawScope.drawShareDecor(
    radius: Float,
    inset: Float,
    stroke: Float,
    discColor: Color,
    lineColor: Color,
) {
    val center = Offset(size.width - inset - radius, inset + radius)
    drawCircle(color = discColor, radius = radius, center = center)
    drawCircle(
        color = lineColor,
        radius = radius * 0.7f,
        center = center,
        style = Stroke(width = stroke),
    )
    val outer = radius * 1.25f
    drawArc(
        color = lineColor,
        // 只扫上方到右侧这一段：文字在圆片的左下方，弧线不往那边走，
        // 所以装饰再淡也不会横穿标题。
        startAngle = 250f,
        sweepAngle = 120f,
        useCenter = false,
        topLeft = Offset(center.x - outer, center.y - outer),
        size = Size(outer * 2f, outer * 2f),
        style = Stroke(width = stroke, cap = StrokeCap.Round),
    )
}

/** 分享图左上角应用图标的边长。 */
private val APP_ICON_SIZE = 32.dp

/** 右上角装饰的几何尺寸（dp），换算成像素的时机见 [drawShareDecor]。 */
private const val DECOR_RADIUS_DP = 42f
private const val DECOR_INSET_DP = 10f
private const val DECOR_STROKE_DP = 1.5f

/** 行与行之间的间距：[ShareItem.heightPx] 的预算与卡面渲染共用同一数值。 */
private const val ITEM_SPACING_DP = 6f
private const val PICTURE_CAPTION_GAP_DP = 4f
private const val BLANK_LINE_DP = 2f
private const val DIVIDER_BLOCK_DP = 9f

/**
 * 把启动图标栅格化成位图，供分享卡使用。
 *
 * `painterResource` 只支持 VectorDrawable 与 PNG/JPG/WEBP 等位图资源，而
 * `mipmap-anydpi-v26/ic_launcher_round` 是 `<adaptive-icon>` XML，直接抛
 * `IllegalArgumentException`（真机冒烟日志 2026-12-05）。所以这里让
 * `AdaptiveIconDrawable` 自己画进位图。
 *
 * **完整优先**：按图标自身视口 1:1 绘制、只留很小的圆角，不按启动器的
 * 108/72 安全区放大取中心——那会把图标四角的内容裁掉。分享图里的品牌标识
 * 要的是完整可辨，不是与启动器像素级一致。
 *
 * 失败时返回 null，卡面退化为只有应用名，绝不因此让分享页崩掉。
 */
@Composable
private fun rememberAppIcon(sizePx: Int): ImageBitmap? {
    // 用 LocalResources 而不是 LocalContext：后者拿资源值在配置变更时不失效
    // （lint 的 LocalContextGetResourceValueCall，直接是 error）。
    val resources = LocalResources.current
    return remember(resources, sizePx) {
        runCatching {
            val drawable = resources.getDrawable(R.mipmap.ic_launcher_round, null)
                ?: return@runCatching null
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        }.getOrNull()
    }
}

/**
 * 右下角的时间水印：一枚半透明圆角小签，写着「日记的时间」；多页时左下角
 * 再来一个小页码（[marker]），单页不显示。
 *
 * 画在记录层而不是卡面里，所以即使正文超出记录高度被截断，水印仍然完整
 * 落在图片右下角；正常长度时它压在文末的留白上，不遮正文。
 *
 * ⚠️ 绘制回调里**绝不允许读取 density**（`dp.toPx()`、`TextUnit` 换算、
 * `fontScale` 都算）：`GraphicsLayer.record` 块的 DrawScope 在录制期间其
 * `density` 会在 `CanvasDrawScope` 与 `LayoutNodeDrawScope` 之间无限互调，
 * 真机直接 StackOverflowError（2026-12-05 冒烟日志）。所以 dp→px、文字度量
 * 全部在组合期完成，回调里只调用以像素计价的 native canvas 绘制。
 */
@Composable
private fun rememberDiaryWatermark(
    text: String,
    marker: String? = null,
): (DrawScope.(IntSize) -> Unit)? {
    if (text.isBlank() && marker == null) return null
    val density = LocalDensity.current
    val accents = LocalAccents.current
    val style = MaterialTheme.typography.labelSmall
    // 小签用 iris 的 container 做填充、onContainer 做文字：这一对在每套配色里
    // 都按 7:1 求解过，比「surface + onSurfaceVariant」更稳，也给了水印自己的色相。
    val chipColor = accents.iris.container.copy(alpha = 0.82f)
    val textColor = accents.iris.onContainer.copy(alpha = 0.9f)
    val metrics = remember(text, marker, density, style, chipColor, textColor) {
        // labelSmall 的字号是 sp：px = sp × density × fontScale。
        val textSizePx = style.fontSize.value * density.density * density.fontScale
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = textSizePx
            color = textColor.toArgb()
        }
        val chipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = chipColor.toArgb() }
        val fontMetrics = textPaint.fontMetrics
        val chipHPadding = CHIP_H_PADDING_DP * density.density
        val chipVPadding = CHIP_V_PADDING_DP * density.density
        WatermarkMetrics(
            text = text,
            marker = marker,
            textPaint = textPaint,
            chipPaint = chipPaint,
            // 文字顶贴在小签内边距处，基线再往下走一个上伸距。
            baseline = chipVPadding - fontMetrics.ascent,
            chipWidth = textPaint.measureText(text) + chipHPadding * 2,
            chipHeight = fontMetrics.descent - fontMetrics.ascent + chipVPadding * 2,
            chipHPadding = chipHPadding,
            padX = CHIP_MARGIN_X_DP * density.density,
            padY = CHIP_MARGIN_Y_DP * density.density,
        )
    }
    return { size ->
        val left = size.width - metrics.padX - metrics.chipWidth
        val top = size.height - metrics.padY - metrics.chipHeight
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            if (metrics.text.isNotBlank()) {
                native.drawRoundRect(
                    RectF(left, top, left + metrics.chipWidth, top + metrics.chipHeight),
                    metrics.chipHeight / 2f,
                    metrics.chipHeight / 2f,
                    metrics.chipPaint,
                )
                native.drawText(
                    metrics.text,
                    left + metrics.chipHPadding,
                    top + metrics.baseline,
                    metrics.textPaint,
                )
            }
            metrics.marker?.let { marker ->
                native.drawText(marker, metrics.padX, top + metrics.baseline, metrics.textPaint)
            }
        }
    }
}

/** 水印小签与页码的全部像素参数：组合期算好，绘制期零换算。 */
private class WatermarkMetrics(
    val text: String,
    val marker: String?,
    val textPaint: Paint,
    val chipPaint: Paint,
    val baseline: Float,
    val chipWidth: Float,
    val chipHeight: Float,
    val chipHPadding: Float,
    val padX: Float,
    val padY: Float,
)

/** 小签的边距与内边距（dp），换算成像素的时机见 [rememberDiaryWatermark]。 */
private const val CHIP_MARGIN_X_DP = 20f
private const val CHIP_MARGIN_Y_DP = 16f
private const val CHIP_H_PADDING_DP = 12f
private const val CHIP_V_PADDING_DP = 6f

/**
 * 卡面固定装饰（内边距、品牌行、日期、行间距与水印留白）的总高估算。
 * 分页预算 = 每张高度上限 − 这个值；宁可估大一点也不要把正文顶到截断线上。
 */
internal fun shareChromeHeightPx(density: Density): Float = with(density) {
    CHROME_HEIGHT_DP.dp.toPx()
}

private const val CHROME_HEIGHT_DP = 200f
