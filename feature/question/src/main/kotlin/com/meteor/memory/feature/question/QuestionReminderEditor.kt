package com.meteor.memory.feature.question

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant

/**
 * 提醒区（ADR-069）：一排 chips + 一个「加一条提醒」。
 *
 * 旧布局把每条提醒排成一整行、下面再放两个全宽按钮，提醒一多就把正文挤到
 * 屏幕之外。这里把提醒压成可横向滚动的胶囊：最多 8 条也只占一行；点「加一条
 * 提醒」展开与生辰页同款的滚轮，选完自动收起。
 */

private val ChipShape = RoundedCornerShape(16.dp)
private const val CHIP_HEIGHT = 32

@Composable
internal fun QuestionReminderEditor(
    reminders: List<ReminderRow>,
    onAdd: (ReminderPick) -> Unit,
    onRemove: (Instant) -> Unit,
    modifier: Modifier = Modifier,
    animationsEnabled: Boolean = true,
) {
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val limitReached = reminders.size >= QuestionSchedule.MAX_REMINDERS

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.question_reminder_section),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                // 小标题跟着它管的内容走：提醒归 tertiary，主色留给问题与保存按钮。
                color = MaterialTheme.colorScheme.tertiary,
            )
            Text(
                text = stringResource(
                    R.string.question_reminder_limit_hint,
                    QuestionSchedule.MAX_REMINDERS,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (reminders.isEmpty()) {
            Text(
                text = stringResource(R.string.question_no_reminder),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
        ) {
            items(
                items = reminders,
                // key 是提醒的时刻本身，不含下标：删掉中间一条不会让后面的 chip 全部重建。
                key = { it.at.toString() },
            ) { row ->
                ReminderChip(
                    row = row,
                    onRemove = { onRemove(row.at) },
                    modifier = if (animationsEnabled) {
                        // 弹簧只管走位，淡入淡出仍是 tween（透明度过冲看起来像渲染错误）。
                        Modifier.animateItem(
                            fadeInSpec = QuestionMotion.itemIn(),
                            placementSpec = QuestionMotion.glide(),
                            fadeOutSpec = QuestionMotion.itemOut(),
                        )
                    } else {
                        Modifier
                    },
                )
            }
            if (!limitReached) {
                item(key = "add-reminder") {
                    AddReminderChip(
                        onClick = { pickerOpen = !pickerOpen },
                        open = pickerOpen,
                        animationsEnabled = animationsEnabled,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = pickerOpen,
            enter = if (animationsEnabled) {
                // 面板是整块面积：展开用 soft 弹簧，透明度仍用 tween。
                expandVertically(expandFrom = Alignment.Top, animationSpec = QuestionMotion.soft()) +
                    fadeIn(animationSpec = QuestionMotion.itemIn())
            } else {
                EnterTransition.None
            },
            exit = if (animationsEnabled) {
                shrinkVertically(shrinkTowards = Alignment.Top, animationSpec = QuestionMotion.soft()) +
                    fadeOut(animationSpec = QuestionMotion.itemOut())
            } else {
                ExitTransition.None
            },
        ) {
            QuestionWheelPicker(
                onCancel = { pickerOpen = false },
                onConfirm = { pick ->
                    pickerOpen = false
                    onAdd(pick)
                },
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun ReminderChip(
    row: ReminderRow,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val removeLabel = stringResource(R.string.question_reminder_remove)
    // 提醒是「之后要发生的事」：待生效的 chip 落在 tertiary 上，和问题（primary）、
    // 回答（secondary）都不是同一个色相。过期的不再是安排，退回中性灰，不占色相。
    val container = if (row.expired) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.tertiaryContainer
    }
    val contentColor = if (row.expired) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onTertiaryContainer
    }
    Surface(modifier = modifier, shape = ChipShape, color = container, contentColor = contentColor) {
        Row(
            modifier = Modifier
                .height(CHIP_HEIGHT.dp)
                .padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = row.label,
                fontSize = 13.sp,
                color = contentColor,
            )
            if (row.expired) {
                Text(
                    text = stringResource(R.string.question_reminder_expired),
                    fontSize = 10.sp,
                    color = contentColor,
                )
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clickable(onClick = onRemove)
                    .semantics { contentDescription = removeLabel },
                contentAlignment = Alignment.Center,
            ) {
                CrossGlyph(tint = contentColor)
            }
        }
    }
}

@Composable
private fun AddReminderChip(
    onClick: () -> Unit,
    open: Boolean,
    animationsEnabled: Boolean,
) {
    // 「加一条」和它展开出来的时间选择器是同一件事，所以同色相（tertiary）。
    // 面板开着时整块 chip 变成填充态：颜色过渡用 tween（state()），过冲会像渲染错误。
    val container by animateColorAsState(
        targetValue = if (open) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = if (animationsEnabled) QuestionMotion.state() else snap(),
        label = "questionAddReminderContainer",
    )
    val border by animateColorAsState(
        targetValue = if (open) {
            MaterialTheme.colorScheme.tertiary
        } else {
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
        },
        animationSpec = if (animationsEnabled) QuestionMotion.state() else snap(),
        label = "questionAddReminderBorder",
    )
    val tint = MaterialTheme.colorScheme.tertiary
    Surface(
        modifier = Modifier
            .height(CHIP_HEIGHT.dp)
            .clickable(onClick = onClick),
        shape = ChipShape,
        color = container,
        border = BorderStroke(1.dp, border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PlusGlyph(tint = tint)
            Text(
                text = stringResource(R.string.question_reminder_add),
                fontSize = 13.sp,
                color = tint,
            )
        }
    }
}

@Composable
private fun CrossGlyph(tint: androidx.compose.ui.graphics.Color) {
    Canvas(Modifier.size(12.dp)) {
        val unit = size.minDimension / 12f
        drawLine(
            color = tint,
            start = Offset(2f * unit, 2f * unit),
            end = Offset(10f * unit, 10f * unit),
            strokeWidth = 1.6f * unit,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(10f * unit, 2f * unit),
            end = Offset(2f * unit, 10f * unit),
            strokeWidth = 1.6f * unit,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun PlusGlyph(tint: androidx.compose.ui.graphics.Color) {
    Canvas(Modifier.size(12.dp)) {
        val stroke = 1.8f * (size.minDimension / 12f)
        val center = size.width / 2f
        drawLine(
            color = tint,
            start = Offset(center - size.width * 0.35f, center),
            end = Offset(center + size.width * 0.35f, center),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(center, center - size.height * 0.35f),
            end = Offset(center, center + size.height * 0.35f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}
