package com.meteor.memory.ui.theme

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.staticCompositionLocalOf
import com.meteor.memory.feature.settings.HapticStrength
import kotlin.math.roundToInt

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

/** 单次震动的时长与振幅，纯值便于单测分级曲线。 */
internal data class MeteorHapticPulse(
    val durationMs: Long,
    val amplitude: Int,
)

internal object MeteorHapticPattern {

    /**
     * 将语义事件与档位折算成一次震动：档位越高，振幅与时长同时增加；轻柔档
     * 也保留可感知的最小振幅，强烈档不超过系统上限 255。
     */
    fun forEvent(kind: MeteorHapticKind, strength: HapticStrength): MeteorHapticPulse {
        val baseDuration = when (kind) {
            MeteorHapticKind.Tick -> 14L
            MeteorHapticKind.Toggle -> 22L
            MeteorHapticKind.Confirm -> 32L
            MeteorHapticKind.Reject -> 48L
        }
        val baseAmplitude = when (kind) {
            MeteorHapticKind.Tick -> 150f
            MeteorHapticKind.Toggle -> 180f
            MeteorHapticKind.Confirm -> 215f
            MeteorHapticKind.Reject -> 235f
        }
        val (durationFactor, amplitudeFactor) = when (strength) {
            HapticStrength.LIGHT -> 0.75f to 0.45f
            HapticStrength.MEDIUM -> 1.0f to 0.72f
            HapticStrength.STRONG -> 1.25f to 1.0f
        }
        return MeteorHapticPulse(
            durationMs = (baseDuration * durationFactor).roundToInt().coerceAtLeast(5).toLong(),
            amplitude = (baseAmplitude * amplitudeFactor).roundToInt().coerceIn(1, 255),
        )
    }
}

/**
 * 直接驱动 [Vibrator]：不再经过 `View.performHapticFeedback`，因此不跟随系统
 * 触感开关，由应用自己的「触感反馈」开关与强度档位控制；无震动马达或振幅控制
 * 的设备自动降级，绝不让反馈影响主操作。需要 VIBRATE 权限（安装期权限）。
 */
internal class AndroidMeteorHapticFeedback(
    context: Context,
    private val strength: HapticStrength?,
) : MeteorHapticFeedback {

    private val appContext = context.applicationContext

    private val vibrator: Vibrator? = run {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    override fun perform(kind: MeteorHapticKind) {
        val level = strength ?: return
        val device = vibrator ?: return
        if (!device.hasVibrator()) return
        val pulse = MeteorHapticPattern.forEvent(kind, level)
        val amplitude = if (device.hasAmplitudeControl()) {
            pulse.amplitude
        } else {
            VibrationEffect.DEFAULT_AMPLITUDE
        }
        runCatching {
            device.vibrate(VibrationEffect.createOneShot(pulse.durationMs, amplitude))
        }
    }
}
