package com.meteor.memory.ui.search

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteor.memory.R
import com.meteor.memory.core.storage.RecordType
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.ui.components.MeteorCard
import com.meteor.memory.ui.components.MeteorChip
import com.meteor.memory.ui.components.MeteorEmptyState
import com.meteor.memory.ui.components.MeteorSpacing
import com.meteor.memory.ui.theme.Accent
import com.meteor.memory.ui.theme.LocalAccents
import com.meteor.memory.ui.theme.LocalAnimationsEnabled
import com.meteor.memory.ui.theme.MeteorAccents
import com.meteor.memory.ui.theme.MotionTokens

/**
 * 搜索页：页头 + 主题色描边搜索框 + 类型筛选胶囊 + 结果卡片。
 *
 * 筛选在本地对结果做类型过滤：搜索索引里没有独立的「图片」记录
 * （图片挂在日记正文里），所以这里提供 日记 / 心情 / 档案 三类。
 *
 * 每种记录类型有自己的色相（[forType]），筛选胶囊、结果卡的
 * 描边与类型标签都读同一份，所以一眼能看出命中的是哪一类。
 */
@Composable
fun SearchScreen(
    state: SearchUiState,
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenDiary: (java.time.LocalDate) -> Unit,
    onOpenMood: (java.time.LocalDate) -> Unit,
    onOpenAttachment: (String) -> Unit,
    onOpenQuestion: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accents = LocalAccents.current
    val animationsEnabled = LocalAnimationsEnabled.current
    var filter by rememberSaveable { mutableStateOf(SearchFilter.ALL) }
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(48.dp).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                BackChevron(tint = accents.sky.base)
            }
            Text(
                text = stringResource(R.string.search_title),
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(26.dp),
                leadingIcon = { SearchGlyph(tint = accents.sky.base) },
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_hint),
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = accents.sky.base,
                    focusedBorderColor = accents.sky.base,
                    cursorColor = accents.sky.base,
                ),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 标签多于一行宽时横向滑动；padding 放在滚动容器内侧，右侧
                // 末尾也能完整滚出来，而不是被裁掉。
                .horizontalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchFilter.entries.forEach { option ->
                MeteorChip(
                    label = stringResource(option.labelRes),
                    accent = accents.at(option.ordinal),
                    selected = filter == option,
                    onClick = { filter = option },
                )
            }
        }

        when (state) {
            SearchUiState.Loading -> Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            SearchUiState.Idle -> EmptyState(
                title = stringResource(R.string.search_idle),
                subtitle = stringResource(R.string.search_idle_hint),
                accent = accents.sky,
            )

            SearchUiState.Empty -> EmptyState(
                title = stringResource(R.string.search_empty),
                subtitle = stringResource(R.string.search_empty_hint),
                accent = accents.iris,
            )

            is SearchUiState.Failed -> Text(
                text = stringResource(R.string.search_failed, state.message),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp),
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.error,
            )

            is SearchUiState.Results -> {
                val rows = state.rows.filter(filter::matches)
                if (rows.isEmpty()) {
                    EmptyState(
                        title = stringResource(R.string.search_empty),
                        subtitle = stringResource(R.string.search_empty_filter_hint),
                        accent = accents.amber,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 14.dp,
                            bottom = 16.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(rows, key = { it.recordId }) { row ->
                            ResultCard(
                                row = row,
                                accent = accents.forType(row.type),
                                modifier = Modifier.animateItem(
                                    fadeInSpec = if (animationsEnabled) {
                                        MotionTokens.enter<Float>()
                                    } else {
                                        null
                                    },
                                    placementSpec = if (animationsEnabled) {
                                        MotionTokens.item<IntOffset>()
                                    } else {
                                        null
                                    },
                                    fadeOutSpec = if (animationsEnabled) {
                                        MotionTokens.exit<Float>()
                                    } else {
                                        null
                                    },
                                ),
                                onClick = {
                                    when (row.type) {
                                        RecordType.DIARY -> onOpenDiary(row.date)
                                        RecordType.MOOD -> onOpenMood(row.date)
                                        // Attachment hits carry the store id as recordId;
                                        // the album viewer resolves `meteor://file/<id>`
                                        // (ADR-065), so the hit is finally clickable.
                                        RecordType.CHAT_LOG -> onOpenAttachment(row.recordId)
                                        RecordType.QUESTION -> onOpenQuestion(row.recordId)
                                        else -> Unit
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class SearchFilter(val labelRes: Int) {
    ALL(R.string.search_filter_all),
    DIARY(R.string.search_filter_diary),
    MOOD(R.string.search_filter_mood),
    PROFILE(R.string.search_filter_profile),
    FILE(R.string.search_filter_file),
    QUESTION(R.string.search_filter_question),
    ;

    fun matches(row: SearchRow): Boolean = when (this) {
        ALL -> true
        DIARY -> row.type == RecordType.DIARY
        MOOD -> row.type == RecordType.MOOD
        PROFILE -> row.type == RecordType.PROFILE || row.type == RecordType.PERSONA
        // Attachment hits are indexed as CHAT_LOG until ADR-029 lands.
        FILE -> row.type == RecordType.CHAT_LOG
        QUESTION -> row.type == RecordType.QUESTION
    }
}

@Composable
private fun EmptyState(title: String, subtitle: String, accent: Accent) {
    MeteorEmptyState(
        title = title,
        body = subtitle,
        accent = accent,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 36.dp),
    )
}

@Composable
private fun ResultCard(
    row: SearchRow,
    accent: Accent,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    MeteorCard(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick),
        accent = accent,
        // A hit is one row of a result list, not a page's hero card: the tightest
        // rung keeps ten hits from reading as ten slabs.
        depth = MeteorDepthLevel.Control,
        contentPadding = MeteorSpacing.lg,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = row.type.label(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = accent.base,
                )
                Text(
                    text = row.dateLabel,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = row.snippet,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BackChevron(tint: androidx.compose.ui.graphics.Color) {
    Canvas(Modifier.size(22.dp)) {
        val stroke = 1.8.dp.toPx()
        val unit = size.width / 24f
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(15f * unit, 6f * unit)
            lineTo(9f * unit, 12f * unit)
            lineTo(15f * unit, 18f * unit)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun SearchGlyph(
    tint: androidx.compose.ui.graphics.Color,
    glyphSize: androidx.compose.ui.unit.Dp = 22.dp,
) {
    Canvas(Modifier.size(glyphSize)) {
        val stroke = 1.8.dp.toPx()
        val unit = this.size.width / 24f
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

/**
 * The hue of one record type.
 *
 * The mapping is fixed per type rather than per row position: a search result
 * list then reads as "these three are diaries, this one is a mood", which is
 * what the type label already says in words.
 */
private fun MeteorAccents.forType(type: RecordType): Accent = when (type) {
    RecordType.DIARY -> sky
    RecordType.MOOD -> amber
    RecordType.PROFILE, RecordType.PERSONA -> teal
    RecordType.CHAT_LOG -> iris
    RecordType.QUESTION -> sage
}

@Composable
private fun RecordType.label(): String = stringResource(
    when (this) {
        RecordType.DIARY -> R.string.type_diary
        RecordType.MOOD -> R.string.type_mood
        RecordType.PROFILE -> R.string.type_profile
        RecordType.CHAT_LOG -> R.string.type_chat_log
        RecordType.PERSONA -> R.string.type_persona
        RecordType.QUESTION -> R.string.type_question
    },
)
