package com.meteor.memory.ui.diagnostics

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteor.memory.R
import com.meteor.memory.ui.components.MeteorCard
import com.meteor.memory.ui.components.MeteorChip
import com.meteor.memory.ui.components.MeteorSectionHeader
import com.meteor.memory.ui.components.MeteorSpacing
import com.meteor.memory.ui.theme.Accent
import com.meteor.memory.ui.theme.LocalAccents
import com.meteor.memory.ui.theme.LocalAnimationsEnabled
import com.meteor.memory.ui.theme.MotionTokens

/**
 * 存储诊断页：刷新 / 重建索引 / 逐文件清单。
 *
 * 配色按状态分配色相，而不是一律用 primary：索引成功用 sage、索引失败用 coral、
 * 正在重建用 amber，已加密的文件用 teal、未识别的用 coral。状态切换时颜色走
 * [MotionTokens.state] 的补间，并受 [LocalAnimationsEnabled] 约束——关掉动效时
 * 直接到位（`snap()`）。
 */
@Composable
fun StorageDiagnosticsScreen(
    onBack: () -> Unit,
    viewModel: StorageDiagnosticsViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val indexSummary by viewModel.indexSummary.collectAsStateWithLifecycle()
    val indexBusy by viewModel.indexBusy.collectAsStateWithLifecycle()
    val indexError by viewModel.indexError.collectAsStateWithLifecycle()
    val accents = LocalAccents.current
    val animationsEnabled = LocalAnimationsEnabled.current

    // 重建索引那条状态行整体换色相：忙碌 / 失败 / 成功各有一个自己的角色，
    // 所以一眼就能分清「正在跑」和「跑完了」。
    val indexAccent: Accent = when {
        indexBusy -> accents.amber
        indexError != null -> accents.coral
        indexSummary != null -> accents.sage
        else -> accents.sky
    }
    val indexStatusColor by animateColorAsState(
        targetValue = indexAccent.base,
        animationSpec = if (animationsEnabled) MotionTokens.state() else snap(),
        label = "diagnostics-index-status",
    )

    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.diagnostics_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = viewModel::refresh,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accents.sky.base,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) { Text(stringResource(R.string.diagnostics_refresh)) }
                Button(
                    onClick = onBack,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accents.teal.container,
                        contentColor = accents.teal.onContainer,
                    ),
                ) { Text(stringResource(R.string.diagnostics_back)) }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 重建索引要跑一会儿，所以它和「正在重建」共用 amber：按下的是琥珀色
            // 按钮，看到的也是琥珀色的进度文字，两者一眼能对上。
            Button(
                onClick = viewModel::rebuildIndex,
                enabled = !indexBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accents.amber.container,
                    contentColor = accents.amber.onContainer,
                ),
            ) {
                Text(stringResource(R.string.diagnostics_rebuild_index))
            }
            when {
                indexBusy -> Text(
                    text = stringResource(R.string.diagnostics_index_running),
                    style = MaterialTheme.typography.bodySmall,
                    color = indexStatusColor,
                )
                indexError != null -> Text(
                    text = stringResource(R.string.diagnostics_index_error, indexError.orEmpty()),
                    style = MaterialTheme.typography.bodySmall,
                    color = indexStatusColor,
                )
                indexSummary != null -> Text(
                    text = stringResource(
                        R.string.diagnostics_index_summary,
                        indexSummary!!.records,
                        indexSummary!!.types,
                        indexSummary!!.persons,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = indexStatusColor,
                )
            }
        }

        snapshot?.let { data ->
            MeteorSectionHeader(
                title = stringResource(R.string.diagnostics_section_files),
                modifier = Modifier.padding(top = MeteorSpacing.sm),
                accent = accents.iris,
                trailing = {
                    MeteorChip(
                        label = stringResource(R.string.diagnostics_count, data.fileCount),
                        accent = accents.iris,
                    )
                },
            )
            Text(
                text = data.rootPath,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(MeteorSpacing.sm),
                contentPadding = PaddingValues(top = MeteorSpacing.sm),
            ) {
                items(data.files, key = { it.relativePath }) { file ->
                    MeteorCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = if (animationsEnabled) MotionTokens.enter<Float>() else null,
                                placementSpec = if (animationsEnabled) MotionTokens.item<IntOffset>() else null,
                                fadeOutSpec = if (animationsEnabled) MotionTokens.exit<Float>() else null,
                            ),
                        accent = if (file.looksEncrypted) accents.teal else accents.coral,
                        contentPadding = MeteorSpacing.md,
                    ) {
                        Text(text = file.relativePath, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = stringResource(
                                if (file.looksEncrypted) R.string.diagnostics_encrypted else R.string.diagnostics_unknown,
                                file.sizeBytes,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (file.looksEncrypted) accents.teal.base else accents.coral.base,
                        )
                        Text(
                            text = file.head,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
