package com.meteor.memory.ui.share

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * 分享图片的落盘：PNG 编码、系统分享的缓存文件、保存到系统相册。
 *
 * **保存到本地 = 直存「图片/<应用名>」文件夹**（真机体验需求）：点击保存不再
 * 弹文件选择器，目标文件夹以应用名命名、存在即复用。Android 10+（分区存储）
 * 经 [MediaStore] 写入 `Pictures/<应用名>/`，无需任何存储权限；Android 8/9
 * 直接写公共目录，需要 `WRITE_EXTERNAL_STORAGE`（清单里 maxSdkVersion=28）。
 * 文件夹在应用启动时尽力预建（[ensureAlbum]），分区存储不允许静默预建公共
 * 文件夹的系统上，由首次保存自动创建、之后一直复用。
 *
 * 系统分享仍走 `cacheDir/share` 与 `${applicationId}.share` FileProvider
 * （与相册分享 `MediaViewerViewModel` 同一管线），接收方拿到只读 content
 * URI，下一次分享顺手清掉一天前的旧文件。
 */
internal object DiaryShareIo {

    suspend fun pngBytes(bitmap: ImageBitmap): ByteArray = withContext(Dispatchers.IO) {
        val buffer = ByteArrayOutputStream()
        bitmap.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, buffer)
        buffer.toByteArray()
    }

    /**
     * 尽早把「图片/<albumName>」建好（存在则复用）。公共存储上做不到的系统
     * 里这是一次无害的空操作，真正的兜底在 [savePagesToAlbum] 的首次保存。
     */
    fun ensureAlbum(albumName: String) {
        runCatching { albumDir(albumName).mkdirs() }
    }

    /**
     * 把每一页 PNG 保存进「图片/<albumName>」，返回成功保存的张数。
     * 重名不覆盖：Android 10+ 由 MediaStore 自动改名，更旧系统由
     * [ShareImageFile.uniqueName] 避让。
     */
    suspend fun savePagesToAlbum(
        context: Context,
        pages: List<ByteArray>,
        fileNames: List<String>,
        albumName: String,
    ): Int = withContext(Dispatchers.IO) {
        var written = 0
        pages.forEachIndexed { index, bytes ->
            val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveViaMediaStore(context, bytes, fileNames[index], albumName)
            } else {
                saveViaPublicDir(context, bytes, fileNames[index], albumName)
            }
            if (ok) written++
        }
        written
    }

    /** Android 10+：MediaStore 写入 `Pictures/<albumName>/`，无需权限。 */
    private fun saveViaMediaStore(
        context: Context,
        bytes: ByteArray,
        name: String,
        albumName: String,
    ): Boolean {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, ShareImageFile.MIME_PNG)
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + "/" + albumName,
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return false
        val ok = runCatching {
            resolver.openOutputStream(uri)?.use { out -> out.write(bytes) } != null
        }.getOrDefault(false)
        if (ok) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            runCatching { resolver.update(uri, values, null, null) }
        } else {
            runCatching { resolver.delete(uri, null, null) }
        }
        return ok
    }

    /** Android 8/9：直接写公共目录（需存储权限），并通知媒体库立即可见。 */
    private fun saveViaPublicDir(
        context: Context,
        bytes: ByteArray,
        name: String,
        albumName: String,
    ): Boolean {
        val dir = albumDir(albumName)
        if (!dir.isDirectory && !dir.mkdirs()) return false
        val target = ShareImageFile.uniqueName(name) { candidate -> File(dir, candidate).exists() }
        val file = File(dir, target)
        val ok = runCatching {
            file.outputStream().use { out -> out.write(bytes) }
        }.isSuccess
        if (ok) {
            MediaScannerConnection.scanFile(
                context,
                arrayOf(file.absolutePath),
                arrayOf(ShareImageFile.MIME_PNG),
                null,
            )
        }
        return ok
    }

    @Suppress("DEPRECATION") // 仅在 Android 8/9 与首次预建时使用，分区存储上自然失效
    private fun albumDir(albumName: String): File =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), albumName)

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
