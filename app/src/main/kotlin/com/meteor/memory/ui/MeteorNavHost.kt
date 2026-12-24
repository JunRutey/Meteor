package com.meteor.memory.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.meteor.memory.BuildConfig
import com.meteor.memory.R
import com.meteor.memory.core.storage.MediaKind
import com.meteor.memory.core.storage.MediaRef
import com.meteor.memory.core.storage.RecordType
import com.meteor.memory.feature.ai.AiPersonChip
import com.meteor.memory.feature.ai.AiScreen
import com.meteor.memory.feature.ai.AiSettingsScreen
import com.meteor.memory.feature.ai.AiSettingsSummary
import com.meteor.memory.feature.ai.AiUsageScreen
import com.meteor.memory.feature.ai.R as AiR
import com.meteor.memory.feature.ai.AiSkillChip
import com.meteor.memory.feature.ai.PersonaScreen
import com.meteor.memory.feature.ai.aiProviderLabel
import com.meteor.memory.feature.calendar.CalendarScreen
import com.meteor.memory.feature.gallery.GalleryScreen
import com.meteor.memory.feature.gallery.MediaViewerScreen
import com.meteor.memory.feature.gallery.R as GalleryR
import com.meteor.memory.feature.people.PeopleListScreen
import com.meteor.memory.feature.people.PeopleRow
import com.meteor.memory.feature.people.PersonDetailScreen
import com.meteor.memory.feature.people.PersonEditScreen
import com.meteor.memory.feature.people.PersonRecordRow
import com.meteor.memory.feature.question.QuestionComposeScreen
import com.meteor.memory.feature.question.QuestionDetailScreen
import com.meteor.memory.feature.question.QuestionListScreen
import com.meteor.memory.feature.media.MediaPickerScreen
import com.meteor.memory.feature.media.PickedMedia
import com.meteor.memory.feature.settings.AppearanceSettingsScreen
import com.meteor.memory.feature.settings.MediaPickerMode
import com.meteor.memory.feature.settings.NotificationSettingsScreen
import com.meteor.memory.feature.settings.SettingsScreen
import com.meteor.memory.feature.settings.UpdateChannel
import com.meteor.memory.feature.settings.R as SettingsR
import com.meteor.memory.ui.about.AboutScreen
import com.meteor.memory.ui.about.ALIPAY_DONATE_URL
import com.meteor.memory.ui.about.ChangelogScreen
import com.meteor.memory.ui.about.ChangelogVersionScreen
import com.meteor.memory.ui.about.DISCUSSIONS_URL
import com.meteor.memory.ui.about.DonateScreen
import com.meteor.memory.ui.about.FeedbackScreen
import com.meteor.memory.ui.about.ISSUES_URL
import com.meteor.memory.ui.about.REPOSITORY_URL
import com.meteor.memory.ui.about.SUPPORT_EMAIL
import com.meteor.memory.ui.about.mailtoUrl
import com.meteor.memory.ui.ai.AiBlocked
import com.meteor.memory.ui.ai.AiViewModel
import com.meteor.memory.ui.ai.PersonaViewModel
import com.meteor.memory.ui.ai.aiUsageTotals
import com.meteor.memory.ui.backup.BackupActions
import com.meteor.memory.ui.calendar.CalendarViewModel
import com.meteor.memory.ui.diagnostics.StorageDiagnosticsScreen
import com.meteor.memory.ui.diary.DiaryEditScreen
import com.meteor.memory.ui.diary.DiaryEditViewModel
import com.meteor.memory.ui.diary.DiaryPreviewScreen
import com.meteor.memory.ui.diary.DiaryPreviewViewModel
import com.meteor.memory.ui.gallery.GalleryViewModel
import com.meteor.memory.ui.gallery.MediaViewerViewModel
import com.meteor.memory.ui.home.DEFAULT_DRAWER_ORDER
import com.meteor.memory.ui.home.DEFAULT_DRAWER_VISIBLE_ITEMS
import com.meteor.memory.ui.home.HomeTabsScreen
import com.meteor.memory.ui.life.BirthDateSettingsScreen
import com.meteor.memory.ui.life.LifeClockScreen
import com.meteor.memory.ui.life.LifeViewModel
import com.meteor.memory.ui.log.LogActions
import com.meteor.memory.ui.people.PeopleViewModel
import com.meteor.memory.ui.people.PersonDetailViewModel
import com.meteor.memory.ui.people.PersonEditViewModel
import com.meteor.memory.ui.question.QuestionComposeViewModel
import com.meteor.memory.ui.question.QuestionDetailViewModel
import com.meteor.memory.ui.question.QuestionListViewModel
import com.meteor.memory.ui.question.QuestionOpenEntryPoint
import com.meteor.memory.ui.search.SearchScreen
import com.meteor.memory.ui.search.SearchViewModel
import com.meteor.memory.ui.settings.AiTestState
import com.meteor.memory.ui.settings.SettingsViewModel
import com.meteor.memory.ui.theme.MotionTokens
import com.meteor.memory.ui.theme.LocalMeteorHapticFeedback
import com.meteor.memory.ui.theme.MeteorHapticKind
import com.meteor.memory.ui.decor.BackdropVariant
import com.meteor.memory.ui.decor.MeteorBackdrop
import com.meteor.memory.ui.theme.rememberPaletteOptions
import com.meteor.memory.update.UpdateError
import com.meteor.memory.update.UpdateState
import com.meteor.memory.update.isPrereleaseVersionName
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private const val ROUTE_SETTINGS = "settings"

/**
 * The primary destinations use a shared fade-through transition. Settings
 * detail pages are the only destinations that slide laterally. All durations
 * and easings come from [MotionTokens] so every screen moves on one scale.
 *
 * A fade-through is sequential, not a cross-fade: most destinations leave their
 * page transparent so the shared aurora shows through, and two transparent
 * pages fading at once expose one another's text (settings over the home page
 * was the reported case). The outgoing page therefore clears first and only
 * then the incoming one fades in, after [MotionTokens.pageOut]'s duration.
 */
private const val SETTINGS_ENTER_SCALE = 0.97f
private const val ROUTE_BIRTH_DATE = "settings/birth-date"
private const val ROUTE_SETTINGS_APPEARANCE = "settings/appearance"
private const val ROUTE_SETTINGS_NOTIFICATIONS = "settings/notifications"
private const val ROUTE_AI_SETTINGS = "settings/ai"
private const val ROUTE_AI_USAGE = "settings/ai/usage"
private const val ROUTE_DIARY_EDIT = "diary/edit"
private const val ROUTE_DIARY_VIEW = "diary/view/{date}"
private const val ROUTE_ABOUT = "about"
private const val ROUTE_ABOUT_DONATE = "about/donate"
private const val ROUTE_ABOUT_FEEDBACK = "about/feedback"
private const val ROUTE_ABOUT_CHANGELOG = "about/changelog"
private const val ROUTE_ABOUT_CHANGELOG_VERSION = "about/changelog/{version}"
private const val ARG_CHANGELOG_VERSION = "version"
private const val ARG_LEGACY_TOKEN = "token"
private const val ROUTE_CHATS = "chats"
private const val ROUTE_DIAGNOSTICS = "diagnostics"
private const val ROUTE_SEARCH = "search"
private const val ROUTE_CALENDAR = "calendar"
private const val ROUTE_PEOPLE = "people"
private const val ROUTE_PERSON = "people/{personId}"
private const val ROUTE_PERSON_EDIT = "people/{personId}/edit"
// 相册总入口（ADR-065）：媒体与导入文件同一个网格，不再有独立的「记录」页。
// date 为可选查询参数：日历入口可带 ?date= 过滤到某天。
private const val ROUTE_ALBUM = "album?date={date}"
// 统一媒体查看器；ref 是完整 meteor://media/<id> 或旧 meteor://image/<token>，Uri.encode 传输。
private const val ROUTE_MEDIA = "media/{ref}"
// 独立的内置媒体选择器（ADR-059）：不在编辑页上叠加，选完把媒体 id 回传给上一个页面。
private const val ROUTE_MEDIA_PICKER = "media-picker?person={person}&kinds={kinds}"
private const val ARG_MEDIA_PICKER_PERSON = "person"
private const val ARG_MEDIA_PICKER_KINDS = "kinds"
private const val MEDIA_PICKER_RESULT = "media_picker_result"
// 旧深链，保留兼容：gallery?date= 与 gallery/{token} 内部重定向到新路由。
private const val ROUTE_GALLERY = "gallery?date={date}"
private const val ROUTE_IMAGE = "gallery/{token}"
private const val ROUTE_AI = "ai?personId={personId}"
private const val ROUTE_PERSONA = "ai/persona/{personId}"
// 每日一问（ADR-068 / ADR-070）：列表、按天新建/补写、单条详情。
private const val ROUTE_QUESTIONS = "questions"
private const val ROUTE_QUESTION_NEW = "questions/new?date={date}"
private const val ROUTE_QUESTION = "questions/{questionId}"
private const val ARG_QUESTION_DATE = "date"

/** Read-only preview of the diary written for [date]. */
private fun diaryViewRoute(date: LocalDate): String = "diary/view/$date"

/** 每日一问详情页：与 [ROUTE_QUESTION] 的模板一一对应。 */
private fun questionRoute(questionId: String): String = "questions/$questionId"

/**
 * 提问页（ADR-070）：[date] 为空表示今天，非空表示按那一天归档。
 *
 * 路由模板带一个可缺省的 query，所以这里要区分「不带参数」与「带日期」两种写法；
 * 不能直接把 null 拼进 URL。
 */
private fun questionComposeRoute(date: LocalDate? = null): String =
    if (date == null) "questions/new" else "questions/new?date=$date"

private fun changelogVersionRoute(number: String): String =
    "$ROUTE_ABOUT_CHANGELOG/${Uri.encode(number)}"

private val MAIN_FADE_ROUTES = setOf(
    ROUTE_SETTINGS,
    ROUTE_SEARCH,
    ROUTE_GALLERY,
    ROUTE_CHATS,
    ROUTE_ALBUM,
    ROUTE_PEOPLE,
    ROUTE_AI,
    ROUTE_QUESTIONS,
    ROUTE_QUESTION_NEW,
    ROUTE_QUESTION,
)

private fun usesMainFadeTransition(route: String?): Boolean = route != null && route in MAIN_FADE_ROUTES

/** Settings root or any second/third-level settings page. */
private fun isSettingsRoute(route: String?): Boolean =
    route == ROUTE_SETTINGS || route?.startsWith("$ROUTE_SETTINGS/") == true

/**
 * The incoming half of a fade-through. It stays fully transparent for
 * [MotionTokens.pageOut]'s duration so the outgoing page can fade to the shared
 * coloured background on its own; only then does it start to appear.
 */
private fun sequentialPageEnter(): EnterTransition =
    fadeIn(MotionTokens.pageIn<Float>(delayMillis = MotionTokens.Short4))

/** The outgoing half: fades to the shared coloured background, never onto a sibling page. */
private fun sequentialPageExit(): ExitTransition =
    fadeOut(MotionTokens.pageOut())

private fun fadeThroughEnterTransition(): EnterTransition =
    sequentialPageEnter() +
        scaleIn(
            initialScale = SETTINGS_ENTER_SCALE,
            animationSpec = MotionTokens.pageIn<Float>(delayMillis = MotionTokens.Short4),
        )

private fun fadeThroughExitTransition(): ExitTransition =
    sequentialPageExit()

private fun Context.openInBrowser(url: String, failureMessage: String? = null) {
    val opened = runCatching {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
    if (!opened && failureMessage != null) {
        Toast.makeText(this, failureMessage, Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun updateStatusText(state: UpdateState): String = when (state) {
    UpdateState.Idle -> stringResource(SettingsR.string.settings_update_idle)
    UpdateState.Checking -> stringResource(SettingsR.string.settings_update_checking)
    UpdateState.UpToDate -> stringResource(SettingsR.string.settings_update_current)
    is UpdateState.Available ->
        if (state.isGraduation) {
            stringResource(SettingsR.string.settings_update_graduation_body, state.versionName)
        } else if (state.isRollback) {
            stringResource(SettingsR.string.settings_update_rollback_body, state.versionName)
        } else {
            stringResource(
                SettingsR.string.settings_update_available_body,
                versionLabel(state.versionName, state.channel == UpdateChannel.PRERELEASE),
            )
        }
    is UpdateState.Downloading ->
        stringResource(
            SettingsR.string.settings_update_downloading,
            versionLabel(state.versionName, isPrereleaseVersionName(state.versionName)),
        )
    is UpdateState.ReadyToInstall ->
        stringResource(
            SettingsR.string.settings_update_ready,
            versionLabel(state.versionName, isPrereleaseVersionName(state.versionName)),
        )
    is UpdateState.InstallPermissionRequired ->
        stringResource(SettingsR.string.settings_update_install_permission)
    is UpdateState.Failed -> when (state.reason) {
        UpdateError.NETWORK -> stringResource(SettingsR.string.settings_update_error_network)
        UpdateError.INVALID_RELEASE -> stringResource(SettingsR.string.settings_update_error_release)
        UpdateError.NO_APK -> stringResource(SettingsR.string.settings_update_error_asset)
        UpdateError.DOWNLOAD -> stringResource(SettingsR.string.settings_update_error_download)
        UpdateError.CHECKSUM -> stringResource(SettingsR.string.settings_update_error_checksum)
        UpdateError.INSTALL -> stringResource(SettingsR.string.settings_update_error_install)
    }
}

/**
 * `1.8.1-rc.82.ec8c49e` on its own means little to most people, and on the
 * prerelease channel every build is one. Naming the series keeps the settings
 * row honest about why the version it offers is not a release number.
 */
@Composable
private fun versionLabel(versionName: String, prerelease: Boolean): String =
    if (prerelease) {
        stringResource(
            SettingsR.string.settings_update_prerelease_version,
            versionName,
            stringResource(SettingsR.string.settings_update_channel_prerelease_suffix),
        )
    } else {
        versionName
    }

@Composable
private fun LifeTab(
    viewModel: LifeViewModel,
    onOpenBirthDate: () -> Unit,
    contentBottomInset: Dp,
) {
    // Collected here, not at the route level: the once-per-second tick otherwise
    // recomposes the header, the tab bar and the diary tab as well.
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifeClockScreen(
        state = state,
        onRetry = viewModel::refresh,
        onStart = viewModel::refresh,
        onStop = viewModel::stop,
        onOpenBirthDate = onOpenBirthDate,
        contentBottomInset = contentBottomInset,
    )
}

/**
 * Every destination of the app.
 *
 * [onSystemScreenOpened] is called right after this graph successfully starts an
 * activity of its own (today: the share sheet). Such a transition also stops our
 * activity, so the shell has to know it was deliberate and must not re-arm the
 * app lock while the person is only picking a share target.
 */
@Composable
fun MeteorNavHost(
    versionName: String,
    animationsEnabled: Boolean = true,
    /** 悬浮底栏: the home bar floats over the content instead of being docked. */
    floatingTabBar: Boolean = true,
    aiEnabled: Boolean = false,
    /** Which picker the media insertion flows open (ADR-059). */
    mediaPickerMode: MediaPickerMode = MediaPickerMode.IN_APP,
    /** Home drawer visibility and order, persisted in SettingsRepository. */
    drawerOrder: List<String> = DEFAULT_DRAWER_ORDER,
    drawerVisibleItems: Set<String> = DEFAULT_DRAWER_VISIBLE_ITEMS,
    /** Writes a drawer change made inside the drawer itself (hide/sort/manage). */
    onDrawerConfigChanged: (order: List<String>, visibleItems: Set<String>) -> Unit = { _, _ -> },
    /** Drawer covers the hidden status-bar area while the home header stays inset. */
    drawerFullscreen: Boolean = false,
    onSystemScreenOpened: () -> Unit = {},
) {
    val navController = rememberNavController()
    val haptics = LocalMeteorHapticFeedback.current
    fun hapticTap(action: () -> Unit) {
        haptics.perform(MeteorHapticKind.Tick)
        action()
    }
    fun hapticToggle(action: () -> Unit) {
        haptics.perform(MeteorHapticKind.Toggle)
        action()
    }
    fun hapticSelect(action: () -> Unit) {
        haptics.perform(MeteorHapticKind.Select)
        action()
    }
    fun hapticMood(action: () -> Unit) {
        haptics.perform(MeteorHapticKind.Mood)
        action()
    }
    fun hapticConfirm(action: () -> Unit) {
        haptics.perform(MeteorHapticKind.Confirm)
        action()
    }
    fun hapticReject(action: () -> Unit) {
        haptics.perform(MeteorHapticKind.Reject)
        action()
    }

    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (animationsEnabled) {
            if (usesMainFadeTransition(targetState.destination.route)) {
                fadeThroughEnterTransition()
            } else if (isSettingsRoute(initialState.destination.route)) {
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                    animationSpec = MotionTokens.slide(),
                )
            } else {
                sequentialPageEnter()
            }
        } else {
            EnterTransition.None
        }
    }
    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (animationsEnabled) {
            if (usesMainFadeTransition(targetState.destination.route)) {
                fadeThroughExitTransition()
            } else if (isSettingsRoute(initialState.destination.route)) {
                slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                    animationSpec = MotionTokens.slide(),
                )
            } else {
                sequentialPageExit()
            }
        } else {
            ExitTransition.None
        }
    }
    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (animationsEnabled) {
            if (
                isSettingsRoute(targetState.destination.route) &&
                targetState.destination.route != initialState.destination.route
            ) {
                slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.End,
                    animationSpec = MotionTokens.slide(),
                )
            } else if (usesMainFadeTransition(targetState.destination.route)) {
                fadeThroughEnterTransition()
            } else {
                sequentialPageEnter()
            }
        } else {
            EnterTransition.None
        }
    }
    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (animationsEnabled) {
            if (
                isSettingsRoute(targetState.destination.route) &&
                targetState.destination.route != initialState.destination.route
            ) {
                slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.End,
                    animationSpec = MotionTokens.slide(),
                )
            } else if (usesMainFadeTransition(initialState.destination.route)) {
                fadeThroughExitTransition()
            } else {
                sequentialPageExit()
            }
        } else {
            ExitTransition.None
        }
    }
    // Predictive back (the edge-swipe gesture) does not use popEnter / popExit:
    // Navigation Compose asks for separate seekable transitions while the finger
    // drags the pop. Leaving them at their defaults brought back the overlap the
    // button-driven pop had just lost — the parent faded in underneath while the
    // outgoing page shrank over it. Seeking the very same pop transitions makes
    // the gesture, its commit and its cancel follow one path: the outgoing page
    // dissolves into the coloured background, and only afterwards does the
    // parent appear (ADR-090 §六、ADR-091).
    val predictivePopEnter:
        AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> EnterTransition = { _ ->
        popEnter.invoke(this)
    }
    val predictivePopExit:
        AnimatedContentTransitionScope<NavBackStackEntry>.(Int) -> ExitTransition = { _ ->
        popExit.invoke(this)
    }

    NavHost(
        navController = navController,
        startDestination = ROUTE_CALENDAR,
        enterTransition = enter,
        exitTransition = exit,
        popEnterTransition = popEnter,
        popExitTransition = popExit,
        predictivePopEnterTransition = predictivePopEnter,
        predictivePopExitTransition = predictivePopExit,
    ) {
        composable(ROUTE_CALENDAR) {
            val viewModel: CalendarViewModel = hiltViewModel()
            val lifeViewModel: LifeViewModel = hiltViewModel()
            val month by viewModel.month.collectAsStateWithLifecycle()
            val moods by viewModel.moods.collectAsStateWithLifecycle()
            val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
            val homeTab by viewModel.homeTab.collectAsStateWithLifecycle()
            val diaryDates by viewModel.diaryDates.collectAsStateWithLifecycle()
            val questionDays by viewModel.questionDays.collectAsStateWithLifecycle()

            RefreshOnResume { viewModel.refresh() }

            HomeTabsScreen(
                appName = stringResource(R.string.app_name),
                versionName = versionName,
                onOpenSearch = { hapticTap { navController.navigate(ROUTE_SEARCH) } },
                onOpenSettings = { hapticTap { navController.navigate(ROUTE_SETTINGS) } },
                onOpenQuestions = { hapticTap { navController.navigate(ROUTE_QUESTIONS) } },
                onOpenAlbum = { hapticTap { navController.navigate("album") } },
                onOpenPeople = { hapticTap { navController.navigate(ROUTE_PEOPLE) } },
                onOpenAi = if (aiEnabled) {
                    { hapticTap { navController.navigate("ai") } }
                } else {
                    null
                },
                selectedTab = homeTab,
                onSelectTab = viewModel::selectHomeTab,
                floatingTabBar = floatingTabBar,
                animationsEnabled = animationsEnabled,
                drawerOrder = drawerOrder,
                drawerVisibleItems = drawerVisibleItems,
                onDrawerConfigChanged = onDrawerConfigChanged,
                drawerFullscreen = drawerFullscreen,
                lifeContent = { contentBottomInset ->
                    LifeTab(
                        viewModel = lifeViewModel,
                        onOpenBirthDate = { hapticTap { navController.navigate(ROUTE_BIRTH_DATE) } },
                        contentBottomInset = contentBottomInset,
                    )
                },
                diaryContent = { contentBottomInset ->
                    // The diary tab carries the meteor shower. `MeteorBackdrop`
                    // lives in `:app`, and `CalendarScreen` is a feature-module
                    // composable that must not depend on it (R1), so the shower is
                    // drawn here, behind the screen, instead of inside it.
                    Box(modifier = Modifier.fillMaxSize()) {
                        MeteorBackdrop(
                            variant = BackdropVariant.Meteor,
                            intensity = 0.8f,
                            modifier = Modifier.fillMaxSize(),
                        )
                        CalendarScreen(
                        appName = stringResource(R.string.app_name),
                        month = month,
                        today = LocalDate.now(),
                        moods = moods,
                        selectedDate = selectedDate,
                        diaryDates = diaryDates,
                        onPreviousMonth = { hapticTap { viewModel.previousMonth() } },
                        onNextMonth = { hapticTap { viewModel.nextMonth() } },
                        onToday = { hapticSelect { viewModel.goToToday() } },
                        onSelectDate = { date ->
                            hapticSelect { viewModel.selectDate(date) }
                        },
                        onToggleMood = { date, mood ->
                            hapticMood { viewModel.toggleMood(date, mood) }
                        },
                        onOpenSettings = { hapticTap { navController.navigate(ROUTE_SETTINGS) } },
                        onOpenDiary = { date ->
                            hapticTap { navController.navigate(diaryViewRoute(date)) }
                        },
                        onEditDiary = { date ->
                            hapticTap { navController.navigate("$ROUTE_DIARY_EDIT/$date") }
                        },
                        onOpenSearch = { hapticTap { navController.navigate(ROUTE_SEARCH) } },
                        onOpenAi = if (aiEnabled) {
                            { hapticTap { navController.navigate("ai") } }
                        } else {
                            null
                        },
                        onOpenQuestions = { date ->
                            hapticTap {
                                // ADR-070：这一天已有问题就打开它，没有就按这一天补写。
                                // 同一天有多条时取最新的一条，其余在总览里。
                                val existing = questionDays[date]
                                if (existing != null) {
                                    navController.navigate(questionRoute(existing))
                                } else {
                                    navController.navigate(questionComposeRoute(date))
                                }
                            }
                        },
                        onOpenAlbum = { hapticTap { navController.navigate("album") } },
                        onOpenPeople = { hapticTap { navController.navigate(ROUTE_PEOPLE) } },
                        showHeader = false,
                        animationsEnabled = animationsEnabled,
                        contentBottomInset = contentBottomInset,
                    )
                    }
                },
            )
        }

        // 每日一问（ADR-068 / ADR-069）：列表、独立提问页、单条详情。
        composable(ROUTE_QUESTIONS) {
            val viewModel: QuestionListViewModel = hiltViewModel()
            val rows by viewModel.rows.collectAsStateWithLifecycle()

            RefreshOnResume { viewModel.refresh() }

            QuestionListScreen(
                rows = rows,
                onCompose = { hapticTap { navController.navigate(questionComposeRoute()) } },
                onOpen = { id -> hapticTap { navController.navigate(questionRoute(id)) } },
                onDelete = { id -> hapticReject { viewModel.delete(id) } },
                onBack = { navController.popBackStack() },
                animationsEnabled = animationsEnabled,
            )
        }

        composable(
            route = ROUTE_QUESTION_NEW,
            arguments = listOf(
                navArgument(ARG_QUESTION_DATE) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            val viewModel: QuestionComposeViewModel = hiltViewModel()
            val state by viewModel.state.collectAsStateWithLifecycle()

            QuestionComposeScreen(
                state = state,
                onDraftChange = viewModel::onDraftChange,
                onAddReminder = { reminder -> hapticToggle { viewModel.addReminder(reminder) } },
                onRemoveReminder = { reminder ->
                    hapticToggle { viewModel.removeReminder(reminder) }
                },
                onSave = {
                    hapticConfirm {
                        viewModel.submit {
                            // 只在这一页仍是栈顶时退回：保存回调迟到时不能把别人顶掉。
                            if (navController.currentBackStackEntry?.id == entry.id) {
                                navController.popBackStack()
                            }
                        }
                    }
                },
                onBack = { navController.popBackStack() },
                animationsEnabled = animationsEnabled,
            )
        }

        composable(
            route = ROUTE_QUESTION,
            arguments = listOf(
                navArgument(QuestionDetailViewModel.ARG_ID) { type = NavType.StringType },
            ),
        ) { entry ->
            val viewModel: QuestionDetailViewModel = hiltViewModel()
            val state by viewModel.state.collectAsStateWithLifecycle()

            RefreshOnResume { viewModel.load() }

            QuestionDetailScreen(
                state = state,
                onDraftChange = viewModel::onDraftChange,
                onTogglePreview = { hapticTap { viewModel.togglePreview() } },
                onStartAnswer = { hapticTap { viewModel.startAnswer() } },
                onCancelAnswer = { hapticTap { viewModel.cancelAnswer() } },
                onSaveAnswer = { hapticConfirm { viewModel.saveAnswer() } },
                onDeleteAnswer = { answerId ->
                    hapticReject { viewModel.deleteAnswer(answerId) }
                },
                onAddReminder = { minute -> hapticToggle { viewModel.addCustomReminder(minute) } },
                onRemoveReminder = { minute ->
                    hapticToggle { viewModel.removeReminder(minute) }
                },
                onInsertLink = viewModel::insertLink,
                // 删除成功才弹栈，且只在用户仍停在这一页时弹：迟到的回调不能把
                // 别人 (或上一页) 顶掉。
                onDelete = { onDeleted ->
                    hapticReject {
                        viewModel.delete {
                            if (navController.currentBackStackEntry?.id == entry.id) onDeleted()
                        }
                    }
                },
                onBack = { navController.popBackStack() },
                animationsEnabled = animationsEnabled,
            )
        }

        composable(ROUTE_PEOPLE) {
            val viewModel: PeopleViewModel = hiltViewModel()
            val people by viewModel.people.collectAsStateWithLifecycle()
            val availableTags by viewModel.customTags.collectAsStateWithLifecycle()
            // Resolved through stringResource, not context.getString: a
            // LocalContext read is not invalidated by a configuration change,
            // so the label would keep the previous locale after a language
            // switch. The map below is not a composable scope, hence the hoist.
            val profileLabel = stringResource(R.string.people_secondary_profile)
            val missingLabel = stringResource(R.string.people_secondary_missing)

            RefreshOnResume { viewModel.refresh() }

            PeopleListScreen(
                people = people.map { entry ->
                    PeopleRow(
                        personId = entry.personId,
                        displayName = entry.displayName ?: entry.personId.take(8),
                        relation = entry.relation,
                        secondary = if (entry.hasProfile) profileLabel else missingLabel,
                        tags = entry.tags,
                    )
                },
                availableTags = availableTags,
                onCreate = { displayName, relation, tags ->
                    hapticTap { viewModel.create(displayName, relation, tags) }
                },
                onAddTag = { tag -> hapticToggle { viewModel.addTag(tag) } },
                onDeleteTag = { tag -> hapticToggle { viewModel.removeTag(tag) } },
                onOpen = { personId ->
                    hapticTap { navController.navigate("people/$personId") }
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = ROUTE_PERSON,
            arguments = listOf(navArgument(PersonDetailViewModel.ARG_PERSON_ID) { type = NavType.StringType }),
        ) { entry ->
            val viewModel: PersonDetailViewModel = hiltViewModel()
            val state by viewModel.state.collectAsStateWithLifecycle()
            val personId = entry.arguments?.getString(PersonDetailViewModel.ARG_PERSON_ID).orEmpty()
            val pickAttachments = rememberAttachmentPicker(viewModel::importAttachments)
            val pickPersonMedia = rememberMediaUriPicker(viewModel::importMedia)
            // The standalone picker already imported the files; the detail page
            // only has to reload the media section (ADR-059).
            HandleMediaPickerResult(navController) { uris ->
                viewModel.importMedia(uris.map { uri -> Uri.parse(uri) })
            }

            RefreshOnResume { viewModel.load() }

            LaunchedEffect(state.deleted) {
                if (state.deleted) navController.popBackStack()
            }

            PersonDetailScreen(
                displayName = state.displayName,
                relation = state.relation,
                tags = state.tags,
                note = state.note,
                notes = state.notes,
                records = state.records.map {
                    PersonRecordRow(
                        recordId = it.recordId,
                        dateLabel = it.dateLabel,
                        typeLabel = recordTypeLabel(it.type),
                    )
                },
                onBack = { navController.popBackStack() },
                onEdit = { hapticTap { navController.navigate("people/$personId/edit") } },
                resolveImage = viewModel::imageFor,
                onActivate = { target ->
                    if (
                        target.startsWith("meteor://image/") ||
                        target.startsWith("meteor://media/")
                    ) {
                        navController.navigate("media/${Uri.encode(target)}")
                    }
                },
                media = state.media,
                onOpenMedia = { ref ->
                    hapticTap { navController.navigate("media/${Uri.encode(ref)}") }
                },
                onAddMedia = {
                    hapticTap {
                        if (mediaPickerMode == MediaPickerMode.IN_APP) {
                            navController.navigate(
                                mediaPickerRoute(
                                    personId = personId,
                                    kinds = MediaKind.entries.toSet(),
                                ),
                            )
                        } else {
                            pickPersonMedia()
                        }
                    }
                },
                onDeleteMedia = { ref -> hapticReject { viewModel.deleteMedia(ref) } },
                mediaImporting = state.importingMedia,
                mediaImportSummary = state.mediaImport,
                mediaLoadFailed = state.mediaError,
                mediaDeleteFailed = state.mediaDeleteFailed,
                resolveMedia = viewModel::mediaBlockFor,
                onAddRecord = { hapticTap { pickAttachments() } },
                importingAttachments = state.isImporting,
                importedAttachmentCount = state.importSummary?.imported,
                failedAttachmentCount = state.importSummary?.failed ?: 0,
                skippedAttachmentCount = state.importSummary?.skipped ?: 0,
                attachmentIndexFailed = state.importSummary?.indexFailed == true,
                onDelete = { hapticReject { viewModel.delete() } },
                deleting = state.deleting,
                deleteFailed = state.deleteFailed,
            )        }

        composable(
            route = ROUTE_PERSON_EDIT,
            arguments = listOf(navArgument(PersonEditViewModel.ARG_PERSON_ID) { type = NavType.StringType }),
        ) { entry ->
            val viewModel: PersonEditViewModel = hiltViewModel()
            val state by viewModel.state.collectAsStateWithLifecycle()
            val personId = entry.arguments
                ?.getString(PersonEditViewModel.ARG_PERSON_ID)
                .orEmpty()
            val pickImage = rememberImagePicker(viewModel::insertImage)
            val pickMedia = rememberMediaUriPicker(viewModel::insertMedia)
            HandleMediaPickerResult(navController) { uris ->
                viewModel.insertMedia(uris.map { uri -> Uri.parse(uri) })
            }

            PersonEditScreen(
                displayName = state.displayName,
                relation = state.relation,
                tags = state.tags,
                availableTags = state.customTags,
                note = state.note,
                notes = state.notes,
                saving = state.saving,
                insertingImage = state.insertingImage,
                saved = state.saved,
                error = state.error,
                onNameChanged = viewModel::onNameChanged,
                onRelationChanged = viewModel::onRelationChanged,
                onTagsChanged = viewModel::onTagsChanged,
                onAddTag = { tag -> hapticToggle { viewModel.addTag(tag) } },
                onDeleteTag = { tag -> hapticToggle { viewModel.removeTag(tag) } },
                onNoteChanged = viewModel::onNoteChanged,
                onNotesChanged = viewModel::onNotesChanged,
                onInsertLink = viewModel::insertLink,
                onPickImage = pickImage,
                onRemoveImage = viewModel::removeImage,
                onSave = { hapticConfirm { viewModel.save() } },
                onBack = { navController.popBackStack() },
                // T10: the page asks before dropping unsaved edits; 保存并返回
                // pops only after the write succeeded, and only while this page
                // is still the current destination (a discard during the write
                // must not pop one screen too many).
                hasUnsavedChanges = state.hasUnsavedChanges,
                onSaveAndReturn = { onSaved ->
                    hapticConfirm {
                        viewModel.save {
                            if (navController.currentBackStackEntry?.id == entry.id) onSaved()
                        }
                    }
                },
                missingImages = state.missingImages,
                resolveImage = viewModel::imageFor,
                onImageCaptionChanged = viewModel::setImageCaption,
                onPickMedia = { kinds ->
                    if (mediaPickerMode == MediaPickerMode.IN_APP) {
                        navController.navigate(mediaPickerRoute(personId = personId, kinds = kinds))
                    } else {
                        pickMedia()
                    }
                },
                insertingMedia = state.insertingMedia,
                resolveMedia = viewModel::mediaBlockFor,
            )
        }

        // 相册总入口（ADR-065）：图片 / 视频 / 音频 / 导入文件同一个网格。
        // 原「记录」段已删除，它的导入、列出、导出、删除、阅读能力都在这里。
        // ADR-078 把两个导入入口合成一个，并把两条导入状态通道合成一条。
        composable(
            route = ROUTE_ALBUM,
            arguments = listOf(
                navArgument(GalleryViewModel.ARG_DATE) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) {
            val galleryViewModel: GalleryViewModel = hiltViewModel()
            val days by galleryViewModel.days.collectAsStateWithLifecycle()
            val counts by galleryViewModel.counts.collectAsStateWithLifecycle()
            val loading by galleryViewModel.loading.collectAsStateWithLifecycle()
            val dateLabel by galleryViewModel.dateLabel.collectAsStateWithLifecycle()
            val filter by galleryViewModel.filter.collectAsStateWithLifecycle()
            val sortMode by galleryViewModel.sortMode.collectAsStateWithLifecycle()
            val importing by galleryViewModel.importing.collectAsStateWithLifecycle()
            val importProgress by galleryViewModel.importProgress.collectAsStateWithLifecycle()
            val importSummary by galleryViewModel.importSummary.collectAsStateWithLifecycle()
            val truncated by galleryViewModel.truncated.collectAsStateWithLifecycle()

            val pickFiles = rememberAttachmentPicker(galleryViewModel::importFiles)
            // 媒体行的选择器**跟随设置**（ADR-059 / ADR-078）：内置选择器选出的条目
            // 带 EXIF 拍摄时间与时长，「按源数据排序」依赖它；系统选择器则只给 URI。
            // 与日记编辑器、人物页用的是同一个判断，用户在哪改设置这里都跟着变。
            val systemMediaPicker = rememberMediaUriPicker(galleryViewModel::importMedia)
            HandleMediaPickerResult(navController) { uris ->
                galleryViewModel.importMedia(uris.map { uri -> Uri.parse(uri) })
            }

            RefreshOnResume { galleryViewModel.refresh() }

            GalleryScreen(
                days = days,
                loading = loading,
                sortMode = sortMode,
                onSortModeChange = { mode ->
                    hapticToggle { galleryViewModel.setSortMode(mode) }
                },
                filter = filter,
                onFilterChange = { filterValue ->
                    hapticToggle { galleryViewModel.setFilter(filterValue) }
                },
                counts = counts,
                animationsEnabled = animationsEnabled,
                onOpen = { ref ->
                    hapticTap { navController.navigate("media/${Uri.encode(ref)}") }
                },
                onDelete = { refs -> hapticReject { galleryViewModel.delete(refs) } },
                onBack = { navController.popBackStack() },
                dateLabel = dateLabel,
                onClearDate = { hapticTap { galleryViewModel.clearDateFilter() } },
                truncated = truncated,
                truncatedLimit = GalleryViewModel.MAX_ITEMS,
                onImportMedia = {
                    hapticTap {
                        if (mediaPickerMode == MediaPickerMode.IN_APP) {
                            navController.navigate(
                                mediaPickerRoute(personId = null, kinds = MediaKind.entries.toSet()),
                            )
                        } else {
                            systemMediaPicker()
                        }
                    }
                },
                // 文件行**不**跟随设置：内建选择器只列 MediaStore 里的图片/视频/音频，
                // 文档（txt、聊天记录、压缩包）不在它的索引里，只能走系统文档选择器。
                onImportFiles = { hapticTap { pickFiles() } },
                importing = importing,
                importProgress = importProgress,
                importSummary = importSummary,
                onDismissImportSummary = { hapticTap { galleryViewModel.clearImportSummary() } },
            )
        }

        // 旧深链兼容：gallery?date= 重定向到相册总入口，保留 date 参数。
        composable(
            route = ROUTE_GALLERY,
            arguments = listOf(
                navArgument(GalleryViewModel.ARG_DATE) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            val date = entry.arguments?.getString(GalleryViewModel.ARG_DATE)
            // Keyed on `date`: a reused destination (single-top or state restore)
            // must re-run the redirect when the argument differs.
            LaunchedEffect(date) {
                navController.navigate(if (date == null) "album" else "album?date=$date") {
                    popUpTo(ROUTE_CALENDAR) { inclusive = false }
                }
            }
        }

        // 旧图片查看器深链：gallery/{token} 重定向到 media/{ref}。
        composable(
            route = ROUTE_IMAGE,
            arguments = listOf(navArgument(ARG_LEGACY_TOKEN) { type = NavType.StringType }),
        ) { entry ->
            val token = entry.arguments?.getString(ARG_LEGACY_TOKEN).orEmpty()
            // Keyed on `token` for the same reason as the gallery redirect above.
            LaunchedEffect(token) {
                val ref = "meteor://image/$token"
                navController.navigate("media/${Uri.encode(ref)}") {
                    popUpTo(ROUTE_CALENDAR) { inclusive = false }
                }
            }
        }

        // 统一媒体查看器：media/{ref}，ref 为完整 meteor://media/<id> 或旧 meteor://image/<token>。
        composable(
            route = ROUTE_MEDIA,
            arguments = listOf(navArgument(MediaViewerViewModel.ARG_REF) { type = NavType.StringType }),
        ) {
            val viewModel: MediaViewerViewModel = hiltViewModel()
            val state by viewModel.state.collectAsStateWithLifecycle()
            val context = LocalContext.current
            // Hoisted out of the LaunchedEffect below: getString on a
            // LocalContext read is not invalidated by configuration changes.
            val clipLabel = stringResource(GalleryR.string.gallery_share_clip_label)
            val chooserLabel = stringResource(GalleryR.string.gallery_share_chooser)

            LaunchedEffect(state.deleted) {
                if (state.deleted) navController.popBackStack()
            }

            LaunchedEffect(state.shareRequest) {
                val request = state.shareRequest ?: return@LaunchedEffect
                val launched = runCatching {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = request.mimeType
                        putExtra(Intent.EXTRA_STREAM, request.uri)
                        clipData = ClipData(
                            ClipDescription(clipLabel, arrayOf(request.mimeType)),
                            ClipData.Item(request.uri),
                        )
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(
                        Intent.createChooser(send, chooserLabel),
                    )
                    onSystemScreenOpened()
                }
                launched.fold(
                    onSuccess = { viewModel.onShareLaunched() },
                    onFailure = { error -> viewModel.onShareLaunchedFailed(error) },
                )
            }

            MediaViewerScreen(
                ref = state.ref,
                kind = state.kind,
                fileName = state.fileName,
                bitmap = state.bitmap,
                caption = state.fileName ?: stringResource(GalleryR.string.gallery_title),
                dateLabel = state.dateLabel,
                onBack = { navController.popBackStack() },
                onShare = { hapticTap { viewModel.share() } },
                onDelete = { hapticReject { viewModel.delete() } },
                loading = state.loading,
                animationsEnabled = animationsEnabled,
                deleting = state.deleting,
                sharing = state.sharing,
                error = state.error,
                hasContent = state.hasContent,
                fileText = state.fileText,
            )
        }

        // 独立的内置媒体选择器（ADR-059）：全屏页面，不在编辑页上叠加。
        composable(
            route = ROUTE_MEDIA_PICKER,
            arguments = listOf(
                navArgument(ARG_MEDIA_PICKER_PERSON) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument(ARG_MEDIA_PICKER_KINDS) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            val requestedKinds = entry.arguments
                ?.getString(ARG_MEDIA_PICKER_KINDS)
                .orEmpty()
                .split(',')
                .mapNotNull { name -> runCatching { MediaKind.valueOf(name.trim()) }.getOrNull() }
                .toSet()
                .ifEmpty { MediaKind.entries.toSet() }
            MediaPickerScreen(
                kinds = requestedKinds,
                animationsEnabled = animationsEnabled,
                onConfirm = { picked ->
                    hapticConfirm {
                        // Only the URIs go back: the host inserts placeholders and runs
                        // the import in the background, so the picker returns at once
                        // and a large video never blocks editing (ADR-061).
                        val uris = ArrayList(picked.map { it.uri.toString() })
                        navController.previousBackStackEntry
                            ?.savedStateHandle
                            ?.set(MEDIA_PICKER_RESULT, uris)
                        navController.popBackStack()
                    }
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = ROUTE_AI,
            arguments = listOf(
                navArgument(AiViewModel.ARG_PERSON_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) {
            val viewModel: AiViewModel = hiltViewModel()
            val state by viewModel.state.collectAsStateWithLifecycle()
            val pickAiFiles = rememberAiFilePicker(viewModel::addFiles)

            RefreshOnResume { viewModel.refresh() }

            AiScreen(
                providerLabel = aiProviderLabel(state.provider),
                skills = state.skills.map { skill ->
                    AiSkillChip(skill.name, aiSkillLabel(skill.name), skill.requiresPerson)
                },
                selectedSkillId = state.selectedSkill,
                people = state.people.map { AiPersonChip(it.personId, it.displayName ?: it.personId.take(8)) },
                selectedPersonId = state.selectedPersonId,
                messages = state.messages,
                busy = state.busy,
                error = aiErrorText(state.errorCode, state.errorDetail),
                blockedMessage = aiBlockedText(state.blocked),
                personaStatus = state.selectedPersonId?.let {
                    stringResource(
                        if (state.personaDistilled) AiR.string.ai_persona_ready else AiR.string.ai_persona_missing,
                    )
                },
                sessionUsage = state.sessionUsage,
                sessionElapsedMs = state.sessionElapsedMs,
                streaming = state.streaming,
                liveContent = state.liveContent,
                liveSteps = state.liveSteps,
                pendingToolApprovals = state.pendingToolApprovals,
                chatMode = state.chatMode,
                reasoning = state.reasoning,
                usageTotals = state.usageTotals,
                speechLoadingId = state.speechLoadingId,
                speakingId = state.speakingId,
                conversations = state.conversations,
                activeConversationId = state.activeConversationId,
                pendingFiles = state.pendingFiles,
                fileUploading = state.fileUploading,
                canUploadFiles = state.canUploadFiles,
                canUseWebTools = state.canUseWebTools,
                onSkillSelect = { name -> hapticToggle { viewModel.selectSkill(name) } },
                onPersonSelect = { personId ->
                    hapticToggle { viewModel.selectPerson(personId) }
                },
                onSend = { text -> hapticTap { viewModel.send(text) } },
                onOpenPersona = { personId ->
                    hapticTap { navController.navigate("ai/persona/$personId") }
                },
                onOpenSettings = { hapticTap { navController.navigate(ROUTE_SETTINGS) } },
                onOpenAiSettings = { hapticTap { navController.navigate(ROUTE_AI_SETTINGS) } },
                onOpenUsage = { hapticTap { navController.navigate(ROUTE_AI_USAGE) } },
                onClear = { hapticTap { viewModel.clear() } },
                onToolApproval = { approved ->
                    if (approved) {
                        hapticConfirm { viewModel.decideToolApproval(true) }
                    } else {
                        hapticReject { viewModel.decideToolApproval(false) }
                    }
                },
                onBack = { navController.popBackStack() },
                onChatModeSelect = { mode -> hapticToggle { viewModel.setChatMode(mode) } },
                onReasoningChange = { value -> hapticToggle { viewModel.setReasoning(value) } },
                onToggleSpeech = { id -> hapticTap { viewModel.toggleSpeech(id) } },
                onNewConversation = { hapticTap { viewModel.newConversation() } },
                onSelectConversation = { id ->
                    hapticTap { viewModel.selectConversation(id) }
                },
                onRenameConversation = viewModel::renameConversation,
                onDeleteConversation = { id ->
                    hapticReject { viewModel.deleteConversation(id) }
                },
                onPickFiles = { hapticTap { pickAiFiles() } },
                onRemovePendingFile = { id ->
                    hapticTap { viewModel.removePendingFile(id) }
                },
                onEditMessage = viewModel::editMessage,
                onRegenerate = viewModel::regenerate,
                onContinue = viewModel::continueResponse,
                onStopGenerating = { hapticTap { viewModel.stopGenerating() } },
                animationsEnabled = animationsEnabled,
            )
        }

        composable(
            route = ROUTE_PERSONA,
            arguments = listOf(navArgument(PersonaViewModel.ARG_PERSON_ID) { type = NavType.StringType }),
        ) { entry ->
            val viewModel: PersonaViewModel = hiltViewModel()
            val state by viewModel.state.collectAsStateWithLifecycle()
            val personId = entry.arguments?.getString(PersonaViewModel.ARG_PERSON_ID).orEmpty()

            RefreshOnResume { viewModel.load() }

            val providerLabel = aiProviderLabel(state.provider)
            PersonaScreen(
                persona = state.ui.copy(providerLabel = state.ui.providerLabel?.let { aiProviderLabel(it) }),
                providerLabel = providerLabel,
                sendsTo = providerLabel,
                busy = state.busy,
                error = aiErrorText(state.errorCode, state.errorDetail),
                blockedMessage = aiBlockedText(state.blocked),
                onDistill = { hapticConfirm { viewModel.distill() } },
                onOpenChat = {
                    hapticTap { navController.navigate("ai?personId=${Uri.encode(personId)}") }
                },
                onOpenAiSettings = { hapticTap { navController.navigate(ROUTE_AI_SETTINGS) } },
                onBack = { navController.popBackStack() },
            )
        }

        composable(ROUTE_SEARCH) { backStackEntry ->
            val viewModel: SearchViewModel = hiltViewModel()
            val state by viewModel.state.collectAsStateWithLifecycle()
            val query by viewModel.query.collectAsStateWithLifecycle()

            // Search is opened from the home screen, which stays below it on
            // the back stack. Reuse its view model so a mood hit can focus
            // that day on the calendar after popping back.
            val calendarEntry = remember(backStackEntry) {
                runCatching { navController.getBackStackEntry(ROUTE_CALENDAR) }.getOrNull()
            }
            val calendarViewModel: CalendarViewModel? = if (calendarEntry != null) {
                hiltViewModel<CalendarViewModel>(calendarEntry)
            } else {
                null
            }

            SearchScreen(
                state = state,
                query = query,
                onQueryChange = viewModel::onQueryChange,
                onOpenDiary = { date ->
                    hapticTap { navController.navigate(diaryViewRoute(date)) }
                },
                onOpenMood = { date ->
                    hapticTap {
                        calendarViewModel?.showDate(date)
                        navController.popBackStack(ROUTE_CALENDAR, inclusive = false)
                    }
                },
                onOpenAttachment = { id ->
                    hapticTap {
                        navController.navigate("media/${Uri.encode("${MediaRef.FILE_SCHEME}$id")}")
                    }
                },
                // 问答命中：recordId 就是 question id，直接进详情（ADR-074）。
                onOpenQuestion = { id ->
                    hapticTap { navController.navigate(questionRoute(id)) }
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(ROUTE_DIAGNOSTICS) {
            StorageDiagnosticsScreen(onBack = { navController.popBackStack() })
        }

        composable(ROUTE_BIRTH_DATE) {
            BirthDateSettingsScreen(
                onSaved = {
                    hapticConfirm { navController.popBackStack() }
                },
            )
        }

        composable(ROUTE_SETTINGS) {
            val viewModel: SettingsViewModel = hiltViewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val logSizeBytes by viewModel.logSizeBytes.collectAsStateWithLifecycle()
            val updateState by viewModel.updateState.collectAsStateWithLifecycle()
            val appLockUnavailable by viewModel.appLockUnavailable.collectAsStateWithLifecycle()
            val context = LocalContext.current
            var notificationPermissionDenied by rememberSaveable { mutableStateOf(false) }
            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission(),
            ) { granted ->
                if (granted) {
                    notificationPermissionDenied = false
                    viewModel.setNotificationsEnabled(true)
                } else {
                    notificationPermissionDenied = true
                }
            }

            RefreshOnResume {
                viewModel.refreshLogSize()
                viewModel.refreshUpdateInstallPermission()
            }

            SettingsScreen(
                settings = settings,
                versionName = versionName,
                onDarkModeChanged = { mode -> hapticToggle { viewModel.setDarkMode(mode) } },
                onOpenAppearanceSettings = {
                    hapticTap { navController.navigate(ROUTE_SETTINGS_APPEARANCE) }
                },
                onAppLockChanged = { enabled ->
                    hapticToggle { viewModel.setAppLockEnabled(enabled) }
                },
                appLockUnavailable = appLockUnavailable,
                onDismissAppLockUnavailable = {
                    hapticTap { viewModel.dismissAppLockUnavailable() }
                },
                onOpenSecuritySettings = { hapticTap { openSecuritySettings(context) } },
                onScreenshotProtectionChanged = { enabled ->
                    hapticToggle { viewModel.setScreenshotProtectionEnabled(enabled) }
                },
                onMediaPickerModeChanged = { mode ->
                    hapticToggle { viewModel.setMediaPickerMode(mode) }
                },
                onVerboseLoggingChanged = { enabled ->
                    hapticToggle { viewModel.setVerboseLogging(enabled) }
                },
                onOpenAbout = { hapticTap { navController.navigate(ROUTE_ABOUT) } },
                onOpenDonate = { hapticTap { navController.navigate(ROUTE_ABOUT_DONATE) } },
                onOpenBirthDate = { hapticTap { navController.navigate(ROUTE_BIRTH_DATE) } },
                onAutoCheckForUpdatesChanged = { enabled ->
                    hapticToggle { viewModel.setAutoCheckForUpdates(enabled) }
                },
                onUpdateChannelChanged = { channel ->
                    hapticToggle { viewModel.setUpdateChannel(channel) }
                },
                updateStatusText = updateStatusText(updateState),
                updateBusy = updateState is UpdateState.Checking || updateState is UpdateState.Downloading,
                onCheckUpdates = { hapticTap { viewModel.checkForUpdates() } },
                logSizeBytes = logSizeBytes,
                notificationPermissionDenied = notificationPermissionDenied,
                onNotificationsEnabledChanged = { enabled ->
                    hapticToggle {
                        if (!enabled) {
                            viewModel.setNotificationsEnabled(false)
                        } else if (
                            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) == PackageManager.PERMISSION_GRANTED
                        ) {
                            notificationPermissionDenied = false
                            viewModel.setNotificationsEnabled(true)
                        } else {
                            notificationPermissionLauncher.launch(
                                Manifest.permission.POST_NOTIFICATIONS,
                            )
                        }
                    }
                },
                onOpenNotificationDetail = {
                    hapticTap { navController.navigate(ROUTE_SETTINGS_NOTIFICATIONS) }
                },
                onOpenNotificationSettings = {
                    hapticTap { viewModel.openNotificationSettings() }
                },
                onDismissNotificationPermissionDenied = {
                    hapticTap { notificationPermissionDenied = false }
                },
                onBack = { navController.popBackStack() },
                onOpenDiagnostics = if (BuildConfig.DEBUG) {
                    { hapticTap { navController.navigate(ROUTE_DIAGNOSTICS) } }
                } else {
                    null
                },
                backupActions = { BackupActions() },
                logActions = { LogActions() },
                aiActions = {
                    AiSettingsSummary(
                        enabled = settings.aiEnabled,
                        consentAccepted = settings.aiConsentAccepted,
                        onEnabledChange = { enabled ->
                            hapticToggle { viewModel.setAiEnabled(enabled) }
                        },
                        onConsentAccepted = {
                            hapticConfirm { viewModel.acceptAiConsent() }
                        },
                        onOpenSettings = {
                            hapticTap { navController.navigate(ROUTE_AI_SETTINGS) }
                        },
                        usageTotals = settings.aiUsageTotals(),
                        onOpenUsage = { hapticTap { navController.navigate(ROUTE_AI_USAGE) } },
                    )
                },
            )
        }

        composable(ROUTE_SETTINGS_APPEARANCE) {
            val viewModel: SettingsViewModel = hiltViewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            AppearanceSettingsScreen(
                settings = settings,
                onDynamicColorChanged = { enabled ->
                    hapticToggle { viewModel.setDynamicColor(enabled) }
                },
                onAnimationsChanged = { enabled ->
                    hapticToggle { viewModel.setAnimationsEnabled(enabled) }
                },
                onShadowsChanged = { enabled ->
                    hapticToggle { viewModel.setShadowsEnabled(enabled) }
                },
                onBlurChanged = { enabled ->
                    hapticToggle { viewModel.setBlurEnabled(enabled) }
                },
                onFloatingTabBarChanged = { enabled ->
                    hapticToggle { viewModel.setFloatingTabBar(enabled) }
                },
                onHapticsChanged = { enabled ->
                    if (enabled) {
                        haptics.perform(MeteorHapticKind.Confirm, settings.hapticsStrength)
                    } else {
                        haptics.perform(MeteorHapticKind.Toggle)
                    }
                    viewModel.setHapticsEnabled(enabled)
                },
                onHapticsStrengthChanged = { strength ->
                    haptics.perform(MeteorHapticKind.Toggle, strength)
                    viewModel.setHapticsStrength(strength)
                },
                onHideStatusBarChanged = { enabled ->
                    hapticToggle { viewModel.setHideStatusBar(enabled) }
                },
                paletteOptions = rememberPaletteOptions(),
                onPaletteChanged = { id ->
                    hapticToggle { viewModel.setPaletteIdAndDisableDynamicColor(id) }
                },
                onDynamicFlowChanged = { enabled ->
                    hapticToggle { viewModel.setDynamicFlowEnabled(enabled) }
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(ROUTE_SETTINGS_NOTIFICATIONS) {
            val viewModel: SettingsViewModel = hiltViewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val notificationsAllowed by viewModel.notificationsAllowed
                .collectAsStateWithLifecycle()
            val dailyReminderAllowed by viewModel.dailyReminderAllowed
                .collectAsStateWithLifecycle()
            val questionReminderAllowed by viewModel.questionReminderAllowed
                .collectAsStateWithLifecycle()
            val canScheduleExactAlarms by viewModel.canScheduleExactAlarms
                .collectAsStateWithLifecycle()

            RefreshOnResume { viewModel.refreshNotificationPermissions() }

            NotificationSettingsScreen(
                settings = settings,
                notificationsAllowed = notificationsAllowed,
                dailyReminderAllowed = dailyReminderAllowed,
                questionReminderAllowed = questionReminderAllowed,
                canScheduleExactAlarms = canScheduleExactAlarms,
                onHeadsUpNotificationsEnabledChanged = { enabled ->
                    hapticToggle { viewModel.setHeadsUpNotificationsEnabled(enabled) }
                },
                onDiaryReminderEnabledChanged = { enabled ->
                    hapticToggle { viewModel.setDiaryReminderEnabled(enabled) }
                },
                onQuestionReminderEnabledChanged = { enabled ->
                    hapticToggle { viewModel.setQuestionReminderEnabled(enabled) }
                },
                onUpdateNotificationEnabledChanged = { enabled ->
                    hapticToggle { viewModel.setUpdateNotificationEnabled(enabled) }
                },
                onOpenDailyReminderSettings = {
                    hapticTap { viewModel.openDailyReminderNotificationSettings() }
                },
                onOpenQuestionReminderSettings = {
                    hapticTap { viewModel.openQuestionReminderNotificationSettings() }
                },
                onOpenExactAlarmSettings = {
                    hapticTap { viewModel.openExactAlarmSettings() }
                },
                onOpenBackgroundRestrictionSettings = {
                    hapticTap { viewModel.openBackgroundRestrictionSettings() }
                },
                onOpenNotificationSettings = {
                    hapticTap { viewModel.openNotificationSettings() }
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(ROUTE_AI_SETTINGS) {
            val viewModel: SettingsViewModel = hiltViewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val apiKeyPresent by viewModel.apiKeyPresent.collectAsStateWithLifecycle()
            val aiTest by viewModel.aiTest.collectAsStateWithLifecycle()
            val aiModels by viewModel.aiModels.collectAsStateWithLifecycle()

            AiSettingsScreen(
                enabled = settings.aiEnabled,
                consentAccepted = settings.aiConsentAccepted,
                model = settings.aiModel,
                reasoning = settings.aiReasoning,
                ttsVoice = settings.aiTtsVoice,
                apiKeyPresent = apiKeyPresent,
                models = aiModels.items,
                modelsLoading = aiModels.loading,
                modelsFailed = aiModels.failed,
                writeEnabled = settings.aiWriteEnabled,
                writeDiary = settings.aiWriteDiary,
                writePeople = settings.aiWritePeople,
                testing = aiTest.running,
                testMessage = aiTestText(aiTest),
                onModelChange = { model -> hapticTap { viewModel.setAiModel(model) } },
                onReasoningChange = { value ->
                    hapticToggle { viewModel.setAiReasoning(value) }
                },
                onTtsVoiceChange = { voice ->
                    hapticToggle { viewModel.setAiTtsVoice(voice) }
                },
                onRefreshModels = { hapticTap { viewModel.refreshAiModels() } },
                onWriteChange = { enabled ->
                    hapticToggle { viewModel.setAiWriteEnabled(enabled) }
                },
                onWriteDiaryChange = { enabled ->
                    hapticToggle { viewModel.setAiWriteDiary(enabled) }
                },
                onWritePeopleChange = { enabled ->
                    hapticToggle { viewModel.setAiWritePeople(enabled) }
                },
                onSaveApiKey = viewModel::saveApiKey,
                onClearApiKey = viewModel::clearApiKey,
                onRequestApiKey = viewModel::apiKeyOnce,
                onTestConnection = { hapticTap { viewModel.testAiConnection() } },
                onBack = { navController.popBackStack() },
                animationsEnabled = animationsEnabled,
            )
        }

        composable(ROUTE_AI_USAGE) {
            val viewModel: SettingsViewModel = hiltViewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            AiUsageScreen(
                usageTotals = settings.aiUsageTotals(),
                onBack = { navController.popBackStack() },
            )
        }

        composable(ROUTE_ABOUT) {
            val context = LocalContext.current
            val linkUnavailable = stringResource(R.string.about_link_unavailable)
            AboutScreen(
                versionName = versionName,
                onOpenChangelog = { navController.navigate(ROUTE_ABOUT_CHANGELOG) },
                onOpenRepository = { context.openInBrowser(REPOSITORY_URL, linkUnavailable) },
                onOpenDiscussions = { context.openInBrowser(DISCUSSIONS_URL, linkUnavailable) },
                onOpenFeedback = { navController.navigate(ROUTE_ABOUT_FEEDBACK) },
                onBack = { navController.popBackStack() },
            )
        }

        composable(ROUTE_ABOUT_FEEDBACK) {
            val context = LocalContext.current
            val linkUnavailable = stringResource(R.string.about_link_unavailable)
            FeedbackScreen(
                onOpenIssues = { context.openInBrowser(ISSUES_URL, linkUnavailable) },
                onOpenEmail = { context.openInBrowser(mailtoUrl(SUPPORT_EMAIL), linkUnavailable) },
                onBack = { navController.popBackStack() },
            )
        }

        composable(ROUTE_ABOUT_DONATE) {
            val context = LocalContext.current
            val openFailed = stringResource(R.string.about_donate_open_failed)
            DonateScreen(
                onOpenAlipay = { context.openInBrowser(ALIPAY_DONATE_URL, openFailed) },
                onBack = { navController.popBackStack() },
            )
        }

        composable(ROUTE_ABOUT_CHANGELOG) {
            ChangelogScreen(
                onOpenVersion = { number ->
                    navController.navigate(changelogVersionRoute(number))
                },
                onBack = { navController.popBackStack() },
            )
        }

        composable(
            route = ROUTE_ABOUT_CHANGELOG_VERSION,
            arguments = listOf(navArgument(ARG_CHANGELOG_VERSION) { type = NavType.StringType }),
        ) { entry ->
            ChangelogVersionScreen(
                versionNumber = entry.arguments?.getString(ARG_CHANGELOG_VERSION).orEmpty(),
                onBack = { navController.popBackStack() },
            )
        }

        // 旧「记录」深链：ADR-065 删除了记录页，重定向到相册（文件段）。
        composable(ROUTE_CHATS) {
            LaunchedEffect(Unit) {
                navController.navigate("album") {
                    popUpTo(ROUTE_CALENDAR) { inclusive = false }
                }
            }
        }

        composable(
            route = ROUTE_DIARY_VIEW,
            arguments = listOf(navArgument(DiaryPreviewViewModel.ARG_DATE) { type = NavType.StringType }),
        ) { entry ->
            val viewModel: DiaryPreviewViewModel = hiltViewModel()
            val state by viewModel.state.collectAsStateWithLifecycle()
            val date = entry.arguments?.getString(DiaryPreviewViewModel.ARG_DATE).orEmpty()
            val context = LocalContext.current

            RefreshOnResume { viewModel.load() }

            DiaryPreviewScreen(
                state = state,
                onEdit = { navController.navigate("$ROUTE_DIARY_EDIT/$date") },
                onBack = { navController.popBackStack() },
                // Without this the preview fell back to "pending" for every
                // `meteor://media/` card (ADR-064).
                resolveMedia = viewModel::mediaState,
                // 分享图唤起的系统分享框也是「我们自己打开的系统界面」，
                // 应用锁状态机要放行这段往返（与相册分享同一处理）。
                onSystemScreenOpened = onSystemScreenOpened,
                onActivate = { target ->
                    when {
                        target.startsWith("meteor://image/") ||
                            target.startsWith("meteor://media/") ->
                            navController.navigate("media/${Uri.encode(target)}")

                        target.startsWith("meteor://person/") ->
                            navController.navigate(
                                "people/${Uri.encode(target.removePrefix("meteor://person/"))}",
                            )

                        target.startsWith("meteor://diary/") ->
                            navController.navigate(
                                "$ROUTE_DIARY_EDIT/${target.removePrefix("meteor://diary/")}",
                            )

                        else -> context.openInBrowser(target)
                    }
                },
            )
        }

        composable(
            route = "$ROUTE_DIARY_EDIT/{${DiaryEditViewModel.ARG_DATE}}",
            arguments = listOf(navArgument(DiaryEditViewModel.ARG_DATE) { type = NavType.StringType }),
        ) { entry ->
            val viewModel: DiaryEditViewModel = hiltViewModel()
            val state by viewModel.state.collectAsStateWithLifecycle()

            val context = LocalContext.current
            val pickImage = rememberImagePicker(viewModel::insertImage)
            val systemMediaPicker = rememberMediaUriPicker(viewModel::importMediaUris)
            HandleMediaPickerResult(navController) { uris ->
                viewModel.enqueueMediaImport(uris.map { uri -> Uri.parse(uri) })
            }

            // T10 保存流程的延伸：保存成功后自动进入当天的只读预览页。
            //
            // 写完的日记，成品形态就是预览页（ADR-018 / ADR-021：编辑区只是录入
            // 通道，排版与媒体的呈现归预览），所以保存成功直接把用户送到结果，
            // 不必再让他自己按返回。三条约束决定了这段接线：
            // 1. 只在成功时走 —— viewModel.save 的 onSaved 只在正文真正写进档案后
            //    回调；失败时页面原地不动，错误仍由 state.error 显示，正文不丢。
            // 2. 编辑器必须离开返回栈 —— 否则从预览页按返回会落回一个「已存完」
            //    的旧编辑器，看起来像这次保存没生效。
            // 3. 不能叠出第二张预览页 —— 见下面 onSave 里的两条分支。
            //
            // 连点保存：ViewModel 在 isSaving 时已忽略重复的 save，这里再用
            // savedNavigated 闩住导航，并沿用 entry.id 判据，让迟到的回调（用户
            // 已返回或已删除该页）既不会导航也不会弹错页。
            var savedNavigated by remember { mutableStateOf(false) }

            DiaryEditScreen(
                state = state,
                onTextChanged = viewModel::onTextChanged,
                onInsertLink = viewModel::insertLink,
                onPickImage = pickImage,
                onRemoveImage = viewModel::removeImage,
                // The host owns the picker choice (ADR-059): the in-app picker is
                // its own destination, the system mode opens the document picker.
                onRequestMediaPicker = { kinds ->
                    if (mediaPickerMode == MediaPickerMode.IN_APP) {
                        navController.navigate(mediaPickerRoute(personId = null, kinds = kinds))
                    } else {
                        systemMediaPicker()
                    }
                },
                onSave = {
                    viewModel.save {
                        if (!savedNavigated && navController.currentBackStackEntry?.id == entry.id) {
                            savedNavigated = true
                            // The usual way in is 预览 → 编辑: `onEdit` above pushes
                            // the editor on top of the view, so popping the editor
                            // reveals that very preview. Its `RefreshOnResume` reads
                            // the archive again on the way back, so it shows the body
                            // that was just written — no second view page, no reload
                            // route. Only a direct 日历 → 编辑 entry has nothing to
                            // return to and needs a fresh preview pushed.
                            val below = navController.previousBackStackEntry
                            val viewBelow = below?.destination?.route == ROUTE_DIARY_VIEW &&
                                below.arguments?.getString(DiaryPreviewViewModel.ARG_DATE) ==
                                state.date.toString()
                            if (viewBelow) {
                                navController.popBackStack()
                            } else {
                                navController.navigate(diaryViewRoute(state.date)) {
                                    // Drop the editor: a back press from the preview
                                    // must not land on a stale, already-saved editor.
                                    // The destination id (not `entry.id`, a UUID that
                                    // would bind to the route overload) is what
                                    // NavOptionsBuilder matches here.
                                    popUpTo(entry.destination.id) { inclusive = true }
                                }
                            }
                        }
                    }
                },
                onBack = { navController.popBackStack() },
                // T10: 删除日记 confirms first, then deletes the archive record,
                // drops its search-index entry and pops the editor. The pop is
                // skipped when the user already left this page while it ran, so
                // a late callback cannot pop one screen too many.
                onDeleteDiary = { onDeleted ->
                    viewModel.deleteDiary {
                        if (navController.currentBackStackEntry?.id == entry.id) onDeleted()
                    }
                },
                // T10: 保存并返回 only pops once the save really landed.
                onSaveAndReturn = { onSaved ->
                    viewModel.save {
                        if (navController.currentBackStackEntry?.id == entry.id) onSaved()
                    }
                },
                resolveImage = viewModel::imageFor,
                onImageCaptionChanged = viewModel::setImageCaption,
                resolveMedia = viewModel::mediaState,
                onRemoveMedia = viewModel::removeMedia,
                onMediaCaptionChanged = viewModel::setMediaCaption,
                onActivate = { target ->
                    when {
                        target.startsWith("meteor://image/") ||
                            target.startsWith("meteor://media/") ->
                            navController.navigate("media/${Uri.encode(target)}")

                        target.startsWith("meteor://person/") ->
                            navController.navigate(
                                "people/${Uri.encode(target.removePrefix("meteor://person/"))}",
                            )

                        target.startsWith("meteor://diary/") ->
                            navController.navigate(
                                "$ROUTE_DIARY_EDIT/${target.removePrefix("meteor://diary/")}",
                            )

                        else -> context.openInBrowser(target)
                    }
                },
            )
        }
    }

    // 通知点击 → 详情页（ADR-068）。通知在 Activity 可能还没起来时投递，所以它只
    // 记下「要打开哪个问题」（QuestionOpenRequest），导航图建好后才在这里消费一次。
    // 放在 NavHost { } 之后：上面的 block 不是 Composable 作用域，拿不到 remember /
    // LaunchedEffect。QuestionOpenRequest 是普通 @Singleton，hiltViewModel() 取不到，
    // 所以经 QuestionOpenEntryPoint 从 Application 拿同一个实例。
    val appContext = LocalContext.current.applicationContext
    val openRequest = remember(appContext) {
        EntryPointAccessors
            .fromApplication(appContext, QuestionOpenEntryPoint::class.java)
            .questionOpenRequest()
    }
    val pendingQuestion by openRequest.pending.collectAsStateWithLifecycle()
    LaunchedEffect(pendingQuestion) {
        val questionId = openRequest.consume() ?: return@LaunchedEffect
        navController.navigate(questionRoute(questionId))
    }
}

@Composable
private fun recordTypeLabel(type: RecordType): String = stringResource(
    when (type) {
        RecordType.DIARY -> R.string.type_diary
        RecordType.MOOD -> R.string.type_mood
        RecordType.PROFILE -> R.string.type_profile
        RecordType.CHAT_LOG -> R.string.type_chat_log
        RecordType.PERSONA -> R.string.type_persona
        RecordType.QUESTION -> R.string.type_question
    },
)

/** Human label for a bundled skill; unknown names fall back to the raw id. */
@Composable
private fun aiSkillLabel(name: String): String = when (name) {
    "meteor-persona-chat" -> stringResource(AiR.string.ai_skill_persona_chat)
    "meteor-persona-distill" -> stringResource(AiR.string.ai_skill_persona_distill)
    "meteor-archive-qa" -> stringResource(AiR.string.ai_skill_archive_qa)
    else -> name
}

/** Maps a provider error to copy that never includes archive content. */
@Composable
private fun aiErrorText(code: Int, detail: String?): String? {
    if (code == 0 && detail == null) return null
    return when {
        detail == "web-tools-unavailable" ||
            detail?.startsWith("web-tools-require-") == true -> stringResource(AiR.string.ai_web_unavailable)
        detail == "files-require-deepseek-flash" -> stringResource(AiR.string.ai_file_not_supported)
        detail == "file-delete-failed" -> stringResource(AiR.string.ai_file_delete_error)
        detail == "file-limit" -> stringResource(AiR.string.ai_file_limit)
        detail == "file-expired" -> stringResource(AiR.string.ai_file_expired)
        detail == "unsupported-file-type" ||
            detail == "file-size-out-of-range" ||
            detail?.startsWith("file-") == true -> stringResource(AiR.string.ai_file_error)
        detail?.startsWith("chat-store-") == true -> stringResource(AiR.string.ai_chat_storage_error)
        detail == "not-configured" || detail == "missing-api-key" -> stringResource(AiR.string.ai_need_config)
        detail == "empty-response" -> stringResource(AiR.string.ai_error_empty)
        detail == "content-filter" -> stringResource(AiR.string.ai_error_content_filter)
        detail == "tts-unavailable" -> stringResource(AiR.string.ai_speech_unavailable)
        detail == "tts-failed" -> stringResource(AiR.string.ai_speech_failed)
        code == 401 || code == 403 -> stringResource(AiR.string.ai_error_auth)
        code == 429 -> stringResource(AiR.string.ai_error_rate)
        code >= 500 || code == 0 -> stringResource(AiR.string.ai_error_network)
        else -> stringResource(AiR.string.ai_error_other, detail ?: code.toString())
    }
}

@Composable
private fun aiBlockedText(blocked: AiBlocked?): String? = when (blocked) {
    AiBlocked.DISABLED -> stringResource(AiR.string.ai_need_disabled)
    AiBlocked.NEEDS_CONSENT -> stringResource(AiR.string.ai_need_consent)
    AiBlocked.NEEDS_KEY -> stringResource(AiR.string.ai_need_key)
    AiBlocked.NEEDS_CONFIG -> stringResource(AiR.string.ai_need_config)
    null -> null
}

@Composable
private fun aiTestText(test: AiTestState): String? = when {
    !test.finished -> null
    test.ok -> stringResource(AiR.string.ai_settings_test_ok)
    else -> stringResource(
        AiR.string.ai_settings_test_fail,
        if (test.code == 0) stringResource(AiR.string.ai_need_config) else "HTTP ${test.code}",
    )
}

/**
 * System image picker, reduced to "read these bytes".
 *
 * Shared by the diary and person editors: both hand the result to their view
 * model, which compresses, encrypts and appends the reference itself.
 */
@Composable
private fun rememberImagePicker(onBytes: (ByteArray) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    runCatching { context.contentResolver.openInputStream(uri)?.readBytes() }
                        .getOrNull()
                }
                if (bytes != null) onBytes(bytes)
            }
        }
    }
    return { launcher.launch("image/*") }
}

@Composable
private fun rememberAttachmentPicker(onUris: (List<Uri>) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onUris(uris)
    }
    return { launcher.launch(arrayOf("*/*")) }
}

/**
 * Multi-select picker for the person editor's media insertion (ADR-052 §5 E).
 *
 * The person editor already takes plain `Uri`s and resolves metadata inside its
 * view model through [MediaImporter], so this only has to hand the system picker
 * the right MIME filters.
 */
/**
 * Path to the standalone media picker (ADR-059). The result comes back through
 * the previous entry's `savedStateHandle`, so the editor never has to know how
 * the picker was drawn.
 */
private fun mediaPickerRoute(personId: String?, kinds: Set<MediaKind>): String {
    val person = personId?.takeIf { it.isNotBlank() }?.let { Uri.encode(it) }.orEmpty()
    val kindList = kinds.joinToString(",") { it.name }
    return "media-picker?person=${Uri.encode(person)}&kinds=${Uri.encode(kindList)}"
}

/**
 * Delivers the device URIs returned by the standalone picker and clears the
 * result, so a configuration change cannot replay the insertion twice.
 *
 * The picker only chooses; the host inserts placeholder cards and runs the
 * import in the background (ADR-061).
 */
@Composable
private fun HandleMediaPickerResult(
    navController: NavHostController,
    onIds: (List<String>) -> Unit,
) {
    val handle = navController.currentBackStackEntry?.savedStateHandle ?: return
    val result = handle.get<ArrayList<String>>(MEDIA_PICKER_RESULT)
    LaunchedEffect(result) {
        if (result.isNullOrEmpty()) return@LaunchedEffect
        onIds(result)
        handle.remove<ArrayList<String>>(MEDIA_PICKER_RESULT)
    }
}

@Composable
private fun rememberMediaUriPicker(onUris: (List<Uri>) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onUris(uris)
    }
    return { launcher.launch(arrayOf("image/*", "video/*", "audio/*")) }
}

@Composable
private fun rememberAiFilePicker(onUris: (List<Uri>) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onUris(uris)
    }
    return { launcher.launch(arrayOf("*/*")) }
}

@Composable
private fun RefreshOnResume(block: () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) block()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}
