package com.meteor.memory.feature.ai

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.core.ui.meteorDepth
import com.meteor.memory.core.ui.meteorOpaqueFill

/** One recurring term with how often it occurs. */
data class PersonaTopicRow(val term: String, val count: Int)

/** One stored line, dated by the record it came from. */
data class PersonaQuoteRow(val dateLabel: String, val text: String)

/** Everything the persona screen renders, already formatted by the caller. */
data class PersonaUi(
    val displayName: String,
    val distilled: Boolean,
    val body: String,
    val generatedLabel: String? = null,
    val providerLabel: String? = null,
    val skillLabel: String? = null,
    val recordCount: Int = 0,
    val diaryMentions: Int = 0,
    val topics: List<PersonaTopicRow> = emptyList(),
    val quotes: List<PersonaQuoteRow> = emptyList(),
)

/**
 * One person's digital persona: the model-written body (when distilled), the
 * local statistics, the explicit "distill over the network" action and the
 * entry into conversation.
 */
@Composable
fun PersonaScreen(
    persona: PersonaUi,
    providerLabel: String,
    sendsTo: String,
    busy: Boolean,
    error: String?,
    blockedMessage: String?,
    onDistill: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showConfirm by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PersonaAvatar(name = persona.displayName)
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    text = persona.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.persona_title),
                    style = MaterialTheme.typography.labelSmall,
                    // The persona is what the assistant is built from, so the header
                    // takes the assistant hue (tertiary) — the same one the persona card
                    // in the chat sheet and the reply bubbles wear.
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            TextButton(onClick = onBack) { Text(stringResource(R.string.ai_back)) }
        }
        HorizontalDivider()

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "summary") {
                Surface(
                    // A card that is inserted or moved settles on the critically damped
                    // spring; the keys are stable strings, never an index.
                    modifier = Modifier
                        .animateItem(
                            fadeInSpec = glide(),
                            placementSpec = glide<IntOffset>(),
                        )
                        .fillMaxWidth()
                        .meteorDepth(
                            level = MeteorDepthLevel.Card,
                            shape = RoundedCornerShape(22.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        ),
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Two local counters, two hues: records are the user's own
                        // material (primary), diary mentions are how often it came up
                        // (secondary). Container fills the chip, `onContainer` inks it,
                        // so the two stay legible on every palette.
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PersonaTag(
                                text = stringResource(
                                    R.string.persona_stats_records,
                                    persona.recordCount,
                                ),
                                fill = MaterialTheme.colorScheme.primaryContainer,
                                ink = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            PersonaTag(
                                text = stringResource(
                                    R.string.persona_stats_diaries,
                                    persona.diaryMentions,
                                ),
                                fill = MaterialTheme.colorScheme.secondaryContainer,
                                ink = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }

                        if (persona.distilled) {
                            val generated = persona.generatedLabel
                            if (generated != null) {
                                Text(
                                    text = stringResource(R.string.persona_generated, generated),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val provider = persona.providerLabel
                            val skill = persona.skillLabel
                            if (provider != null && skill != null) {
                                Text(
                                    text = stringResource(R.string.persona_by, provider, skill),
                                    style = MaterialTheme.typography.bodySmall,
                                    // Written by the model, so it wears the assistant hue.
                                    color = MaterialTheme.colorScheme.tertiary,
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.persona_body_missing),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }

                        val blocked = blockedMessage
                        if (blocked != null) {
                            Text(text = blocked, style = MaterialTheme.typography.bodyMedium)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { showConfirm = true },
                                enabled = !busy && blocked == null,
                                shape = RoundedCornerShape(22.dp),
                            ) {
                                Text(
                                    text = stringResource(
                                        when {
                                            busy -> R.string.persona_distilling
                                            persona.distilled -> R.string.persona_redistill
                                            else -> R.string.persona_distill
                                        },
                                    ),
                                )
                            }
                            OutlinedButton(
                                onClick = onOpenChat,
                                enabled = !busy,
                                shape = RoundedCornerShape(22.dp),
                            ) {
                                Text(stringResource(R.string.persona_open_chat))
                            }
                            if (blocked != null) {
                                TextButton(onClick = onOpenAiSettings) {
                                    Text(stringResource(R.string.ai_open_settings))
                                }
                            }
                        }

                        val message = error
                        if (message != null) {
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }

                        Text(
                            text = stringResource(R.string.ai_send_to, providerLabel),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (persona.distilled) {
                item(key = "body") {
                    Surface(
                        modifier = Modifier
                            .animateItem(
                                fadeInSpec = glide(),
                                placementSpec = glide<IntOffset>(),
                            )
                            .fillMaxWidth()
                            .meteorDepth(
                                level = MeteorDepthLevel.Card,
                                shape = RoundedCornerShape(22.dp),
                                tint = MaterialTheme.colorScheme.tertiary,
                            ),
                        // The distilled body is the model's own writing about this
                        // person, so it sits on the assistant hue's container — the same
                        // fill a reply bubble wears — with a hairline of the base hue.
                        // Composited over the page rather than translucent: this card
                        // carries a shadow, and a translucent fill would let it show
                        // through the card itself.
                        color = meteorOpaqueFill(
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.38f),
                        ),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f),
                        ),
                    ) {
                        Text(
                            text = persona.body,
                            modifier = Modifier.padding(18.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            item(key = "topics") {
                Surface(
                    modifier = Modifier
                        .animateItem(
                            fadeInSpec = glide(),
                            placementSpec = glide<IntOffset>(),
                        )
                        .fillMaxWidth()
                        .meteorDepth(
                            level = MeteorDepthLevel.Card,
                            shape = RoundedCornerShape(22.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        ),
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.persona_topics),
                            style = MaterialTheme.typography.titleSmall,
                            // Local statistics about the user's own material, so the
                            // section takes the primary hue.
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (persona.topics.isEmpty()) {
                            Text(
                                text = stringResource(R.string.persona_topics_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            val topCount = persona.topics.maxOf { it.count }.coerceAtLeast(1)
                            persona.topics.forEach { topic ->
                                PersonaTopicBar(topic = topic, topCount = topCount)
                            }
                        }
                    }
                }
            }

            item(key = "quotes") {
                Surface(
                    modifier = Modifier
                        .animateItem(
                            fadeInSpec = glide(),
                            placementSpec = glide<IntOffset>(),
                        )
                        .fillMaxWidth()
                        .meteorDepth(
                            level = MeteorDepthLevel.Card,
                            shape = RoundedCornerShape(22.dp),
                            tint = MaterialTheme.colorScheme.tertiary,
                        ),
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.persona_quotes),
                            style = MaterialTheme.typography.titleSmall,
                            // Snippets the model picked out of the archive: the assistant's
                            // selection, so this section takes the assistant hue.
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                        if (persona.quotes.isEmpty()) {
                            Text(
                                text = stringResource(R.string.persona_quotes_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            persona.quotes.forEach { quote ->
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = quote.dateLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(text = quote.text, style = MaterialTheme.typography.bodyMedium)
                                }
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirm) {
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            title = { Text(stringResource(R.string.persona_confirm_title)) },
            text = { Text(stringResource(R.string.persona_confirm_body, sendsTo)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirm = false
                        onDistill()
                    },
                ) {
                    Text(stringResource(R.string.persona_confirm_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) {
                    Text(stringResource(R.string.persona_confirm_cancel))
                }
            },
        )
    }
}

/** The initial in a circle: a persona's face on this page. */
@Composable
private fun PersonaAvatar(name: String) {
    // The avatar stands for the persona the assistant speaks as, so it wears the
    // assistant hue (tertiary): container fills the circle, base inks the letter.
    // The initial repeats a name that is already the heading right next to it, so it
    // is removed from the accessibility tree rather than announced twice.
    Surface(
        modifier = Modifier
            .size(44.dp)
            .clearAndSetSemantics {},
        shape = CircleShape,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = name.trim().take(1).uppercase().ifEmpty { "?" },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
    }
}

/** One statistic chip: container fill, `onContainer` ink. */
@Composable
private fun PersonaTag(text: String, fill: Color, ink: Color) {
    Surface(color = fill, shape = RoundedCornerShape(16.dp)) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge,
            color = ink,
        )
    }
}

/**
 * One recurring term with a bar for its weight.
 *
 * The bar is scaled against the heaviest term in the list, so the rows compare
 * with each other rather than with an absolute count. It settles on the
 * critically damped spring because a bar that travels is what `glide()` is for;
 * the number beside it stays a plain label.
 */
@Composable
private fun PersonaTopicBar(topic: PersonaTopicRow, topCount: Int) {
    val weight by animateFloatAsState(
        targetValue = (topic.count.toFloat() / topCount).coerceIn(0f, 1f),
        animationSpec = glide(),
        label = "personaTopicWeight",
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = topic.term, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = stringResource(R.string.persona_topic_weight, topic.count),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(
            progress = { weight },
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.primaryContainer,
        )
    }
}

/*
 * Motion value duplicated rather than imported: `MotionTokens` lives in `:app`
 * and a feature module must not depend on it (docs/DEVELOPMENT.md §15.2).
 * `glide()` below is `MotionTokens.glide()`: critically damped, so a value that
 * travels or resizes settles without overshooting. Opacity and colour stay on
 * tweens; nothing here animates them.
 */

/** Critically damped spring, matching `MotionTokens.glide()`. */
private fun <T> glide(): SpringSpec<T> =
    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
