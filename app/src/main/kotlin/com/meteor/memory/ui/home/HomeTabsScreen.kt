package com.meteor.memory.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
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
import com.meteor.memory.ui.components.MeteorRadii
import com.meteor.memory.ui.components.MeteorSpacing
import com.meteor.memory.ui.theme.Accent
import com.meteor.memory.ui.theme.LocalAccents
import com.meteor.memory.ui.theme.LocalMeteorHapticFeedback
import com.meteor.memory.ui.theme.MeteorHapticKind
import com.meteor.memory.ui.theme.MotionTokens

/** The floating bar's own height; its content decides nothing about the surface. */
private val HomeTabBarHeight = 68.dp

/**
 * What the tab content has to leave free at the bottom of the page: the bar,
 * the gap it hangs off the screen edge by, and a little air above it. Content
 * scrolls *under* the bar, so a scroll container that ends with less than this
 * leaves its last item hidden behind it.
 */
private val HomeTabBarInset = HomeTabBarHeight + MeteorSpacing.md + MeteorSpacing.sm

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
    /** The life tab, given the space [HomeTabBarInset] that the floating bar covers. */
    lifeContent: @Composable (Dp) -> Unit,
    /** The diary tab, given the space [HomeTabBarInset] that the floating bar covers. */
    diaryContent: @Composable (Dp) -> Unit,
    animationsEnabled: Boolean = true,
    drawerOrder: List<String> = DEFAULT_DRAWER_ORDER,
    drawerVisibleItems: Set<String> = DEFAULT_DRAWER_VISIBLE_ITEMS,
    drawerFullscreen: Boolean = false,
    onDrawerConfigChanged: (order: List<String>, visibleItems: Set<String>) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val tabStateHolder = rememberSaveableStateHolder()
    var drawerOpen by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = drawerOpen) { drawerOpen = false }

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

    // The page content is the one thing the floating surfaces see through: the
    // bar and the drawer both blur it. With the switch off (or on a device
    // older than Android 12) the state carries no layer and every modifier
    // below is a no-op.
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

        Column(Modifier.fillMaxSize()) {
            HomeHeader(
                appName = appName,
                onOpenSearch = onOpenSearch,
                onOpenSettings = onOpenSettings,
                onOpenDrawer = { drawerOpen = true },
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .meteorBackdropSource(backdrop),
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
                        if (tab == 0) lifeContent(HomeTabBarInset) else diaryContent(HomeTabBarInset)
                    }
                }
            }
        }

        // The bar is a sibling of the page, not the last row of it: it floats over
        // the content, which scrolls underneath and reserves [HomeTabBarInset] of
        // room at its end. Being on top of the content is also what gives the blur
        // something to show.
        HomeTabBar(
            selectedTab = selectedTab,
            onSelect = onSelectTab,
            animationsEnabled = animationsEnabled,
            backdrop = backdrop,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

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
            exit = if (animationsEnabled) {
                fadeOut(MotionTokens.exit())
            } else {
                ExitTransition.None
            },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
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
                .requiredHeight(overlayHeight),
            enter = if (animationsEnabled) {
                slideInHorizontally(animationSpec = MotionTokens.enter()) { -it } +
                    fadeIn(MotionTokens.enter())
            } else {
                EnterTransition.None
            },
            exit = if (animationsEnabled) {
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
                backdrop = backdrop,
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
 * Bottom navigation: a floating bar, 68dp tall, that sits *over* the page.
 *
 * Each tab owns an accent, and the selection is one soft container that glides
 * from tab to tab and takes the selected tab's hue with it, instead of each tab
 * fading its own pill in and out. The glyph and the label inside it follow the
 * same state: colour first, then a small bounce of the glyph, so the selection
 * never depends on telling two hues apart.
 *
 * **Why a card and not a strip.** Every other surface in the app is a rounded,
 * hairline-outlined card on the tinted backdrop; the bar used to be a full-bleed
 * white strip with a divider line on top, which read as a different product. It
 * now uses the same vocabulary ([MeteorRadii.sheet] corners, an
 * `outlineVariant` hairline, `surface` fill) through [MeteorFloatingBar], and
 * the divider is gone — the hairline already separates the bar from the page.
 *
 * The bar hangs clear of the screen edges, so it reads as one more card resting
 * on the page rather than as a strip welded to the bottom.
 */
@Composable
private fun HomeTabBar(
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    animationsEnabled: Boolean,
    backdrop: MeteorBackdropState,
    modifier: Modifier = Modifier,
) {
    val accents = LocalAccents.current
    val tabs = listOf(
        TabSpec(stringResource(R.string.home_tab_life), accents.sky, star = true),
        TabSpec(stringResource(R.string.home_tab_diary), accents.coral, star = false),
    )
    MeteorFloatingBar(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = MeteorSpacing.lg,
                end = MeteorSpacing.lg,
                bottom = MeteorSpacing.md,
            ),
        backdrop = backdrop,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(HomeTabBarHeight),
        ) {
            // Every tab gets the same slot, so the indicator's travel is exact
            // and needs no measurement of the tabs themselves.
            val slotWidth = maxWidth / tabs.size
            val indicatorOffset by animateDpAsState(
                targetValue = slotWidth * selectedTab,
                animationSpec = if (animationsEnabled) MotionTokens.glide() else snap(),
                label = "tab-indicator-offset",
            )
            val indicatorColor by animateColorAsState(
                targetValue = tabs[selectedTab].accent.container,
                animationSpec = if (animationsEnabled) MotionTokens.state() else snap(),
                label = "tab-indicator-color",
            )
            Box(
                Modifier
                    .offset(x = indicatorOffset)
                    .width(slotWidth)
                    .fillMaxHeight()
                    .padding(
                        horizontal = MeteorSpacing.md,
                        vertical = MeteorSpacing.sm,
                    )
                    .clip(RoundedCornerShape(MeteorRadii.card))
                    .background(indicatorColor),
            )
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, tab ->
                    HomeTabItem(
                        label = tab.label,
                        selected = selectedTab == index,
                        accent = tab.accent,
                        star = tab.star,
                        onClick = { onSelect(index) },
                        animationsEnabled = animationsEnabled,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        }
    }
}

/** One bottom-navigation tab: its label, its accent and which glyph it draws. */
private data class TabSpec(val label: String, val accent: Accent, val star: Boolean)

/** The box each tab glyph is drawn in; both paths are normalised to it. */
private val TabGlyphSize = 22.dp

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
    // `Path`s on every frame for the whole ~200 ms the indicator and the glyph are
    // animating — the one moment this bar is redrawing at the display rate.
    val density = LocalDensity.current
    val glyphPath = remember(star, density) {
        val side = with(density) { TabGlyphSize.toPx() }
        if (star) starPath(side, side) else notebookPath(side, side)
    }
    // A `Stroke` is immutable, so it only has to be rebuilt when the density does.
    val glyphStroke = remember(density) {
        Stroke(width = with(density) { 1.8.dp.toPx() }, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }
    Column(
        modifier = modifier
            .selectable(
                selected = selected,
                // No press wash on the tab bar. `selectable` defaults to the
                // global `MeteorPress`, whose wash fills the control's own
                // bounds — and half the bar is a large rounded rectangle, so the
                // feedback showed as a big grey slab taking over the selected
                // side of the bar rather than as a tap on a tab. The indicator
                // and the glyph already answer the tap (colour, then scale), so
                // the selection change is the feedback here.
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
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
            modifier = Modifier.padding(top = 4.dp),
            color = tint,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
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
