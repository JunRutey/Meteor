package com.meteor.memory.ui.life

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.meteor.memory.R
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.core.ui.MeteorDepthText
import com.meteor.memory.core.ui.meteorDepth
import com.meteor.memory.ui.components.MeteorCard
import com.meteor.memory.ui.components.MeteorEmptyState
import com.meteor.memory.ui.components.MeteorRadii
import com.meteor.memory.ui.components.MeteorReveal
import com.meteor.memory.ui.components.MeteorSpacing
import com.meteor.memory.ui.components.MeteorWaveProgress
import com.meteor.memory.ui.decor.BackdropVariant
import com.meteor.memory.ui.decor.MeteorBackdrop
import com.meteor.memory.ui.theme.Accent
import com.meteor.memory.ui.theme.LocalAccents
import com.meteor.memory.ui.theme.ScreenProfile
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * 生辰页：在线时长 + 大字号年龄 + 下次生日倒计时 + 动态波浪这一岁进度。
 *
 * 视觉按设计稿：76sp 整数部分、32sp 小数部分与 14sp 右下角「岁了」同行、
 * 倒计时卡片、波浪进度条与 13% 留白。年龄每秒刷新，直接复用 [LifePageState] 的指标。
 * 屏幕比例适配见 [ScreenProfile]：窄屏缩放英雄数字、矮屏收紧纵向节奏、宽屏把
 * 英雄区与倒计时卡并排，避免平板上出现一整列被拉宽的卡片。
 *
 * 配色来自 [LocalAccents]：年龄整数与小数各用一个色相，四个倒计时单元依次轮换，
 * 进度条再换一个，页面因此有了色相层次而不是一整片蓝灰。页面本身不再刷底色，
 * 全局极光从 [com.meteor.memory.ui.MeteorRoot] 透上来；这里只在自己的英雄区
 * 叠一层局部轨道装饰（不是全屏 Aurora）。
 */
@Composable
fun LifeClockScreen(
    state: LifePageState,
    onRetry: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenBirthDate: () -> Unit,
    /**
     * Space the host keeps free at the bottom of the page for something floating
     * over it (the home tab bar): the scroll column ends with this much extra
     * room so the footer can scroll clear of it.
     */
    contentBottomInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnStart = rememberUpdatedState(onStart)
    val currentOnStop = rememberUpdatedState(onStop)
    DisposableEffect(lifecycleOwner) {
        val lifecycle = lifecycleOwner.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> currentOnStart.value()
                Lifecycle.Event.ON_STOP -> currentOnStop.value()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        // Switching the home tab disposes and re-creates this composable without
        // any lifecycle event, so a screen that is already started must kick the
        // ticker off right here — otherwise the countdown would stay frozen.
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) currentOnStart.value()
        onDispose {
            lifecycle.removeObserver(observer)
            currentOnStop.value()
        }
    }

    val accents = LocalAccents.current
    Box(modifier = modifier.fillMaxSize()) {
        when (state) {
            LifePageState.Loading -> CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = accents.sky.base,
            )

            LifePageState.Missing -> MeteorEmptyState(
                title = stringResource(R.string.life_missing_profile),
                body = stringResource(R.string.life_missing_profile_body),
                modifier = Modifier.align(Alignment.Center),
                accent = accents.iris,
                action = {
                    Button(onClick = onOpenBirthDate) {
                        Text(text = stringResource(R.string.life_set_birth_date))
                    }
                },
            )

            LifePageState.Failed -> MeteorCard(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(MeteorSpacing.xl),
                accent = accents.coral,
            ) {
                Text(
                    text = stringResource(R.string.life_load_failed),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(MeteorSpacing.lg))
                Button(
                    onClick = onRetry,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(text = stringResource(R.string.life_retry))
                }
            }

            is LifePageState.Ready -> MeteorReveal(visible = true) {
                LifeClockContent(
                    profile = state.profile,
                    metrics = state.metrics,
                    contentBottomInset = contentBottomInset,
                )
            }
        }
    }
}

@Composable
private fun LifeClockContent(
    profile: BirthProfile,
    metrics: BirthdayMetrics,
    contentBottomInset: Dp,
) {
    val locale = LocalLocale.current.platformLocale
    val dateFormatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale)
    }
    // A lunar birthday only shows its lunar form: pairing it with the Gregorian
    // date of the birth year invites a comparison against the next birthday's
    // Gregorian date, and those two legitimately differ because a fixed lunar
    // date drifts across Gregorian years.
    val birthday = when (profile) {
        is BirthProfile.Solar -> stringResource(
            R.string.life_birthday_solar,
            dateFormatter.format(profile.gregorianDate),
        )

        is BirthProfile.Lunar -> if (profile.leapMonth) {
            stringResource(
                R.string.life_birthday_lunar_leap,
                profile.year,
                profile.month,
                profile.day,
            )
        } else {
            stringResource(
                R.string.life_birthday_lunar,
                profile.year,
                profile.month,
                profile.day,
            )
        }
    }

    val ageText = String.format(locale, "%.9f", metrics.ageYears)
    val wholeAge = ageText.substringBefore('.')
    val fractionAge = "." + ageText.substringAfter('.')
    val days = metrics.secondsUntilBirthday / SECONDS_PER_DAY
    val hours = (metrics.secondsUntilBirthday % SECONDS_PER_DAY) / SECONDS_PER_HOUR
    val minutes = (metrics.secondsUntilBirthday % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
    val seconds = metrics.secondsUntilBirthday % SECONDS_PER_MINUTE
    val nextBirthdayLabel = dateFormatter.format(metrics.nextBirthday)
    val progress = ((metrics.ageYears % 1.0) * 100.0).toInt().coerceIn(0, 100)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screen = ScreenProfile.of(maxWidth, maxHeight)
        val compact = screen.short || screen.narrow
        val horizontalPadding = if (screen.wide) MeteorSpacing.xl else MeteorSpacing.lg
        val heroColumnWidth = if (screen.wide) {
            // Mirror the 1f : 1.1f weights of the two-column row below.
            (maxWidth - horizontalPadding * 2 - MeteorSpacing.xl) / 2.1f
        } else {
            maxWidth - horizontalPadding * 2
        }
        // 76sp + 9 decimals + 「岁了」 needs ~310dp; scale it down on split-screen
        // phones and in the narrow half of a two-column tablet layout.
        val heroScale = when {
            screen.short -> 0.70f
            heroColumnWidth < 290.dp -> 0.80f
            heroColumnWidth < 310.dp -> 0.90f
            else -> 1f
        }
        // On unusually tall phones, take a little of the extra height as top air
        // so the content does not sit pinned to the top with a blank bottom.
        val topBreathing = if (screen.tall) {
            ((maxHeight - 720.dp) / 4f).coerceAtMost(48.dp)
        } else {
            0.dp
        }
        val sectionGap = if (compact) MeteorSpacing.md else MeteorSpacing.xl

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    top = MeteorSpacing.lg + topBreathing,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 960.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LifeStatusRow(
                    elapsedHours = metrics.elapsedHours,
                    compact = compact,
                )

                if (screen.wide) {
                    Spacer(Modifier.height(sectionGap))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(MeteorSpacing.xl),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LifeHero(
                            wholeAge = wholeAge,
                            fractionAge = fractionAge,
                            birthday = birthday,
                            compact = compact,
                            scale = heroScale,
                            modifier = Modifier.weight(1f),
                        )
                        LifeCountdownCard(
                            nextBirthdayLabel = nextBirthdayLabel,
                            days = days,
                            hours = hours,
                            minutes = minutes,
                            seconds = seconds,
                            progress = progress,
                            compact = compact,
                            twoColumnUnits = false,
                            modifier = Modifier.weight(1.1f),
                        )
                    }
                } else {
                    Spacer(Modifier.height(sectionGap))
                    LifeHero(
                        wholeAge = wholeAge,
                        fractionAge = fractionAge,
                        birthday = birthday,
                        compact = compact,
                        scale = heroScale,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(sectionGap))
                    LifeCountdownCard(
                        nextBirthdayLabel = nextBirthdayLabel,
                        days = days,
                        hours = hours,
                        minutes = minutes,
                        seconds = seconds,
                        progress = progress,
                        compact = compact,
                        // Short *and* narrow viewports cannot fit four readable
                        // countdown tiles across one row; switch to a 2×2 grid.
                        twoColumnUnits = screen.short && screen.narrow,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Text(
                    text = stringResource(R.string.life_footer),
                    modifier = Modifier.padding(
                        top = if (compact) MeteorSpacing.lg else MeteorSpacing.xl,
                        bottom = if (compact) MeteorSpacing.md else MeteorSpacing.xl,
                    ),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(contentBottomInset))
            }
        }
    }
}

@Composable
private fun LifeStatusRow(
    elapsedHours: Long,
    compact: Boolean,
) {
    val accents = LocalAccents.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = MeteorSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.life_online_status),
            fontSize = if (compact) 14.sp else 15.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(MeteorSpacing.md))
        Box(
            modifier = Modifier
                .heightIn(min = 36.dp)
                .meteorDepth(
                    level = MeteorDepthLevel.Control,
                    shape = RoundedCornerShape(MeteorRadii.pill),
                    tint = accents.amber.base,
                )
                .background(accents.amber.container, RoundedCornerShape(MeteorRadii.pill))
                .padding(horizontal = 14.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.life_elapsed_hours, elapsedHours),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = accents.amber.onContainer,
            )
        }
    }
}

@Composable
private fun LifeHero(
    wholeAge: String,
    fractionAge: String,
    birthday: String,
    compact: Boolean,
    scale: Float,
    modifier: Modifier = Modifier,
) {
    val accents = LocalAccents.current
    // The hero is the one place on this page that carries decoration: an orbit
    // field sized to the block itself, so it reads as a halo around the age
    // instead of a second page background.
    Box(modifier) {
        MeteorBackdrop(
            variant = BackdropVariant.Orbit,
            intensity = 0.5f,
            modifier = Modifier.matchParentSize(),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = if (compact) MeteorSpacing.xs else MeteorSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.life_age_prefix),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.padding(top = if (compact) 2.dp else 6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                // The age is the page's one hero, and it changes every
                // second. [MeteorDepthText] gives it a lit fill and a
                // two-layer shadow derived from its own accent; with the
                // shadow switch off it is the plain text it always was.
                MeteorDepthText(
                    text = wholeAge,
                    tint = accents.sky.base,
                    style = LocalTextStyle.current.copy(
                        fontSize = (76 * scale).sp,
                        lineHeight = (80 * scale).sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                )
                MeteorDepthText(
                    text = fractionAge,
                    tint = accents.teal.base,
                    style = LocalTextStyle.current.copy(
                        fontSize = (32 * scale).sp,
                        lineHeight = (40 * scale).sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
                // The unit is a footnote to the number: bottom-aligned with the
                // decimal digits and clearly smaller, so it reads as the
                // bottom-right corner of the changing age instead of a peer.
                Text(
                    text = stringResource(R.string.life_age_suffix),
                    modifier = Modifier.padding(start = MeteorSpacing.xs, bottom = (3 * scale).dp),
                    fontSize = (14 * scale).sp,
                    lineHeight = (18 * scale).sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = stringResource(R.string.life_age_caption),
                modifier = Modifier.padding(top = if (compact) MeteorSpacing.xs else MeteorSpacing.md),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // A fixed height clipped the chip once the label wrapped (long lunar
            // dates and large font scales). Let it grow; single-line content
            // still keeps the 36dp pill shape.
            Box(
                modifier = Modifier
                    .padding(top = if (compact) MeteorSpacing.sm else MeteorSpacing.md)
                    .heightIn(min = 36.dp)
                    .meteorDepth(
                        level = MeteorDepthLevel.Control,
                        shape = RoundedCornerShape(MeteorRadii.pill),
                        tint = accents.iris.base,
                    )
                    .background(accents.iris.container, RoundedCornerShape(MeteorRadii.pill))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = birthday,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = accents.iris.onContainer,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun LifeCountdownCard(
    nextBirthdayLabel: String,
    days: Long,
    hours: Long,
    minutes: Long,
    seconds: Long,
    progress: Int,
    compact: Boolean,
    twoColumnUnits: Boolean,
    modifier: Modifier = Modifier,
) {
    val accents = LocalAccents.current
    MeteorCard(
        modifier = modifier,
        accent = accents.teal,
        contentPadding = if (compact) MeteorSpacing.md else MeteorSpacing.lg,
    ) {
        Text(
            text = nextBirthdayLabel,
            modifier = Modifier.fillMaxWidth(),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        val unitsTop = if (compact) MeteorSpacing.sm else 14.dp
        if (twoColumnUnits) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = unitsTop),
                verticalArrangement = Arrangement.spacedBy(MeteorSpacing.sm),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MeteorSpacing.sm),
                ) {
                    CountdownUnit(
                        value = days,
                        label = stringResource(R.string.life_countdown_days),
                        accent = accents.sky,
                        compact = true,
                        modifier = Modifier.weight(1f),
                    )
                    CountdownUnit(
                        value = hours,
                        label = stringResource(R.string.life_countdown_hours),
                        accent = accents.teal,
                        compact = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MeteorSpacing.sm),
                ) {
                    CountdownUnit(
                        value = minutes,
                        label = stringResource(R.string.life_countdown_minutes),
                        accent = accents.sage,
                        compact = true,
                        modifier = Modifier.weight(1f),
                    )
                    CountdownUnit(
                        value = seconds,
                        label = stringResource(R.string.life_countdown_seconds),
                        accent = accents.amber,
                        compact = true,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = unitsTop),
                horizontalArrangement = Arrangement.spacedBy(MeteorSpacing.sm),
            ) {
                CountdownUnit(
                    value = days,
                    label = stringResource(R.string.life_countdown_days),
                    accent = accents.sky,
                    compact = compact,
                    modifier = Modifier.weight(1f),
                )
                CountdownUnit(
                    value = hours,
                    label = stringResource(R.string.life_countdown_hours),
                    accent = accents.teal,
                    compact = compact,
                    modifier = Modifier.weight(1f),
                )
                CountdownUnit(
                    value = minutes,
                    label = stringResource(R.string.life_countdown_minutes),
                    accent = accents.sage,
                    compact = compact,
                    modifier = Modifier.weight(1f),
                )
                CountdownUnit(
                    value = seconds,
                    label = stringResource(R.string.life_countdown_seconds),
                    accent = accents.amber,
                    compact = compact,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        MeteorWaveProgress(
            progress = progress / 100f,
            modifier = Modifier.padding(top = if (compact) MeteorSpacing.sm else MeteorSpacing.lg),
            accent = accents.coral,
            height = if (compact) 10.dp else 14.dp,
        )
        Text(
            text = stringResource(R.string.life_year_progress, progress),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = MeteorSpacing.sm),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CountdownUnit(
    value: Long,
    label: String,
    accent: Accent,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    MeteorCard(
        modifier = modifier,
        accent = accent,
        tinted = true,
        // A countdown unit sits *inside* the countdown card, so it must not
        // cast a shadow of its own: a shadow onto the card it already rests on
        // only darkens that card, and four of them turned the page into a
        // smudge. The tint and the hairline already separate it.
        depth = MeteorDepthLevel.Flat,
        contentPadding = if (compact) MeteorSpacing.sm else MeteorSpacing.md,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (compact) 44.dp else 52.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // 天 / 时 / 分 / 秒：数字本身带层次，而不是只有外框。秒这一格每秒
            // 变一次，两层投影每变一次各排一次版——对几个数字来说可以忽略。
            MeteorDepthText(
                text = value.toString(),
                tint = accent.base,
                style = LocalTextStyle.current.copy(
                    fontSize = if (compact) 22.sp else 28.sp,
                    lineHeight = if (compact) 26.sp else 32.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
            )
            Text(
                text = label,
                modifier = Modifier.padding(top = 2.dp),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val SECONDS_PER_DAY = 24 * 60 * 60
private const val SECONDS_PER_HOUR = 60 * 60
private const val SECONDS_PER_MINUTE = 60
