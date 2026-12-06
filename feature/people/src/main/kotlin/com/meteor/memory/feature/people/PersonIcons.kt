package com.meteor.memory.feature.people

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Hand-drawn 24dp icons matching the rest of the app (AI, calendar, search).
 * Keeping them local means `:feature-people` needs no icon dependency and the
 * stroke language stays identical to the other feature screens.
 */
internal enum class PersonIconKind {
    Back,
    Edit,
    More,
    Plus,
    Close,
}

@Composable
internal fun PersonIcon(
    kind: PersonIconKind,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    iconSize: Dp = 22.dp,
) {
    Canvas(modifier.size(iconSize)) {
        drawPersonIcon(kind, tint)
    }
}

private fun DrawScope.drawPersonIcon(kind: PersonIconKind, color: Color) {
    val w = size.width
    val h = size.height

    fun p(x: Float, y: Float) = Offset(x * w / 24f, y * h / 24f)
    fun Path.move(x: Float, y: Float) = moveTo(p(x, y).x, p(x, y).y)
    fun Path.line(x: Float, y: Float) = lineTo(p(x, y).x, p(x, y).y)
    fun Path.cubic(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
        val first = p(x1, y1)
        val second = p(x2, y2)
        val third = p(x3, y3)
        cubicTo(first.x, first.y, second.x, second.y, third.x, third.y)
    }

    val stroke = Stroke(
        width = size.minDimension * (1.8f / 22f),
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
    )

    fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
        drawLine(color, p(x1, y1), p(x2, y2), stroke.width, StrokeCap.Round)
    }

    fun dot(x: Float, y: Float, radius: Float = 1.35f) {
        drawCircle(color = color, radius = radius * w / 24f, center = p(x, y))
    }

    fun path(block: Path.() -> Unit) {
        drawPath(Path().apply(block), color, style = stroke)
    }

    when (kind) {
        PersonIconKind.Back -> path {
            move(15.5f, 5f)
            line(8.5f, 12f)
            line(15.5f, 19f)
        }

        PersonIconKind.Edit -> path {
            move(4f, 20f)
            line(5f, 15f)
            line(15.5f, 4.5f)
            cubic(16.5f, 3.5f, 18f, 3.5f, 19f, 4.5f)
            cubic(20f, 5.5f, 20f, 7f, 19f, 8f)
            line(8.5f, 18.5f)
            close()
        }

        PersonIconKind.More -> {
            dot(6.5f, 12f)
            dot(12f, 12f)
            dot(17.5f, 12f)
        }

        PersonIconKind.Plus -> {
            line(12f, 5.5f, 12f, 18.5f)
            line(5.5f, 12f, 18.5f, 12f)
        }

        PersonIconKind.Close -> {
            line(7f, 7f, 17f, 17f)
            line(17f, 7f, 7f, 17f)
        }
    }
}

/**
 * 头部与空状态的几何装饰：三枚低透明度的圆，颜色取调用方传入的
 * `MaterialTheme.colorScheme` 角色（§15.1.3）。
 *
 * 装饰不承载信息——不是控件、不是标签、不是状态指示——所以这里**不加任何语义
 * 节点**，`Canvas` 本身也不会产生可读节点。透明度压得很低，文字对比度仍由它
 * 所在的表面决定，不由装饰决定。
 */
@Composable
internal fun PersonDecor(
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

/** 装饰永远不画不透明色：三档透明度，足够看出形状，不足以影响文字。 */
private const val DECOR_ALPHA_LEAD = 0.13f
private const val DECOR_ALPHA_PARTNER = 0.1f
private const val DECOR_ALPHA_THIRD = 0.08f

/** 头像底色在一套配色的三个色相之间轮转；取模保证任何 seed 都安全。 */
private const val AVATAR_ROLE_COUNT = 3

/**
 * 头像的 (container, onContainer) 一对颜色，按 [seed] 在三个色相之间轮转。
 *
 * 一套配色里的 `primary` / `secondary` / `tertiary` 是三个**不同色相**（晨雾蓝：
 * 蓝 / 青绿 / 陶土），所以相邻的人不会撞成同一种颜色；container 系列是柔和浅色，
 * 做填充正合适，文字用对应的 onContainer，对比度由配色自己保证。
 *
 * [seed] 传 personId 的 hash 而不是列表下标：插入或删除一个人不会让其余所有头像
 * 同时变色，列表页和详情页也会给同一个人同一种颜色。
 */
@Composable
internal fun personAvatarColors(seed: Int): Pair<Color, Color> {
    val scheme = MaterialTheme.colorScheme
    return when (seed.mod(AVATAR_ROLE_COUNT)) {
        0 -> scheme.primaryContainer to scheme.onPrimaryContainer
        1 -> scheme.secondaryContainer to scheme.onSecondaryContainer
        else -> scheme.tertiaryContainer to scheme.onTertiaryContainer
    }
}

/**
 * 动效规格，与 `:app` 的 `ui/theme/MotionTokens.kt` **同值**。
 *
 * `MotionTokens` 在 `:app`，`:feature-people` 不能反向依赖它（AGENTS §3 / 开发手册
 * §15.2），所以需要同样的规格时只能在这里复制常量；改 `:app` 的 token 时记得同步。
 *
 * 弹簧用于会**移动或缩放**的东西；透明度与颜色用 tween——那两样一旦过冲，看起来
 * 就是渲染错误（MotionTokens 里的原话）。
 */
internal object PersonMotion {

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
    fun <T> state(): TweenSpec<T> = tween(durationMillis = 200, easing = FastOutSlowInEasing)

    /** MotionTokens.item()：列表项出现，250 ms。 */
    fun <T> itemIn(): TweenSpec<T> = tween(durationMillis = 250, easing = FastOutSlowInEasing)

    /** MotionTokens.exit()：列表项消失，150 ms，永远比进场短。 */
    fun <T> itemOut(): TweenSpec<T> = tween(durationMillis = 150, easing = FastOutLinearInEasing)
}
