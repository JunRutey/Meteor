package com.meteor.memory.ui.diary

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteor.memory.R
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.core.ui.meteorDepth
import com.meteor.memory.feature.editor.MarkdownPreview
import com.meteor.memory.feature.editor.MediaBlockState
import com.meteor.memory.feature.media.MediaGlyph
import com.meteor.memory.feature.media.MediaGlyphKind
import com.meteor.memory.ui.components.MeteorCard
import com.meteor.memory.ui.components.MeteorEmptyState
import com.meteor.memory.ui.components.MeteorRadii
import com.meteor.memory.ui.components.MeteorSpacing
import com.meteor.memory.ui.share.DiaryShareBody
import com.meteor.memory.ui.share.DiaryShareCaptures
import com.meteor.memory.ui.share.DiaryShareDialog
import com.meteor.memory.ui.share.DiarySharePagesHost
import com.meteor.memory.ui.share.MAX_PAGE_HEIGHT_PX
import com.meteor.memory.ui.share.ShareImageFile
import com.meteor.memory.ui.share.ShareItem
import com.meteor.memory.ui.share.rememberShareItems
import com.meteor.memory.ui.share.shareChromeHeightPx
import com.meteor.memory.ui.theme.Accent
import com.meteor.memory.ui.theme.LocalAccents
import com.meteor.memory.ui.theme.LocalAnimationsEnabled
import com.meteor.memory.ui.theme.LocalMeteorHapticFeedback
import com.meteor.memory.ui.theme.MeteorHapticKind
import com.meteor.memory.ui.theme.MotionTokens
import kotlinx.coroutines.launch

/**
 * 只读预览：正文用与编辑器同一套 Markdown 渲染，右上角「修改日记」跳编辑，
 * 「分享」把整篇日记生成成分享图（左上角应用图标 + 名称、右下角时间水印）。
 * 长日记按每张图的高度预算切成**多张**，完整分享全部内容；支持保存到本地
 * 或唤起系统分享框。
 *
 * ADR-055：`meteor://media/` 引用在这里和编辑模式画的是同一张卡（图片 / 视频
 * 播放器 / 音频播放器），所以「编辑」与「预览」不会对同一份正文给出两种样子。
 */
@Composable
fun DiaryPreviewScreen(
    state: DiaryPreviewState,
    onEdit: () -> Unit,
    onBack: () -> Unit,
    onActivate: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    resolveMedia: (String) -> MediaBlockState = { MediaBlockState.Pending },
    /** 系统分享框已拉起：应用锁状态机靠它放行这段往返（见 `RootViewModel`）。 */
    onSystemScreenOpened: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val accents = LocalAccents.current
    val haptics = LocalMeteorHapticFeedback.current
    val captures = remember { DiaryShareCaptures() }
    var sharePages by remember { mutableStateOf<List<ByteArray>?>(null) }
    var sharePending by remember { mutableStateOf(false) }
    var shareFailed by remember { mutableStateOf(false) }
    val shareLabel = stringResource(R.string.diary_share)
    val editLabel = stringResource(R.string.diary_preview_edit)

    // 分享图按屏幕宽度定宽渲染（左右留 16dp），上限防止平板上出一张过宽的图。
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val shareWidthPx = with(density) {
        (configuration.screenWidthDp.dp - 32.dp).toPx().toInt().coerceIn(360, 1440)
    }

    // 测量与渲染共用同一份条目（见 rememberShareItems）；再按「每张图的正文
    // 预算」装箱成页——行是原子单位，绝不把一行切在两张图之间。
    val items = rememberShareItems(
        body = state.body,
        images = state.images,
        mediaBlocks = state.mediaBlocks,
        contentWidthPx = shareWidthPx - with(density) { 56.dp.toPx() }.toInt(),
    )
    val budgetPx = remember(density) {
        (MAX_PAGE_HEIGHT_PX - shareChromeHeightPx(density)).toInt()
    }
    val truncatedNotice = stringResource(R.string.diary_share_truncated)
    val typography = MaterialTheme.typography
    val noticeItem = remember(truncatedNotice, density, typography) {
        ShareItem.Text(
            text = AnnotatedString(truncatedNotice),
            style = typography.bodyMedium,
            heightPx = with(density) { 30.dp.toPx() }.toInt(),
        )
    }
    val pages = remember(items, budgetPx, noticeItem) {
        val slices = DiaryShareBody.paginate(items.map { it.heightPx }, budgetPx)
        val result = slices.slices.map { items.slice(it) }.toMutableList()
        if (slices.truncated && result.isNotEmpty()) {
            result[result.lastIndex] = result.last() + noticeItem
        }
        result.toList()
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DiaryScreenHeader(
                // 主日期始终是日记所属那天；只有当天写的才在日期后补 HH:mm，
                // 补写的日记只剩日期本身。
                dateLabel = diaryDayLabel(state.date),
                timeLabel = state.sameDayTimeLabel,
                onBack = onBack,
                actions = {
                    if (state.exists) {
                        DiaryShareButton(
                            label = shareLabel,
                            enabled = !sharePending && sharePages == null,
                            loading = sharePending,
                            accent = accents.sky,
                            onClick = {
                                haptics.perform(MeteorHapticKind.Tick)
                                if (!sharePending && sharePages == null) {
                                    sharePending = true
                                    shareFailed = false
                                    scope.launch {
                                        val captured = runCatching {
                                            captures.capturePngs()
                                        }.getOrNull()
                                        sharePending = false
                                        if (!captured.isNullOrEmpty()) {
                                            haptics.perform(MeteorHapticKind.Confirm)
                                            sharePages = captured
                                        } else {
                                            haptics.perform(MeteorHapticKind.Reject)
                                            shareFailed = true
                                        }
                                    }
                                }
                            },
                        )
                        IconButton(
                            onClick = {
                                haptics.perform(MeteorHapticKind.Tick)
                                onEdit()
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .semantics { contentDescription = editLabel },
                        ) {
                            MediaGlyph(
                                kind = MediaGlyphKind.Edit,
                                iconSize = 22.dp,
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                },
            )

            if (shareFailed) {
                Text(
                    text = stringResource(R.string.diary_share_failed),
                    modifier = Modifier.padding(horizontal = 20.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (state.exists) {
                // The reading surface is the app's card, so the preview and the
                // editor share one radius and one hairline instead of each
                // inventing their own.
                MeteorCard(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    accent = accents.sky,
                    contentPadding = MeteorSpacing.xs,
                ) {
                    MarkdownPreview(
                        body = state.body,
                        modifier = Modifier.fillMaxSize(),
                        resolveImage = { token -> state.images[token] },
                        onActivate = onActivate,
                        resolveMedia = resolveMedia,
                    )
                }
            } else {
                MeteorEmptyState(
                    title = stringResource(R.string.diary_row_empty),
                    body = stringResource(R.string.diary_preview_empty_body),
                    modifier = Modifier.padding(horizontal = MeteorSpacing.xl),
                    accent = accents.iris,
                )
            }
        }

        // 离屏的分享图卡面（每页一个记录节点）：只记录不绘制，页面上永远看
        // 不见（见 ShareImageHost）。
        DiarySharePagesHost(
            captures = captures,
            widthPx = shareWidthPx,
            dateLabel = diaryDayLabel(state.date),
            pages = pages,
            watermark = state.watermarkLabel.orEmpty(),
        )
    }

    sharePages?.let { captured ->
        val cacheStamp = remember(captured) { System.currentTimeMillis() }
        DiaryShareDialog(
            pages = captured,
            suggestedNames = captured.indices.map { index ->
                ShareImageFile.suggestedName(state.date, captured.size, index)
            },
            cacheNames = captured.indices.map { index ->
                ShareImageFile.cacheFileName(state.date, cacheStamp, captured.size, index)
            },
            onDismiss = { sharePages = null },
            onShareLaunched = onSystemScreenOpened,
        )
    }
}

/**
 * 日记图片分享的主操作：实心主题色胶囊 + 图标与文字，而不是一个容易被
 * 当成次要工具的灰色小图标。按压有轻微回弹，生成图片时在同位置显示进度。
 */
@Composable
private fun DiaryShareButton(
    label: String,
    enabled: Boolean,
    loading: Boolean,
    accent: Accent,
    onClick: () -> Unit,
) {
    val animationsEnabled = LocalAnimationsEnabled.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = if (animationsEnabled) MotionTokens.bouncy() else snap(),
        label = "diary-share-button-scale",
    )
    val shape = RoundedCornerShape(MeteorRadii.pill)
    val contentColor = MaterialTheme.colorScheme.onPrimary
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .meteorDepth(level = MeteorDepthLevel.Control, shape = shape, tint = accent.base)
            .height(44.dp)
            .clip(shape)
            .background(if (enabled) accent.base else accent.base.copy(alpha = 0.55f))
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(17.dp),
                    color = contentColor,
                    strokeWidth = 2.dp,
                )
            } else {
                MediaGlyph(
                    kind = MediaGlyphKind.Share,
                    iconSize = 18.dp,
                    tint = contentColor,
                )
            }
            Text(
                text = label,
                color = contentColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
