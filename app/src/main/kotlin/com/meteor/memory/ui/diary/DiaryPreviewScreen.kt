package com.meteor.memory.ui.diary

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteor.memory.R
import com.meteor.memory.feature.editor.MarkdownPreview
import com.meteor.memory.feature.editor.MediaBlockState
import com.meteor.memory.ui.share.DiaryShareBody
import com.meteor.memory.ui.share.DiaryShareDialog
import com.meteor.memory.ui.share.DiaryShareImageHost
import com.meteor.memory.ui.share.ShareImageFile
import com.meteor.memory.ui.share.rememberShareImageCapture
import kotlinx.coroutines.launch

/**
 * 只读预览：正文用与编辑器同一套 Markdown 渲染，右上角「修改日记」跳编辑，
 * 「分享」把整篇日记生成成一张分享图（左上角应用图标 + 名称、右下角时间水印），
 * 支持保存到本地或唤起系统分享框。记录不存在时不显示这两个入口。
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
    val capture = rememberShareImageCapture()
    var shareBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var sharePending by remember { mutableStateOf(false) }
    var shareFailed by remember { mutableStateOf(false) }

    // 分享图按屏幕宽度定宽渲染（左右留 16dp），上限防止平板上出一张过宽的图。
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val shareWidthPx = with(density) {
        (configuration.screenWidthDp.dp - 32.dp).toPx().toInt().coerceIn(360, 1440)
    }
    val truncatedNotice = stringResource(R.string.diary_share_truncated)
    val shareBody = remember(state.body, truncatedNotice) {
        DiaryShareBody.bounded(state.body, truncatedNotice)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DiaryScreenHeader(
                // 主日期是日记所属那天。当天写的带写入时刻（15:16），补写的只剩
                // 那天本身，写入时刻挪到下面的「记录于」。
                dateLabel = if (state.backfilled) {
                    diaryDayLabel(state.date)
                } else {
                    state.writtenAtLabel ?: diaryDayLabel(state.date)
                },
                onBack = onBack,
                supportingContent = {
                    // 「记录于」只在补写时出现：当天写的写入时刻已经在主日期里，
                    // 再来一行就是把同一个时刻显示两遍。
                    if (state.backfilled) {
                        state.writtenAtLabel?.let { stamped ->
                            Text(
                                text = stringResource(R.string.diary_signed_at, stamped),
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    if (state.exists) {
                        TextButton(
                            onClick = {
                                if (!sharePending && shareBitmap == null) {
                                    sharePending = true
                                    shareFailed = false
                                    scope.launch {
                                        val captured = runCatching {
                                            capture.toImageBitmap()
                                        }.getOrNull()
                                        sharePending = false
                                        if (captured != null) {
                                            shareBitmap = captured
                                        } else {
                                            shareFailed = true
                                        }
                                    }
                                }
                            },
                        ) {
                            Text(text = stringResource(R.string.diary_share))
                        }
                        TextButton(onClick = onEdit) {
                            Text(text = stringResource(R.string.diary_preview_edit))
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
                MarkdownPreview(
                    body = state.body,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = MaterialTheme.shapes.medium,
                        ),
                    resolveImage = { token -> state.images[token] },
                    onActivate = onActivate,
                    resolveMedia = resolveMedia,
                )
            } else {
                Text(
                    text = stringResource(R.string.diary_row_empty),
                    modifier = Modifier.padding(horizontal = 20.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // 离屏的分享图卡面：只记录不绘制，页面上永远看不见（见 ShareImageHost）。
        DiaryShareImageHost(
            capture = capture,
            widthPx = shareWidthPx,
            dateLabel = diaryDayLabel(state.date),
            body = shareBody.body,
            images = state.images,
            mediaBlocks = state.mediaBlocks,
            watermark = state.watermarkLabel.orEmpty(),
        )
    }

    shareBitmap?.let { bitmap ->
        DiaryShareDialog(
            bitmap = bitmap,
            suggestedName = ShareImageFile.suggestedName(state.date),
            cacheFileName = ShareImageFile.cacheFileName(
                date = state.date,
                timestampMs = System.currentTimeMillis(),
            ),
            onDismiss = { shareBitmap = null },
            onShareLaunched = onSystemScreenOpened,
        )
    }
}
