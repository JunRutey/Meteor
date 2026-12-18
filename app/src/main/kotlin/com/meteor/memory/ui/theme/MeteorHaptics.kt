package com.meteor.memory.ui.theme

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.staticCompositionLocalOf

/** 界面需要表达的几个触觉语义；具体用哪一档由实现层决定。 */
enum class MeteorHapticKind {
    /** 轻触：图标、胶囊、标签页。 */
    Tick,
    /** 切换：开关、选中态改变。 */
    Toggle,
    /** 确认：保存、分享完成等成功动作。 */
    Confirm,
    /** 拒绝 / 失败。 */
    Reject,
}

fun interface MeteorHapticFeedback {
    fun perform(kind: MeteorHapticKind)
}

private object NoOpMeteorHapticFeedback : MeteorHapticFeedback {
    override fun perform(kind: MeteorHapticKind) = Unit
}

val LocalMeteorHapticFeedback = staticCompositionLocalOf<MeteorHapticFeedback> {
    NoOpMeteorHapticFeedback
}

/**
 * 走系统 [View.performHapticFeedback]：不需要 VIBRATE 权限，也自然尊重用户
 * 在系统里关闭触感的设置；应用内开关只负责再关一层。低版本没有 CONFIRM /
 * REJECT 常量时回落到更早的通用档位。
 */
internal class AndroidMeteorHapticFeedback(
    private val view: View,
    private val enabled: Boolean,
) : MeteorHapticFeedback {
    override fun perform(kind: MeteorHapticKind) {
        if (!enabled) return
        val constant = when (kind) {
            MeteorHapticKind.Tick -> HapticFeedbackConstants.CLOCK_TICK
            MeteorHapticKind.Toggle -> HapticFeedbackConstants.CONTEXT_CLICK
            MeteorHapticKind.Confirm -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.CONTEXT_CLICK
            }

            MeteorHapticKind.Reject -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
        }
        view.performHapticFeedback(constant)
    }
}
