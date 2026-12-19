package com.meteor.memory.update

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hand-off between an update notification tap and the app shell.
 *
 * The notification can arrive while the activity is dead, cold-starting, or
 * already showing another screen. [MainActivity] only records the tap here;
 * [com.meteor.memory.ui.RootViewModel] consumes it once and decides from the
 * updater's live state whether to show the foreground progress dialog or
 * reopen the system installer.
 *
 * The pending value is a monotonically increasing token instead of a Boolean:
 * a second tap arriving while the first is being handled must not be lost.
 */
@Singleton
class UpdateNotificationRequest @Inject constructor() {

    private val _pending = MutableStateFlow(0L)
    val pending: StateFlow<Long> = _pending.asStateFlow()

    fun request() {
        _pending.value += 1L
    }

    /** Returns the consumed token, or null when there is nothing pending. */
    fun consume(): Long? {
        val current = _pending.value
        if (current == 0L) return null
        _pending.value = 0L
        return current
    }
}
