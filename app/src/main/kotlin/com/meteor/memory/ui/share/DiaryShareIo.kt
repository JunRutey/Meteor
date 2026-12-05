package com.meteor.memory.ui.share

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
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
 * 「保存到本地」走 SAF，与日志导出、备份导出同一条原则：应用不碰共享存储、
 * 不需要任何存储权限，位置由用户自己选——单张用文件选择器定文件名，多张则
 * 让用户挑一个文件夹，逐张写入。
 */
internal object DiaryShareIo {

    suspend fun pngBytes(bitmap: ImageBitmap): ByteArray = withContext(Dispatchers.IO) {
        val buffer = ByteArrayOutputStream()
        bitmap.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, buffer)
        buffer.toByteArray()
    }

    /**
     * 把每一页 PNG 写进分享缓存，返回可授给接收方的 content URI 列表；
     * 任何一页写失败都返回 null。
     */
    suspend fun shareUris(
        context: Context,
        pages: List<ByteArray>,
        fileNames: List<String>,
    ): List<Uri>? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, SHARE_DIR)
            if (!dir.isDirectory && !dir.mkdirs()) return@runCatching null
            pruneOldShares(dir)
            val uris = ArrayList<Uri>(pages.size)
            pages.forEachIndexed { index, bytes ->
                val file = File(dir, fileNames[index])
                file.outputStream().use { out -> out.write(bytes) }
                uris += FileProvider.getUriForFile(
                    context,
                    "${context.packageName}$SHARE_AUTHORITY_SUFFIX",
                    file,
                )
            }
            uris
        }.getOrNull()
    }

    /** 写进用户在 SAF 里选定的单个目标（单张保存）；返回是否写完。 */
    suspend fun writeDocument(context: Context, uri: Uri, bytes: ByteArray): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)
                    ?.use { out -> out.write(bytes) } != null
            }.getOrDefault(false)
        }

    /**
     * 把每一页 PNG 写进用户在 SAF 里选定的文件夹（`OpenDocumentTree` 的结果）。
     * 返回成功写入的张数。
     */
    suspend fun savePagesToFolder(
        context: Context,
        treeUri: Uri,
        pages: List<ByteArray>,
        fileNames: List<String>,
    ): Int = withContext(Dispatchers.IO) {
        runCatching {
            var written = 0
            pages.forEachIndexed { index, bytes ->
                val child = DocumentsContract.createDocument(
                    context.contentResolver,
                    treeUri,
                    ShareImageFile.MIME_PNG,
                    fileNames[index],
                ) ?: return@runCatching written
                context.contentResolver.openOutputStream(child)
                    ?.use { out -> out.write(bytes) }
                    ?: return@runCatching written
                written++
            }
            written
        }.getOrDefault(0)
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
