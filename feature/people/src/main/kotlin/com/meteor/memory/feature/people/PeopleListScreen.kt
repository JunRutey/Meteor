package com.meteor.memory.feature.people

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.meteor.memory.core.storage.Relation
import com.meteor.memory.core.ui.MeteorDepthLevel
import com.meteor.memory.core.ui.meteorDepth

/** Row of the people overview. Labels are computed by the caller. */
data class PeopleRow(
    val personId: String,
    val displayName: String,
    val relation: Relation?,
    val secondary: String,
    val tags: List<String> = emptyList(),
)

@Composable
fun relationLabel(relation: Relation?): String = stringResource(
    when (relation) {
        Relation.FAMILY -> R.string.people_relation_family
        Relation.FRIEND -> R.string.people_relation_friend
        Relation.FORMER_FRIEND -> R.string.people_relation_former
        null -> R.string.people_relation_none
    },
)

/**
 * Every label to render for one person.
 *
 * Built-in relations are ordinary tags now (ADR-045), so the tag list is the
 * source of truth. A profile may still carry only the legacy `relation` field,
 * so fold that label back in unless the tag list already has it. An empty
 * result means 未分类.
 */
@Composable
internal fun personTagLabels(relation: Relation?, tags: List<String>): List<String> =
    PeopleTagLibrary.selectedTags(tags, relation?.let { relationLabel(it) })

@Composable
fun PeopleListScreen(
    people: List<PeopleRow>,
    availableTags: List<String>,
    onCreate: (String, Relation?, List<String>) -> Unit,
    onAddTag: (String) -> Unit,
    onDeleteTag: (String) -> Unit,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showCreate by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // 头部三枚低透明度圆：只是氛围，不承载任何信息，因此没有语义节点。
            Box(modifier = Modifier.weight(1f)) {
                PersonDecor(
                    lead = MaterialTheme.colorScheme.primaryContainer,
                    partner = MaterialTheme.colorScheme.secondaryContainer,
                    third = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.matchParentSize(),
                )
                Text(
                    text = stringResource(R.string.people_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { showCreate = true }) { Text(stringResource(R.string.people_create)) }
                TextButton(onClick = onBack) { Text(stringResource(R.string.people_back)) }
            }
        }

        // 空状态卡片随列表出现/消失：弹簧缩放 + 淡入淡出。列表里没人时它就是页面
        // 主体，出现得慢一点、大一点才对得起它占的位置。
        AnimatedVisibility(
            visible = people.isEmpty(),
            enter = scaleIn(animationSpec = PersonMotion.soft(), initialScale = 0.92f) +
                fadeIn(animationSpec = PersonMotion.itemIn()),
            exit = scaleOut(animationSpec = PersonMotion.soft(), targetScale = 0.96f) +
                fadeOut(animationSpec = PersonMotion.itemOut()),
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .meteorDepth(
                        level = MeteorDepthLevel.Card,
                        shape = RoundedCornerShape(22.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    ),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                // 装饰在卡片内部、文字之下：圆角把它裁成卡片的形状，文字对比度仍由
                // surface 决定。
                Box(modifier = Modifier.fillMaxWidth()) {
                    PersonDecor(
                        lead = MaterialTheme.colorScheme.primaryContainer,
                        partner = MaterialTheme.colorScheme.tertiaryContainer,
                        third = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.matchParentSize(),
                    )
                    Text(
                        text = stringResource(R.string.people_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = 4.dp,
                end = 16.dp,
                bottom = 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // key 是 personId，不含下标：插入一个人不会让后面所有卡片失效。
            items(people, key = { it.personId }) { row ->
                // 头像色相取自 personId 而不是列表下标：插入或删除一个人不会让其余
                // 所有头像同时变色。
                val (avatarContainer, avatarInk) = personAvatarColors(row.personId.hashCode())
                Card(
                    // animateItem: a newly created or deleted person used to make
                    // every following card jump; the list is small, so the cost
                    // of the placement animation is negligible.
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem(
                            fadeInSpec = PersonMotion.itemIn(),
                            placementSpec = PersonMotion.glide(),
                            fadeOutSpec = PersonMotion.itemOut(),
                        )
                        // A row that is itself a card gets the tightest rung: it
                        // has to read as a tile resting on the page, not as a
                        // slab floating over the rows below it.
                        .meteorDepth(
                            level = MeteorDepthLevel.Control,
                            shape = RoundedCornerShape(20.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        .clickable { onOpen(row.personId) },
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 头像：三个色相轮转的 container 底 + onContainer 字。
                        Surface(
                            modifier = Modifier.size(42.dp),
                            shape = CircleShape,
                            color = avatarContainer,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = row.displayName.trim().firstOrNull()?.toString() ?: "?",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = avatarInk,
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = row.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val primaryLabel = row.relation?.let { relationLabel(it) }
                                val labels = personTagLabels(row.relation, row.tags)
                                if (labels.isEmpty()) {
                                    Text(
                                        text = relationLabel(null),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    labels.forEach { label ->
                                        // 关系标签用 secondary（一个和头像、主色都不同
                                        // 的色相），其余标签退回中性色，扫一眼能分出主次。
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (label == primaryLabel) {
                                                MaterialTheme.colorScheme.secondary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                }
                            }
                            // 联系信息分区：和标签、头像都不同角色，用 tertiary 的墨色。
                            Text(
                                text = row.secondary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        CreatePersonDialog(
            availableTags = availableTags,
            onAddTag = onAddTag,
            onDeleteTag = onDeleteTag,
            onDismiss = { showCreate = false },
            onConfirm = { name, relation, tags ->
                showCreate = false
                onCreate(name, relation, tags)
            },
        )
    }
}

@Composable
private fun CreatePersonDialog(
    availableTags: List<String>,
    onAddTag: (String) -> Unit,
    onDeleteTag: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (String, Relation?, List<String>) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    // ADR-045: a new person starts 未分类. The old 朋友 preselection was saved as
    // a real relation and could not be removed before creating the profile.
    var relation by remember { mutableStateOf(PeopleTagLibrary.NEW_PERSON_RELATION) }
    var tags by remember { mutableStateOf(PeopleTagLibrary.NEW_PERSON_TAGS) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.people_create_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    label = { Text(text = stringResource(R.string.people_name)) },
                    placeholder = { Text(text = stringResource(R.string.people_name_hint)) },
                )
                PersonTagEditor(
                    relation = relation,
                    tags = tags,
                    availableTags = availableTags,
                    onSelectionChanged = { selected, derived ->
                        tags = selected
                        relation = derived
                    },
                    onAddTag = onAddTag,
                    onDeleteTag = onDeleteTag,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim(), relation, tags) },
                enabled = name.isNotBlank(),
            ) {
                Text(stringResource(R.string.people_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.people_cancel)) }
        },
    )
}
