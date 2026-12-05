package com.meteor.memory.ui.share

import android.Manifest
import android.content.ClipData
import android.content.ClipDescription
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.meteor.memory.R
import kotlinx.coroutines.launch

/**
 * 「分享日记」对话框：横向翻页预览将要生成的每一张图（长日记会切成多张，
 * 完整分享全部内容），再决定「保存到本地」还是「分享…」。
 *
 * - **保存到本地直存相册**：图片写进「图片/<应用名>」文件夹（存在即复用），
 *   不再弹文件选择器。Android 10+ 经 MediaStore 保存、零权限；Android 8/9
 *   需要一次「存储」权限授权（拒绝时明确提示，不再静默失败）；
 * - 分享把 PNG 写进 `cacheDir/share`，经 `${applicationId}.share` FileProvider
 *   交给系统分享框（单张 ACTION_SEND，多张 ACTION_SEND_MULTIPLE），成功后
 *   回调 [onShareLaunched] —— 应用锁的状态机要靠它知道「人只是去选了分享
 *   目标」，不能在这段时间把人锁在门外（见 `RootViewModel`）。
 */
@Composable
internal fun DiaryShareDialog(
    pages: List<ByteArray>,
    suggestedNames: List<String>,
    cacheNames: List<String>,
    onDismiss: () -> Unit,
    onShareLaunched: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipLabel = stringResource(R.string.diary_share_clip_label)
    val chooserLabel = stringResource(R.string.diary_share_chooser)
    val albumName = stringResource(R.string.app_name)

    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<ShareStatus>(ShareStatus.Idle) }

    val saveToAlbum = {
        if (!busy) {
            busy = true
            status = ShareStatus.Idle
            scope.launch {
                val written = DiaryShareIo.savePagesToAlbum(
                    context = context,
                    pages = pages,
                    fileNames = suggestedNames,
                    albumName = albumName,
                )
                busy = false
                status = if (written == pages.size && written > 0) {
                    ShareStatus.Saved(written)
                } else {
                    ShareStatus.Failed
                }
            }
        }
    }

    // Android 8/9 写公共相册需要「存储」权限；Android 10+ 直接保存。
    val requestPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) saveToAlbum() else status = ShareStatus.PermissionDenied
    }
    val onSaveClick = {
        val alreadyGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        ) == PackageManager.PERMISSION_GRANTED
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> saveToAlbum()
            alreadyGranted -> saveToAlbum()
            else -> requestPermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    val sendShare = {
        if (!busy) {
            busy = true
            status = ShareStatus.Idle
            scope.launch {
                val uris = DiaryShareIo.shareUris(context, pages, cacheNames)
                busy = false
                if (uris == null) {
                    status = ShareStatus.Failed
                } else {
                    val send = Intent(
                        if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE,
                    ).apply {
                        type = ShareImageFile.MIME_PNG
                        if (uris.size == 1) {
                            putExtra(Intent.EXTRA_STREAM, uris[0])
                        } else {
                            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                        }
                        clipData = ClipData(
                            ClipDescription(clipLabel, arrayOf(ShareImageFile.MIME_PNG)),
                            ClipData.Item(uris[0]),
                        ).apply {
                            uris.drop(1).forEach { addItem(ClipData.Item(it)) }
                        }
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

    val pagerState = rememberPagerState(pageCount = { pages.size })

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(text = stringResource(R.string.diary_share_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // 预览卡：圆角 + 描边，所见即最终生成的那张图；多张时左右滑动翻页。
                val previewShape = MaterialTheme.shapes.medium
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth(),
                ) { pageIndex ->
                    val page = pages[pageIndex]
                    val decoded = remember(page) { decodePreview(page) }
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
                        if (decoded != null) {
                            Image(
                                bitmap = decoded,
                                contentDescription = null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(
                                        decoded.width.toFloat() / decoded.height.coerceAtLeast(1),
                                    ),
                                contentScale = ContentScale.FillWidth,
                            )
                        }
                    }
                }
                if (pages.size > 1) {
                    Text(
                        text = stringResource(
                            R.string.diary_share_page_label,
                            pagerState.currentPage + 1,
                            pages.size,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(R.string.diary_share_hint, albumName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (busy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                when (val current = status) {
                    ShareStatus.Idle -> Unit
                    is ShareStatus.Saved -> Text(
                        text = if (current.count > 1) {
                            stringResource(R.string.diary_share_saved_many, current.count, albumName)
                        } else {
                            stringResource(R.string.diary_share_saved, albumName)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    ShareStatus.PermissionDenied -> Text(
                        text = stringResource(R.string.diary_share_permission_needed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    ShareStatus.Failed -> Text(
                        text = stringResource(R.string.diary_share_save_failed),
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
            TextButton(onClick = onSaveClick, enabled = !busy) {
                Text(text = stringResource(R.string.diary_share_save))
            }
        },
    )
}

/** 预览用降采样解码：整图以字节驻留内存，只有当前页附近才解成位图。 */
private fun decodePreview(bytes: ByteArray): ImageBitmap? = runCatching {
    val options = BitmapFactory.Options().apply { inSampleSize = PREVIEW_SAMPLE_SIZE }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
}.getOrNull()

private const val PREVIEW_SAMPLE_SIZE = 2

private sealed interface ShareStatus {
    data object Idle : ShareStatus
    data class Saved(val count: Int) : ShareStatus
    data object PermissionDenied : ShareStatus
    data object Failed : ShareStatus
}
