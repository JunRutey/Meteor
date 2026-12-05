package com.meteor.memory.ui.share

import android.content.ClipData
import android.content.ClipDescription
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meteor.memory.R
import kotlinx.coroutines.launch

/**
 * 「分享日记」对话框：先看到将要生成的那张图，再决定「保存到本地」还是
 * 「分享…」唤起系统分享框。
 *
 * - 保存走 SAF 文件选择器（[ActivityResultContracts.CreateDocument]），位置
 *   由用户挑，不申请任何存储权限；
 * - 分享把 PNG 写进 `cacheDir/share`，经 `${applicationId}.share` FileProvider
 *   交给系统分享框，成功后回调 [onShareLaunched] —— 应用锁的状态机要靠它知道
 *   「人只是去选了分享目标」，不能在这段时间把人锁在门外（见 `RootViewModel`）。
 */
@Composable
internal fun DiaryShareDialog(
    bitmap: ImageBitmap,
    suggestedName: String,
    cacheFileName: String,
    onDismiss: () -> Unit,
    onShareLaunched: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipLabel = stringResource(R.string.diary_share_clip_label)
    val chooserLabel = stringResource(R.string.diary_share_chooser)

    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(ShareStatus.Idle) }

    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ShareImageFile.MIME_PNG),
    ) { uri ->
        // 用户取消选择时 uri 为 null，什么也不做。
        if (uri != null && !busy) {
            busy = true
            status = ShareStatus.Idle
            scope.launch {
                val bytes = DiaryShareIo.pngBytes(bitmap)
                val written = DiaryShareIo.writeDocument(context, uri, bytes)
                busy = false
                status = if (written) ShareStatus.Saved else ShareStatus.Failed
            }
        }
    }

    val sendShare = {
        if (!busy) {
            busy = true
            status = ShareStatus.Idle
            scope.launch {
                val bytes = DiaryShareIo.pngBytes(bitmap)
                val uri = DiaryShareIo.shareUri(context, bytes, cacheFileName)
                busy = false
                if (uri == null) {
                    status = ShareStatus.Failed
                } else {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = ShareImageFile.MIME_PNG
                        putExtra(Intent.EXTRA_STREAM, uri)
                        clipData = ClipData(
                            ClipDescription(clipLabel, arrayOf(ShareImageFile.MIME_PNG)),
                            ClipData.Item(uri),
                        )
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    val launched = runCatching {
                        context.startActivity(Intent.createChooser(send, chooserLabel))
                    }
                    launched.fold(
                        onSuccess = {
                            onShareLaunched()
                            onDismiss()
                        },
                        onFailure = { status = ShareStatus.Failed },
                    )
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(text = stringResource(R.string.diary_share_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // 预览卡：圆角 + 描边，所见即最终生成的那张图。
                val previewShape = MaterialTheme.shapes.medium
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                        .clip(previewShape)
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = previewShape,
                        ),
                ) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(
                                bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1),
                            ),
                        contentScale = ContentScale.FillWidth,
                    )
                }
                Text(
                    text = stringResource(R.string.diary_share_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (busy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                when (status) {
                    ShareStatus.Idle -> Unit
                    ShareStatus.Saved -> Text(
                        text = stringResource(R.string.diary_share_saved),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    ShareStatus.Failed -> Text(
                        text = stringResource(R.string.diary_share_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            // 「分享…」是主行动，用实心胶囊按钮；「保存到本地」保持低调的文字按钮。
            Button(
                onClick = sendShare,
                enabled = !busy,
                shape = RoundedCornerShape(20.dp),
            ) {
                Text(text = stringResource(R.string.diary_share_send))
            }
        },
        dismissButton = {
            TextButton(
                onClick = { createDocument.launch(suggestedName) },
                enabled = !busy,
            ) {
                Text(text = stringResource(R.string.diary_share_save))
            }
        },
    )
}

private enum class ShareStatus { Idle, Saved, Failed }
