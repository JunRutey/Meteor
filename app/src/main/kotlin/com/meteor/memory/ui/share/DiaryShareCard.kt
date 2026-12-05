package com.meteor.memory.ui.share

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.meteor.memory.R
import com.meteor.memory.feature.editor.LineReference
import com.meteor.memory.feature.editor.MarkdownReferences
import com.meteor.memory.feature.editor.MarkdownStyles
import com.meteor.memory.feature.editor.MediaBlockState

/**
 * 日记分享图片的卡面：左上角应用图标 + 应用名，正文按预览页同一套 Markdown
 * 规则渲染，右下角是「日记的时间」水印（见 [rememberDiaryWatermark]，它画在
 * 记录区域右下角，正文被截断时依然在图上）。
 *
 * 卡面本身**不放水印、不含可滚动组件**（[ShareImageHost] 的硬约束）：文末的
 * 留白就是给水印预留的位置，正常长度的日记水印正好落在留白里。
 */
@Composable
internal fun DiaryShareImageHost(
    capture: ShareImageCapture,
    widthPx: Int,
    dateLabel: String,
    body: String,
    images: Map<String, ImageBitmap>,
    mediaBlocks: Map<String, MediaBlockState>,
    watermark: String,
) {
    ShareImageHost(
        capture = capture,
        widthPx = widthPx,
        overlay = rememberDiaryWatermark(watermark),
    ) {
        DiaryShareCard(
            dateLabel = dateLabel,
            body = body,
            images = images,
            mediaBlocks = mediaBlocks,
        )
    }
}

@Composable
private fun DiaryShareCard(
    dateLabel: String,
    body: String,
    images: Map<String, ImageBitmap>,
    mediaBlocks: Map<String, MediaBlockState>,
) {
    val imageLabel = stringResource(R.string.diary_share_image_missing)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 28.dp, vertical = 26.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val appIcon = rememberAppIcon(
                sizePx = with(LocalDensity.current) { APP_ICON_SIZE.roundToPx() },
            )
            if (appIcon != null) {
                Image(
                    bitmap = appIcon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(APP_ICON_SIZE)
                        .clip(CircleShape),
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = dateLabel,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(6.dp))

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            body.lines().forEach { line ->
                ShareBodyLine(
                    line = line,
                    images = images,
                    mediaBlocks = mediaBlocks,
                    imageLabel = imageLabel,
                )
            }
        }

        // 给右下角时间水印预留的空白（与 [rememberDiaryWatermark] 的边距呼应）。
        Spacer(modifier = Modifier.height(46.dp))
    }
}

/**
 * 一行正文的分享图渲染，与 `MarkdownPreview` 的逐行规则保持同一份语义：
 * 整行引用画成图片，`#`/`##`/`###` 是标题，`- ` 是列表，`---` 是分隔线，
 * 其余按行内 Markdown（粗体 / 斜体 / 颜色 / 链接）着色。
 */
@Composable
private fun ShareBodyLine(
    line: String,
    images: Map<String, ImageBitmap>,
    mediaBlocks: Map<String, MediaBlockState>,
    imageLabel: String,
) {
    val reference = MarkdownReferences.of(line)
    if (reference != null) {
        ShareReference(
            reference = reference,
            images = images,
            mediaBlocks = mediaBlocks,
            imageLabel = imageLabel,
        )
        return
    }

    val trimmed = line.trim()
    val typography = MaterialTheme.typography
    val (style, content) = when {
        trimmed.startsWith("### ") -> typography.titleSmall to trimmed.removePrefix("### ")
        trimmed.startsWith("## ") -> typography.titleMedium to trimmed.removePrefix("## ")
        trimmed.startsWith("# ") -> typography.titleLarge to trimmed.removePrefix("# ")
        trimmed.startsWith("- ") -> typography.bodyMedium to "• ${trimmed.removePrefix("- ")}"
        else -> typography.bodyMedium to trimmed
    }

    when {
        trimmed.isBlank() -> Spacer(modifier = Modifier.height(2.dp))
        trimmed == "---" -> HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        else -> Text(
            text = MarkdownStyles.annotate(content, imageLabel),
            style = style,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 整行引用：图片（旧 `meteor://image/` 或新媒体的图片）内联画出，其余媒体只留描述。 */
@Composable
private fun ShareReference(
    reference: LineReference,
    images: Map<String, ImageBitmap>,
    mediaBlocks: Map<String, MediaBlockState>,
    imageLabel: String,
) {
    val bitmap: ImageBitmap? = when (reference) {
        is LineReference.Image -> images[reference.token]
        is LineReference.Media -> {
            val state = mediaBlocks[reference.id]
            (state as? MediaBlockState.Image)?.bitmap
        }
    }
    val knownImage = when (reference) {
        is LineReference.Image -> true
        is LineReference.Media -> mediaBlocks[reference.id] is MediaBlockState.Image
    }
    val caption = reference.caption

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when {
            bitmap != null -> Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.FillWidth,
            )

            knownImage -> Text(
                text = imageLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (caption.isNotBlank()) {
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

/** 分享图左上角应用图标的边长。 */
private val APP_ICON_SIZE = 30.dp

/**
 * 把启动图标栅格化成位图，供分享卡使用。
 *
 * `painterResource` 只支持 VectorDrawable 与 PNG/JPG/WEBP 等位图资源，而
 * `mipmap-anydpi-v26/ic_launcher_round` 是 `<adaptive-icon>` XML，直接抛
 * `IllegalArgumentException`（真机冒烟日志 2026-12-05）。所以这里让
 * `AdaptiveIconDrawable` 自己画进位图：自适应图标视口是 108dp、安全圆是
 * 72dp，按 108/72 放大取中心再裁圆，效果与启动器的圆形图标一致。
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
            val outer = (sizePx * ADAPTIVE_VIEWPORT / ADAPTIVE_SAFE_DIAMETER).toInt()
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val offset = (outer - sizePx) / 2
            drawable.setBounds(-offset, -offset, outer - offset, outer - offset)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        }.getOrNull()
    }
}

/** 自适应图标视口与安全圆直径（dp），提取图标时按两者之比放大取中心。 */
private const val ADAPTIVE_VIEWPORT = 108f
private const val ADAPTIVE_SAFE_DIAMETER = 72f

/**
 * 右下角的时间水印：一枚半透明圆角小签，写着「日记的时间」。
 *
 * 画在记录层而不是卡面里，所以即使正文超出记录高度被截断，水印仍然完整
 * 落在图片右下角；正常长度时它压在文末的留白上，不遮正文。
 */
@Composable
private fun rememberDiaryWatermark(text: String): (DrawScope.(IntSize) -> Unit)? {
    if (text.isBlank()) return null
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall
    val chipColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f)
    val layout = remember(text, style) {
        measurer.measure(text = AnnotatedString(text), style = style)
    }
    return remember(layout, chipColor, textColor) {
        val overlay: DrawScope.(IntSize) -> Unit = { size ->
            val padX = 20.dp.toPx()
            val padY = 16.dp.toPx()
            val chipHPadding = 12.dp.toPx()
            val chipVPadding = 6.dp.toPx()
            val textWidth = layout.size.width.toFloat()
            val textHeight = layout.size.height.toFloat()
            val chipWidth = textWidth + chipHPadding * 2
            val chipHeight = textHeight + chipVPadding * 2
            val left = size.width - padX - chipWidth
            val top = size.height - padY - chipHeight
            drawRoundRect(
                color = chipColor,
                topLeft = Offset(left, top),
                size = Size(chipWidth, chipHeight),
                cornerRadius = CornerRadius(chipHeight / 2f),
            )
            drawText(
                textLayoutResult = layout,
                color = textColor,
                topLeft = Offset(left + chipHPadding, top + chipVPadding),
            )
        }
        overlay
    }
}
