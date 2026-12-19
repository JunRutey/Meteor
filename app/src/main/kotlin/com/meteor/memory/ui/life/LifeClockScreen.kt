package com.meteor.memory.ui.life

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import com.meteor.memory.ui.components.MeteorProgress
import com.meteor.memory.ui.components.MeteorRadii
import com.meteor.memory.ui.components.MeteorReveal
import com.meteor.memory.ui.components.MeteorSpacing
import com.meteor.memory.ui.decor.BackdropVariant
import com.meteor.memory.ui.decor.MeteorBackdrop
import com.meteor.memory.ui.theme.Accent
import com.meteor.memory.ui.theme.LocalAccents
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * 生辰页：在线时长 + 大字号年龄 + 下次生日倒计时。
 *
 * 视觉按设计稿：76sp 整数部分、32sp 小数部分与 14sp 右下角「岁了」同行、
 * 倒计时卡片、8dp 进度条与 13% 留白。年龄每秒刷新，直接复用 [LifePageState] 的指标。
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
    val accents = LocalAccents.current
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = MeteorSpacing.lg, end = MeteorSpacing.lg, top = MeteorSpacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = MeteorSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.life_online_status),
                fontSize = 15.sp,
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
                    text = stringResource(R.string.life_elapsed_hours, metrics.elapsedHours),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = accents.amber.onContainer,
                )
            }
        }

        // The hero is the one place on this page that carries decoration: an orbit
        // field sized to the block itself, so it reads as a halo around the age
        // instead of a second page background.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = MeteorSpacing.xl),
        ) {
            MeteorBackdrop(
                variant = BackdropVariant.Orbit,
                intensity = 0.5f,
                modifier = Modifier.matchParentSize(),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = MeteorSpacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.life_age_prefix),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.padding(top = 6.dp),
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
                            fontSize = 76.sp,
                            lineHeight = 80.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                    )
                    MeteorDepthText(
                        text = fractionAge,
                        tint = accents.teal.base,
                        style = LocalTextStyle.current.copy(
                            fontSize = 32.sp,
                            lineHeight = 40.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                    // The unit is a footnote to the number: bottom-aligned with the
                    // decimal digits and clearly smaller, so it reads as the
                    // bottom-right corner of the changing age instead of a peer.
                    Text(
                        text = stringResource(R.string.life_age_suffix),
                        modifier = Modifier.padding(start = MeteorSpacing.xs, bottom = 3.dp),
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(R.string.life_age_caption),
                    modifier = Modifier.padding(top = MeteorSpacing.md),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Box(
            // A fixed height clipped the chip once the label wrapped (long lunar
            // dates and large font scales). Let it grow; single-line content
            // still keeps the 36dp pill shape.
            modifier = Modifier
                .padding(top = MeteorSpacing.md)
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

        MeteorCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = MeteorSpacing.xl),
            accent = accents.teal,
            contentPadding = MeteorSpacing.lg,
        ) {
            Text(
                text = stringResource(R.string.life_next_birthday_label, nextBirthdayLabel),
                modifier = Modifier.fillMaxWidth(),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(MeteorSpacing.sm),
            ) {
                CountdownUnit(
                    value = days,
                    label = stringResource(R.string.life_countdown_days),
                    accent = accents.sky,
                    modifier = Modifier.weight(1f),
                )
                CountdownUnit(
                    value = hours,
                    label = stringResource(R.string.life_countdown_hours),
                    accent = accents.teal,
                    modifier = Modifier.weight(1f),
                )
                CountdownUnit(
                    value = minutes,
                    label = stringResource(R.string.life_countdown_minutes),
                    accent = accents.sage,
                    modifier = Modifier.weight(1f),
                )
                CountdownUnit(
                    value = seconds,
                    label = stringResource(R.string.life_countdown_seconds),
                    accent = accents.amber,
                    modifier = Modifier.weight(1f),
                )
            }

            MeteorProgress(
                progress = progress / 100f,
                modifier = Modifier.padding(top = MeteorSpacing.lg),
                accent = accents.coral,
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

        Text(
            text = stringResource(R.string.life_footer),
            modifier = Modifier.padding(top = MeteorSpacing.xl, bottom = MeteorSpacing.xl),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(contentBottomInset))
    }
}

@Composable
private fun CountdownUnit(
    value: Long,
    label: String,
    accent: Accent,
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
        contentPadding = MeteorSpacing.md,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // 天 / 时 / 分 / 秒：数字本身带层次，而不是只有外框。秒这一格每秒
            // 变一次，两层投影每变一次各排一次版——对几个数字来说可以忽略。
            MeteorDepthText(
                text = value.toString(),
                tint = accent.base,
                style = LocalTextStyle.current.copy(
                    fontSize = 28.sp,
                    lineHeight = 32.sp,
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
