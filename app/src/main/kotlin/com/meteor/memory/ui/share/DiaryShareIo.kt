package com.meteor.memory.ui.share

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * 分享图片的落盘：PNG 编码、系统分享的缓存文件、保存到本地的 SAF 目标。
 *
 * 缓存与相册分享（`MediaViewerViewModel.buildShareRequest`）共用
 * `cacheDir/share` 与同一个 `${applicationId}.share` FileProvider：系统分享的
 * 接收方拿到只读 content URI，下一次分享顺手清掉一天前的旧文件。
 * 「保存到本地」走 SAF（`CreateDocument`），与日志导出、备份导出同一条原则：
 * 应用不碰共享存储、不需要任何存储权限，位置由用户自己选。
 */
internal object DiaryShareIo {

    suspend fun pngBytes(bitmap: ImageBitmap): ByteArray = withContext(Dispatchers.IO) {
        val buffer = ByteArrayOutputStream()
        bitmap.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, buffer)
        buffer.toByteArray()
    }

    /** 把 PNG 写进分享缓存并返回可授给接收方的 content URI；失败返回 null。 */
    suspend fun shareUri(context: Context, bytes: ByteArray, fileName: String): Uri? =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.cacheDir, SHARE_DIR)
                if (!dir.isDirectory && !dir.mkdirs()) return@runCatching null
                pruneOldShares(dir)
                val file = File(dir, fileName)
                file.outputStream().use { out -> out.write(bytes) }
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}$SHARE_AUTHORITY_SUFFIX",
                    file,
                )
            }.getOrNull()
        }

    /** 写进用户在 SAF 里选好的目标；返回是否写完。 */
    suspend fun writeDocument(context: Context, uri: Uri, bytes: ByteArray): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)
                    ?.use { out -> out.write(bytes) } != null
            }.getOrDefault(false)
        }

    /** Best-effort cleanup of files from earlier shares. */
    private fun pruneOldShares(dir: File) {
        val cutoff = System.currentTimeMillis() - SHARE_MAX_AGE_MS
        dir.listFiles().orEmpty()
            .filter { it.isFile && it.lastModified() < cutoff }
            .forEach { old -> runCatching { old.delete() } }
    }

    private const val SHARE_DIR = "share"
    private const val SHARE_AUTHORITY_SUFFIX = ".share"
    private const val SHARE_MAX_AGE_MS = 24L * 60 * 60 * 1000
}
