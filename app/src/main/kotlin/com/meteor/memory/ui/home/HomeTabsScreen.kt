package com.meteor.memory.ui.home

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteor.memory.R
import com.meteor.memory.core.ui.MeteorBackdropState
import com.meteor.memory.core.ui.meteorBackdropSource
import com.meteor.memory.core.ui.rememberMeteorBackdropState
import com.meteor.memory.feature.calendar.CalendarHeader
import com.meteor.memory.ui.components.MeteorFloatingBar
import com.meteor.memory.ui.components.MeteorSpacing
import com.meteor.memory.ui.decor.BackdropVariant
import com.meteor.memory.ui.decor.MeteorBackdrop
import com.meteor.memory.ui.theme.Accent
import com.meteor.memory.ui.theme.LocalAccents
import com.meteor.memory.ui.theme.LocalMeteorHapticFeedback
import com.meteor.memory.ui.theme.MeteorHapticKind
import com.meteor.memory.ui.theme.MotionTokens
import java.util.concurrent.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** The floating capsule's height. It is a capsule, so its radius is half of this. */
private val FloatingBarHeight = 76.dp

/** Between the capsule's outline and the selection pill inside it. */
private val FloatingBarPadding = 8.dp

/**
 * One tab's width in the capsule. Two of them plus the padding is the whole
 * bar, so the bar is 224dp wide whatever the labels say — a fixed width is also
 * what keeps a long label from being cut off by the row's intrinsic width.
 */
private val FloatingTabWidth = 104.dp

/**
 * What the tab content has to leave free at the bottom of the page when the bar
 * floats: the capsule, the gap it hangs off the screen edge by, and a little
 * air above it. Content scrolls *under* the floating bar, so a scroll container
 * that ends with less than this leaves its last item hidden behind it. The
 * docked bar sits below the content and needs nothing.
 */
private val FloatingBarInset = FloatingBarHeight + MeteorSpacing.md + MeteorSpacing.sm

/** The docked bar's height; it is the bottom edge of the page. */
private val DockedBarHeight = 72.dp

/** Between the docked bar's top hairline and the selection pill inside it. */
private val DockedBarPadding = 6.dp

/**
 * The selection pill's width in the docked bar, where a tab is as wide as the
 * page allows. The control itself is this wide too, so the press wash and the
 * pill share one outline.
 */
private val DockedPillWidth = 84.dp

/**
 * The home copies the root's aurora inside its own opaque page layer (see
 * below), so the strength has to be the one `MeteorRoot` draws it at. Keep the
 * two in sync or the page will visibly change brightness when transitioning.
 */
private const val HomeAuroraIntensity = 0.55f

@Composable
fun HomeTabsScreen(
    appName: String,
    versionName: String,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenQuestions: () -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenPeople: () -> Unit,
    onOpenAi: (() -> Unit)?,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    /** The life tab, given the space the floating bar covers at the bottom (0 when docked). */
    lifeContent: @Composable (Dp) -> Unit,
    /** The diary tab, given the space the floating bar covers at the bottom (0 when docked). */
    diaryContent: @Composable (Dp) -> Unit,
    /**
     * 悬浮底栏: the bar floats over the content as a capsule; off, it is docked
     * to the bottom of the page and the content stops above it.
     */
    floatingTabBar: Boolean = true,
    animationsEnabled: Boolean = true,
    drawerOrder: List<String> = DEFAULT_DRAWER_ORDER,
    drawerVisibleItems: Set<String> = DEFAULT_DRAWER_VISIBLE_ITEMS,
    drawerFullscreen: Boolean = false,
    onDrawerConfigChanged: (order: List<String>, visibleItems: Set<String>) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val tabStateHolder = rememberSaveableStateHolder()
    var drawerOpen by rememberSaveable { mutableStateOf(false) }
    var drawerBackProgress by remember { mutableFloatStateOf(0f) }
    var predictiveDrawerExit by remember { mutableStateOf(false) }
    var drawerPanelWidthPx by remember { mutableIntStateOf(0) }

    fun openDrawer() {
        drawerBackProgress = 0f
        predictiveDrawerExit = false
        drawerOpen = true
    }

    // Registered before HomeDrawer's content is composed, so HomeDrawer's own
    // BackHandler for sort mode (registered later, LIFO) still wins while sorting
    // and only lets a gesture close the drawer once sorting has finished.
    PredictiveBackHandler(enabled = drawerOpen) { progressFlow ->
        var sawProgress = false
        try {
            progressFlow.collect { event ->
                sawProgress = true
                if (animationsEnabled) {
                    drawerBackProgress = normalizeDrawerBackProgress(event.progress)
                }
            }
            // The flow completing without cancellation means commit; a hardware
            // back press delivers no progress and goes straight to the close.
            if (sawProgress && animationsEnabled) {
                animate(
                    initialValue = drawerBackProgress,
                    targetValue = 1f,
                    animationSpec = MotionTokens.exit(),
                ) { value, _ -> drawerBackProgress = value }
                predictiveDrawerExit = true
            }
            drawerOpen = false
        } catch (cancellation: CancellationException) {
            // The handler cancels this coroutine on cancel; NonCancellable is
            // required for the rebound animation to run before rethrowing.
            withContext(NonCancellable) {
                if (animationsEnabled) {
                    animate(
                        initialValue = drawerBackProgress,
                        targetValue = 0f,
                        animationSpec = MotionTokens.state(),
                    ) { value, _ -> drawerBackProgress = value }
                } else {
                    drawerBackProgress = 0f
                }
            }
            throw cancellation
        }
    }

    fun closeThen(action: () -> Unit) {
        drawerOpen = false
        action()
    }

    val view = LocalView.current
    val density = LocalDensity.current
    // This composable only gets the area inside the root's safe-area padding, so
    // it cannot size the drawer to the window from `maxHeight`. Measure where
    // this box sits in the window instead, then give the overlay the window's
    // height minus the top gap: the sheet stays where it was drawn in 1.7.4 but
    // its bottom now lands on the real window bottom.
    var windowBounds by remember { mutableStateOf(Rect.Zero) }

    // The page is what the floating bottom bar sees through and blurs. The
    // side drawer is deliberately not a glass surface any more, so it does not
    // consume this state. With the switch off (or on a device older than
    // Android 12) the state carries no layer and every modifier below is a
    // no-op.
    val backdrop = rememberMeteorBackdropState()

    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInWindow()
                if (bounds != windowBounds) windowBounds = bounds
            },
    ) {
        // The panel starts where this box starts (below the status bar when it is
        // visible, at the window top when it is hidden) and must end at the real
        // window bottom. So its height is "window height minus the top gap" with
        // no vertical offset: the node is taller than its parent by exactly the
        // navigation-bar gap, and only that bottom part is drawn outside the
        // parent. Content gets the bottom gap back as padding.
        val overlayWidth = with(density) { view.width.toDp() }
        val overlayHeight = with(density) {
            (view.height - windowBounds.top).coerceAtLeast(0f).toDp()
        }
        val overlayOffsetX = with(density) { (-windowBounds.left).toDp() }
        val contentBottomInset = with(density) {
            (view.height - windowBounds.bottom).coerceAtLeast(0f).toDp()
        }

        // The page layer is what the floating bar's glass sees through, and it
        // has to be an *opaque* page. The recorded layer is drawn in place of
        // the pixels under the glass; recording only transparent foreground
        // content left the original page visible underneath, so the bar looked
        // like a plain solid plate instead of blurring what passed behind it.
        // `meteorBackdropSource` therefore sits *before* the background in the
        // chain (so the fill is part of what gets recorded) and the aurora is
        // painted inside it as well. The opaque page covers the root's global
        // aurora, so this copy is the one that shows on home.
        //
        // The floating bar must stay outside this node: a blurring surface
        // recorded into its own source would blur itself. The scrim and drawer
        // are overlays as well and stay outside. The docked bar is part of the
        // page and stays inside.
        Box(
            Modifier
                .fillMaxSize()
                .meteorBackdropSource(backdrop)
                .background(MaterialTheme.colorScheme.background),
        ) {
            MeteorBackdrop(
                variant = BackdropVariant.Aurora,
                intensity = HomeAuroraIntensity,
                modifier = Modifier.fillMaxSize(),
            )
            Column(Modifier.fillMaxSize()) {
                HomeHeader(
                    appName = appName,
                    onOpenSearch = onOpenSearch,
                    onOpenSettings = onOpenSettings,
                    onOpenDrawer = { openDrawer() },
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    // Crossfade instead of a hard swap: the two tabs are the app's main
                    // navigation and used to cut instantly. The state holder stays keyed
                    // per tab so each side keeps its scroll position.
                    //
                    // Gated like every other motion here: with animations off the swap
                    // has to be a cut, and this is the one transition on the screen that
                    // used to keep animating regardless (§15.3).
                    Crossfade(
                        targetState = selectedTab,
                        animationSpec = if (animationsEnabled) MotionTokens.enter() else snap(),
                        label = "home-tab",
                    ) { tab ->
                        tabStateHolder.SaveableStateProvider(tab) {
                            val inset = if (floatingTabBar) FloatingBarInset else 0.dp
                            if (tab == 0) lifeContent(inset) else diaryContent(inset)
                        }
                    }
                }
                // Docked, the bar is the last row of the page: nothing scrolls
                // under it and nothing has to be padded out of its way.
                if (!floatingTabBar) {
                    HomeTabBar(
                        floating = false,
                        selectedTab = selectedTab,
                        onSelect = onSelectTab,
                        animationsEnabled = animationsEnabled,
                        backdrop = backdrop,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Floating, the bar is a sibling of the page rather than its last row: it
        // sits over the content, which scrolls underneath and reserves
        // [FloatingBarInset] of room at its end. Being on top of the content is
        // also what gives the blur something to show.
        if (floatingTabBar) {
            HomeTabBar(
                floating = true,
                selectedTab = selectedTab,
                onSelect = onSelectTab,
                animationsEnabled = animationsEnabled,
                backdrop = backdrop,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        // 侧边栏（ADR-071）：遮罩与面板分开动画，遮罩只淡入淡出，面板从左侧滑入。
        AnimatedVisibility(
            visible = drawerOpen,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = overlayOffsetX)
                .requiredSize(overlayWidth, overlayHeight),
            enter = if (animationsEnabled) {
                fadeIn(MotionTokens.enter())
            } else {
                EnterTransition.None
            },
            exit = if (animationsEnabled && !predictiveDrawerExit) {
                fadeOut(MotionTokens.exit())
            } else {
                ExitTransition.None
            },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        MaterialTheme.colorScheme.scrim.copy(
                            alpha = drawerBackScrimAlpha(drawerBackProgress),
                        ),
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { drawerOpen = false },
                    ),
            )
        }

        AnimatedVisibility(
            visible = drawerOpen,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = overlayOffsetX)
                // Only the height is forced here: `requiredSize` would also fix
                // the minimum width to the window, which stretched the 300dp panel
                // across the whole screen.
                .requiredHeight(overlayHeight)
                .onSizeChanged { layoutSize -> drawerPanelWidthPx = layoutSize.width }
                .graphicsLayer {
                    translationX = drawerBackPanelTranslation(
                        drawerBackProgress,
                        drawerPanelWidthPx.toFloat(),
                    )
                },
            enter = if (animationsEnabled) {
                slideInHorizontally(animationSpec = MotionTokens.enter()) { -it } +
                    fadeIn(MotionTokens.enter())
            } else {
                EnterTransition.None
            },
            exit = if (animationsEnabled && !predictiveDrawerExit) {
                slideOutHorizontally(animationSpec = MotionTokens.exit()) { -it } +
                    fadeOut(MotionTokens.exit())
            } else {
                ExitTransition.None
            },
        ) {
            HomeDrawer(
                versionName = versionName,
                onOpenQuestions = { closeThen(onOpenQuestions) },
                onOpenAlbum = { closeThen(onOpenAlbum) },
                onOpenPeople = { closeThen(onOpenPeople) },
                onOpenSearch = { closeThen(onOpenSearch) },
                onOpenSettings = { closeThen(onOpenSettings) },
                onOpenAi = onOpenAi?.let { action -> { closeThen(action) } },
                onClose = { drawerOpen = false },
                drawerOrder = drawerOrder,
                drawerVisibleItems = drawerVisibleItems,
                onDrawerConfigChanged = onDrawerConfigChanged,
                contentBottomInset = contentBottomInset,
                seamlessTop = drawerFullscreen,
                animationsEnabled = animationsEnabled,
            )
        }
    }
}

@Composable
private fun HomeHeader(
    appName: String,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDrawer: () -> Unit,
) {
    CalendarHeader(
        appName = appName,
        onOpenSearch = onOpenSearch,
        onOpenSettings = onOpenSettings,
        onOpenDrawer = onOpenDrawer,
        modifier = Modifier.padding(start = 20.dp, end = 8.dp),
    )
}

/**
 * The home's bottom navigation, in one of two shapes.
 *
 * **Floating** ([floating] true) is a capsule that sits *over* the page: a
 * 224dp-wide, 76dp-tall pill with the glyph above its label, hanging clear of
 * the screen edges and letting the content scroll underneath. It is not as wide
 * as the page on purpose — two tabs stretched across the full width make each
 * one half a screen wide, and the selection then reads as a big coloured button
 * taking over half the bar rather than as "this tab is selected".
 *
 * **Docked** (false) is the bottom edge of the page: full width, a hairline on
 * top, nothing scrolling under it. It is the choice for anyone who wants the
 * navigation to be furniture rather than an overlay.
 *
 * Both share the same tab, the same accents and the same gliding selection
 * pill; only the surface around them differs.
 */
@Composable
private fun HomeTabBar(
    floating: Boolean,
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    animationsEnabled: Boolean,
    backdrop: MeteorBackdropState,
    modifier: Modifier = Modifier,
) {
    val accents = LocalAccents.current
    val scheme = MaterialTheme.colorScheme
    val tabs = listOf(
        TabSpec(stringResource(R.string.home_tab_life), accents.sky, star = true),
        TabSpec(stringResource(R.string.home_tab_diary), accents.coral, star = false),
    )
    // 0f is the first tab, 1f the second: the pill travels exactly one tab.
    val travel by animateFloatAsState(
        targetValue = selectedTab.toFloat(),
        animationSpec = if (animationsEnabled) MotionTokens.glide() else snap(),
        label = "tab-indicator-travel",
    )
    val indicatorColor by animateColorAsState(
        targetValue = tabs[selectedTab].accent.container,
        animationSpec = if (animationsEnabled) MotionTokens.state() else snap(),
        label = "tab-indicator-color",
    )
    if (floating) {
        MeteorFloatingBar(
            modifier = modifier.padding(bottom = MeteorSpacing.md),
            backdrop = backdrop,
            shape = CircleShape,
        ) {
            HomeTabRow(
                tabs = tabs,
                selectedTab = selectedTab,
                onSelect = onSelect,
                animationsEnabled = animationsEnabled,
                travel = travel,
                indicatorColor = indicatorColor,
                tabWidth = FloatingTabWidth,
                pillWidth = null,
                modifier = Modifier
                    .height(FloatingBarHeight)
                    .padding(FloatingBarPadding),
            )
        }
    } else {
        Column(modifier.fillMaxWidth()) {
            // The docked bar is part of the page, so it is separated from it by
            // a hairline rather than by a shadow.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(scheme.outlineVariant),
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(DockedBarHeight)
                    .background(scheme.surface)
                    .padding(vertical = DockedBarPadding),
            ) {
                HomeTabRow(
                    tabs = tabs,
                    selectedTab = selectedTab,
                    onSelect = onSelect,
                    animationsEnabled = animationsEnabled,
                    travel = travel,
                    indicatorColor = indicatorColor,
                    tabWidth = null,
                    pillWidth = DockedPillWidth,
                )
            }
        }
    }
}

/**
 * The tabs and the pill that glides behind the selected one.
 *
 * @param tabWidth a fixed width per tab (the capsule), or `null` to share the
 *   row's width between them (docked).
 * @param pillWidth a fixed pill width (docked, where a tab is as wide as the
 *   page allows), or `null` for a pill exactly as wide as the tab (capsule).
 */
@Composable
private fun HomeTabRow(
    tabs: List<TabSpec>,
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    animationsEnabled: Boolean,
    travel: Float,
    indicatorColor: Color,
    tabWidth: Dp?,
    pillWidth: Dp?,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        // The pill is placed in its own layout pass, where it can see how wide
        // the row is, so it needs no measurement of the tabs themselves.
        Box(Modifier.matchParentSize()) {
            Box(
                Modifier
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val slot = if (pillWidth != null) {
                            constraints.maxWidth / tabs.size
                        } else {
                            placeable.width
                        }
                        val start = if (pillWidth != null) {
                            (slot - placeable.width) / 2f
                        } else {
                            0f
                        }
                        layout(placeable.width, placeable.height) {
                            placeable.place((slot * travel + start).roundToInt(), 0)
                        }
                    }
                    .then(
                        if (pillWidth != null) {
                            Modifier.width(pillWidth)
                        } else {
                            Modifier.fillMaxWidth(0.5f)
                        },
                    )
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(indicatorColor),
            )
        }
        Row(
            modifier = Modifier.fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, tab ->
                val onClick = { onSelect(index) }
                if (tabWidth != null) {
                    // The capsule: the tab is exactly one pill wide.
                    HomeTabItem(
                        label = tab.label,
                        selected = selectedTab == index,
                        accent = tab.accent,
                        star = tab.star,
                        onClick = onClick,
                        animationsEnabled = animationsEnabled,
                        modifier = Modifier.width(tabWidth).fillMaxHeight(),
                    )
                } else {
                    // Docked: the tab gets half the bar, and the control inside
                    // it is only as wide as the pill, so the press wash and the
                    // selection share one outline instead of the wash covering
                    // half the screen.
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        HomeTabItem(
                            label = tab.label,
                            selected = selectedTab == index,
                            accent = tab.accent,
                            star = tab.star,
                            onClick = onClick,
                            animationsEnabled = animationsEnabled,
                            modifier = Modifier.width(pillWidth ?: DockedPillWidth).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

/** One bottom-navigation tab: its label, its accent and which glyph it draws. */
private data class TabSpec(val label: String, val accent: Accent, val star: Boolean)

/** The box each tab glyph is drawn in; both paths are normalised to it. */
private val TabGlyphSize = 26.dp

@Composable
private fun HomeTabItem(
    label: String,
    selected: Boolean,
    accent: Accent,
    star: Boolean,
    onClick: () -> Unit,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    // The container's colour and the glyph's tint read the same spec, so the
    // glyph never arrives before the tile it sits on.
    val haptics = LocalMeteorHapticFeedback.current
    val tint by animateColorAsState(
        targetValue = if (selected) {
            accent.base
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = if (animationsEnabled) MotionTokens.state() else snap(),
        label = "tab-tint",
    )
    // The selected glyph is drawn a little larger: colour alone would leave the
    // state invisible to anyone who cannot distinguish the two hues.
    val glyphScale by animateFloatAsState(
        targetValue = if (selected) 1.14f else 1f,
        animationSpec = if (animationsEnabled) MotionTokens.bouncy() else snap(),
        label = "tab-glyph-scale",
    )
    // The glyph outline depends only on its box, so it is built once per density
    // instead of once per draw. Building it inside the draw lambda allocated two
    // `Path`s on every frame for the whole ~200 ms the pill and the glyph are
    // animating — the one moment this bar is redrawing at the display rate.
    val density = LocalDensity.current
    val glyphPath = remember(star, density) {
        val side = with(density) { TabGlyphSize.toPx() }
        if (star) starPath(side, side) else notebookPath(side, side)
    }
    // A `Stroke` is immutable, so it only has to be rebuilt when the density does.
    val glyphStroke = remember(density) {
        Stroke(width = with(density) { 2.dp.toPx() }, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }
    Column(
        modifier = modifier
            .selectable(
                selected = selected,
                onClick = {
                    haptics.perform(MeteorHapticKind.Select)
                    onClick()
                },
                role = Role.Tab,
            )
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Canvas(
            Modifier
                .size(TabGlyphSize)
                .graphicsLayer {
                    scaleX = glyphScale
                    scaleY = glyphScale
                },
        ) {
            drawPath(path = glyphPath, color = tint, style = glyphStroke)
        }
        Text(
            text = label,
            modifier = Modifier.padding(top = 2.dp),
            color = tint,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

private fun starPath(width: Float, height: Float): Path {
    val centerX = width / 2
    val centerY = height / 2
    val outer = width * 0.47f
    val inner = outer * 0.42f
    return Path().apply {
        for (index in 0 until 10) {
            val radius = if (index % 2 == 0) outer else inner
            val angle = Math.toRadians(-90.0 + index * 36.0)
            val x = centerX + kotlin.math.cos(angle).toFloat() * radius
            val y = centerY + kotlin.math.sin(angle).toFloat() * radius
            if (index == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

private fun notebookPath(width: Float, height: Float): Path {
    val top = height * 0.16f
    val bottom = height * 0.84f
    return Path().apply {
        moveTo(width * 0.5f, top + height * 0.08f)
        cubicTo(
            width * 0.34f, top,
            width * 0.16f, top - height * 0.02f,
            width * 0.08f, top,
        )
        lineTo(width * 0.08f, bottom)
        cubicTo(
            width * 0.16f, bottom - height * 0.02f,
            width * 0.34f, bottom,
            width * 0.5f, bottom + height * 0.08f,
        )
        cubicTo(
            width * 0.66f, bottom,
            width * 0.84f, bottom - height * 0.02f,
            width * 0.92f, bottom,
        )
        lineTo(width * 0.92f, top)
        cubicTo(
            width * 0.84f, top - height * 0.02f,
            width * 0.66f, top,
            width * 0.5f, top + height * 0.08f,
        )
        close()
        moveTo(width * 0.5f, top + height * 0.08f)
        lineTo(width * 0.5f, bottom + height * 0.08f)
    }
}
