package com.meteor.memory.system

import android.net.Uri

/**
 * Stable hand-off between notifications and their entry points.
 *
 * PendingIntent identity is `Intent.filterEquals`: action, data and component
 * matter, extras do not. The question id therefore travels in the data URI,
 * which also survives OEM intent rewriting better than extras. MainActivity
 * reads the extra first and falls back to the URI.
 */
object NotificationContract {
    const val ACTION_OPEN_QUESTION = "com.meteor.memory.action.OPEN_QUESTION"
    const val EXTRA_QUESTION_ID = "question_id"
    const val ACTION_OPEN_UPDATE = "com.meteor.memory.action.OPEN_UPDATE"

    private const val SCHEME = "meteor"
    private const val OPEN_QUESTION_HOST = "notification-question"

    fun openQuestionUri(questionId: String): Uri =
        Uri.Builder()
            .scheme(SCHEME)
            .authority(OPEN_QUESTION_HOST)
            .appendPath(questionId)
            .build()

    fun questionIdFrom(uri: Uri?): String? {
        if (uri?.scheme != SCHEME || uri.authority != OPEN_QUESTION_HOST) return null
        return uri.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }
    }
}
