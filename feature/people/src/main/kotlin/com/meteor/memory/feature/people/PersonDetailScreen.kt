package com.meteor.memory.feature.people

import android.text.format.Formatter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteor.memory.core.storage.Relation
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.core.ui.meteorDepth
import com.meteor.memory.feature.editor.MarkdownPreview
import com.meteor.memory.feature.editor.MediaBlockState
import com.meteor.memory.feature.media.MediaGlyph
import com.meteor.memory.feature.media.MediaGlyphKind

/** One aggregated record shown on a person's page. */
data class PersonRecordRow(
    val recordId: String,
    val dateLabel: String,
    val typeLabel: String,
    val title: String? = null,
    val sizeBytes: Long? = null,
)

/**
 * Logical aggregation of one person: profile from the file, records from the
 * index. The two live in different places on disk by design (archive v0.5).
 *
 * The profile has **two** text fields (ADR-023): a one-line 备注 and the
 * Markdown 正文. They are shown — and edited — separately, because until now
 * everything the user typed ended up in the same place under the wrong label.
 *
 * This page scrolls as a whole. The old version kept the header fixed and let
 * only the record list scroll, which cut off a long 正文 on short screens.
 */
@Composable
fun PersonDetailScreen(
    displayName: String,
    relation: Relation?,
    tags: List<String>,
    note: String,
    notes: String,
    records: List<PersonRecordRow>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onEdit: () -> Unit = {},
    resolveImage: (String) -> ImageBitmap? = { null },
    onActivate: (String) -> Unit = {},
    onAddRecord: () -> Unit = {},
    importingAttachments: Boolean = false,
    importedAttachmentCount: Int? = null,
    failedAttachmentCount: Int = 0,
    skippedAttachmentCount: Int = 0,
    attachmentIndexFailed: Boolean = false,
    onDelete: () -> Unit = {},
    deleting: Boolean = false,
    deleteFailed: Boolean = false,
    /** Owner of the media section; empty keeps the "add media" action inert. */
    personId: String = "",
    /** Pictures, videos and audio filed under this person (ADR-052 §5 E). */
    media: List<PersonMediaRow> = emptyList(),
    /**
     * Opens the shared `media/{ref}` viewer/player route. The host owns the
     * navigation; this screen never learns what a ref means.
     */
    onOpenMedia: (String) -> Unit = {},
    /** Asks the host to open the in-app media picker for this person. */
    onAddMedia: (String) -> Unit = {},
    /** Asks the album repository to delete one media file (after confirmation). */
    onDeleteMedia: (String) -> Unit = {},
    mediaImporting: Boolean = false,
    mediaImportSummary: PersonMediaImportSummary? = null,
    mediaLoadFailed: Boolean = false,
    mediaDeleteFailed: Boolean = false,
    /**
     * Tells the body renderer how to draw one `meteor://media/<id>` reference
     * (ADR-052 §5 D, ADR-055). Default draws the neutral "still decrypting"
     * frame, so a caller that does not resolve media sees no broken cards.
     */
    resolveMedia: (String) -> MediaBlockState = { MediaBlockState.Pending },
) {
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        DetailTopBar(
            onBack = onBack,
            onEdit = onEdit,
            onRequestDelete = { confirmingDelete = true },
            deleting = deleting,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 14.dp,
                bottom = 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ProfileHero(
                    displayName = displayName,
                    relation = relation,
                    tags = tags,
                    note = note,
                    // 同一个 seed（personId）→ 列表页与详情页给同一个人同一种头像底色。
                    avatarSeed = personId.hashCode(),
                )
            }

            if (deleteFailed) {
                item { StatusLine(stringResource(R.string.people_delete_failed), error = true) }
            }

            item {
                SectionCard(title = stringResource(R.string.people_note_section)) {
                    if (note.isBlank()) {
                        Placeholder(stringResource(R.string.people_note_empty))
                    } else {
                        Text(text = note, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            item {
                SectionCard(title = stringResource(R.string.people_body_section)) {
                    if (notes.isBlank()) {
                        Placeholder(stringResource(R.string.people_body_empty))
                    } else {
                        MarkdownPreview(
                            body = notes,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                            resolveImage = resolveImage,
                            onActivate = onActivate,
                            resolveMedia = resolveMedia,
                        )
                    }
                }
            }

            item {
                PersonMediaSection(
                    personId = personId,
                    rows = media,
                    onOpenMedia = onOpenMedia,
                    onAddMedia = onAddMedia,
                    onDeleteMedia = onDeleteMedia,
                    importing = mediaImporting,
                    importSummary = mediaImportSummary,
                    loadFailed = mediaLoadFailed,
                    deleteFailed = mediaDeleteFailed,
                )
            }

            item {
                SectionHeader(
                    title = stringResource(R.string.people_records),
                    action = stringResource(
                        if (importingAttachments) {
                            R.string.people_record_importing
                        } else {
                            R.string.people_record_add
                        },
                    ),
                    onAction = onAddRecord,
                    enabled = !importingAttachments,
                )
            }

            importedAttachmentCount?.let { imported ->
                item {
                    StatusLine(
                        stringResource(
                            R.string.people_record_import_summary,
                            imported,
                            failedAttachmentCount,
                        ),
                    )
                }
            }
            if (skippedAttachmentCount > 0) {
                item {
                    StatusLine(
                        stringResource(
                            R.string.people_record_import_skipped,
                            skippedAttachmentCount,
                        ),
                    )
                }
            }
            if (attachmentIndexFailed) {
                item { StatusLine(stringResource(R.string.people_record_index_failed), error = true) }
            }

            if (records.isEmpty()) {
                item { EmptyCard(stringResource(R.string.people_records_empty)) }
            }

            items(records, key = { it.recordId }) { row ->
                RecordCard(
                    row = row,
                    modifier = Modifier.animateItem(
                        fadeInSpec = PersonMotion.itemIn(),
                        placementSpec = PersonMotion.glide(),
                        fadeOutSpec = PersonMotion.itemOut(),
                    ),
                )
            }
        }
    }

    if (confirmingDelete) {
        DeleteDialog(
            displayName = displayName,
            deleting = deleting,
            onDismiss = { if (!deleting) confirmingDelete = false },
            onConfirm = {
                confirmingDelete = false
                onDelete()
            },
        )
    }
}

@Composable
private fun DetailTopBar(
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onRequestDelete: () -> Unit,
    deleting: Boolean,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val backDescription = stringResource(R.string.people_back)
    val editDescription = stringResource(R.string.people_edit)
    val moreDescription = stringResource(R.string.people_more_actions)
    // 菜单开着时「⋯」转 90°：小而脆的弹簧（MotionTokens.bouncy()），只是状态提示，
    // 语义仍由原来的 contentDescription 承担。
    val moreRotation by animateFloatAsState(
        targetValue = if (menuExpanded) 90f else 0f,
        animationSpec = PersonMotion.bouncy(),
        label = "personMoreRotation",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(44.dp)
                .semantics { contentDescription = backDescription },
        ) {
            PersonIcon(PersonIconKind.Back, iconSize = 22.dp)
        }
        Text(
            text = stringResource(R.string.people_detail_title),
            modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        IconButton(
            onClick = onEdit,
            modifier = Modifier
                .size(44.dp)
                .semantics { contentDescription = editDescription },
        ) {
            MediaGlyph(
                MediaGlyphKind.Edit,
                iconSize = 22.dp,
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier
                    .size(44.dp)
                    .semantics { contentDescription = moreDescription },
            ) {
                PersonIcon(
                    PersonIconKind.More,
                    modifier = Modifier.rotate(moreRotation),
                    iconSize = 22.dp,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    // `DropdownMenuItem` hard-codes a bounded ripple and does not
                    // clip, so its press feedback is a rectangle. Clipping to the
                    // same shape the menu uses keeps it inside the panel.
                    modifier = Modifier.clip(RoundedCornerShape(14.dp)),
                    text = {
                        Text(
                            text = stringResource(R.string.people_delete),
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    enabled = !deleting,
                    onClick = {
                        menuExpanded = false
                        onRequestDelete()
                    },
                )
            }
        }
    }
}

@Composable
private fun ProfileHero(
    displayName: String,
    relation: Relation?,
    tags: List<String>,
    note: String,
    avatarSeed: Int,
) {
    val initial = displayName.trim().firstOrNull()?.toString() ?: "?"
    val (avatarContainer, avatarInk) = personAvatarColors(avatarSeed)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .meteorDepth(
                level = MeteorDepthLevel.Card,
                shape = RoundedCornerShape(24.dp),
                tint = MaterialTheme.colorScheme.primary,
            ),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // 头部装饰：三个色相各一枚低透明度圆，裁在卡片圆角之内。不承载信息，
            // 所以没有语义节点；透明度压得很低，名字的对比度仍由 surface 决定。
            PersonDecor(
                lead = MaterialTheme.colorScheme.primaryContainer,
                partner = MaterialTheme.colorScheme.secondaryContainer,
                third = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.matchParentSize().clip(RoundedCornerShape(24.dp)),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier.size(64.dp),
                    shape = CircleShape,
                    color = avatarContainer,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    ),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = initial,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = avatarInk,
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = displayName.ifBlank { stringResource(R.string.people_detail_unnamed) },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val emphasizedLabel = relation?.let { relationLabel(it) }
                        val labels = personTagLabels(relation, tags)
                        if (labels.isEmpty()) {
                            TagPill(label = relationLabel(null), emphasized = false)
                        } else {
                            labels.forEach { label ->
                                TagPill(label = label, emphasized = label == emphasizedLabel)
                            }
                        }
                    }
                    if (note.isNotBlank()) {
                        // 备注属于「联系信息」那一类，和标签不同角色，用 tertiary 的墨色。
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TagPill(label: String, emphasized: Boolean) {
    // 关系标签走 secondary 这一个色相（与列表页的关系标签同一角色），其余标签留在
    // 中性色上：一眼能看出「这个人跟我的关系」和「其他标签」的区别。
    val container = if (emphasized) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val border = if (emphasized) {
        MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val ink = if (emphasized) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = container,
        border = BorderStroke(1.dp, border),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium,
            color = ink,
            maxLines = 1,
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .meteorDepth(
                level = MeteorDepthLevel.Card,
                shape = RoundedCornerShape(22.dp),
                tint = MaterialTheme.colorScheme.primary,
            ),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                // 备注 / 正文这两块纯阅读内容的标题留在 primary：真正的主色只给
                // 「这个人是谁」和「这块是关于他的什么」，不撒得到处都是。
                color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}

@Composable
internal fun SectionHeader(
    title: String,
    action: String,
    onAction: () -> Unit,
    enabled: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            // 记录/媒体这类「可操作分区」的标题走 secondary：和 SectionCard 里的
            // 备注/正文标题（primary）区分开，扫一眼就知道哪块有动作。
            color = MaterialTheme.colorScheme.secondary,
        )
        TextButton(onClick = onAction, enabled = enabled) {
            Text(text = action, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun RecordCard(row: PersonRecordRow, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .meteorDepth(
                level = MeteorDepthLevel.Control,
                shape = RoundedCornerShape(18.dp),
                tint = MaterialTheme.colorScheme.secondary,
            ),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, top = 10.dp, end = 6.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = row.title ?: row.typeLabel,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (row.title != null) {
                        // 记录类型走 tertiary：卡片里 title / 类型 / 日期三层各用一个
                        // 角色，层次不靠字号硬撑。
                        Text(
                            text = row.typeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                        row.sizeBytes?.let { size ->
                            Text(
                                text = Formatter.formatShortFileSize(LocalContext.current, size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        text = row.dateLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun EmptyCard(message: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .meteorDepth(
                level = MeteorDepthLevel.Control,
                shape = RoundedCornerShape(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            ),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun StatusLine(message: String, error: Boolean = false) {
    Text(
        text = message,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        style = MaterialTheme.typography.bodySmall,
        color = if (error) {
            MaterialTheme.colorScheme.error
        } else {
            // 成功/进度类提示走 secondary：和分区标题、错误色都不撞。
            MaterialTheme.colorScheme.secondary
        },
    )
}

@Composable
private fun Placeholder(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DeleteDialog(
    displayName: String,
    deleting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.people_delete_confirm_title)) },
        text = {
            Text(
                stringResource(
                    R.string.people_delete_confirm_body,
                    displayName.ifBlank { stringResource(R.string.people_detail_unnamed) },
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !deleting) {
                Text(
                    text = stringResource(
                        if (deleting) R.string.people_deleting else R.string.people_delete_confirm_action,
                    ),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !deleting) {
                Text(stringResource(R.string.people_cancel))
            }
        },
    )
}
