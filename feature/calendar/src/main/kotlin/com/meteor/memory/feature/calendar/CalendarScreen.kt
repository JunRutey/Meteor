package com.meteor.memory.feature.calendar

import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.meteor.memory.core.storage.Mood
import com.meteor.memory.core.ui.LocalShadowsEnabled
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.core.ui.meteorDepth
import com.meteor.memory.core.ui.meteorRimLight
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * 弹簧与 tween 规格，与 `:app` 的 `ui/theme/MotionTokens.kt` **同值**（开发手册 §15.2）。
 *
 * `MotionTokens` 在 `:app`，`:feature-calendar` 不能反向依赖它（§3.1），所以这里复制
 * 常量并在注释里说明来源；改 `:app` 的 token 时记得同步这里。
 *
 * 纪律同 §15.2：颜色与透明度用 tween（一旦过冲，看起来就是渲染错误）；会位移或会缩放的
 * 值用弹簧。弹簧只有这三档，不要在调用点自建。
 */
private object CalendarMotion {

    /**
     * MotionTokens.MoodCarouselMillis：多心情叠层每张停留的时长。
     * 与 `:app` 同值，feature 不能反向依赖 MotionTokens（§15.2）。
     */
    const val MOOD_CAROUSEL_MILLIS = 2_800L

    /** MotionTokens.state()：留在屏上的控件改颜色，200 ms、无过冲。 */
    fun <T> state(): TweenSpec<T> = tween(durationMillis = 200, easing = FastOutSlowInEasing)

    /** MotionTokens.slide()：心情叠层上下流转，300 ms、强调减速。 */
    fun <T> slide(): TweenSpec<T> =
        tween(durationMillis = 300, easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f))

    /** MotionTokens.exit()：退场比进场短，150 ms、加速离开。 */
    fun <T> exit(): TweenSpec<T> = tween(durationMillis = 150, easing = FastOutLinearInEasing)

    /** MotionTokens.bouncy()：小而脆，胶囊 / 图标被点了一下。 */
    fun <T> bouncy(): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)

    /** MotionTokens.glide()：会走位的值（选中指示块）。临界阻尼，不晃。 */
    fun <T> glide(): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
}

/** Dim unselected moods once the day already holds [Mood.MAX_PER_DAY]. */
private const val MOOD_DISABLED_ALPHA = 0.35f

/**
 * A soft, round, accent-tinted halo behind a selected mood button.
 *
 * The app's selected state used to lean on the platform elevation shadow, whose
 * corners show as hard edges on a circle and whose colour is black, so it
 * darkened the page instead of carrying the mood hue. This draws a radial falloff
 * in `secondary` instead.
 *
 * A radial gradient rather than a blurred outline: `MaskFilter` / `BlurStyle` come
 * from `compose.ui.graphics`, which this module does not declare, and adding the
 * dependency would be an architecture change rather than a UI one. A gradient
 * gives the same rounded, hue-tinted falloff with no dependency.
 *
 * Placement matters: it goes before `background`, and the button must not sit in
 * a parent that clips, because the halo is drawn outside the button's bounds on
 * purpose.
 */
@Composable
private fun Modifier.moodGlow(selected: Boolean, animationsEnabled: Boolean): Modifier {
    val hue = MaterialTheme.colorScheme.secondary
    // A tween, not a spring: opacity cannot overshoot without reading as a
    // rendering glitch.
    val glow by animateFloatAsState(
        targetValue = if (selected) 0.5f else 0f,
        animationSpec = if (animationsEnabled) CalendarMotion.state() else snap(),
        label = "moodGlow",
    )
    // The halo is part of the depth system: with shadows off the app has to
    // fall back to the plain flat selected state, not keep half of the lift.
    if (glow <= 0.001f || !LocalShadowsEnabled.current) return this
    return this.drawBehind {
        // The halo reaches past the button's own circle, so the gradient's outer
        // radius is larger than the button; the button's background then paints
        // over the centre and only the spill stays visible.
        val reach = size.minDimension * 0.5f + 12.dp.toPx()
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    hue.copy(alpha = glow * 0.55f),
                    hue.copy(alpha = glow * 0.22f),
                    hue.copy(alpha = 0f),
                ),
                center = Offset(size.width / 2f, size.height / 2f),
                radius = reach,
            ),
            radius = reach,
            center = Offset(size.width / 2f, size.height / 2f),
        )
    }
}

/** 可轮换的色相数：primary（蓝）/ secondary（青绿）/ tertiary（陶土）。 */
private const val HUE_COUNT = CalendarRules.HUE_COUNT

/** 日格高度（设计稿 `docs/design/home.html`）。选中指示块与格子共用这一个值。 */
private val DAY_CELL_HEIGHT = 52.dp

/** 多心情横向叠层：20dp 主表情，左右邻项各向外错开 5dp，共 30dp。 */
private val MOOD_STACK_WIDTH = 30.dp
private val MOOD_STACK_HEIGHT = 22.dp
private val MOOD_FACE_SIZE = 20.dp
private val MOOD_PEEK_OFFSET = 5.dp

/** 邻项在中央圆形范围内被遮住，切边藏在表情轮廓里，不会出现直角截断。 */
private val MOOD_PEEK_MASK_RADIUS = 8.5.dp
private const val MOOD_PEEK_ALPHA = 0.68f

/**
 * 选中日指示块的阴影强度：比普通 `Card` 更实，但仍远低于「脏」。
 *
 * 指示块只有一层低透明度的 container 填充，没有描边也没有内容，它的存在感
 * 全部来自「浮起来」这件事，所以它的投影要比一张内容卡片更明确。
 */
private const val SELECTION_STRENGTH = 1.6f

/** 周六 / 周日。规则在 [CalendarRules]，那里可以单测。 */
private fun LocalDate.isWeekend(): Boolean = CalendarRules.isWeekend(this)

/** 日期 → 色相下标；种子是日期本身，同一天永远同色。见 [CalendarRules.hueIndex]。 */
private fun LocalDate.hueIndex(): Int = CalendarRules.hueIndex(this)

/** 色相下标 → container 填充色（柔和浅色），用于选中指示块。 */
@Composable
private fun hueContainer(index: Int): Color = when (index) {
    0 -> MaterialTheme.colorScheme.primaryContainer
    1 -> MaterialTheme.colorScheme.secondaryContainer
    else -> MaterialTheme.colorScheme.tertiaryContainer
}

/** 色相下标 → base 色，用于描边与纯文字。 */
@Composable
private fun hueBase(index: Int): Color = when (index) {
    0 -> MaterialTheme.colorScheme.primary
    1 -> MaterialTheme.colorScheme.secondary
    else -> MaterialTheme.colorScheme.tertiary
}

/** 色相下标 → onContainer 墨色，画在对应 container 上才保证对比度。 */
@Composable
private fun hueOnContainer(index: Int): Color = when (index) {
    0 -> MaterialTheme.colorScheme.onPrimaryContainer
    1 -> MaterialTheme.colorScheme.onSecondaryContainer
    else -> MaterialTheme.colorScheme.onTertiaryContainer
}

/** Emoji shown on a day cell and in the picker. Presentation only. */
fun Mood.emoji(): String = CalendarRules.emoji(this)

/**
 * 首页「心情日历」：月份网格 + 本月统计 + 选中日卡片 + 快捷入口。
 *
 * 日历仍然手写（ADR-017）：格子只有几十个，手写比引入日历库更可控。
 * 一天最多选 [Mood.MAX_PER_DAY] 个心情：点一次选中，再点一次取消（ADR-035）。
 * 视觉以设计稿 `docs/design/home.html` 为准：52dp 圆角日格、淡蓝统计条、
 * 20dp 圆角卡片、44dp 胶囊按钮与两宫格快捷入口。
 */
@Composable
fun CalendarScreen(
    appName: String,
    month: YearMonth,
    today: LocalDate,
    moods: Map<LocalDate, List<Mood>>,
    selectedDate: LocalDate?,
    diaryDates: Set<LocalDate>,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onToggleMood: (LocalDate, Mood) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDiary: (LocalDate) -> Unit,
    onEditDiary: (LocalDate) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenAi: (() -> Unit)?,
    /**
     * 每日一问（ADR-068 / ADR-070）：日卡片左下角。宿主按这一天是否已有问题决定
     * 打开详情还是带日期的新建页；本屏只把选中的日期交出去。
     */
    onOpenQuestions: (LocalDate) -> Unit,
    /**
     * The album hub: photos, video, audio and the imported-record list all live
     * in one place, so the old separate gallery and notes entries are merged
     * into this single callback (ADR-060).
     */
    onOpenAlbum: () -> Unit,
    onOpenPeople: () -> Unit,
    onToday: () -> Unit = { onSelectDate(today) },
    showHeader: Boolean = true,
    /**
     * 全局动效开关（开发手册 §15.3）：宿主把 `AppSettings.animationsEnabled` 透传进来。
     * 关掉时所有状态切换直接落到终值（`snap`），不播放过渡。带默认值，不改调用方。
     */
    animationsEnabled: Boolean = true,
    /**
     * Space the host keeps free at the bottom of the page for something floating
     * over it (the home tab bar). The scroll column ends with this much extra
     * room so the last row can scroll clear of it, and the floating AI entry is
     * lifted by the same amount so it sits above it instead of on top of it.
     */
    contentBottomInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            if (showHeader) {
                CalendarHeader(
                    appName = appName,
                    onOpenSearch = onOpenSearch,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier.padding(start = 20.dp, end = 8.dp),
                )
            }

            MonthBar(
                month = month,
                onPreviousMonth = onPreviousMonth,
                onNextMonth = onNextMonth,
                onToday = onToday,
            )

            WeekdayHeader()

            MonthGrid(
                month = month,
                today = today,
                moods = moods,
                selectedDate = selectedDate,
                diaryDates = diaryDates,
                animationsEnabled = animationsEnabled,
                onSelectDate = onSelectDate,
            )

            MonthSummary(
                month = month,
                today = today,
                moods = moods,
                diaryDates = diaryDates,
            )

            selectedDate?.let { date ->
                DayCard(
                    date = date,
                    today = today,
                    moods = moods[date].orEmpty(),
                    hasDiary = date in diaryDates,
                    animationsEnabled = animationsEnabled,
                    onToggleMood = { mood -> onToggleMood(date, mood) },
                    onRightClick = {
                        if (date in diaryDates) onOpenDiary(date) else onEditDiary(date)
                    },
                    onLeftClick = { onOpenQuestions(date) },
                )
            }

            QuickActions(
                onOpenAlbum = onOpenAlbum,
                onOpenPeople = onOpenPeople,
            )

            // Leave room for the floating AI entry so it never covers the
            // quick-action row when the page is scrolled to the bottom, and for
            // whatever the host floats over the page.
            Spacer(
                Modifier.height(
                    (if (onOpenAi != null) 84.dp else 24.dp) + contentBottomInset,
                ),
            )
        }

        onOpenAi?.let { open ->
            val aiLabel = stringResource(R.string.calendar_open_ai)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 8.dp + contentBottomInset)
                    .size(48.dp)
                    // The one thing on the page that floats above the scroll
                    // column, so it takes the top rung — and, having no hairline
                    // of its own, a lit edge.
                    .meteorDepth(
                        level = MeteorDepthLevel.Floating,
                        shape = CircleShape,
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                    .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
                    .meteorRimLight(
                        shape = CircleShape,
                        level = MeteorDepthLevel.Floating,
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                    .clickable(onClick = open)
                    .semantics {
                        contentDescription = aiLabel
                        role = Role.Button
                    },
                contentAlignment = Alignment.Center,
            ) {
                AiSparkIcon(label = aiLabel)
            }
        }
    }
}

@Composable
fun CalendarHeader(
    appName: String,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * 侧边栏（ADR-071）：非空时标题「Meteor」可点，并出现一个向下的小箭头；
     * 为空时保持原来的纯标题（嵌入式日历不展示页头）。
     */
    onOpenDrawer: (() -> Unit)? = null,
) {
    val menuLabel = stringResource(R.string.calendar_open_menu)
    Row(
        modifier = modifier.fillMaxWidth().height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .height(48.dp)
                .then(
                    if (onOpenDrawer != null) {
                        Modifier
                            .clickable(onClick = onOpenDrawer)
                            .semantics { contentDescription = menuLabel }
                    } else {
                        Modifier
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = appName,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (onOpenDrawer != null) {
                MenuChevron()
            }
        }
        Row {
            val searchLabel = stringResource(R.string.calendar_open_search)
            IconAction(
                label = searchLabel,
                onClick = onOpenSearch,
            ) { MagnifierIcon(label = searchLabel) }

            val settingsLabel = stringResource(R.string.calendar_open_settings)
            IconAction(
                label = settingsLabel,
                onClick = onOpenSettings,
            ) { SlidersIcon(label = settingsLabel) }
        }
    }
}

/** 标题右侧的向下小箭头：暗示「Meteor」是一个可展开的菜单入口。 */
@Composable
private fun MenuChevron() {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.padding(start = 4.dp).size(16.dp)) {
        val unit = size.minDimension / 16f
        val stroke = 1.6f * unit
        drawLine(
            color = tint,
            start = Offset(4f * unit, 6.5f * unit),
            end = Offset(8f * unit, 10.5f * unit),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(8f * unit, 10.5f * unit),
            end = Offset(12f * unit, 6.5f * unit),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun IconAction(
    label: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun MonthBar(
    month: YearMonth,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onToday: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(
                R.string.calendar_month_label,
                month.year,
                month.monthValue,
            ),
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .padding(end = 4.dp)
                    .meteorDepth(
                        level = MeteorDepthLevel.Control,
                        shape = RoundedCornerShape(18.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    .background(
                        MaterialTheme.colorScheme.primaryContainer,
                        RoundedCornerShape(18.dp),
                    )
                    .clickable(onClick = onToday)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.calendar_today),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    // 文字画在 container 上，必须用 onContainer 墨色（对比度由配色求解器保证）。
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            val previousLabel = stringResource(R.string.calendar_previous_month)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clickable(onClick = onPreviousMonth)
                    .semantics { contentDescription = previousLabel },
                contentAlignment = Alignment.Center,
            ) {
                ChevronIcon(previous = true)
            }

            val nextLabel = stringResource(R.string.calendar_next_month)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clickable(onClick = onNextMonth)
                    .semantics { contentDescription = nextLabel },
                contentAlignment = Alignment.Center,
            ) {
                ChevronIcon(previous = false)
            }
        }
    }
}

@Composable
private fun WeekdayHeader() {
    val locale = Locale.getDefault()
    val weekendTint = MaterialTheme.colorScheme.tertiary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .padding(horizontal = 12.dp),
    ) {
        DayOfWeek.entries.forEach { day ->
            // 周末列与日格用同一色相（tertiary），表头只是把「休息日」这件事提前说一遍。
            val isWeekend = day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY
            Text(
                text = day.getDisplayName(TextStyle.NARROW, locale),
                modifier = Modifier.weight(1f),
                fontSize = 12.sp,
                color = if (isWeekend) weekendTint else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    today: LocalDate,
    moods: Map<LocalDate, List<Mood>>,
    selectedDate: LocalDate?,
    diaryDates: Set<LocalDate>,
    animationsEnabled: Boolean,
    onSelectDate: (LocalDate) -> Unit,
) {
    val lifecycleStarted = rememberLifecycleStarted()
    val carouselRunning = animationsEnabled && lifecycleStarted
    val leading = month.atDay(1).dayOfWeek.value - 1
    val cells: List<LocalDate?> = remember(month) {
        List(leading) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    }
    val selectedIndex = selectedDate
        ?.takeIf { YearMonth.from(it) == month }
        ?.let { leading + it.dayOfMonth - 1 }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        // 格子宽度由 7 等分决定；选中指示块要跟着它走，所以先在约束里算出来。
        val cellWidth = maxWidth / 7

        // 装饰层（§15.1.3）：不是控件、不承载信息、不加语义节点，颜色只取
        // container / base 加低透明度，且永不画不透明色。静态，不做无限动画。
        CalendarDecor()

        // 选中指示块：一整块跟着选中日滑过去，而不是让两个格子各自闪一下。
        // 位移用弹簧（glide，临界阻尼不晃），显隐用 tween（透明度过冲会像渲染错误）。
        val index = selectedIndex ?: 0
        val indicatorAlpha by animateFloatAsState(
            targetValue = if (selectedIndex != null) 1f else 0f,
            animationSpec = if (animationsEnabled) CalendarMotion.state() else snap(),
            label = "selectionAlpha",
        )
        val indicatorX by animateDpAsState(
            targetValue = cellWidth * (index % 7),
            animationSpec = if (animationsEnabled) CalendarMotion.glide() else snap(),
            label = "selectionX",
        )
        val indicatorY by animateDpAsState(
            targetValue = DAY_CELL_HEIGHT * (index / 7),
            animationSpec = if (animationsEnabled) CalendarMotion.glide() else snap(),
            label = "selectionY",
        )
        // 指示块的颜色跟着「所选日期」在三个色相里轮换（种子 = 日期，同一天稳定）。
        // 填充色走 tween：换日时位移是弹簧，颜色是淡入淡出，两者不抢。
        val selectedHue = remember(selectedDate) { selectedDate?.hueIndex() ?: 0 }
        val indicatorFill by animateColorAsState(
            targetValue = hueContainer(selectedHue),
            animationSpec = if (animationsEnabled) CalendarMotion.state() else snap(),
            label = "selectionFill",
        )

        if (indicatorAlpha > 0f) {
            Box(
                modifier = Modifier
                    .offset(x = indicatorX, y = indicatorY)
                    .size(width = cellWidth, height = DAY_CELL_HEIGHT)
                    .alpha(indicatorAlpha)
                    // The selected day is the one thing on this page that is
                    // lifted: the block carries its own hue into the shadow, so
                    // the selection reads as a tile resting on the grid rather
                    // than as a differently coloured cell. It is the page's
                    // primary state, so its shadow is pushed past the plain
                    // `Card` rung — a selection that only *looks* like a fill
                    // is exactly what made this read as "no shadow" before.
                    .meteorDepth(
                        level = MeteorDepthLevel.Card,
                        shape = RoundedCornerShape(14.dp),
                        tint = hueBase(selectedHue),
                        strength = SELECTION_STRENGTH,
                    )
                    .background(indicatorFill, RoundedCornerShape(14.dp)),
            )
        }

        Column {
            cells.chunked(7).forEach { week ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    week.forEach { date ->
                        Box(modifier = Modifier.weight(1f).height(DAY_CELL_HEIGHT)) {
                            if (date != null) {
                                DayCell(
                                    date = date,
                                    moods = moods[date].orEmpty(),
                                    isFuture = date.isAfter(today),
                                    isToday = date == today,
                                    isSelected = date == selectedDate,
                                    hasDiary = date in diaryDates,
                                    animationsEnabled = animationsEnabled,
                                    carouselRunning = carouselRunning,
                                    onClick = { onSelectDate(date) },
                                )
                            }
                        }
                    }
                    repeat(7 - week.size) { Box(Modifier.weight(1f).height(DAY_CELL_HEIGHT)) }
                }
            }
        }
    }
}

/** 应用不在前台时停掉所有无限轮播，回到前台再恢复（§15.3）。 */
@Composable
private fun rememberLifecycleStarted(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var started by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner) {
        val lifecycle = lifecycleOwner.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> started = true
                Lifecycle.Event.ON_STOP -> started = false
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        started = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        onDispose {
            lifecycle.removeObserver(observer)
            started = false
        }
    }
    return started
}

/**
 * 几何装饰（§15.1.3）：只做局部，只画低透明度的 container / base，不承载任何信息，
 * 因此不加语义节点、不参与点击。静态绘制——没有无限动画，也就不存在离屏耗电。
 *
 * 用 `matchParentSize` 而不是 `fillMaxSize`：日历区在可滚动列里，高度约束是无限，
 * 背景层必须跟着父盒子解析出的实际尺寸走。
 */
@Composable
private fun BoxScope.CalendarDecor() {
    val fill = MaterialTheme.colorScheme.tertiaryContainer
    val stroke = MaterialTheme.colorScheme.secondary
    Canvas(modifier = Modifier.matchParentSize()) {
        val unit = size.width / 100f
        // 右上角的大弧：圆心在画布外，只有一小段弧落在网格右上角。
        drawCircle(
            color = fill.copy(alpha = 0.18f),
            radius = 30f * unit,
            center = Offset(size.width * 1.04f, -size.height * 0.02f),
        )
        // 左下角的小圆点，与右上弧呼应。
        drawCircle(
            color = stroke.copy(alpha = 0.07f),
            radius = 8f * unit,
            center = Offset(size.width * 0.03f, size.height * 0.97f),
        )
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    moods: List<Mood>,
    isFuture: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    hasDiary: Boolean,
    animationsEnabled: Boolean,
    carouselRunning: Boolean,
    onClick: () -> Unit,
) {
    val surface = MaterialTheme.colorScheme
    val weekend = date.isWeekend()
    val moodLabels = moods.map { mood -> mood.label() }
    val dayDescription = if (moodLabels.isEmpty()) {
        date.dayOfMonth.toString()
    } else {
        stringResource(
            R.string.calendar_day_description,
            date.dayOfMonth,
            moodLabels.joinToString(stringResource(R.string.calendar_mood_separator)),
        )
    }

    // 语义分配（§15.1.1：feature 只能读 colorScheme 的角色，三色相已经够区分）：
    //   选中日   → 指示块用「该日色相」的 container 填充 + 同色相描边 + onContainer 文字
    //   今天     → tertiaryContainer 淡填充 + tertiary 描边（与「选中」区分开）
    //   有日记   → secondary 圆点（青绿），与日卡上的双勾同色
    //   周末     → tertiary 文字（陶土），不加底色，避免整列变成色块
    // 选中日的色相由日期决定，与指示块（[MonthGrid] 里同一套 [hueIndex]）保持一致。
    val selectedHue = remember(date) { date.hueIndex() }
    val todayFill by animateColorAsState(
        targetValue = if (isToday && !isSelected) surface.tertiaryContainer else Color.Transparent,
        animationSpec = if (animationsEnabled) CalendarMotion.state() else snap(),
        label = "todayFill",
    )
    val numberColor = when {
        isSelected -> hueOnContainer(selectedHue)
        isFuture -> surface.onSurfaceVariant
        weekend -> surface.tertiary
        else -> surface.onSurface
    }
    val borderColor by animateColorAsState(
        targetValue = when {
            isSelected -> hueBase(selectedHue)
            isToday -> surface.tertiary
            else -> Color.Transparent
        },
        animationSpec = if (animationsEnabled) CalendarMotion.state() else snap(),
        label = "dayBorder",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(todayFill, RoundedCornerShape(14.dp))
            .border(2.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = dayDescription
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = date.dayOfMonth.toString(),
            fontSize = 15.sp,
            // 今天加粗：除了描边再给一个不依赖颜色的线索。
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
            color = numberColor,
        )
        if (hasDiary && !isFuture) {
            // 有日记：青绿小圆点。颜色与图标同用 secondary，但形状不同，不只靠颜色区分。
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(4.dp)
                    .background(surface.secondary, CircleShape),
            )
        }
        if (moods.isNotEmpty()) {
            MoodStack(
                moods = moods,
                animationsEnabled = animationsEnabled,
                carouselRunning = carouselRunning,
            )
        }
    }
}

/** 保存日格在窗口中的布局坐标；每次轮询只读它判断是否离屏，不触发重组。 */
private class MoodStackCoordinates {
    var value: LayoutCoordinates? = null
}

/** 日格中心是否还与宿主窗口相交。滚出屏幕时轮播停在当前帧，不白白占动画时钟。 */
private fun LayoutCoordinates?.isVisibleIn(view: View): Boolean {
    val coordinates = this ?: return false
    if (!coordinates.isAttached) return false
    val bounds = coordinates.boundsInWindow()
    if (bounds.width <= 0f || bounds.height <= 0f) return false
    val origin = IntArray(2)
    view.getLocationInWindow(origin)
    val viewportLeft = origin[0].toFloat()
    val viewportTop = origin[1].toFloat()
    return bounds.right > viewportLeft &&
        bounds.left < viewportLeft + view.width &&
        bounds.bottom > viewportTop &&
        bounds.top < viewportTop + view.height
}

/**
 * 一天的心情横向叠放：正中只完整显示一个表情，左右邻项在它身后只露出一弯弧形边。
 *
 * 表情不带圆底或描边。多选时按 [CalendarMotion.MOOD_CAROUSEL_MILLIS] 轮换中心心情：
 * 旧的一组向左滑出、下一组从右侧滑入，左右邻项也跟着循环换位。动画关闭、应用退到后台
 * 或日格滚出窗口时停在当前心情。表情变化仅用于视觉，完整日期与全部心情由 [DayCell]
 * 的语义节点一次读出。
 */
@Composable
private fun MoodStack(
    moods: List<Mood>,
    animationsEnabled: Boolean,
    carouselRunning: Boolean,
) {
    var frontIndex by remember(moods) { mutableIntStateOf(0) }
    val view = LocalView.current
    val coordinates = remember { MoodStackCoordinates() }
    val rotate = animationsEnabled && carouselRunning && moods.size > 1

    LaunchedEffect(rotate, moods.size) {
        if (!rotate) return@LaunchedEffect
        while (true) {
            delay(CalendarMotion.MOOD_CAROUSEL_MILLIS)
            if (coordinates.value.isVisibleIn(view)) {
                frontIndex = CalendarRules.nextCarouselIndex(frontIndex, moods.size)
            }
        }
    }

    MoodStackViewport(
        moods = moods,
        frontIndex = frontIndex,
        animationsEnabled = animationsEnabled,
        modifier = Modifier
            .onGloballyPositioned { coordinates.value = it }
            .clearAndSetSemantics { },
    )
}

/**
 * 当前这一帧的横向叠层：左右邻项放在中央表情后方，只在表情轮廓外自然露出。
 *
 * 邻项保持完整表情，不做矩形裁条：整个邻项层在中央画一个透明圆，把切边藏进主表情的
 * 圆形脸部轮廓里，所以露出来的是自然的弧形边，不是被直线截断的半张脸。邻项没有圆底、
 * 描边或卡片背板。
 */
@Composable
private fun MoodStackContent(
    moods: List<Mood>,
    front: Int,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (moods.size > 1) {
            val previous = if (front == 0) moods.lastIndex else front - 1
            val next = (front + 1) % moods.size
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .moodPeekMask(),
                contentAlignment = Alignment.Center,
            ) {
                MoodPeek(mood = moods[previous], offsetX = -MOOD_PEEK_OFFSET)
                MoodPeek(mood = moods[next], offsetX = MOOD_PEEK_OFFSET)
            }
        }
        Box(
            modifier = Modifier.size(MOOD_FACE_SIZE),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = moods[front].emoji(),
                fontSize = 15.sp,
                lineHeight = 20.sp,
                maxLines = 1,
            )
        }
    }
}

/** 邻项也是原始表情，只是整体后退一层；没有圆底与描边。 */
@Composable
private fun MoodPeek(
    mood: Mood,
    offsetX: Dp,
) {
    Box(
        modifier = Modifier
            .offset(x = offsetX)
            .size(MOOD_FACE_SIZE)
            .alpha(MOOD_PEEK_ALPHA),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = mood.emoji(),
            fontSize = 15.sp,
            lineHeight = 20.sp,
            maxLines = 1,
        )
    }
}

/**
 * 把邻项层裁成「整块矩形减去中央圆形」。
 *
 * 遮罩边界完全落在主表情的圆形轮廓下方：眼睛看到的是邻项从主表情背后露出的一弯弧边，
 * 而不是垂直截断的窄条。使用 [drawWithCache] 让 Path 只随尺寸变化重建，动画过程中不
 * 逐帧分配。
 */
private fun Modifier.moodPeekMask(): Modifier = drawWithCache {
    val center = Offset(size.width / 2f, size.height / 2f)
    val radius = MOOD_PEEK_MASK_RADIUS.toPx()
    val centerHole = Path().apply {
        addOval(
            Rect(
                left = center.x - radius,
                top = center.y - radius,
                right = center.x + radius,
                bottom = center.y + radius,
            ),
        )
    }
    val outsideCenter = Path().apply {
        op(
            Path().apply { addRect(Rect(0f, 0f, size.width, size.height)) },
            centerHole,
            PathOperation.Difference,
        )
    }
    onDrawWithContent {
        clipPath(outsideCenter) {
            this@onDrawWithContent.drawContent()
        }
    }
}

/**
 * 多心情日格的轮播视口。
 *
 * 轮换时整组叠层像横向转盘：旧中心向左滑出，下一张从右侧滑入。整个视口裁到 30×22dp；
 * 静止时两个邻项都完整落在视口内，只在中央表情后方露出弧形边，所以裁切只发生在滑动
 * 过程中。外层轮询只改 [frontIndex]，不碰存储顺序。
 */
@Composable
private fun MoodStackViewport(
    moods: List<Mood>,
    frontIndex: Int,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = frontIndex.coerceIn(0, moods.lastIndex),
        transitionSpec = {
            if (!animationsEnabled || moods.size <= 1) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                val enter =
                    slideInHorizontally(
                        animationSpec = CalendarMotion.slide(),
                        initialOffsetX = { width -> width },
                    ) + fadeIn(animationSpec = CalendarMotion.state())
                val exit =
                    slideOutHorizontally(
                        animationSpec = CalendarMotion.exit(),
                        targetOffsetX = { width -> -width },
                    ) + fadeOut(animationSpec = CalendarMotion.exit())
                enter togetherWith exit using SizeTransform(clip = false)
            }
        },
        modifier = modifier
            .size(MOOD_STACK_WIDTH, MOOD_STACK_HEIGHT)
            .clipToBounds(),
        contentKey = { it },
        label = "moodStackCarousel",
    ) { index ->
        MoodStackContent(
            moods = moods,
            front = index,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun MonthSummary(
    month: YearMonth,
    today: LocalDate,
    moods: Map<LocalDate, List<Mood>>,
    diaryDates: Set<LocalDate>,
) {
    val recordedDays = remember(month, moods, diaryDates) {
        (moods.keys + diaryDates).count { YearMonth.from(it) == month }
    }
    val streak = remember(today, moods, diaryDates) {
        var cursor = today
        var count = 0
        while (diaryDates.contains(cursor) || moods.containsKey(cursor)) {
            count++
            cursor = cursor.minusDays(1)
        }
        count
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp)
            .height(36.dp)
            .meteorDepth(
                level = MeteorDepthLevel.Control,
                shape = RoundedCornerShape(12.dp),
                tint = MaterialTheme.colorScheme.tertiary,
            )
            .background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = stringResource(R.string.calendar_month_summary, recordedDays, streak),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }
}

@Composable
private fun DayCard(
    date: LocalDate,
    today: LocalDate,
    moods: List<Mood>,
    hasDiary: Boolean,
    animationsEnabled: Boolean,
    onToggleMood: (Mood) -> Unit,
    onRightClick: () -> Unit,
    onLeftClick: () -> Unit,
) {
    val locale = Locale.getDefault()
    val dateLabel = stringResource(
        R.string.calendar_date_label,
        date.monthValue,
        date.dayOfMonth,
        date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale),
    )
    val atLimit = moods.size >= Mood.MAX_PER_DAY
    val moodSummary = if (moods.isNotEmpty() && !date.isAfter(today)) {
        val separator = stringResource(R.string.calendar_mood_separator)
        moods.map { it.label() }.joinToString(separator)
    } else {
        null
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp)
            .meteorDepth(
                level = MeteorDepthLevel.Card,
                shape = RoundedCornerShape(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(20.dp))
            .border(
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                RoundedCornerShape(20.dp),
            )
            .padding(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = dateLabel,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (hasDiary && !date.isAfter(today)) DoubleCheckMark()
            // 心情直接接在日期同一行，不再单开一行，也不再带「今日心情」前缀。
            // 字距收紧并让字号在窄屏/大字号下按半磅步进缩小，最多三个心情也能
            // 完整留在一行里，而不是被挤成省略号。
            if (moodSummary != null) {
                Text(
                    text = moodSummary,
                    modifier = Modifier.weight(1f),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    letterSpacing = 0.sp,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = 10.sp,
                        maxFontSize = 14.sp,
                        stepSize = 0.5.sp,
                    ),
                )
            }
        }

        if (date.isAfter(today)) {
            val encouragements = stringArrayResource(R.array.calendar_future_encouragements)
            // 每次显示随机取一个色相；种子 = 日期，所以同一天不闪、换天才变。
            val hue = remember(date) { date.hueIndex() }
            Text(
                text = remember(date) { encouragements.random() },
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp),
                color = hueBase(hue),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Mood.entries.forEach { candidate ->
                    val label = candidate.label()
                    val selected = candidate in moods
                    // A fourth mood is not selectable; deselect first. The
                    // caption below explains the cap so the dimmed state reads
                    // as "full", not "broken".
                    val enabled = selected || !atLimit
                    // 心情选择：选中用 secondaryContainer 填充 + secondary 描边（青绿）。
                    // 颜色切换走 tween，缩放走弹簧——小元素对点击的反应用 bouncy。
                    val fill by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        animationSpec = if (animationsEnabled) CalendarMotion.state() else snap(),
                        label = "moodFill",
                    )
                    val pressScale by animateFloatAsState(
                        targetValue = if (selected) 1.08f else 1f,
                        animationSpec = if (animationsEnabled) CalendarMotion.bouncy() else snap(),
                        label = "moodScale",
                    )
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .alpha(if (enabled) 1f else MOOD_DISABLED_ALPHA)
                            .scale(pressScale)
                            // Every mood button is a button, so every one of
                            // them sits a little proud of the card; the selected
                            // one takes the next rung, which is what makes the
                            // halo read as "picked up" rather than "tinted".
                            .meteorDepth(
                                level = if (selected) {
                                    MeteorDepthLevel.Card
                                } else {
                                    MeteorDepthLevel.Control
                                },
                                shape = CircleShape,
                                tint = MaterialTheme.colorScheme.secondary,
                            )
                            .moodGlow(selected = selected, animationsEnabled = animationsEnabled)
                            .background(color = fill, shape = CircleShape)
                            .then(
                                if (selected) {
                                    Modifier.border(
                                        2.dp,
                                        MaterialTheme.colorScheme.secondary,
                                        CircleShape,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .toggleable(
                                value = selected,
                                enabled = enabled,
                                role = Role.Checkbox,
                                onValueChange = { onToggleMood(candidate) },
                            )
                            .semantics { contentDescription = label },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = candidate.emoji(), fontSize = 22.sp)
                    }
                }
            }

            Text(
                text = if (moods.isEmpty()) {
                    stringResource(R.string.calendar_mood_hint, Mood.MAX_PER_DAY)
                } else {
                    stringResource(
                        R.string.calendar_mood_hint_selected,
                        moods.size,
                        Mood.MAX_PER_DAY,
                    )
                },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            // 左按钮固定为「每日一问」（ADR-068）：这个位置原来叫「存张记忆」/
            // 「查看当天图片」，现在让给提问入口；看某天的图片请从相册进。
            val leftLabel = R.string.calendar_open_questions
            val rightLabel = when {
                hasDiary -> R.string.calendar_view_diary
                date == today -> R.string.calendar_record_now
                else -> R.string.calendar_backfill_diary
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onLeftClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        // The two actions of the selected day are the card's
                        // only controls, so they take the control rung: clearly
                        // pressable, but not a second card floating on the card.
                        .meteorDepth(
                            level = MeteorDepthLevel.Control,
                            shape = RoundedCornerShape(24.dp),
                            tint = MaterialTheme.colorScheme.secondary,
                        ),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                ) {
                    Text(
                        text = stringResource(leftLabel),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Button(
                    onClick = onRightClick,
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .meteorDepth(
                            level = MeteorDepthLevel.Control,
                            shape = RoundedCornerShape(24.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        ),
                    shape = RoundedCornerShape(24.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                ) {
                    Text(
                        text = stringResource(rightLabel),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

/**
 * Bottom quick entries (ADR-060). The album hub owns photos, video, audio and
 * the imported-record list, so the old "gallery" and "notes" tiles collapsed
 * into one entry: two balanced cards with the icon in a tinted square.
 *
 * 每日一问 is not a third tile here: it sits on the day card's left button
 * (ADR-068).
 */
@Composable
private fun QuickActions(
    onOpenAlbum: () -> Unit,
    onOpenPeople: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 两个入口各占一个色相：相册用 primary（蓝），人物用 tertiary（陶土）。
        // 底色用对应的 container，图标用 base——container 填充 + base 画图标。
        QuickActionTile(
            label = stringResource(R.string.calendar_open_gallery),
            hint = stringResource(R.string.calendar_quick_album_hint),
            onClick = onOpenAlbum,
            containerColor = scheme.primaryContainer,
            iconTint = scheme.primary,
            modifier = Modifier.weight(1f),
        ) { tint -> AlbumGlyph(tint = tint) }
        QuickActionTile(
            label = stringResource(R.string.calendar_open_people),
            hint = stringResource(R.string.calendar_quick_people_hint),
            onClick = onOpenPeople,
            containerColor = scheme.tertiaryContainer,
            iconTint = scheme.tertiary,
            modifier = Modifier.weight(1f),
        ) { tint -> PeopleGlyph(tint = tint) }
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    hint: String,
    onClick: () -> Unit,
    containerColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
    icon: @Composable (Color) -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .height(76.dp)
            .meteorDepth(level = MeteorDepthLevel.Card, shape = shape, tint = iconTint)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(containerColor),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(20.dp)) { icon(iconTint) }
        }
        // 文字列吃掉剩余宽度并允许收缩（weight + 默认 fillMaxWidth），这样长 hint
        // 不会把图标挤变形，也不会被 Row 的测量顺序推出可视区。
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = hint,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // hint 是「图片 · 视频 · 文件」这种带间隔号的长串：行高收紧一点，
                // 单行也更省高度，文字仍完整显示，不靠截断。
                lineHeight = 13.sp,
            )
        }
    }
}

@Composable
private fun Mood.label(): String = stringResource(
    when (this) {
        Mood.HAPPY -> R.string.mood_happy
        Mood.CALM -> R.string.mood_calm
        Mood.EXCITED -> R.string.mood_excited
        Mood.TIRED -> R.string.mood_tired
        Mood.SAD -> R.string.mood_sad
        Mood.ANGRY -> R.string.mood_angry
        Mood.EMM -> R.string.mood_emm
    },
)

@Composable
private fun SlidersIcon(label: String) {
    val tint = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(22.dp).semantics { contentDescription = label }) {
        val stroke = 1.8.dp.toPx()
        val unit = size.width / 24f
        fun line(x1: Float, x2: Float, y: Float) = drawLine(
            color = tint,
            start = Offset(x1 * unit, y * unit),
            end = Offset(x2 * unit, y * unit),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        line(4f, 14f, 7f)
        line(18f, 20f, 7f)
        line(4f, 6f, 17f)
        line(10f, 20f, 17f)
        drawCircle(
            color = tint,
            radius = 2f * unit,
            center = Offset(16f * unit, 7f * unit),
            style = Stroke(width = stroke),
        )
        drawCircle(
            color = tint,
            radius = 2f * unit,
            center = Offset(8f * unit, 17f * unit),
            style = Stroke(width = stroke),
        )
    }
}

@Composable
private fun MagnifierIcon(label: String) {
    val tint = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(22.dp).semantics { contentDescription = label }) {
        val stroke = 1.8.dp.toPx()
        val unit = size.width / 24f
        drawCircle(
            color = tint,
            radius = 6.5f * unit,
            center = Offset(11f * unit, 11f * unit),
            style = Stroke(width = stroke),
        )
        drawLine(
            color = tint,
            start = Offset(16f * unit, 16f * unit),
            end = Offset(20.5f * unit, 20.5f * unit),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun ChevronIcon(previous: Boolean) {
    val tint = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        val unit = size.width / 24f
        val path = Path().apply {
            if (previous) {
                moveTo(15f * unit, 6f * unit)
                lineTo(9f * unit, 12f * unit)
                lineTo(15f * unit, 18f * unit)
            } else {
                moveTo(9f * unit, 6f * unit)
                lineTo(15f * unit, 12f * unit)
                lineTo(9f * unit, 18f * unit)
            }
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(
                width = stroke,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

/**
 * Combined album glyph (ADR-060): two stacked cards, the front one carrying a
 * photo mark. The back card is the imported-record half of the hub, so one icon
 * covers "photos / video / audio + records" without a second entry.
 */
@Composable
private fun AlbumGlyph(tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        val unit = size.width / 24f
        // Back card: the records half, peeking out behind the front one.
        drawRoundRect(
            color = tint,
            topLeft = Offset(7.5f * unit, 3f * unit),
            size = Size(13f * unit, 12.5f * unit),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.5f * unit),
            style = Stroke(width = stroke),
        )
        // Front card: photos and video.
        drawRoundRect(
            color = tint,
            topLeft = Offset(3.5f * unit, 8f * unit),
            size = Size(13f * unit, 12.5f * unit),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.5f * unit),
            style = Stroke(width = stroke),
        )
        drawCircle(
            color = tint,
            radius = 1.3f * unit,
            center = Offset(7.8f * unit, 12.6f * unit),
            style = Stroke(width = stroke),
        )
        val hills = Path().apply {
            moveTo(5f * unit, 18.6f * unit)
            lineTo(8.4f * unit, 15.4f * unit)
            lineTo(10.6f * unit, 17.6f * unit)
            lineTo(12.4f * unit, 15.8f * unit)
            lineTo(15f * unit, 18.6f * unit)
        }
        drawPath(
            path = hills,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun PeopleGlyph(tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        val unit = size.width / 24f
        drawCircle(
            color = tint,
            radius = 3f * unit,
            center = Offset(9f * unit, 9f * unit),
            style = Stroke(width = stroke),
        )
        val shoulder = Path().apply {
            moveTo(3.5f * unit, 19f * unit)
            cubicTo(
                4.1f * unit, 16f * unit,
                6.5f * unit, 14.5f * unit,
                9f * unit, 14.5f * unit,
            )
            cubicTo(
                11.5f * unit, 14.5f * unit,
                13.9f * unit, 16f * unit,
                14.5f * unit, 19f * unit,
            )
        }
        drawPath(path = shoulder, color = tint, style = Stroke(width = stroke, cap = StrokeCap.Round))
        drawCircle(
            color = tint,
            radius = 2.4f * unit,
            center = Offset(17f * unit, 10f * unit),
            style = Stroke(width = stroke),
        )
        val second = Path().apply {
            moveTo(16f * unit, 14.8f * unit)
            cubicTo(
                18.4f * unit, 14.5f * unit,
                20.2f * unit, 15.8f * unit,
                20.8f * unit, 18.5f * unit,
            )
        }
        drawPath(path = second, color = tint, style = Stroke(width = stroke, cap = StrokeCap.Round))
    }
}

@Composable
private fun AiSparkIcon(label: String) {
    val tint = MaterialTheme.colorScheme.secondary
    Canvas(Modifier.size(22.dp).semantics { contentDescription = label }) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val big = size.minDimension / 2f
        val small = big * 0.26f
        val star = Path().apply {
            moveTo(cx, cy - big)
            lineTo(cx + small, cy - small)
            lineTo(cx + big, cy)
            lineTo(cx + small, cy + small)
            lineTo(cx, cy + big)
            lineTo(cx - small, cy + small)
            lineTo(cx - big, cy)
            lineTo(cx - small, cy - small)
            close()
        }
        drawPath(star, color = tint)
    }
}

/**
 * WhatsApp-style double tick: two overlapping check paths, drawn rather than
 * typed so the overlap is exact on every font.
 *
 * It only says "there is a diary that day" — no read/delivered semantics.
 */
@Composable
private fun DoubleCheckMark(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.calendar_has_diary)
    // 「这天有日记」与日格上的小圆点同色（secondary，青绿），语义一致。
    val tint = MaterialTheme.colorScheme.secondary
    Canvas(
        modifier = modifier
            .size(width = 20.dp, height = 12.dp)
            .semantics { contentDescription = label },
    ) {
        val stroke = Stroke(
            width = 1.8.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )
        val first = Path().apply {
            moveTo(size.width * 0.02f, size.height * 0.55f)
            lineTo(size.width * 0.20f, size.height * 0.86f)
            lineTo(size.width * 0.54f, size.height * 0.14f)
        }
        val second = Path().apply {
            moveTo(size.width * 0.38f, size.height * 0.55f)
            lineTo(size.width * 0.56f, size.height * 0.86f)
            lineTo(size.width * 0.98f, size.height * 0.14f)
        }
        drawPath(first, color = tint, style = stroke)
        drawPath(second, color = tint, style = stroke)
    }
}
