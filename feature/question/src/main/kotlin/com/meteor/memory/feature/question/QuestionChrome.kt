package com.meteor.memory.feature.question

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.core.ui.meteorDepth

/**
 * 每日一问（ADR-069）三个页面共用的页头与小组件。
 *
 * 页头只有「返回 / 标题 / 右侧动作」三件事，提问、浏览、回答三页因此长得一样：
 * 打开任何一个页面，第一眼都能看到自己在哪、能往哪走。
 */

/** 页面淡入 / 淡出时长，与 `:app` 的 `MotionTokens` 同值（200ms 进、150ms 出）。 */
private const val ENTER_MS = 200
private const val EXIT_MS = 150

/**
 * 弹簧规格，与 `:app` 的 `ui/theme/MotionTokens.kt` **同值**。
 *
 * `MotionTokens` 在 `:app`，`:feature-question` 不能反向依赖它（开发手册 §15.2），
 * 所以这里复制常量并在注释里说明来源；改 `:app` 的 token 时记得同步。
 *
 * 弹簧只给会**移动或缩放**的东西；透明度与颜色仍然用 tween——那两样一旦过冲，看
 * 起来就是渲染错误。
 */
internal object QuestionMotion {

    /** MotionTokens.bouncy()：小而脆，胶囊 / 图标被点了一下。 */
    fun <T> bouncy(): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)

    /** MotionTokens.glide()：会走位的值（指示条、卡片抬起）。临界阻尼，不晃。 */
    fun <T> glide(): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

    /** MotionTokens.soft()：大面（整宽卡片、页面级容器），比 glide 更慢更软。 */
    fun <T> soft(): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow)

    /** MotionTokens.state()：留在屏上的控件改颜色，200 ms、无过冲。 */
    fun <T> state(): TweenSpec<T> = tween(durationMillis = ENTER_MS, easing = FastOutSlowInEasing)

    /** MotionTokens.item()：列表项出现，250 ms。 */
    fun <T> itemIn(): TweenSpec<T> = tween(durationMillis = 250, easing = FastOutSlowInEasing)

    /** MotionTokens.exit()：列表项消失，150 ms，永远比进场短。 */
    fun <T> itemOut(): TweenSpec<T> = tween(durationMillis = EXIT_MS, easing = FastOutLinearInEasing)
}

@Composable
internal fun QuestionScreenHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** 非空时左侧显示文字按钮（回答编辑页的「取消」），否则显示返回箭头。 */
    backLabel: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (backLabel == null) {
            QuestionBackButton(onClick = onBack)
        } else {
            TextButton(onClick = onBack) {
                Text(
                    text = backLabel,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        Text(
            text = title,
            modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        trailing?.invoke(this)
    }
}

/**
 * 返回箭头：48dp 触达区，图标按 24 单位画，和日历 / 相册页的线条语言一致。
 *
 * 画出来而不是引 Material 图标：`:feature-question` 不依赖 `material-icons`。
 */
@Composable
internal fun QuestionBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.question_back)
    val tint = MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) {
            val unit = size.minDimension / 24f
            val stroke = 1.8f * unit
            drawLine(
                color = tint,
                start = Offset(15f * unit, 5f * unit),
                end = Offset(8f * unit, 12f * unit),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = tint,
                start = Offset(8f * unit, 12f * unit),
                end = Offset(15f * unit, 19f * unit),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

/** 列表页右上角的「＋」：40dp 圆形主色浅底，点击进入提问页。 */
@Composable
internal fun QuestionPlusButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.question_new_action)
    val tint = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .size(40.dp)
            .meteorDepth(
                level = MeteorDepthLevel.Control,
                shape = CircleShape,
                tint = tint,
            )
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(18.dp)) {
            val stroke = 2.dp.toPx()
            val center = Offset(size.width / 2f, size.height / 2f)
            val arm = size.width * 0.3f
            drawLine(
                color = tint,
                start = Offset(center.x - arm, center.y),
                end = Offset(center.x + arm, center.y),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = tint,
                start = Offset(center.x, center.y - arm),
                end = Offset(center.x, center.y + arm),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

/**
 * 空状态与页头用的几何装饰：三枚低透明度的圆，颜色取调用方传入的
 * `MaterialTheme.colorScheme` 角色（开发手册 §15.1.3）。
 *
 * 装饰不承载信息——不是控件、不是标签、不是状态指示——因此**不加任何语义节点**，
 * `Canvas` 自身也不会产生可读节点。填充保持低透明度，文字对比度由它所在的表面
 * 决定，不由装饰决定。
 */
@Composable
internal fun QuestionDecor(
    lead: Color,
    partner: Color,
    third: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val unit = size.minDimension
        drawCircle(
            color = lead.copy(alpha = DECOR_ALPHA_LEAD),
            radius = unit * 0.62f,
            center = Offset(size.width - unit * 0.2f, unit * 0.1f),
        )
        drawCircle(
            color = partner.copy(alpha = DECOR_ALPHA_PARTNER),
            radius = unit * 0.44f,
            center = Offset(size.width * 0.64f, size.height - unit * 0.18f),
        )
        drawCircle(
            color = third.copy(alpha = DECOR_ALPHA_THIRD),
            radius = unit * 0.3f,
            center = Offset(unit * 0.22f, size.height * 0.8f),
        )
    }
}

/** 装饰永远不画不透明色：三档透明度，够看出形状，不足以影响文字。 */
private const val DECOR_ALPHA_LEAD = 0.13f
private const val DECOR_ALPHA_PARTNER = 0.1f
private const val DECOR_ALPHA_THIRD = 0.08f

/**
 * 「⋯」溢出菜单：列表卡片与详情页头共用，只放「删除问题」。
 *
 * 删除不可恢复，所以收进菜单而不是常驻在正文旁边；点开菜单才会看到它，
 * 少了一次误触。
 */
@Composable
internal fun QuestionOverflowMenu(
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    val label = stringResource(R.string.question_more)
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(enabled = enabled) { expanded = true }
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(20.dp)) {
                val radius = 1.7.dp.toPx()
                val x = size.width / 2f
                listOf(0.24f, 0.5f, 0.76f).forEach { fraction ->
                    drawCircle(color = tint, radius = radius, center = Offset(x, size.height * fraction))
                }
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                // `DropdownMenuItem` hard-codes a bounded ripple and does not
                // clip, so its press feedback is a rectangle. Clipping to the
                // same shape the menu uses keeps it inside the panel.
                modifier = Modifier.clip(RoundedCornerShape(14.dp)),
                text = { Text(text = stringResource(R.string.question_delete)) },
                onClick = {
                    expanded = false
                    onRequestDelete()
                },
            )
        }
    }
}

/** 「待回答 / 已回答」状态小胶囊。 */
@Composable
internal fun QuestionStatusPill(answered: Boolean) {
    // 两个状态是两个色相而不是同一个色的深浅：已回答 = secondary（答完了，稳），
    // 待回答 = tertiary（等着你回来，带一点暖意）。container 做填充，onContainer
    // 做文字，对比度由配色自己保证。
    val container = if (answered) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.tertiaryContainer
    }
    val content = if (answered) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onTertiaryContainer
    }
    Surface(shape = RoundedCornerShape(8.dp), color = container) {
        Text(
            text = stringResource(
                if (answered) R.string.question_answered_badge else R.string.question_open_badge,
            ),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = content,
        )
    }
}

/**
 * 让内容**首次出现**时也走进场动效的容器。
 *
 * `AnimatedVisibility(visible = true)` 在首次组合时不会播放进场动效（初始状态与
 * 目标状态相同），所以这里用 `MutableTransitionState(false)` 再把目标翻成 true。
 * 内容之后的重组合不会再播一次。
 */
@Composable
internal fun QuestionAppear(
    animationsEnabled: Boolean,
    content: @Composable () -> Unit,
) {
    val state = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = state,
        enter = if (animationsEnabled) {
            scaleIn(animationSpec = QuestionMotion.soft(), initialScale = 0.94f) +
                fadeIn(animationSpec = QuestionMotion.itemIn())
        } else {
            EnterTransition.None
        },
        exit = if (animationsEnabled) {
            scaleOut(animationSpec = QuestionMotion.soft(), targetScale = 0.96f) +
                fadeOut(animationSpec = QuestionMotion.itemOut())
        } else {
            ExitTransition.None
        },
    ) {
        content()
    }
}

/** 淡入 / 淡出容器；关掉动效时直接出现，不做任何过渡。 */
@Composable
internal fun QuestionFade(
    visible: Boolean,
    animationsEnabled: Boolean,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = if (animationsEnabled) {
            fadeIn(QuestionMotion.state())
        } else {
            EnterTransition.None
        },
        exit = if (animationsEnabled) {
            fadeOut(QuestionMotion.itemOut())
        } else {
            ExitTransition.None
        },
    ) {
        content()
    }
}
