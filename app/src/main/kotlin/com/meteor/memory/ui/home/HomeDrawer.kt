package com.meteor.memory.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.meteor.memory.R
import com.meteor.memory.core.ui.MeteorBackdropState
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.core.ui.meteorBackdropBlur
import com.meteor.memory.core.ui.meteorDepth
import com.meteor.memory.feature.calendar.R as CalendarR
import com.meteor.memory.ui.theme.Accent
import com.meteor.memory.ui.theme.MeteorAccents
import com.meteor.memory.ui.theme.LocalAccents
import com.meteor.memory.ui.theme.MotionTokens

/** Every function row is the same height; the drag maths depends on it. */
private val DRAWER_ROW_HEIGHT = 54.dp

/**
 * How much of the panel's own colour sits over the blurred page.
 *
 * The glass first shipped at 86%, which was still too see-through on device:
 * large numerals on the home page read clearly through the navigation labels.
 * 92% keeps the frosted colour shift visible while the labels win the contrast.
 * Below Android 12, or with blur switched off, the panel is fully opaque.
 */
private const val DRAWER_GLASS_ALPHA = 0.92f

/**
 * The accent each drawer entry is tinted with.
 *
 * Colour here is identity, not decoration: the palette's six roles are handed
 * out so that no two neighbouring entries share a hue, which lets the drawer be
 * scanned by colour as well as by label. The mapping is fixed rather than
 * positional, so reordering the drawer never re-tints a feature.
 */
private fun DrawerItem.accent(accents: MeteorAccents): Accent = when (this) {
    DrawerItem.QUESTIONS -> accents.amber
    DrawerItem.ALBUM -> accents.sky
    DrawerItem.PEOPLE -> accents.coral
    DrawerItem.AI -> accents.iris
    DrawerItem.SEARCH -> accents.teal
}

/**
 * 首页左侧功能抽屉（ADR-071）：点顶部「Meteor」滑出。
 *
 * 它不替换首页已有的快捷入口，只做一个「功能总入口」：每日一问的总览、
 * 相册、人际关系、AI、搜索、设置都在这里。面板本身不含导航，只把点击
 * 交给宿主的回调；关闭由 [onClose] 与遮罩负责。
 *
 * 侧边栏自己的可见性与顺序由 [DrawerReorderState] 持有（1.7.6）：长按任意
 * 功能可以隐藏它、进入拖动排序，或打开「管理功能」勾选；设置入口固定在底部，
 * 不参与这些操作。排序模式是抽屉的编辑态，拖动的几何计算与落盘时机都在
 * `DrawerReorder.kt` 里，这个文件只负责画。
 *
 * 视觉与首页一致：面板用主题底色加一层当前配色的淡染（[drawerPanelTint]），
 * 右侧 24dp 圆角，40dp 浅色图标方块。
 */
@Composable
internal fun HomeDrawer(
    versionName: String,
    onOpenQuestions: () -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenPeople: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAi: (() -> Unit)?,
    onClose: () -> Unit,
    onDrawerConfigChanged: (order: List<String>, visibleItems: Set<String>) -> Unit,
    modifier: Modifier = Modifier,
    drawerOrder: List<String> = DEFAULT_DRAWER_ORDER,
    drawerVisibleItems: Set<String> = DEFAULT_DRAWER_VISIBLE_ITEMS,
    /** How far the full-bleed surface escapes the host's safe-area padding. */
    contentTopInset: Dp = 0.dp,
    contentBottomInset: Dp = 0.dp,
    /**
     * True while the status bar is hidden: the panel is already flush with the
     * window top, so a rounded top corner plus a shadow would draw a seam
     * across an otherwise seamless panel. Square it off instead of growing the
     * panel (see the 1.7.6 design note).
     */
    seamlessTop: Boolean = false,
    animationsEnabled: Boolean = true,
    /**
     * The home page's backdrop state: with the blur on, the panel becomes glass
     * over the page it slides across instead of an opaque slab.
     */
    backdrop: MeteorBackdropState? = null,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val accents = LocalAccents.current
    val rowHeightPx = with(density) { DRAWER_ROW_HEIGHT.toPx() }
    // The dragged row is lifted inside its own graphics layer instead of getting
    // a separate shadow modifier: the elevation is part of the per-frame layer
    // update, so it appears and disappears with the drag without re-laying out.
    val draggedRowShape = remember { RoundedCornerShape(14.dp) }
    val draggedRowElevationPx = with(density) { 8.dp.toPx() }

    val reorder = rememberDrawerReorderState(
        persistedOrder = drawerOrder,
        persistedVisibleItems = drawerVisibleItems,
        aiAvailable = onOpenAi != null,
        onPersist = onDrawerConfigChanged,
    )
    val listState = rememberLazyListState()
    var menuForId by remember { mutableStateOf<String?>(null) }
    var manageOpen by rememberSaveable { mutableStateOf(false) }

    val aiAvailable = onOpenAi != null
    val rows = reorder.displayedIds().mapNotNull(DrawerItem::fromId)
    val allItems = remember(reorder.order, aiAvailable) {
        reorder.order.mapNotNull(DrawerItem::fromId)
            .filter { item -> item != DrawerItem.AI || aiAvailable }
    }

    fun open(item: DrawerItem) {
        when (item) {
            DrawerItem.QUESTIONS -> onOpenQuestions()
            DrawerItem.ALBUM -> onOpenAlbum()
            DrawerItem.PEOPLE -> onOpenPeople()
            DrawerItem.AI -> onOpenAi?.invoke()
            DrawerItem.SEARCH -> onOpenSearch()
        }
    }

    fun startSorting() {
        menuForId = null
        reorder.startSorting()
    }

    // Back leaves the reorder mode first, so a gesture can never be lost by
    // closing the whole drawer.
    BackHandler(enabled = reorder.sorting) { reorder.finishSorting() }

    val panelShape = RoundedCornerShape(
        topEnd = if (seamlessTop) 0.dp else 24.dp,
        bottomEnd = 24.dp,
    )
    // Glass only when there is a blurred backdrop to look through; otherwise the
    // panel stays the opaque sheet it has always been.
    val glass = backdrop?.active == true
    Surface(
        modifier = modifier
            .width(300.dp)
            .fillMaxHeight()
            // The panel floats above the page it slides over, so it takes the top
            // rung of the ladder. A fullscreen drawer has no page left to float
            // over and stays flat, exactly as its old zero elevation did.
            .meteorDepth(
                level = if (seamlessTop) MeteorDepthLevel.Flat else MeteorDepthLevel.Floating,
                shape = panelShape,
                tint = accents.sky.base,
            )
            // After `meteorDepth` and before Surface's own fill, like every other
            // floating surface: the backdrop is cut to the panel's outline and
            // the panel's colour is painted over it.
            .then(
                if (glass) {
                    Modifier
                        .clip(panelShape)
                        .meteorBackdropBlur(backdrop!!)
                } else {
                    Modifier
                },
            ),
        shape = panelShape,
        // 面板与页面同底色，而不是卡片那种纯白：侧边栏盖在首页之上，用页面的
        // 底色才像「从页面里滑出来的一层」，不像贴上去的另一块白板。开启模糊时
        // 底色转为半透明，让身后那一页模糊后透上来。
        color = if (glass) {
            MaterialTheme.colorScheme.background.copy(alpha = DRAWER_GLASS_ALPHA)
        } else {
            MaterialTheme.colorScheme.background
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                // 淡染画在内容底下：Surface 已经按面板形状裁剪，所以渐变不会溢出圆角。
                .drawerPanelTint(accents)
                .padding(
                    start = 20.dp,
                    end = 16.dp,
                    top = 16.dp + contentTopInset,
                    bottom = 16.dp + contentBottomInset,
                ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                AnimatedContent(
                    targetState = reorder.sorting,
                    transitionSpec = {
                        if (animationsEnabled) {
                            fadeIn(MotionTokens.enter()) togetherWith fadeOut(MotionTokens.exit())
                        } else {
                            androidx.compose.animation.EnterTransition.None togetherWith
                                androidx.compose.animation.ExitTransition.None
                        }
                    },
                    label = "drawer-header-action",
                ) { sorting ->
                    if (sorting) {
                        DrawerSortDoneButton(onClick = { reorder.finishSorting() })
                    } else {
                        CloseButton(onClick = onClose)
                    }
                }
            }
            Crossfade(
                targetState = reorder.sorting,
                animationSpec = MotionTokens.enter(),
                label = "drawer-subtitle",
            ) { sorting ->
                Text(
                    text = stringResource(
                        if (sorting) R.string.home_drawer_sort_hint else R.string.home_drawer_tagline,
                    ),
                    modifier = Modifier.padding(top = 2.dp),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 22.dp)
                    // The gesture lives on the list, not on a row: LazyColumn
                    // disposes and re-creates a row's composition when its index
                    // changes, which would cancel a row-owned drag on the first
                    // swap. A container-level gesture survives every swap.
                    .then(
                        if (reorder.sorting) {
                            Modifier.drawerReorderDrag(
                                state = reorder,
                                listState = listState,
                                rowHeightPx = rowHeightPx,
                                animationsEnabled = animationsEnabled,
                                onGrab = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                            )
                        } else {
                            Modifier
                        },
                    ),
                // While sorting the finger belongs to the drag gesture, not to
                // the list: a five-row drawer never needs scrolling anyway.
                userScrollEnabled = !reorder.sorting,
            ) {
                item(key = "section") {
                    Text(
                        text = stringResource(R.string.home_drawer_section),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.size(6.dp))
                }

                items(items = rows, key = { item -> item.id }) { item ->
                    val dragging = reorder.drag?.id == item.id
                    val clickRow: (() -> Unit)? = if (reorder.sorting) null else ({ open(item) })
                    // Lifting and dropping the dragged row is animated rather
                    // than switched: the value is read inside the layer block,
                    // so the transition repaints one row without recomposing.
                    val lift = remember { Animatable(0f) }
                    LaunchedEffect(dragging) {
                        lift.animateTo(
                            targetValue = if (dragging) 1f else 0f,
                            animationSpec = if (animationsEnabled) {
                                MotionTokens.state()
                            } else {
                                snap()
                            },
                        )
                    }

                    Box(
                        modifier = Modifier
                            // Every row glides to the slot a drag made room in,
                            // except the dragged row itself: it is placed by its
                            // own translation, and letting the list animate its
                            // slot as well would make it hop.
                            .animateItem(
                                fadeInSpec = if (animationsEnabled) MotionTokens.enter<Float>() else null,
                                placementSpec = if (animationsEnabled && !dragging) {
                                    MotionTokens.item<IntOffset>()
                                } else {
                                    null
                                },
                                fadeOutSpec = if (animationsEnabled) MotionTokens.exit<Float>() else null,
                            )
                            // The dragged row is drawn above its neighbours, and
                            // its offset is read inside the layer block: a moving
                            // finger then only re-draws that one row instead of
                            // recomposing the list.
                            .zIndex(if (dragging) 1f else 0f)
                            .graphicsLayer {
                                translationY = if (dragging) reorder.dragOffsetPx else 0f
                                val liftAmount = lift.value
                                scaleX = 1f + 0.02f * liftAmount
                                scaleY = 1f + 0.02f * liftAmount
                                shadowElevation = draggedRowElevationPx * liftAmount
                                shape = draggedRowShape
                            },
                    ) {
                        DrawerRow(
                            label = stringResource(item.labelRes),
                            hint = stringResource(item.hintRes),
                            onClick = clickRow,
                            onLongClick = if (reorder.sorting) {
                                null
                            } else {
                                {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuForId = item.id
                                }
                            },
                            elevated = dragging,
                            trailing = if (reorder.sorting) {
                                { DrawerDragHandle(animationsEnabled = animationsEnabled) }
                            } else {
                                null
                            },
                            accent = item.accent(accents),
                        ) { DrawerGlyph(item, tint = item.accent(accents).base) }

                        DrawerItemMenu(
                            expanded = menuForId == item.id,
                            onDismiss = { menuForId = null },
                            onHide = {
                                menuForId = null
                                reorder.hide(item.id)
                            },
                            onSort = { startSorting() },
                            onManage = {
                                menuForId = null
                                manageOpen = true
                            },
                        )
                    }
                }

                if (rows.isEmpty()) {
                    item(key = "empty") {
                        EmptyDrawerState(
                            onManage = { manageOpen = true },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            // Pinned footer: settings never scrolls with the list above, so its
            // position cannot change when items are added, hidden or reordered.
            Spacer(Modifier.size(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.size(12.dp))
            DrawerRow(
                label = stringResource(CalendarR.string.calendar_open_settings),
                hint = stringResource(R.string.home_drawer_settings_hint),
                onClick = onOpenSettings,
                accent = accents.sage,
            ) { SettingsGlyph(tint = accents.sage.base) }

            Text(
                text = stringResource(R.string.home_drawer_version, versionName),
                modifier = Modifier.padding(start = 8.dp, top = 10.dp),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (manageOpen) {
        DrawerManageDialog(
            items = allItems,
            selected = reorder.visibleItems,
            animationsEnabled = animationsEnabled,
            onCancel = { manageOpen = false },
            onConfirm = { updated ->
                manageOpen = false
                reorder.setVisible(updated)
            },
        )
    }
}

/**
 * The panel's wash: a soft falloff of the active palette's own pastels.
 *
 * The panel used to be plain `surface`, which is the same white under all six
 * light palettes, so a drawer opened over a tinted page read as a separate
 * product. This tints it with the palette instead, and because the hues come
 * from [LocalAccents] it follows a palette switch, Material You and 动态流光
 * without this file knowing any of them.
 *
 * Same three rules as every other decoration (§15.1.3): it carries no meaning
 * and so gets no semantics node, it takes its colour from the theme, and it
 * never draws an opaque colour — the brightest stop stays well under opaque, so
 * text contrast is still decided by the surface underneath.
 *
 * Static: there is no clock, so an open drawer costs nothing per frame.
 */
private fun Modifier.drawerPanelTint(accents: MeteorAccents): Modifier = drawBehind {
    val w = size.width
    val h = size.height
    // 顶部由主色相向下淡出：与首页极光顶部偏冷的那一团同向，抽屉滑出时像从页面里
    // 拉出来的一层，而不是盖上去的一块板。
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                accents.sky.container.copy(alpha = 0.55f),
                accents.sky.container.copy(alpha = 0f),
            ),
            startY = 0f,
            endY = h * 0.55f,
        ),
    )
    // 底部一抹暖色相与顶部呼应，也给固定在底部的设置行一点层次。
    val warmCenter = Offset(w * 0.1f, h)
    val warmRadius = maxOf(w, h) * 0.7f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                accents.coral.container.copy(alpha = 0.42f),
                accents.coral.container.copy(alpha = 0f),
            ),
            center = warmCenter,
            radius = warmRadius,
        ),
        radius = warmRadius,
        center = warmCenter,
    )
}

@Composable
private fun DrawerItemMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onHide: () -> Unit,
    onSort: () -> Unit,
    onManage: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        offset = DpOffset(12.dp, 0.dp),
        modifier = Modifier.widthIn(min = 172.dp),
        shape = RoundedCornerShape(20.dp),
    ) {
        DrawerMenuEntry(
            labelRes = R.string.home_drawer_action_hide,
            glyph = { HideGlyph() },
            onClick = onHide,
        )
        DrawerMenuEntry(
            labelRes = R.string.home_drawer_action_sort,
            glyph = { SortGlyph() },
            onClick = onSort,
        )
        DrawerMenuEntry(
            labelRes = R.string.home_drawer_action_manage,
            glyph = { ManageGlyph() },
            onClick = onManage,
        )
    }
}

@Composable
private fun DrawerMenuEntry(
    labelRes: Int,
    glyph: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { glyph() }
        Text(
            text = stringResource(labelRes),
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun EmptyDrawerState(
    onManage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = stringResource(R.string.home_drawer_empty),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(
            onClick = onManage,
            modifier = Modifier.padding(top = 4.dp),
        ) {
            Text(
                text = stringResource(R.string.home_drawer_action_manage),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

/**
 * 「管理功能」勾选面板：全部功能都在，勾上的才显示；确定后才落盘，取消保持
 * 原样。用应用自己的圆角与配色，不跟随平台复选框样式之外的东西。
 */
@Composable
private fun DrawerManageDialog(
    items: List<DrawerItem>,
    selected: Set<String>,
    animationsEnabled: Boolean,
    onCancel: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    var draft by remember { mutableStateOf(selected) }
    val visibleState = remember { MutableTransitionState(false).apply { targetState = true } }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 30.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                visibleState = visibleState,
                enter = if (animationsEnabled) {
                    fadeIn(MotionTokens.enter()) +
                        scaleIn(initialScale = 0.94f, animationSpec = MotionTokens.enter())
                } else {
                    androidx.compose.animation.EnterTransition.None
                },
            ) {
                Surface(
                    modifier = Modifier.meteorDepth(
                        level = MeteorDepthLevel.Floating,
                        shape = RoundedCornerShape(22.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    ),
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(Modifier.fillMaxWidth().padding(top = 22.dp)) {
                        Text(
                            text = stringResource(R.string.home_drawer_manage_title),
                            modifier = Modifier.padding(horizontal = 20.dp),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.home_drawer_manage_note),
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(
                            modifier = Modifier
                                .heightIn(max = 336.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(top = 12.dp),
                        ) {
                            items.forEach { item ->
                                val checked = item.id in draft
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .toggleable(
                                            value = checked,
                                            role = Role.Checkbox,
                                            onValueChange = { nowChecked ->
                                                draft = if (nowChecked) {
                                                    draft + item.id
                                                } else {
                                                    draft - item.id
                                                }
                                            },
                                        )
                                        .heightIn(min = 48.dp)
                                        .padding(horizontal = 20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ManageCheckMark(checked = checked)
                                    Text(
                                        text = stringResource(item.labelRes),
                                        modifier = Modifier.padding(start = 14.dp),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.size(6.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(onClick = onCancel) {
                                Text(
                                    text = stringResource(R.string.home_drawer_manage_cancel),
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { onConfirm(draft) }) {
                                Text(
                                    text = stringResource(R.string.home_drawer_manage_confirm),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManageCheckMark(checked: Boolean) {
    val fill by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.primary
        } else {
            Color.Transparent
        },
        animationSpec = MotionTokens.state(),
        label = "manage-check-fill",
    )
    val outline = MaterialTheme.colorScheme.outline
    Canvas(Modifier.size(22.dp)) {
        val radius = CornerRadius(6.dp.toPx())
        val mark = androidx.compose.ui.geometry.Size(size.width, size.height)
        drawRoundRect(color = fill, size = mark, cornerRadius = radius)
        drawRoundRect(
            color = if (checked) fill else outline,
            size = mark,
            cornerRadius = radius,
            style = Stroke(width = 1.6.dp.toPx()),
        )
        if (checked) {
            val unit = size.width / 22f
            val tick = Path().apply {
                moveTo(5.5f * unit, 11.5f * unit)
                lineTo(9.3f * unit, 15.3f * unit)
                lineTo(16.5f * unit, 7.5f * unit)
            }
            drawPath(
                path = tick,
                color = Color.White,
                style = Stroke(
                    width = 2.1f * unit,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

/**
 * One drawer row. [onClick] is null in reorder mode: the row is not a button
 * then, the list-level drag gesture owns the pointer instead.
 */
@Composable
private fun DrawerRow(
    label: String,
    hint: String,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
    elevated: Boolean = false,
    accent: Accent? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    icon: @Composable () -> Unit,
) {
    val clickModifier = if (onClick == null) {
        Modifier
    } else if (onLongClick != null) {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    } else {
        Modifier.clickable(onClick = onClick)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(DRAWER_ROW_HEIGHT)
            .clip(RoundedCornerShape(14.dp))
            .then(clickModifier)
            .background(
                if (elevated) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    Color.Transparent
                },
            )
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(accent?.container ?: MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(22.dp)) { icon() }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = label,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = hint,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

@Composable
private fun CloseButton(onClick: () -> Unit) {
    val label = stringResource(R.string.home_drawer_close)
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(16.dp)) {
            val unit = size.minDimension / 16f
            val stroke = 1.6f * unit
            drawLine(
                color = tint,
                start = Offset(3f * unit, 3f * unit),
                end = Offset(13f * unit, 13f * unit),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = tint,
                start = Offset(13f * unit, 3f * unit),
                end = Offset(3f * unit, 13f * unit),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun HideGlyph() {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(20.dp)) {
        val stroke = 1.6.dp.toPx()
        val unit = size.width / 20f
        val eye = Path().apply {
            moveTo(1.5f * unit, 10f * unit)
            cubicTo(5f * unit, 3.6f * unit, 15f * unit, 3.6f * unit, 18.5f * unit, 10f * unit)
            cubicTo(15f * unit, 16.4f * unit, 5f * unit, 16.4f * unit, 1.5f * unit, 10f * unit)
            close()
        }
        drawPath(eye, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(tint, radius = 2.4f * unit, center = Offset(10f * unit, 10f * unit), style = Stroke(width = stroke))
        drawLine(
            color = tint,
            start = Offset(3.5f * unit, 17f * unit),
            end = Offset(16.5f * unit, 3f * unit),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun SortGlyph() {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(20.dp)) {
        val stroke = 1.6.dp.toPx()
        val unit = size.width / 20f
        listOf(5f, 10f, 15f).forEachIndexed { index, y ->
            val end = if (index == 1) 16f else 12f
            drawLine(
                color = tint,
                start = Offset(3f * unit, y * unit),
                end = Offset(end * unit, y * unit),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun ManageGlyph() {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(20.dp)) {
        val stroke = 1.6.dp.toPx()
        val unit = size.width / 20f
        fun line(x1: Float, x2: Float, y: Float) = drawLine(
            color = tint,
            start = Offset(x1 * unit, y * unit),
            end = Offset(x2 * unit, y * unit),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        line(2f, 12f, 6f)
        line(15f, 18f, 6f)
        line(2f, 5f, 14f)
        line(8f, 18f, 14f)
        drawCircle(tint, radius = 1.9f * unit, center = Offset(13.5f * unit, 6f * unit), style = Stroke(width = stroke))
        drawCircle(tint, radius = 1.9f * unit, center = Offset(6.5f * unit, 14f * unit), style = Stroke(width = stroke))
    }
}

// --- 图标：全部用 Canvas 画，避免给 :app 引入 material-icons ----------------

@Composable
private fun DrawerGlyph(item: DrawerItem, tint: Color) {
    when (item) {
        DrawerItem.QUESTIONS -> QuestionGlyph(tint)
        DrawerItem.ALBUM -> AlbumGlyph(tint)
        DrawerItem.PEOPLE -> PeopleGlyph(tint)
        DrawerItem.AI -> SparkGlyph(tint)
        DrawerItem.SEARCH -> SearchGlyph(tint)
    }
}

@Composable
private fun QuestionGlyph(tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        val unit = size.width / 24f
        val bubble = Path().apply {
            moveTo(7f * unit, 3.5f * unit)
            lineTo(17f * unit, 3.5f * unit)
            cubicTo(
                19f * unit, 3.5f * unit,
                20.5f * unit, 5f * unit,
                20.5f * unit, 7f * unit,
            )
            lineTo(20.5f * unit, 13f * unit)
            cubicTo(
                20.5f * unit, 15f * unit,
                19f * unit, 16.5f * unit,
                17f * unit, 16.5f * unit,
            )
            lineTo(11f * unit, 16.5f * unit)
            lineTo(7.5f * unit, 20f * unit)
            lineTo(7.5f * unit, 16.5f * unit)
            lineTo(7f * unit, 16.5f * unit)
            cubicTo(
                5f * unit, 16.5f * unit,
                3.5f * unit, 15f * unit,
                3.5f * unit, 13f * unit,
            )
            lineTo(3.5f * unit, 7f * unit)
            cubicTo(
                3.5f * unit, 5f * unit,
                5f * unit, 3.5f * unit,
                7f * unit, 3.5f * unit,
            )
            close()
        }
        drawPath(
            path = bubble,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        val hook = Path().apply {
            moveTo(9.2f * unit, 8f * unit)
            cubicTo(
                9.2f * unit, 6.4f * unit,
                10.4f * unit, 5.6f * unit,
                12f * unit, 5.6f * unit,
            )
            cubicTo(
                13.6f * unit, 5.6f * unit,
                14.8f * unit, 6.5f * unit,
                14.8f * unit, 8f * unit,
            )
            cubicTo(
                14.8f * unit, 10f * unit,
                12f * unit, 10.2f * unit,
                12f * unit, 12.4f * unit,
            )
        }
        drawPath(path = hook, color = tint, style = Stroke(width = stroke, cap = StrokeCap.Round))
        drawCircle(color = tint, radius = 0.95f * unit, center = Offset(12f * unit, 14.4f * unit))
    }
}

@Composable
private fun AlbumGlyph(tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        val unit = size.width / 24f
        drawRoundRect(
            color = tint,
            topLeft = Offset(7.5f * unit, 3f * unit),
            size = Size(13f * unit, 12.5f * unit),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.5f * unit),
            style = Stroke(width = stroke),
        )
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
private fun SparkGlyph(tint: Color) {
    Canvas(Modifier.size(22.dp)) {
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

@Composable
private fun SearchGlyph(tint: Color) {
    Canvas(Modifier.size(22.dp)) {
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
private fun SettingsGlyph(tint: Color) {
    Canvas(Modifier.size(22.dp)) {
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
