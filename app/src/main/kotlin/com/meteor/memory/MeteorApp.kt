package com.meteor.memory

import android.app.Application
import android.os.Process
import com.meteor.memory.core.log.AppLog
import com.meteor.memory.system.NotificationFeature
import com.meteor.memory.ui.share.DiaryShareIo
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class MeteorApp : Application() {

    @Inject
    lateinit var appLog: AppLog

    @Inject
    lateinit var notificationFeature: NotificationFeature

    override fun onCreate() {
        super.onCreate()
        appLog.info(START_TAG, "process started pid=${Process.myPid()}")
        notificationFeature.initialize()
        installCrashHandler()
        ensureShareAlbum()
    }

    /**
     * 在最早的时机把分享图的相册文件夹（图片/<应用名>）建好，存在则复用。
     *
     * 分区存储（Android 10+）不允许静默预建公共文件夹，那次调用自然是空
     * 操作，真正的兜底是第一次保存时 MediaStore 自动创建——之后一直复用。
     */
    private fun ensureShareAlbum() {
        val albumName = getString(R.string.app_name)
        Thread {
            runCatching { DiaryShareIo.ensureAlbum(albumName) }
                .onFailure { appLog.debug(START_TAG, "share album ensure skipped") }
        }.start()
    }

    /**
     * Records uncaught exceptions before the process dies.
     *
     * Without this a crash leaves nothing behind: the log file only ever holds
     * what the app chose to write, and a dying process writes nothing.
     */
    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                appLog.error(TAG, "uncaught exception on thread ${thread.name}", error)
            }.onFailure { loggingFailure ->
                // Never mask the original crash with a logging failure.
                loggingFailure.printStackTrace()
            }
            previous?.uncaughtException(thread, error)
        }
    }

    private companion object {
        const val TAG = "Crash"
        const val START_TAG = "AppStart"
    }
}
