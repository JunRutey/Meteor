package com.meteor.memory.feature.ai

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.core.ui.meteorDepth
import com.meteor.memory.core.ui.meteorOpaqueFill
import java.text.NumberFormat

/** Lifetime AI chat accounting, shown on the dedicated usage page and summaries. */
data class AiUsageTotals(
    val tokens: Long = 0,
    val requests: Int = 0,
    val elapsedMs: Long = 0,
    val cacheHitTokens: Long = 0,
    val cacheTokens: Long = 0,
)

/** Dedicated usage page; the AI settings page no longer carries the statistics card. */
@Composable
fun AiUsageScreen(
    usageTotals: AiUsageTotals,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AiSubPageHeader(
            title = stringResource(R.string.ai_usage_page_title),
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
        ) {
            AiUsageTotalsCard(usageTotals)
        }
    }
}

/** Compact entry used by Settings and by the chat settings sheet. */
@Composable
internal fun AiUsageSummaryCard(
    totals: AiUsageTotals,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .meteorDepth(
                level = MeteorDepthLevel.Control,
                shape = RoundedCornerShape(16.dp),
                tint = MaterialTheme.colorScheme.secondary,
            )
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        // An entry into another page, not a statistic itself: the secondary hue marks
        // it as chrome, so the primary one stays for the numbers on the usage page.
        // The wash is composited over the page colour rather than painted
        // translucent: the shadow is drawn behind this surface, and a
        // translucent fill let it show through the middle of the card.
        color = meteorOpaqueFill(
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.ai_usage_page_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    text = stringResource(
                        R.string.ai_usage_summary_line,
                        NumberFormat.getIntegerInstance().format(totals.tokens),
                        totals.requests,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AiIcon(
                AiIconKind.ChevronRight,
                iconSize = 16.dp,
                tint = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@Composable
private fun AiUsageTotalsCard(totals: AiUsageTotals) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .meteorDepth(
                level = MeteorDepthLevel.Card,
                shape = RoundedCornerShape(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            ),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.ai_usage_total_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.ai_usage_total_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Three counters, three hues: tokens are what the user spends (primary),
            // requests are how often they ask (secondary), elapsed time is what it
            // cost them (tertiary). Each tile fills with its container and inks the
            // number with its base, so the three read as three kinds of thing rather
            // than as one list of equal rows.
            AiStatTile(
                label = stringResource(R.string.ai_usage_total_tokens),
                value = NumberFormat.getIntegerInstance().format(totals.tokens),
                fill = MaterialTheme.colorScheme.primaryContainer,
                ink = MaterialTheme.colorScheme.primary,
            )
            AiStatTile(
                label = stringResource(R.string.ai_usage_total_requests),
                value = NumberFormat.getIntegerInstance().format(totals.requests.toLong()),
                fill = MaterialTheme.colorScheme.secondaryContainer,
                ink = MaterialTheme.colorScheme.secondary,
            )
            AiStatTile(
                label = stringResource(R.string.ai_usage_total_elapsed),
                value = aiElapsedLabel(totals.elapsedMs),
                fill = MaterialTheme.colorScheme.tertiaryContainer,
                ink = MaterialTheme.colorScheme.tertiary,
            )
            if (totals.cacheTokens > 0) {
                // The counters are Long (lifetime totals can exceed Int), and the
                // row takes a percentage: convert once, here, rather than widening
                // the row's parameter to a type it never needs.
                val percent = (totals.cacheHitTokens * 100 / totals.cacheTokens).toInt()
                AiCacheRow(percent = percent)
            }
        }
    }
}

@Composable
private fun AiStatTile(
    label: String,
    value: String,
    fill: Color,
    ink: Color,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = fill.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = ink,
            )
        }
    }
}

/**
 * Cache hit rate: the one number on this page that is a share of something, so
 * it gets a bar instead of a tile. The bar is the secondary hue — the same
 * "how often" hue the request counter uses — and its fill settles on a spring
 * because a bar that travels is exactly what `glide()` is for.
 */
@Composable
private fun AiCacheRow(percent: Int) {
    val fraction by animateFloatAsState(
        targetValue = (percent / 100f).coerceIn(0f, 1f),
        animationSpec = glide(),
        label = "cacheHitRate",
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.ai_usage_total_cache),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.ai_usage_total_cache_value, percent),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.secondary,
            trackColor = MaterialTheme.colorScheme.secondaryContainer,
        )
    }
}

@Composable
private fun aiElapsedLabel(elapsedMs: Long): String {
    val seconds = (elapsedMs / 1000).coerceAtLeast(0)
    return when {
        seconds >= 3600 -> stringResource(
            R.string.ai_usage_duration_hours_minutes,
            seconds / 3600,
            (seconds % 3600) / 60,
        )

        seconds >= 60 -> stringResource(
            R.string.ai_usage_duration_minutes_seconds,
            seconds / 60,
            seconds % 60,
        )

        else -> stringResource(R.string.ai_usage_duration_seconds, seconds)
    }
}

/*
 * Motion value duplicated rather than imported: `MotionTokens` lives in `:app`
 * and a feature module must not depend on it (docs/DEVELOPMENT.md §15.2).
 * `glide()` below is `MotionTokens.glide()`: critically damped, so a travelling
 * value settles without overshooting.
 */

/** Critically damped spring, matching `MotionTokens.glide()`. */
private fun <T> glide(): SpringSpec<T> =
    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
