package com.meteor.memory.ui.diary

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteor.memory.R
import com.meteor.memory.ui.theme.LocalAccents
import com.meteor.memory.ui.theme.LocalAnimationsEnabled
import com.meteor.memory.ui.theme.MotionTokens
import java.time.LocalDate
import java.time.format.TextStyle

/**
 * 日记页通用页头：左侧返回箭头、20sp 标题（带时间时可按需略缩）、右侧动作。
 *
 * 标题下可挂一行 13sp 辅助信息（如媒体导入状态），与设计稿一致：
 * 页头不画卡片，直接落在页面底色上。返回箭头用调色板的 sky 着色，按下时
 * 轻微缩放再弹回；关掉动画时直接到位。
 */
@Composable
internal fun DiaryScreenHeader(
    dateLabel: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    // 仅当天写的日记才有的 `HH:mm`，紧跟在日期后面；补写时为空，只剩日期。
    timeLabel: String? = null,
    supportingContent: @Composable ColumnScope.() -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    val backLabel = stringResource(R.string.diary_back)
    val accents = LocalAccents.current
    val animationsEnabled = LocalAnimationsEnabled.current
    // The arrow is the only affordance on the left; a small spring on press is
    // what makes it feel like a button rather than a drawn glyph.
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val arrowScale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = if (animationsEnabled) MotionTokens.bouncy() else snap(),
        label = "diary-back-scale",
    )
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onBack,
                    )
                    .semantics { contentDescription = backLabel },
                contentAlignment = Alignment.Center,
            ) {
                BackChevron(
                    tint = accents.sky.base,
                    modifier = Modifier.graphicsLayer {
                        scaleX = arrowScale
                        scaleY = arrowScale
                    },
                )
            }
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dateLabel,
                    // 尾部还有时间时把日期余下的宽度让出来；空间不够先缩小日期字号，
                    // 保证「日期 + HH:mm」在 360dp 宽、两个动作的页头里也完整显示。
                    modifier = Modifier.weight(1f, fill = false),
                    autoSize = if (timeLabel.isNullOrBlank()) {
                        null
                    } else {
                        TextAutoSize.StepBased(
                            minFontSize = 15.sp,
                            maxFontSize = 20.sp,
                            stepSize = 0.5.sp,
                        )
                    },
                    // The edit header can carry two actions (删除 + 预览); let the
                    // date ellipsize instead of wrapping inside the 56dp row.
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!timeLabel.isNullOrBlank()) {
                    Text(
                        text = timeLabel,
                        modifier = Modifier.padding(start = 4.dp),
                        maxLines = 1,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                content = actions,
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = supportingContent,
        )
    }
}

/**
 * 日记所属那天的标题：「11 月 3 日 · 周一」。
 *
 * 分享图等只需要日期的场景用它；编辑页与预览页的页头通过 [DiaryScreenHeader]
 * 的 `timeLabel` 在日期后补 `HH:mm`（仅当天写的日记），补写的不带时分。
 */
@Composable
internal fun diaryDayLabel(date: LocalDate): String {
    val locale = LocalLocale.current.platformLocale
    return stringResource(
        R.string.diary_day_label,
        date.monthValue,
        date.dayOfMonth,
        date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
    )
}

@Composable
private fun BackChevron(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        val unit = size.width / 24f
        val path = Path().apply {
            moveTo(15f * unit, 6f * unit)
            lineTo(9f * unit, 12f * unit)
            lineTo(15f * unit, 18f * unit)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
